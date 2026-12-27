package com.example.churchmusicplayer.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.churchmusicplayer.MainActivity

/**
 * Opens the app again once it has updated itself, since Android ends it to
 * install. Only then: an APK put on by hand opens nothing. Where Android does
 * not let an app open itself, nothing happens and the person opens it.
 */
class Relaunch : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val since = System.currentTimeMillis() - prefs(context).getLong(KEY, 0)
        forget(context)
        if (since !in 0..WITHIN_MS) return
        // Note(yoochan.kim): Android may bring back the screen it ended as well; that one is used, not a second put over it.
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
        )
    }

    companion object {
        private const val PREFS = "update"
        private const val KEY = "installingAt"
        private const val WITHIN_MS = 10 * 60_000L

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // Note(yoochan.kim): commit, not apply, as the process may be gone a moment later
        fun expect(context: Context) {
            prefs(context).edit().putLong(KEY, System.currentTimeMillis()).commit()
        }

        fun forget(context: Context) {
            prefs(context).edit().remove(KEY).commit()
        }
    }
}
