package com.example.churchmusicplayer.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.churchmusicplayer.BuildConfig
import com.example.churchmusicplayer.data.ServerAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Where an update stands. What an activity has to do for it, it does on seeing the step. */
sealed interface UpdateStep {
    data object Idle : UpdateStep

    /** This device has not let the app install anything yet: its settings screen has to be opened. */
    data object NeedsPermission : UpdateStep

    /** percent is null when the server did not say how large the file is. */
    data class Downloading(val percent: Int?) : UpdateStep

    /** Received whole. Android takes the screen from here, so the tablet's pin comes off first. */
    data object Ready : UpdateStep
    data object Installing : UpdateStep

    /** Android asks the person itself, with this. */
    data class Confirm(val ask: Intent) : UpdateStep
}

enum class UpdateFailure(val message: String) {
    DOWNLOAD("새 버전을 받지 못했습니다. 다시 눌러 주십시오"),
    INSTALL("새 버전을 설치하지 못했습니다. 다시 눌러 주십시오"),

    /** The device's own guard, as Play Protect is, which another press does not get past. */
    BLOCKED("이 기기가 설치를 막았습니다. 방송실에 알려 주십시오"),
}

/**
 * Fetches this app's newest APK from the media server and hands it to Android.
 *
 * The file goes straight into Android's own install session as it arrives, so
 * nothing is left on the device by one that fails. Android checks the rest:
 * another app, another key or an older version is refused there.
 */
class AppUpdater(private val app: Context, private val scope: CoroutineScope) {
    private val _step = MutableStateFlow<UpdateStep>(UpdateStep.Idle)
    val step: StateFlow<UpdateStep> = _step

    private val _failure = MutableStateFlow<UpdateFailure?>(null)
    val failure: StateFlow<UpdateFailure?> = _failure

    private val installer = app.packageManager.packageInstaller
    private var sessionId: Int? = null

    private val answers = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onAnswer(intent)
    }

    init {
        ContextCompat.registerReceiver(app, answers, IntentFilter(ANSWER), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun start() {
        if (_step.value != UpdateStep.Idle) return
        if (mayInstall()) download() else _step.value = UpdateStep.NeedsPermission
    }

    /**
     * Back from the settings screen. Note(yoochan.kim): Android 11 ends the app as
     * the switch is turned on, so this may be a new process that never saw start().
     */
    fun permissionAnswered() {
        if (mayInstall()) download() else _step.value = UpdateStep.Idle
    }

    fun install() {
        val id = sessionId ?: return
        if (_step.value != UpdateStep.Ready) return
        _step.value = UpdateStep.Installing
        Relaunch.expect(app)
        try {
            installer.openSession(id).use { it.commit(answerTo(id).intentSender) }
        } catch (error: Exception) {
            fail(UpdateFailure.INSTALL, error)
        }
    }

    /**
     * Android's question is off the screen and [ANSWER_WAIT_MS] went by with no
     * answer. Note(yoochan.kim): some versions say nothing when it is dismissed by
     * a touch beside it, so that is taken as no.
     */
    fun unanswered() {
        if (_step.value !is UpdateStep.Confirm) return
        Relaunch.forget(app)
        _step.value = UpdateStep.Idle
    }

    fun failed(failure: UpdateFailure) = fail(failure, null)

    fun dismissFailure() {
        _failure.value = null
    }

    fun close() = app.unregisterReceiver(answers)

    private fun mayInstall() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || app.packageManager.canRequestPackageInstalls()

    private fun download() {
        _step.value = UpdateStep.Downloading(0)
        scope.launch(Dispatchers.IO) {
            try {
                fetch()
                _step.value = UpdateStep.Ready
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                fail(UpdateFailure.DOWNLOAD, error)
            }
        }
    }

    private suspend fun fetch() {
        sessionId = null
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val connection = URL(ServerAddress.of(app) + "apk/" + BuildConfig.FLAVOR).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        // Note(yoochan.kim): asked for as it is, or the length stops being told
        connection.setRequestProperty("Accept-Encoding", "identity")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val length = connection.contentLength.toLong()
            val id = installer.createSession(params())
            sessionId = id
            installer.openSession(id).use { session ->
                session.openWrite("app", 0, length).use { out ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        var received = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            received += read
                            _step.value = UpdateStep.Downloading(if (length > 0) (received * 100 / length).toInt() else null)
                        }
                        if (length > 0 && received != length) throw IOException("Cut short at $received of $length")
                        session.fsync(out)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun params() = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(app.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
    }

    private fun answerTo(id: Int): PendingIntent {
        // Note(yoochan.kim): mutable, since Android writes its answer into it
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            app, id, Intent(ANSWER).setPackage(app.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }

    private fun onAnswer(intent: Intent) {
        // An earlier try, let go of as this one started.
        if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != sessionId) return
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (ask != null) _step.value = UpdateStep.Confirm(ask) else fail(UpdateFailure.INSTALL, null)
            }
            PackageInstaller.STATUS_SUCCESS -> _step.value = UpdateStep.Idle
            else -> {
                val why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                val refused = IOException("Install refused, $status: $why")
                when {
                    // Note(yoochan.kim): Android gives a guard's refusal the same status as a person's no, and only the words differ.
                    status == PackageInstaller.STATUS_FAILURE_BLOCKED || why.orEmpty().contains(BY_GUARD) ->
                        fail(UpdateFailure.BLOCKED, refused)
                    // The person said no: nothing to tell them.
                    status == PackageInstaller.STATUS_FAILURE_ABORTED -> {
                        Log.i(TAG, "Update not installed", refused)
                        Relaunch.forget(app)
                        _step.value = UpdateStep.Idle
                    }
                    else -> fail(UpdateFailure.INSTALL, refused)
                }
            }
        }
    }

    private fun fail(failure: UpdateFailure, error: Exception?) {
        Log.w(TAG, "Update failed: $failure", error)
        Relaunch.forget(app)
        _failure.value = failure
        _step.value = UpdateStep.Idle
    }

    companion object {
        private const val TAG = "AppUpdater"
        private const val ANSWER = "com.example.churchmusicplayer.INSTALL_ANSWER"
        private const val BY_GUARD = "INSTALL_FAILED_VERIFICATION"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val BUFFER_BYTES = 64 * 1024

        /** How long Android may take to install, with this app in front again, before it is taken as a no. */
        const val ANSWER_WAIT_MS = 30_000L
    }
}
