package com.example.churchmusicplayer.data

import android.os.SystemClock
import com.example.churchmusicplayer.BuildConfig
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.engineio.client.transports.Polling
import io.socket.engineio.client.transports.WebSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val CONNECT_TIMEOUT_MS = 45_000L
private const val TIME_TIMEOUT_MS = 5_000
private const val PING_CHECK_INTERVAL_MS = 15_000L
private const val PING_SILENCE_LIMIT_MS = 45_000L
private const val GRACE_PERIOD_MS = 3_000L

/**
 * The one connection to the media server, and the only place that knows the
 * wire protocol exists.
 *
 * Protocol v1 in three moves: say hello, write an attribute, invoke a command.
 * What comes back is a ready payload describing the server, state patches
 * carrying whatever changed, and a refusal when something is not allowed.
 */
/**
 * @param serverUrl where the media server is, read afresh on every connect —
 *   the address is a setting on this device, so a corrected one has to take
 *   effect on the next attempt rather than the next launch.
 * @param clientName what this device calls itself, for the admin to read.
 */
class SocketManager(
    private val serverUrl: () -> String,
    private val clientName: String,
    private val clock: ChurchClock,
) {
    private lateinit var socket: Socket
    private var isInitialized = false
    private var lastPingTime: Long = 0
    private var pingCheckJob: Job? = null
    private var gracePeriodJob: Job? = null
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus

    /** What the server said it is. Empty until the handshake completes. */
    private val _ready = MutableStateFlow<ServerInfo?>(null)
    val ready: StateFlow<ServerInfo?> = _ready

    /** Attribute values, merged from patches as they arrive. */
    private val _state = MutableStateFlow(JSONObject())
    val state: StateFlow<JSONObject> = _state

    /** The most recent refusal, for the screen to explain. */
    private val _rejection = MutableStateFlow<Rejection?>(null)
    val rejection: StateFlow<Rejection?> = _rejection

    /** A chat message the server did not take. */
    private val _chatRefusals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val chatRefusals: SharedFlow<Unit> = _chatRefusals

    /** This device's public key, made on the first connect rather than at launch, since making it takes a moment. */
    private val deviceKey: String? by lazy { DeviceKey.publicKey() }

    fun initSocket() {
        if (isInitialized) return
        try {
            _connectionStatus.value = ConnectionStatus.Connecting

            // The standalone server uses the default Socket.IO path; the old
            // Next.js one served it under /api/socket.
            //
            // Note(yoochan.kim): forceNew because IO.socket() otherwise hands
            // back a cached socket for an address already seen. Pressing 다시
            // 연결하기 would then add a second set of handlers to a socket that
            // is already in whatever state it got stuck in, rather than
            // starting the connection over.
            val options = IO.Options().apply {
                timeout = CONNECT_TIMEOUT_MS
                forceNew = true
                // Note(yoochan.kim): websocket first. Socket.IO otherwise opens
                // on HTTP long-polling and upgrades, and the tablet's upgrade
                // never lands — it stays on polling and every press takes a
                // visible moment. Polling is kept behind it, so a device that
                // cannot hold a websocket still connects.
                transports = arrayOf(WebSocket.NAME, Polling.NAME)
            }

            val fresh = IO.socket(serverUrl(), options)
            socket = fresh
            registerHandlers(fresh)

            fresh.connect()
            startPingCheck()
            isInitialized = true
        } catch (e: Exception) {
            _connectionStatus.value = ConnectionStatus.Error("초기화 실패: ${e.message}")
        }
    }

    /**
     * Handlers belong to one connection.
     *
     * Note(yoochan.kim): each checks that it is still the current socket before
     * doing anything. A socket for an address that has since been corrected
     * goes on failing in the background, and its errors used to be reported as
     * if they were the new connection's — the panel would say 연결중 and then
     * fall back to 연결 끊김 while the new socket was in fact fine.
     */
    private fun registerHandlers(target: Socket) {
        fun stale(): Boolean = !::socket.isInitialized || socket !== target

        target.on(Protocol.S2C.PING) { args ->
            if (stale()) return@on
            lastPingTime = System.currentTimeMillis()
            val beat = args.firstOrNull() as? JSONObject ?: return@on
            clock.sync(beat.optString("at"), beat.optDouble("offsetSec", 0.0))
        }

        target.on(Socket.EVENT_CONNECT) {
            if (stale()) return@on
            lastPingTime = System.currentTimeMillis()
            gracePeriodJob?.cancel()
            // Identify before anything else: the server refuses writes until a
            // client has said which protocol version it speaks.
            emit(Protocol.C2S.HELLO, JSONObject().apply {
                put("client", clientName)
                put("protocolVersion", Protocol.VERSION)
                // Note(yoochan.kim): left out where there is no key, as an app
                // from before keys did, and the device is known by its name.
                deviceKey?.let { put("deviceKey", it) }
                put("showsChat", true)
            })
        }

        target.on(Protocol.S2C.READY) { args ->
            if (stale()) return@on
            val payload = args.firstOrNull() as? JSONObject ?: return@on
            val info = ServerInfo.from(payload)
            _ready.value = info
            _connectionStatus.value =
                if (info.accepted) ConnectionStatus.Connected
                else ConnectionStatus.Outdated
            // The key given at hello counts only once this connection's
            // challenge is signed with it. A server from before keys sends no
            // challenge and does not list the command, so nothing is sent.
            val challenge = payload.optString("challenge")
            if (info.accepted && deviceKey != null && challenge.isNotEmpty() && info.supportsCommand(Protocol.Command.PROVE_DEVICE)) {
                DeviceKey.sign(challenge)?.let { invoke(Protocol.Command.PROVE_DEVICE, JSONObject().put("signature", it)) }
            }
            // Note(yoochan.kim): the heartbeat is 30s apart, so the clock asks once as it connects rather than sitting empty until then.
            if (info.accepted) coroutineScope.launch { askTime() }
        }

        target.on(Protocol.S2C.STATE) { args ->
            if (stale()) return@on
            val patch = args.firstOrNull() as? JSONObject ?: return@on
            // A patch carries only what changed, so it is merged rather than
            // swapped in — dropping the rest would blank fields nobody touched.
            // Note(yoochan.kim): what did not change stays the same object, so a
            // whole conversation is not read again for every step of a volume drag.
            val current = _state.value
            val merged = JSONObject()
            for (key in current.keys()) merged.put(key, current.get(key))
            for (key in patch.keys()) merged.put(key, patch.get(key))
            _state.value = merged
        }

        target.on(Protocol.S2C.REJECTED) { args ->
            if (stale()) return@on
            val payload = args.firstOrNull() as? JSONObject ?: return@on
            val target2 = payload.optString("target")
            val reason = RejectReason.of(payload.optString("reason"))
            // Note(yoochan.kim): a locked fader is inert, not a conversation
            if (target2 == Protocol.Attribute.VOLUME && reason == RejectReason.DEVICE_BUSY) return@on
            // Nor is a proof the server did not take: the device stays known by
            // its name, and the person at the panel has nothing to do about it.
            if (target2 == Protocol.Command.PROVE_DEVICE) return@on
            // Nor what was read: nobody pressed for it.
            if (target2 == Protocol.Command.CONFIRM_OWN_CHAT) return@on
            // A message refused is said under the message itself.
            if (target2 == Protocol.Command.SEND_CHAT) {
                _chatRefusals.tryEmit(Unit)
                return@on
            }
            _rejection.value = Rejection(target = target2, reason = reason, at = System.currentTimeMillis())
        }

        target.on(Socket.EVENT_CONNECT_ERROR) { if (!stale()) handleDisconnection() }
        target.on(Socket.EVENT_DISCONNECT) { if (!stale()) handleDisconnection() }
    }

    /** Sets one attribute. A refusal comes back separately, as a rejection. */
    fun write(field: String, value: Any) {
        emit(Protocol.C2S.WRITE, JSONObject().apply {
            put("field", field)
            put("value", value)
        })
    }

    fun invoke(command: String, args: JSONObject = JSONObject()) {
        emit(Protocol.C2S.INVOKE, JSONObject().apply {
            put("command", command)
            put("args", args)
        })
    }

    // Note(yoochan.kim): no read() here on purpose — the server sends the whole
    // state right after ready, so connecting is already asking.

    private fun emit(event: String, payload: JSONObject) {
        if (::socket.isInitialized) socket.emit(event, payload)
    }

    fun clearRejection() {
        _rejection.value = null
    }

    /**
     * Church time from the server's `GET /time`, counted as heard halfway
     * through the round trip. A server from before it simply leaves the clock
     * to the next heartbeat.
     */
    private fun askTime() {
        try {
            val connection = URL(serverUrl() + "time").openConnection() as HttpURLConnection
            connection.connectTimeout = TIME_TIMEOUT_MS
            connection.readTimeout = TIME_TIMEOUT_MS
            val sentAt = SystemClock.elapsedRealtime()
            val body = try {
                if (connection.responseCode != 200) return
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
            val heardAt = (sentAt + SystemClock.elapsedRealtime()) / 2
            val answer = JSONObject(body)
            clock.sync(answer.optString("churchTime"), answer.optDouble("offsetSec", 0.0), heardAt)
        } catch (_: Exception) {
            // Nothing to say: the next heartbeat sets the clock.
        }
    }

    private fun startPingCheck() {
        // Note(yoochan.kim): one watchdog at a time. Every reconnect used to
        // start another and leave the last one running.
        pingCheckJob?.cancel()
        pingCheckJob = coroutineScope.launch {
            while (isActive) {
                delay(PING_CHECK_INTERVAL_MS)
                val silence = System.currentTimeMillis() - lastPingTime
                if (silence > PING_SILENCE_LIMIT_MS && _connectionStatus.value == ConnectionStatus.Connected) {
                    handleDisconnection()
                }
            }
        }
    }

    private fun handleDisconnection() {
        when (_connectionStatus.value) {
            is ConnectionStatus.Connected -> {
                _connectionStatus.value = ConnectionStatus.GracePeriod(System.currentTimeMillis())
                startGracePeriod()
            }
            is ConnectionStatus.GracePeriod -> {
                // Already counting down; nothing to do.
            }
            else -> {
                _connectionStatus.value = ConnectionStatus.Disconnected
            }
        }
    }

    private fun startGracePeriod() {
        gracePeriodJob?.cancel()
        gracePeriodJob = coroutineScope.launch {
            delay(GRACE_PERIOD_MS)
            if (_connectionStatus.value is ConnectionStatus.GracePeriod) {
                _connectionStatus.value = ConnectionStatus.Disconnected
            }
        }
    }

    /**
     * Ends the current connection and everything listening to it.
     *
     * `off()` before `disconnect()` on purpose: a socket that is merely
     * disconnected keeps its handlers and goes on retrying in the background,
     * and its failures would be read as the next connection's.
     */
    private fun teardown() {
        if (::socket.isInitialized) {
            socket.off()
            socket.disconnect()
        }
        pingCheckJob?.cancel()
        gracePeriodJob?.cancel()
    }

    fun reconnect() {
        teardown()
        // The handshake and every attribute arrive again, so nothing is kept
        // from a connection that is gone.
        _ready.value = null
        _state.value = JSONObject()
        isInitialized = false
        initSocket()
    }

    fun disconnect() {
        teardown()
        coroutineScope.cancel()
        isInitialized = false
    }
}

/** What the server told us about itself in the ready payload. */
data class ServerInfo(
    val protocolVersion: Int,
    val accepted: Boolean,
    val attributes: Set<String>,
    val commands: Set<String>,
    val songs: List<Song>,
    val contact: Helpline,
) {
    fun supportsCommand(command: String): Boolean = command in commands

    companion object {
        fun from(payload: JSONObject): ServerInfo = ServerInfo(
            protocolVersion = payload.optInt("protocolVersion"),
            accepted = payload.optBoolean("accepted"),
            attributes = payload.optJSONArray("attributes").toStringSet(),
            commands = payload.optJSONArray("commands").toStringSet(),
            songs = payload.optJSONArray("songs").let { array ->
                buildList {
                    for (i in 0 until (array?.length() ?: 0)) {
                        val song = array!!.optJSONObject(i) ?: continue
                        add(Song(id = song.optString("id"), title = song.optString("title")))
                    }
                }
            },
            contact = Helpline.from(payload.optJSONObject("contact")),
        )

        private fun org.json.JSONArray?.toStringSet(): Set<String> =
            buildSet { for (i in 0 until (this@toStringSet?.length() ?: 0)) add(this@toStringSet!!.optString(i)) }
    }
}

/** A refusal, kept with its arrival time so the screen can let it fade. */
data class Rejection(val target: String, val reason: RejectReason, val at: Long)

sealed interface ConnectionStatus {
    data object Connected : ConnectionStatus
    data object Connecting : ConnectionStatus
    data object Disconnected : ConnectionStatus
    data class GracePeriod(val startTime: Long) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus

    /** The server refused this version; reconnecting cannot fix it, only an update can. */
    data object Outdated : ConnectionStatus
}
