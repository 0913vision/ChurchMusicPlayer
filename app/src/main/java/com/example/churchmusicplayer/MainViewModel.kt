package com.example.churchmusicplayer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.churchmusicplayer.data.*
import com.example.churchmusicplayer.update.AppUpdater
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val VOLUME_WRITE_INTERVAL_MS = 80L
// Note(yoochan.kim): the protocol's own pace for a console drag
private const val LEVEL_WRITE_INTERVAL_MS = 100L

/** How often a device out of the server's reach looks at whose hours these are. */
private const val DUTY_CHECK_MS = 5_000L

@OptIn(FlowPreview::class)
class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    // Note(yoochan.kim): the address is a setting on this device, not a fact
    // about the app — see ServerAddress
    private val churchClock = ChurchClock()
    private val socketManager = SocketManager({ ServerAddress.of(app) }, DeviceName.of(app), churchClock)

    /** Church time, once the server has said it. */
    val clock: StateFlow<ChurchClock.Anchor?> = churchClock.anchor

    val connectionStatus = socketManager.connectionStatus
    val rejection = socketManager.rejection

    private val state = socketManager.state
    private val ready = socketManager.ready

    val volume: StateFlow<Int> = state.mapState { it.optInt(Protocol.Attribute.VOLUME, 0) }
    val isPlaying: StateFlow<Boolean> =
        state.mapState { it.optString(Protocol.Attribute.PLAYBACK) == Protocol.Playback.PLAYING }
    val currentSong: StateFlow<String> = state.mapState { it.optString(Protocol.Attribute.SONG) }

    /** The device is mid-transition, so audio writes will be refused. */
    val processing: StateFlow<Boolean> = state.mapState { it.optBoolean(Protocol.Attribute.AUDIO_LOCK) }

    /** An admin has closed the gate; nothing this app sends will be accepted. */
    val adminLocked: StateFlow<Boolean> = state.mapState { it.optBoolean(Protocol.Attribute.ADMIN_LOCK) }

    /** Granted admin from the admin web, so the gate does not close this device. */
    val isAdmin: StateFlow<Boolean> = state.mapState { it.optBoolean(Protocol.Attribute.IS_ADMIN) }

    /** What the server is running, if anything — the reason a gate is closed. */
    val flow: StateFlow<FlowStatus> = state.mapState { readFlow(it) }

    /**
     * A button per song the server offers, in the order it lists them. The app
     * holds no list of its own, so a song added to the server's manifest shows
     * up here on the next connection without a release.
     */
    val songChoices: StateFlow<List<Song>> = ready.mapState { info -> info?.songs.orEmpty() }

    /** With no song to play, the transport has nothing to do. */
    val canPlay: StateFlow<Boolean> = songChoices.mapState { choices -> choices.isNotEmpty() }

    /**
     * Whether the selected song is what is actually sounding.
     *
     * A flow puts its own track on the deck without touching which song is
     * selected, so during one the selection describes what will come back
     * afterwards — not what is playing now. Ticking it then would name the
     * wrong music.
     */
    val songIsLive: StateFlow<Boolean> = flow.mapState { it !is FlowStatus.Playing }

    /**
     * Who to call when something is wrong, as the server names them.
     *
     * It changes with the services' hours, so the attribute is followed and the
     * handshake's is for a server from before it. Kept on the device, because
     * the screen that needs it most is the one shown when the server is out of
     * reach; there the hours kept with it are looked at again every few seconds.
     */
    val helpline: StateFlow<Helpline> = combine(state, ready, connectionStatus, everyFewSeconds()) { all, info, status, _ ->
        val told = Helpline.from(all.optJSONObject(Protocol.Attribute.CONTACT))
        val live = if (told is Helpline.Known) told else info?.contact ?: Helpline.Unknown
        val reachable = status is ConnectionStatus.Connected || status is ConnectionStatus.GracePeriod
        if (reachable && live is Helpline.Known) live else ContactStore.last(app)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ContactStore.last(app))

    /** This device's conversation with 방송실. */
    val chat = Chat(
        app, viewModelScope,
        deliver = { id, text ->
            val connected = connectionStatus.value == ConnectionStatus.Connected
            if (connected) socketManager.invoke(Protocol.Command.SEND_CHAT, JSONObject().put("id", id).put("text", text))
            connected
        },
        tellRead = { upTo ->
            if (ready.value?.supportsCommand(Protocol.Command.CONFIRM_OWN_CHAT) == true) {
                socketManager.invoke(Protocol.Command.CONFIRM_OWN_CHAT, JSONObject().put("upTo", upTo))
            }
        },
    )

    /** False only once the server has said what it does and chat is not in it. */
    val hasChat: StateFlow<Boolean> = ready.mapState { it?.supportsCommand(Protocol.Command.SEND_CHAT) ?: true }

    /**
     * The inputs the desk offers, named by the server and in its order — the app
     * holds no list of its own, so rewiring or renaming one at the church never
     * means reinstalling this app.
     */
    val consoleInputs: StateFlow<List<ConsoleInput>> = state.mapState { readConsoleInputs(it) }

    /** The version of this app, for this kind of device, that the server has to give. */
    val release: StateFlow<AppRelease> = state.mapState { readRelease(it) }

    /** Note(yoochan.kim): here rather than on the settings page, so leaving the page does not stop it. */
    val updater = AppUpdater(app, viewModelScope)

    // Note(yoochan.kim): a drag fires per pixel; the device wants only the latest
    private val volumeWrites = MutableSharedFlow<Int>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val levelWrites = MutableSharedFlow<Pair<String, Double>>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        viewModelScope.launch { socketManager.initSocket() }
        viewModelScope.launch {
            ready.collect { info -> (info?.contact as? Helpline.Known)?.let { ContactStore.remember(app, it) } }
        }
        viewModelScope.launch {
            state.map { it.optJSONObject(Protocol.Attribute.CONTACTS) to it.optJSONObject(Protocol.Attribute.CONTACT) }
                .distinctUntilChanged()
                .collect { (contacts, contact) ->
                    if (contacts != null) ContactStore.rememberRoster(app, contacts, contact)
                }
        }
        viewModelScope.launch { churchClock.ahead.collect { ahead -> ahead?.let { ContactStore.rememberAhead(app, it) } } }
        viewModelScope.launch {
            state.map { it.optJSONObject(Protocol.Attribute.CHAT) }.distinctUntilChanged().collect { chat.receive(it) }
        }
        viewModelScope.launch { socketManager.chatRefusals.collect { chat.refused() } }
        viewModelScope.launch {
            volumeWrites.sample(VOLUME_WRITE_INTERVAL_MS).collect {
                socketManager.write(Protocol.Attribute.VOLUME, it)
            }
        }
        viewModelScope.launch {
            levelWrites.sample(LEVEL_WRITE_INTERVAL_MS).collect { (input, db) ->
                socketManager.invoke(
                    Protocol.Command.SET_CONSOLE_INPUT_LEVEL,
                    JSONObject().put("input", input).put("db", db),
                )
            }
        }
        viewModelScope.launch {
            state.collect { all ->
                if (all.has(Protocol.Attribute.CLOCK_OFFSET)) churchClock.setOffset(all.optDouble(Protocol.Attribute.CLOCK_OFFSET))
            }
        }
    }

    fun changeVolume(newVolume: Int) {
        volumeWrites.tryEmit(newVolume)
    }

    /** Moves an adjustable input's fader, in dB as the desk shows it; −90 is its −∞. */
    fun setConsoleInputLevel(input: String, db: Double) {
        levelWrites.tryEmit(input to db)
    }

    fun togglePlayback() {
        val next = if (isPlaying.value) Protocol.Playback.PAUSED else Protocol.Playback.PLAYING
        socketManager.write(Protocol.Attribute.PLAYBACK, next)
    }

    fun changeSong(songId: String) {
        if (songId == currentSong.value) return
        socketManager.write(Protocol.Attribute.SONG, songId)
    }

    fun enableConsoleInput(input: String) {
        socketManager.invoke(
            Protocol.Command.ENABLE_CONSOLE_INPUT,
            JSONObject().put("input", input),
        )
    }

    /** Puts the desk back to the state a service starts from. The server paces it. */
    fun initializeConsole() = socketManager.invoke(Protocol.Command.INITIALIZE_CONSOLE)

    fun dismissRejection() = socketManager.clearRejection()

    fun reconnect() = socketManager.reconnect()

    override fun onCleared() {
        super.onCleared()
        socketManager.disconnect()
        updater.close()
    }

    private fun everyFewSeconds() = flow {
        while (true) {
            emit(Unit)
            delay(DUTY_CHECK_MS)
        }
    }

    private fun <T, R> StateFlow<T>.mapState(transform: (T) -> R): StateFlow<R> =
        map(transform).stateIn(viewModelScope, SharingStarted.Eagerly, transform(value))
}

/**
 * Reads the flow attribute.
 *
 * A phase this build does not know means the server is newer than the app, so
 * it becomes Unknown and is shown as such. Treating it as idle would tell the
 * operator nothing is running while a service is under way.
 */
/**
 * One console input as the server describes it: its id, the name to show, and
 * what the desk last answered. `known` is false while the desk is silent, which
 * is a different thing from being off. An adjustable one is an input a person
 * sets the level of, and `db` is where the desk says its fader is.
 */
data class ConsoleInput(
    val id: String,
    val label: String,
    val known: Boolean = false,
    val on: Boolean = false,
    val adjustable: Boolean = false,
    val db: Double = 0.0,
)

private fun readConsoleInputs(state: JSONObject): List<ConsoleInput> {
    val inputs = state.optJSONArray(Protocol.Attribute.CONSOLE) ?: return emptyList()
    return (0 until inputs.length()).mapNotNull { index ->
        val entry = inputs.optJSONObject(index) ?: return@mapNotNull null
        val id = entry.optString("id")
        if (id.isEmpty()) return@mapNotNull null
        val read = entry.optJSONObject("state")
        val known = read?.optString("kind") == "read"
        ConsoleInput(
            id = id,
            label = entry.optString("label").ifEmpty { id },
            known = known,
            on = known && read!!.optBoolean("on"),
            adjustable = entry.optBoolean("adjustable"),
            db = if (known) read!!.optDouble("db", 0.0) else 0.0,
        )
    }
}

private fun readRelease(state: JSONObject): AppRelease {
    val mine = state.optJSONObject(Protocol.Attribute.APP_VERSIONS)?.optJSONObject(BuildConfig.FLAVOR)
    if (mine?.optString("kind") != "known") return AppRelease.Unknown
    return AppRelease.Known(mine.optInt("versionCode"), mine.optString("versionName"))
}

private fun readFlow(state: JSONObject): FlowStatus {
    val flow = state.optJSONObject(Protocol.Attribute.FLOW) ?: return FlowStatus.Idle
    return when (flow.optString("phase")) {
        Protocol.FlowPhase.IDLE -> FlowStatus.Idle
        Protocol.FlowPhase.WAITING -> FlowStatus.Waiting(
            name = flow.optString("name"),
            startsAt = flow.optString("startsAt"),
        )
        Protocol.FlowPhase.PLAYING -> {
            val track = flow.optJSONObject("track")
            FlowStatus.Playing(
                name = flow.optString("name"),
                trackTitle = track?.optString("title").orEmpty(),
                index = track?.optInt("index") ?: 0,
                total = track?.optInt("total") ?: 0,
                endsAt = flow.optString("endsAt"),
            )
        }
        Protocol.FlowPhase.HOLDING -> FlowStatus.Holding(
            name = flow.optString("name"),
            unlockAt = flow.optString("unlockAt"),
        )
        else -> FlowStatus.Unknown
    }
}
