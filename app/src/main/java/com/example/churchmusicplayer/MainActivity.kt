package com.example.churchmusicplayer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.withResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.churchmusicplayer.data.AppRelease
import com.example.churchmusicplayer.data.ConnectionStatus
import com.example.churchmusicplayer.data.Rejection
import com.example.churchmusicplayer.data.ServerAddress
import com.example.churchmusicplayer.data.Song
import com.example.churchmusicplayer.ui.Layout
import com.example.churchmusicplayer.ui.LocalUiScale
import com.example.churchmusicplayer.ui.unbreakable
import com.example.churchmusicplayer.ui.weldWords
import com.example.churchmusicplayer.data.ChurchClock
import com.example.churchmusicplayer.ui.components.ChatFooter
import com.example.churchmusicplayer.ui.components.ChatPage
import com.example.churchmusicplayer.ui.components.DarkClock
import com.example.churchmusicplayer.ui.components.Fader
import com.example.churchmusicplayer.ui.components.LevelSheet
import com.example.churchmusicplayer.ui.components.SettingsPage
import com.example.churchmusicplayer.ui.components.StatusOverlay
import com.example.churchmusicplayer.ui.components.UPDATE_YELLOW
import com.example.churchmusicplayer.ui.components.clockText
import com.example.churchmusicplayer.ui.components.levelText
import com.example.churchmusicplayer.ui.components.rememberChurchTime
import com.example.churchmusicplayer.ui.components.consoleHold
import com.example.churchmusicplayer.ui.components.disconnectedNotice
import com.example.churchmusicplayer.ui.components.lockedNotice
import com.example.churchmusicplayer.ui.components.outdatedNotice
import com.example.churchmusicplayer.update.AppUpdater
import com.example.churchmusicplayer.update.UpdateFailure
import com.example.churchmusicplayer.update.UpdateStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.ui.platform.LocalFocusManager
import com.example.churchmusicplayer.data.Helpline
import com.example.churchmusicplayer.data.phoneShape

private const val BUTTON_COOLDOWN_MS = 1_000L
// Note(yoochan.kim): how long a console press waits for the desk before it
// gives up and lets the button be pressed again
private const val CONSOLE_PENDING_MS = 6_000L
// Note(yoochan.kim): one hold, one length — for a single button and for both at
// once. Long enough that nobody arrives here by brushing the screen, short
// enough to feel like a press rather than a wait. Which of the two happens is
// decided by how many fingers are down, not by who times out first.
private const val HOLD_MS = 1_000L
// Note(yoochan.kim): how late the second finger may be and still count as "at
// the same time" — two hands never land on the same millisecond.
private const val TOGETHER_MS = 300L

// Note(yoochan.kim): the screen's two columns, shared by every row of it
private const val LEFT_COLUMN = 0.75f
private const val RIGHT_COLUMN = 1f

/** How tall the volume number's figures stand, as a share of its type size (Roboto's 0.711, and a little air) */
private const val FIGURE_HEIGHT = 0.72f

/** The least of its column's width the record's cell gives way to, when the fader needs the room */
private const val RECORD_MIN_SHARE = 0.6f

/** Most of its column the song list may take before it starts scrolling */
private const val SONG_LIST_SHARE = 0.5f

/** How much of its column a song key takes, the rest left between it and the record */
private const val SONG_KEY_SHARE = 0.95f

/** The bar that appears beside a song list with more in it than fits */
private val SCROLL_HINT_WIDTH = 5.dp

/** Between the gear and whatever stands to its left in the status bar */
private val GEAR_GAP = 10.dp

// Note(yoochan.kim): dialogs are read at the same arm's length as the panel, so
// they take a size of their own rather than the framework's default
private val DIALOG_TITLE = 26.sp
private val DIALOG_BODY = 21.sp

/** How tall a dialog's keys are to press, and those of one people type in */
private val DIALOG_KEY = 40.dp
private val DIALOG_KEY_WIDE = 56.dp

/** The widest a dialog people type in gets, on a tablet */
private val DIALOG_WIDE_MAX = 480.dp

// Note(yoochan.kim): the app's zoom is carried by the sizes themselves now,
// not by the system font scale, so these two carry it as well.
private val dialogTitle: TextUnit @Composable get() = DIALOG_TITLE * LocalUiScale.current
private val dialogBody: TextUnit @Composable get() = DIALOG_BODY * LocalUiScale.current

private const val UI_PREFS = "ui"
private const val UI_SCALE_KEY = "scale"

/**
 * A press with no ripple.
 *
 * The framework tints its ripple with the theme's accent, which on an
 * unthemed app is Material purple — a colour nothing else on this panel uses,
 * drawn in a rectangle that has nothing to do with the glyph inside it.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.quietClickable(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        enabled = enabled,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/**
 * A press you can feel: the platform's own key tick, the same one a keyboard
 * gives. Compose's haptic types are advisory and some devices ignore them, so
 * this goes through the view, where the constant is honoured.
 */
@Composable
private fun rememberTap(): () -> Unit {
    val view = LocalView.current
    return { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
}

/** Says one thing at a time: a second press replaces the notice, never queues behind it. */
@Composable
private fun rememberToast(): (String) -> Unit {
    val context = LocalContext.current
    val holder = remember { arrayOfNulls<Toast>(1) }
    return { message ->
        holder[0]?.cancel()
        holder[0] = Toast.makeText(context, message, Toast.LENGTH_SHORT).also { it.show() }
    }
}

/** White where the framework would use its accent: cursor, handles, selection. */
private val PANEL_SELECTION = TextSelectionColors(
    handleColor = Color.White,
    backgroundColor = Color.White.copy(alpha = 0.3f),
)

private fun loadUiScale(context: Context): Float =
    context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getFloat(UI_SCALE_KEY, 1f).coerceIn(0.9f, 1.5f)

private fun saveUiScale(context: Context, value: Float) {
    context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().putFloat(UI_SCALE_KEY, value).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            var uiScale by remember { mutableStateOf(loadUiScale(context)) }
            // Note(yoochan.kim): changing the zoom lays the panel out afresh and
            // the system bars come back with it — closing the dialog alone does
            // not, so this follows the zoom rather than the window's focus.
            if (BuildConfig.KIOSK) {
                LaunchedEffect(uiScale) { hideSystemBars() }
            }
            // Note(yoochan.kim): an equipment panel decides its own type size.
            // The system font scale is switched off outright — whoever set it
            // was thinking about their messages, not about a panel on a wall,
            // and the same setting differs on every device. The app's own 배율
            // is applied by Layout to each size instead of being handed to the
            // system, because a device is free to ignore a scale above 1 and
            // one of ours does exactly that.
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1f),
                LocalUiScale provides uiScale,
            ) {
                MaterialTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainScreen(
                            uiScale = uiScale,
                            onUiScale = { scale ->
                                uiScale = scale
                                saveUiScale(context, scale)
                            },
                        )
                    }
                }
            }
        }
        // Kiosk is the tablet build's job: it is mounted in one place and must
        // not be navigated away from. The phone build is an ordinary app.
        if (BuildConfig.KIOSK) {
            // Note(yoochan.kim): and it must not go dark either. A panel on the
            // wall showing nothing reads as broken, and someone in a service
            // would have to find the power button before they find the music.
            // A phone is held and put down, so this is the tablet's alone.
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            // Note(yoochan.kim): and it takes the whole screen. Pinned, the
            // system bars have nothing left to offer — the clock and the back
            // arrow lead nowhere here — so they only leave a grey strip above
            // the panel. A swipe still brings them back for whoever is setting
            // the tablet up.
            WindowCompat.setDecorFitsSystemWindows(window, false)
            hideSystemBars()

            startLockTask()
        }
    }

    /**
     * Note(yoochan.kim): a dialog is its own window, and dismissing it hands the
     * bars back. So they are hidden again whenever this window has the focus —
     * which also covers the shade being pulled down and let go.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && BuildConfig.KIOSK) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

@Composable
fun MainScreen(
    viewModel: MainViewModel = viewModel(),
    uiScale: Float = 1f,
    onUiScale: (Float) -> Unit = {},
) {
    // Sizes follow the window, not the build variant.
    Layout.forWidth(LocalConfiguration.current.screenWidthDp)

    // Note(yoochan.kim): saved, since Android 11 ends the app as it is let install an update
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showChat by rememberSaveable { mutableStateOf(false) }
    // What is being written stays through leaving the page and coming back.
    var chatDraft by rememberSaveable { mutableStateOf("") }
    var showAddress by remember { mutableStateOf(false) }
    var showClock by remember { mutableStateOf(false) }
    // The input whose level sheet is open, by id, so it follows the desk's answers.
    var levelOf by remember { mutableStateOf<String?>(null) }

    val volume by viewModel.volume.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val songChoices by viewModel.songChoices.collectAsState()
    val songIsLive by viewModel.songIsLive.collectAsState()
    val canPlay by viewModel.canPlay.collectAsState()
    val connectionStatus by viewModel.connectionStatus.collectAsState()
    val processing by viewModel.processing.collectAsState()
    val adminLocked by viewModel.adminLocked.collectAsState()
    val isAdmin by viewModel.isAdmin.collectAsState()
    val flow by viewModel.flow.collectAsState()
    val helpline by viewModel.helpline.collectAsState()
    val rejection by viewModel.rejection.collectAsState()
    val consoleInputs by viewModel.consoleInputs.collectAsState()
    val clock by viewModel.clock.collectAsState()
    val lastRelease by viewModel.release.collectAsState()
    val updateStep by viewModel.updater.step.collectAsState()
    val hasChat by viewModel.hasChat.collectAsState()
    val chat by viewModel.chat.messages.collectAsState()
    val outgoingChat by viewModel.chat.outgoing.collectAsState()
    val seenChat by viewModel.chat.seen.collectAsState()
    val fromRoom = chat.lastOrNull { it.fromRoom }

    val disconnected = connectionStatus !is ConnectionStatus.Connected &&
        connectionStatus !is ConnectionStatus.GracePeriod
    // What a server out of reach said last is not what it has now.
    val release = if (disconnected) AppRelease.Unknown else lastRelease

    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var showContact by rememberSaveable { mutableStateOf(false) }
    // Note(yoochan.kim): the tablet calls nobody, and pinned to this app it could not leave for one that does.
    val onContact: (() -> Unit)? = if (BuildConfig.FLAVOR == "phone") ({ showContact = true }) else null
    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1718))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp)
        ) {
            ConnectionStatusBar(
                status = connectionStatus,
                onReconnectClick = { viewModel.reconnect() },
                processing = processing,
                onOpenSettings = { showSettings = true },
                updateWaiting = (release as? AppRelease.Known)?.isNewer == true,
                // Note(yoochan.kim): a device granted admin works through the gate, and only says it is closed (the user, 2026-12-11).
                gateClosed = adminLocked && isAdmin,
                clock = clock,
                onOpenClock = { showClock = true },
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Wide screens cap the content column; stretching controls across a
            // whole tablet makes them worse, not bigger.
            Box(
                Modifier
                    .fillMaxHeight()
                    .widthIn(max = Layout.contentMaxWidth)
                    .fillMaxWidth()
            ) {
            MainContent(
                volume = volume,
                isPlaying = isPlaying,
                currentSong = currentSong,
                songChoices = songChoices,
                songIsLive = songIsLive,
                canPlay = canPlay,
                onVolumeChange = { viewModel.changeVolume(it) },
                onPlaybackToggle = { viewModel.togglePlayback() },
                onSongChange = { viewModel.changeSong(it) },
                processing = processing,
                consoleInputs = consoleInputs,
                onEnableConsole = { viewModel.enableConsoleInput(it) },
                onInitializeConsole = { viewModel.initializeConsole() },
                onOpenLevel = { levelOf = it },
            )
            }

            // Two things take the whole screen away, and for the same reason:
            // nothing the operator does here would be accepted. Losing the
            // connection is one; an admin closing the gate is the other, and
            // before v1 the app could not tell that second one apart from
            // everything simply not working.
            // Note(yoochan.kim): the media server relays the APK, so the link
            // is just the address this app already knows plus its own flavor
            val openDownload = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(ServerAddress.of(context) + "apk/" + BuildConfig.FLAVOR))
                )
            }
            when {
                connectionStatus is ConnectionStatus.Outdated -> StatusOverlay(outdatedNotice(openDownload), helpline, onContact)
                // Note(yoochan.kim): the address belongs here, not in settings —
                // a wrong one is only ever discovered from this screen
                disconnected -> StatusOverlay(disconnectedNotice { showAddress = true }, helpline, onContact)
                adminLocked && !isAdmin -> StatusOverlay(lockedNotice(flow, openDownload), helpline, onContact)
            }
        }

        // Note(yoochan.kim): outside what the overlays cover, since 방송실 using the panel is when somebody has something to ask it.
        if (hasChat) ChatFooter(unread = fromRoom?.takeIf { it.id != seenChat }, onOpen = { showChat = true })
    }

    // Note(yoochan.kim): the sheet goes with whatever takes the panel away — a lost
    // link, a closed gate, the desk falling silent — since nothing it sends would land.
    val levelInput = consoleInputs.firstOrNull { it.id == levelOf && it.adjustable }
    val panelOpen = !disconnected && !(adminLocked && !isAdmin) && consoleInputs.any { it.known }
    LaunchedEffect(levelInput == null, panelOpen) {
        if (levelInput == null || !panelOpen) levelOf = null
    }
    if (levelInput != null && panelOpen) {
        LevelSheet(
            input = levelInput,
            onLevel = { viewModel.setConsoleInputLevel(levelInput.id, it) },
            onEnable = { viewModel.enableConsoleInput(levelInput.id) },
            onDismiss = { levelOf = null },
        )
    }

    if (showClock) DarkClock(anchor = clock, onDismiss = { showClock = false })

    // Note(yoochan.kim): up from the line that opens it, and back down to it (the user, 2026-12-27).
    AnimatedVisibility(
        visible = showChat,
        enter = slideInVertically(tween(280, easing = LinearOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(200, easing = FastOutLinearInEasing)) { it },
    ) {
        ChatPage(
            messages = chat,
            outgoing = outgoingChat,
            draft = chatDraft,
            onDraft = { chatDraft = it },
            onSend = {
                viewModel.chat.send(chatDraft)
                chatDraft = ""
            },
            onSendAgain = { viewModel.chat.sendAgain(it) },
            onSeen = { viewModel.chat.markSeen() },
            onBack = {
                focus.clearFocus()
                showChat = false
            },
        )
    }

    if (showSettings) {
        SettingsPage(
            uiScale = uiScale,
            onUiScale = onUiScale,
            release = release,
            step = updateStep,
            onUpdate = { viewModel.updater.start() },
            helpline = helpline,
            onContact = onContact,
            address = remember(showAddress) { ServerAddress.shown(context) },
            onChangeAddress = { showAddress = true },
            onBack = { showSettings = false },
        )
    }
    }
    UpdateSteps(viewModel.updater)

    // Note(yoochan.kim): a refusal is a passing message like any other, so it
    // goes where the others go. Before v1 it was indistinguishable from the app
    // doing nothing — that is what matters, not which surface says it.
    val sayRejection = rememberToast()
    LaunchedEffect(rejection) {
        val reason = rejection ?: return@LaunchedEffect
        sayRejection(reason.reason.message)
        viewModel.dismissRejection()
    }

    val onDuty = helpline
    if (showContact && onDuty is Helpline.Known) ContactDialog(uiScale, onDuty) { showContact = false }

    if (showAddress) {
        AddressDialog(
            scale = uiScale,
            onDismiss = { showAddress = false },
            onChanged = { viewModel.reconnect() },
        )
    }
}

/**
 * The parts of an update only an activity can do: opening Android's screens
 * for it, with the tablet's pin off while they are up and back on after.
 */
@Composable
private fun UpdateSteps(updater: AppUpdater) {
    val activity = LocalContext.current as Activity
    val step by updater.step.collectAsState()
    val failure by updater.failure.collectAsState()
    var unpinned by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updater.permissionAnswered()
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        asked = true
    }

    LaunchedEffect(step) {
        when (val now = step) {
            is UpdateStep.NeedsPermission, is UpdateStep.Ready -> if (BuildConfig.KIOSK && !unpinned) {
                activity.stopLockTask()
                unpinned = true
            }
            is UpdateStep.Confirm -> try {
                question.launch(now.ask)
            } catch (_: ActivityNotFoundException) {
                updater.failed(UpdateFailure.INSTALL)
            }
            else -> {}
        }
        if (step is UpdateStep.Ready) updater.install()
        if (step is UpdateStep.NeedsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                permission.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)),
                )
            } catch (_: ActivityNotFoundException) {
                updater.failed(UpdateFailure.INSTALL)
            }
        }
    }

    // Note(yoochan.kim): only a pin taken off here goes back on, and only with the app in
    // front again, since Android pins nothing else.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(step, unpinned) {
        if (!unpinned || (step !is UpdateStep.Idle && step !is UpdateStep.Downloading)) return@LaunchedEffect
        lifecycle.withResumed {
            activity.startLockTask()
            unpinned = false
        }
    }

    // Note(yoochan.kim): Google may put a warning of its own up after the question, for as long
    // as it is read, so only time with the app in front counts.
    LaunchedEffect(step, asked) {
        if (!asked) return@LaunchedEffect
        if (step is UpdateStep.Confirm) {
            var left = AppUpdater.ANSWER_WAIT_MS
            while (left > 0) {
                lifecycle.withResumed {}
                delay(1_000)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) left -= 1_000
            }
            updater.unanswered()
        }
        asked = false
    }

    val say = rememberToast()
    LaunchedEffect(failure) {
        say((failure ?: return@LaunchedEffect).message)
        updater.dismissFailure()
    }
}

/**
 * A dialog laid out by hand.
 *
 * The framework's own pads its content by a fixed amount and centres its
 * buttons inside a minimum width, which puts every edge on a different line
 * from the panel behind it. Here the margins are the top bar's, so a dialog
 * reads as part of the same screen.
 */
@Composable
private fun PanelDialog(
    scale: Float,
    title: String,
    onDismiss: () -> Unit,
    /** What the way out is called. "취소" when there is something to confirm. */
    dismissLabel: String = "닫기",
    /**
     * Whether the way out comes before the other keys. A dialog that asks a
     * question puts the answer last, where the thumb ends up; one that only
     * shows something puts its way out there instead.
     */
    dismissFirst: Boolean = false,
    /** Out to the screen's edges, for one people type in: the framework's own width cuts an address short at the largest type. */
    wide: Boolean = false,
    buttons: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = !wide)) {
        ScaledByApp(scale) {
            Surface(
                color = Color(0xFF2A2829),
                shape = RoundedCornerShape(20.dp),
                modifier = if (wide) Modifier.padding(horizontal = 16.dp).widthIn(max = DIALOG_WIDE_MAX) else Modifier,
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = Layout.statusBarPaddingH,
                        top = Layout.statusBarPaddingH,
                        end = Layout.statusBarPaddingH,
                        bottom = if (wide) 12.dp else Layout.statusBarPaddingH,
                    ),
                ) {
                    Text(weldWords(title), color = Color.White, fontSize = dialogTitle, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(Layout.statusBarPaddingH))
                    content()
                    Spacer(Modifier.height(if (wide) 12.dp else Layout.statusBarPaddingH))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val dismiss: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .height(if (wide) DIALOG_KEY_WIDE else DIALOG_KEY)
                                    .quietClickable { onDismiss() },
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text(
                                    dismissLabel,
                                    color = Color.White,
                                    fontSize = dialogBody,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        if (dismissFirst) {
                            dismiss()
                            Spacer(Modifier.width(28.dp))
                        }
                        buttons()
                        if (!dismissFirst) dismiss()
                    }
                }
            }
        }
    }
}

/** Whether to call or to write. Either opens the phone's own app with the number in it, and nothing is sent or dialled from here. */
@Composable
private fun ContactDialog(scale: Float, contact: Helpline.Known, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val say = rememberToast()
    val open = { action: String, scheme: String ->
        onDismiss()
        try {
            context.startActivity(Intent(action, Uri.fromParts(scheme, contact.phone, null)))
        } catch (_: ActivityNotFoundException) {
            say("이 기기에서는 열 수 없습니다")
        }
    }
    PanelDialog(
        scale = scale,
        title = contact.name,
        onDismiss = onDismiss,
        dismissFirst = true,
        wide = true,
        buttons = {
            Spacer(Modifier.weight(1f))
            DialogKey("문자") { open(Intent.ACTION_SENDTO, "smsto") }
            Spacer(Modifier.width(28.dp))
            DialogKey("전화") { open(Intent.ACTION_DIAL, "tel") }
        },
    ) {
        Text(weldWords(phoneShape(contact.phone)),color = Color(0xFFB9B2AE), fontSize = dialogBody, lineHeight = dialogBody * 1.35f)
    }
}

@Composable
private fun DialogKey(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.height(DIALOG_KEY_WIDE).widthIn(min = 48.dp).quietClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = dialogBody, fontWeight = FontWeight.Bold)
    }
}

/** Nothing here but the address: this is not a place to wander into. */
@Composable
private fun AddressDialog(scale: Float, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(ServerAddress.shown(context)) }
    val valid = ServerAddress.normalize(address) != null

    PanelDialog(
        scale = scale,
        title = "서버 주소 바꾸기",
        onDismiss = onDismiss,
        wide = true,
        buttons = {
            // Note(yoochan.kim): the way back to the address this build shipped
            // with, for when the typing went wrong — kept away from the keys
            // that finish
            Box(
                modifier = Modifier
                    .height(DIALOG_KEY_WIDE)
                    .quietClickable { address = ServerAddress.shown(ServerAddress.fromBuild) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("초기화", color = Color(0xFFB9B2AE), fontSize = dialogBody)
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .height(DIALOG_KEY_WIDE)
                    .quietClickable(enabled = valid) {
                        val previous = ServerAddress.of(context)
                        ServerAddress.set(context, address)
                        if (ServerAddress.of(context) != previous) onChanged()
                        onDismiss()
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    "저장",
                    color = if (valid) Color.White else Color(0xFF6B6664),
                    fontSize = dialogBody,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(28.dp))
        },
    ) {
        // Note(yoochan.kim): the cursor's handles take their colour from here,
        // not from the field
        CompositionLocalProvider(LocalTextSelectionColors provides PANEL_SELECTION) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A1718), RoundedCornerShape(12.dp))
                    .border(2.dp, Color(0xFF8A8380), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp * LocalUiScale.current),
            ) {
                // Note(yoochan.kim): an address is read whole or not at all, so
                // one too long for the box is set smaller, down to the size of
                // normal type; the line keeps its height meanwhile
                val style = LocalTextStyle.current.copy(
                    color = Color.White,
                    fontSize = dialogBody,
                    lineHeight = dialogBody * 1.25f,
                )
                val measurer = rememberTextMeasurer()
                val room = with(LocalDensity.current) { (maxWidth - 4.dp).toPx() }
                val width = measurer.measure(address, style, softWrap = false, maxLines = 1).size.width
                val zoom = LocalUiScale.current
                val fitted = (zoom * room / width.coerceAtLeast(1)).coerceIn(minOf(1f, zoom), zoom)
                BasicTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    textStyle = style.copy(fontSize = DIALOG_BODY * fitted),
                    cursorBrush = SolidColor(if (valid) Color.White else Color(0xFFE05B5B)),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// Note(yoochan.kim): a dialog is its own window, whose compose root re-installs
// the system density and the app's zoom along with it — so both are set again
@Composable
private fun ScaledByApp(scale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale = 1f),
        LocalUiScale provides scale,
        content = content,
    )
}

@Composable
fun MainContent(
    volume: Int,
    isPlaying: Boolean,
    currentSong: String,
    songChoices: List<Song>,
    songIsLive: Boolean,
    canPlay: Boolean,
    onVolumeChange: (Int) -> Unit,
    onPlaybackToggle: () -> Unit,
    onSongChange: (String) -> Unit,
    processing: Boolean,
    consoleInputs: List<ConsoleInput>,
    onEnableConsole: (String) -> Unit,
    onInitializeConsole: () -> Unit,
    onOpenLevel: (String) -> Unit,
) {
    Column(
        modifier = Modifier.padding(
            horizontal = Layout.screenPaddingH,
            vertical = Layout.screenPaddingV,
        ),
    ) {
        // Note(yoochan.kim): two columns, not a grid of four cells. The widths
        // are shared — the disc stands over the fader, the songs over the
        // transport — but the heights are each column's own. So a song added to
        // the list takes its room from the transport beside it, and the fader
        // is left alone.
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            BoxWithConstraints(modifier = Modifier.weight(LEFT_COLUMN)) {
            // The record is round, so its cell is square — a size it can
            // work out from the column's width alone, on a phone or a
            // tablet, without asking what the other column is doing.
            // Note(yoochan.kim): unless the fader under it would fall short of
            // its floor, as with the largest type on a short phone: then the
            // record gives way, down to three fifths of the column, and keeps
            // to its smaller cell (the user, 2026-12-18).
            val faderFloor = Layout.faderMinHeight
            val record = minOf(maxWidth, maxOf(maxWidth * RECORD_MIN_SHARE, maxHeight - faderFloor))
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(record)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RecordVisualization(isPlaying = isPlaying, processing = processing)
                }

                // Note(yoochan.kim): the fader takes everything the disc does
                // not, and keeps a floor besides — a fader too short to aim at
                // is the one thing on this screen that must not happen.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .heightIn(min = faderFloor),
                    contentAlignment = Alignment.Center,
                ) {
                    Fader(
                        volume = volume,
                        onVolumeChange = onVolumeChange,
                        processing = processing,
                    )
                }
            }
            }

            // Note(yoochan.kim): songs are added by editing the manifest, so
            // the list has to be able to grow without taking the transport
            // down with it. Past this share of the column it scrolls instead;
            // the rest is the volume's and the key's, whatever the server says.
            BoxWithConstraints(modifier = Modifier.weight(RIGHT_COLUMN)) {
                val songsMax = maxHeight * SONG_LIST_SHARE
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.heightIn(max = songsMax)) {
                        SongSelection(
                            currentSong = currentSong,
                            choices = songChoices,
                            songIsLive = songIsLive,
                            onSongChange = onSongChange,
                            processing = processing,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        VolumeAndPlayback(
                            volume = volume,
                            isPlaying = isPlaying,
                            onPlaybackToggle = onPlaybackToggle,
                            processing = processing,
                            canPlay = canPlay,
                        )
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            ToggleConsoleButton(
                inputs = consoleInputs,
                onEnable = onEnableConsole,
                onInitialize = onInitializeConsole,
                onOpenLevel = onOpenLevel,
            )
        }
    }
}

/**
 * A button per console input the server offers, named as the server names it.
 *
 * The list, its length and its labels all belong to the building's wiring, so
 * they arrive with the state rather than living here — rewiring or renaming an
 * input is a server change and never a new build of this app.
 */
@Composable
fun ToggleConsoleButton(
    inputs: List<ConsoleInput>,
    onEnable: (String) -> Unit,
    onInitialize: () -> Unit,
    onOpenLevel: (String) -> Unit,
) {
    val tap = rememberTap()
    val say = rememberToast()

    // Note(yoochan.kim): where each button ended up, so the one gesture detector
    // over the whole row can tell which button a finger is on.
    // Note(yoochan.kim): measured in the row's own coordinates, because that is
    // where the gesture reads pointer positions. A button's boundsInParent would
    // be relative to whichever line of buttons it sits on.
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var surface by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // What a held press means, decided in one place when the hold completes.
    //
    //   one finger  — send that input's switch-on again. The button is inert
    //                 when the desk already says on, so nothing else claims it.
    //   two fingers — put the whole desk back to the state a service starts
    //                 from, which no single button can do.
    //
    // Note(yoochan.kim): both are the same length on purpose. They do not race,
    // because there is one clock and one decision: the fingers are counted when
    // it runs out, not whenever each of them happened to land.
    var confirming by remember { mutableStateOf(false) }
    val resolve: (Set<String>) -> Unit = { touched ->
        tap()
        if (touched.size >= 2) {
            // Note(yoochan.kim): this one moves the masters, which is heard in
            // the room the moment it happens. A held press is deliberate enough
            // to open the question but not deliberate enough to be the answer.
            confirming = true
        } else {
            val id = touched.first()
            say("${inputs.firstOrNull { it.id == id }?.label ?: id} 소리를 원래대로 맞췄습니다")
            onEnable(id)
        }
    }
    if (confirming) {
        PanelDialog(
            scale = LocalUiScale.current,
            title = "주의",
            onDismiss = { confirming = false },
            dismissLabel = "아니요",
            dismissFirst = true,
            buttons = {
                Box(
                    modifier = Modifier
                        .height(DIALOG_KEY)
                        .quietClickable {
                            confirming = false
                            // Note(yoochan.kim): a desk gone silent meanwhile is refused (consoleSilent), and that refusal is what is said.
                            if (inputs.any { it.known }) say("본당 음향을 예배와 동일하게 맞췄습니다")
                            onInitialize()
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text("네", color = Color.White, fontSize = dialogBody, fontWeight = FontWeight.Bold)
                }
            },
        ) {
            Text(
                weldWords("본당 음향을 예배와 동일하게 변경합니다. 진행하시겠습니까?"),
                color = Color(0xFF9E9894),
                fontSize = dialogBody,
                lineHeight = dialogBody * 1.35f,
            )
        }
    }

    // Note(yoochan.kim): the input this panel just asked for. It stays pending
    // until the desk answers, rather than for a fixed second — a timer shorter
    // than the desk's reply flashes the button back to "off" on the way to
    // "on", which reads as the press having failed.
    var pending by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(inputs) {
        if (inputs.any { it.id == pending && it.on }) pending = null
    }
    LaunchedEffect(pending) {
        if (pending != null) {
            delay(CONSOLE_PENDING_MS)
            pending = null
        }
    }

    // Note(yoochan.kim): a silent desk is a fault, not a neutral — and a press
    // would never reach it anyway
    if (inputs.isEmpty() || inputs.none { it.known }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Layout.consoleButtonPaddingV)
                .background(Color(0xFF262425), RoundedCornerShape(10.dp))
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.LinkOff,
                    contentDescription = null,
                    tint = Color(0xFF9E9894),
                    modifier = Modifier.size(20.dp),
                )
                Text("음향 장비 응답 없음", color = Color(0xFF9E9894), fontSize = Layout.consoleButtonText)
            }
        }
        return
    }

    // Note(yoochan.kim): three to a row once there are three, each its name over what
    // it is doing, so a third input takes no row of its own from the fader (the user
    // picked 가, 2026-12-18). Rows share one gap between them, so a fourth wrapping
    // costs the fader as little height as possible.
    val trio = inputs.size >= 3
    val perRow = if (trio) 3 else 2
    val trioText = trioTextSize(inputs)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { surface = it }
            .consoleHold(bounds = bounds.toMap(), holdMs = HOLD_MS, graceMs = TOGETHER_MS, onHold = resolve),
        verticalArrangement = Arrangement.spacedBy(Layout.consoleButtonPaddingV),
    ) {
        // Note(yoochan.kim): with two, the screen is two columns — the record over
        // the fader on the left, the songs over the transport on the right — and
        // this row is the third floor of the same building, so it takes the
        // same widths rather than splitting itself evenly. Three split evenly.
        inputs.chunked(perRow).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(if (trio) Layout.consoleTrioGap else Layout.consoleButtonGap),
            ) {
                pair.forEachIndexed { index, input ->
                    val weight = if (trio) 1f else if (index == 0) LEFT_COLUMN else RIGHT_COLUMN
                    if (input.adjustable) {
                        // Note(yoochan.kim): its level is set in a sheet, so a press opens that
                        // and it takes no part in the held press.
                        LevelKey(
                            input = input,
                            stacked = trio,
                            textSize = trioText,
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .onGloballyPositioned { bounds.remove(input.id) },
                        ) { onOpenLevel(input.id) }
                        return@forEachIndexed
                    }
                    val waiting = pending == input.id
                    ConsoleButton(
                        // Note(yoochan.kim): the state is one word to the line
                        // breaker — a name and what it is doing may part, but
                        // "켜져 있음" must not.
                        label = if (input.on) "${unbreakable(input.label)} 켜져 있음"
                                else "${unbreakable(input.label)} 켜기",
                        // The longest thing this button can ever say, so it is
                        // that tall from the first frame and never resizes.
                        widest = "${unbreakable(input.label)} 켜져 있음",
                        stacked = if (trio) input.label to (if (input.on) "켜져 있음" else "켜기") else null,
                        textSize = trioText,
                        enabled = !waiting && !input.on,
                        // Note(yoochan.kim): red is the desk saying "off", and
                        // while a press is in flight the desk has not answered
                        // yet — so it says nothing.
                        alert = input.known && !input.on && !waiting,
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            // Only a button the desk says is already on takes
                            // part: a press on it means nothing else.
                            .onGloballyPositioned { placed ->
                                val root = surface
                                if (input.on && root != null) {
                                    bounds[input.id] = root.localBoundingBoxOf(placed)
                                } else {
                                    bounds.remove(input.id)
                                }
                            },
                    ) {
                        onEnable(input.id)
                        pending = input.id
                    }
                }
                repeat(perRow - pair.size) { gap ->
                    Spacer(Modifier.weight(if (trio) 1f else if (pair.size + gap == 0) LEFT_COLUMN else RIGHT_COLUMN))
                }
            }
        }
    }
}

/**
 * A key's face in a row of three: its name, and under it what it is doing.
 *
 * Note(yoochan.kim): the words sit in the middle of their key, whatever the keys
 * beside it hold. A name on one line next to names on two is centred, not pinned
 * over its state to line the states up (the user, 2026-12-18: "외부입력 글자
 * 자체는 수직 정렬을 맞춰 줘야 하는 거 아냐? 0dB까진 아니어도"). The state is one
 * phrase and never parts, and the longest state is drawn invisibly underneath, so
 * the key keeps its height when it goes from 켜기 to 켜져 있음. The space between
 * name and state grows with the type, so the two still read as two things when
 * the name wraps.
 */
@Composable
private fun StackedLabel(
    name: String,
    state: String,
    widestState: String,
    size: TextUnit,
    stateColor: Color = Color.Unspecified,
) {
    val ui = LocalUiScale.current
    val plain = LocalTextStyle.current.copy(
        fontSize = size,
        lineHeight = size * 1.2f,
        textAlign = TextAlign.Center,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(weldWords(name), style = plain)
        Spacer(Modifier.height(2.dp + 6.dp * (ui - 1f).coerceAtLeast(0f)))
        Box(contentAlignment = Alignment.Center) {
            Text(weldWords(unbreakable(widestState)), style = plain, color = Color.Transparent)
            Text(weldWords(unbreakable(state)), style = plain, color = stateColor)
        }
    }
}

/** A key in a row of three keeps this little to its sides, so its words have the width. */
private val TRIO_SIDE = 3.dp

/**
 * The mockup's padding for a key in a row of three: a little more under the words than
 * over them.
 */
@Composable
private fun trioPadding(): PaddingValues =
    PaddingValues(start = TRIO_SIDE, end = TRIO_SIDE, top = Layout.consoleTrioPadTop, bottom = Layout.consoleTrioPadBottom)

/**
 * The size of the words on a row of three keys: the old two keys' size, unless a word
 * would not fit a key's width whole.
 *
 * Note(yoochan.kim): most of the people at this panel read with presbyopia (the user,
 * 2026-12-18: "대부분 노안이셔서 글자 작으면 좀 불편해하심"), so the words are as large as
 * the keys can hold. A name may take two lines and the state keeps one, but no word is
 * ever cut; only when one would be, at the largest type on a narrow phone, does the
 * whole row step down to the size where it fits, and no further.
 */
@Composable
private fun trioTextSize(inputs: List<ConsoleInput>): TextUnit {
    val wanted = Layout.consoleTrioText
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = wanted)
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val row = minOf(screen, Layout.contentMaxWidth) - Layout.screenPaddingH * 2
    val inner = (row - Layout.consoleTrioGap * 2) / 3 - TRIO_SIDE * 2
    val units = remember(inputs) {
        inputs.flatMap { input ->
            val states = if (input.adjustable) listOf("응답 없음", "−60 dB") else listOf("켜져 있음", "켜기")
            input.label.split(" ") + states
        }
    }
    fun widthOf(text: String): Int = measurer.measure(unbreakable(text), style, maxLines = 1, softWrap = false).size.width
    val widest = remember(units, style, density) { units.maxOfOrNull(::widthOf) ?: 0 }
    val longestName = remember(inputs, style, density) { inputs.maxOfOrNull { widthOf(it.label) } ?: 0 }
    val room = with(density) { inner.toPx() }
    // Note(yoochan.kim): a name takes one line if a size at most an eighth smaller lets it,
    // since a second line makes every key in the row a line taller (the user, 2026-12-18:
    // "버튼 높이가 좀 쓸데없이 높아 보이는데" — 99 dp at 보통 with 목사님 마이크 on two
    // lines). Past that the size is kept and the name wraps: larger type is what 크게 is for.
    val oneLine = if (longestName > room) room / longestName * 0.98f else 1f
    val wordsWhole = if (widest > room) room / widest * 0.97f else 1f
    val share = minOf(wordsWhole, if (oneLine >= ONE_LINE_GIVE) oneLine else 1f)
    return wanted * share
}

/** How much smaller the keys' words may be set to keep every name on one line. */
private const val ONE_LINE_GIVE = 0.875f

@Composable
private fun ConsoleButton(
    label: String,
    widest: String,
    enabled: Boolean,
    alert: Boolean,
    modifier: Modifier = Modifier,
    /** In a row of three, the name and the state, drawn one over the other. */
    stacked: Pair<String, String>? = null,
    textSize: TextUnit = Layout.consoleTrioText,
    onClick: () -> Unit,
) {
    val tap = rememberTap()
    Button(
        modifier = modifier
            .padding(vertical = Layout.consoleButtonPaddingV)
            .then(if (stacked != null) Modifier.heightIn(min = Layout.consoleTrioMinHeight * LocalUiScale.current) else Modifier),
        onClick = {
            if (enabled) {
                tap()
                onClick()
            }
        },
        colors = ButtonDefaults.buttonColors(
            // Note(yoochan.kim): red is the desk saying this input is off
            containerColor = if (alert) Color(0xFF3B0404) else Color(0xFF302E2F),
            // Note(yoochan.kim): the sunken face is what says "no press here";
            // the words on it are a reading of the desk and stay legible. Grey
            // text on a grey button reads as broken rather than as settled.
            disabledContainerColor = Color(0xFF262425),
            disabledContentColor = Color(0xFF9E9894),
        ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = if (stacked != null) trioPadding() else PaddingValues(vertical = 6.dp, horizontal = 8.dp),
        enabled = enabled
    ) {
        if (stacked != null) {
            StackedLabel(
                name = stacked.first,
                state = stacked.second,
                widestState = "켜져 있음",
                size = textSize,
            )
            return@Button
        }
        // Note(yoochan.kim): the longest wording this button can hold is drawn
        // invisibly underneath, so the height is the tallest it will ever need
        // from the first frame, and the words in view sit centred in it however
        // few lines they take.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            WrappingLabel(widest, fontSize = Layout.consoleButtonText, transparent = true)
            WrappingLabel(label, fontSize = Layout.consoleButtonText)
        }
    }
}

/**
 * An input a person sets the level of: its name and where the desk says its fader
 * is, red like the others while it is off. A press opens its level sheet.
 */
@Composable
private fun LevelKey(
    input: ConsoleInput,
    stacked: Boolean,
    modifier: Modifier = Modifier,
    textSize: TextUnit = Layout.consoleTrioText,
    onClick: () -> Unit,
) {
    val tap = rememberTap()
    val off = input.known && !input.on
    val level = if (input.known) "${levelText(input.db)} dB" else "응답 없음"
    // Note(yoochan.kim): the grip's grey rather than the sunken keys' — on this raised key the quieter one
    // only just reads (4.7:1, the reviews 2026-12-18).
    val levelColor = if (off) Color(0xFFE8A3A3) else Color(0xFFB9B4B2)
    Button(
        modifier = modifier
            .padding(vertical = Layout.consoleButtonPaddingV)
            .then(if (stacked) Modifier.heightIn(min = Layout.consoleTrioMinHeight * LocalUiScale.current) else Modifier),
        onClick = {
            tap()
            onClick()
        },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (off) Color(0xFF3B0404) else Color(0xFF302E2F),
            contentColor = Color.White,
            disabledContainerColor = Color(0xFF262425),
            disabledContentColor = Color(0xFF9E9894),
        ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = if (stacked) trioPadding() else PaddingValues(vertical = 6.dp, horizontal = 8.dp),
        enabled = input.known,
    ) {
        if (stacked) {
            StackedLabel(
                name = input.label,
                state = level,
                widestState = "응답 없음",
                size = textSize,
                stateColor = levelColor,
            )
        } else {
            WrappingLabel("${unbreakable(input.label)} ${unbreakable(level)}", fontSize = Layout.consoleButtonText)
        }
    }
}

@Composable
private fun WrappingLabel(
    text: String,
    fontSize: TextUnit,
    align: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier,
    transparent: Boolean = false,
    color: Color = Color.Unspecified,
) {
    val welded = remember(text) { weldWords(text) }
    Text(
        welded,
        fontSize = fontSize,
        // Note(yoochan.kim): a hair more than the default, so a name and its
        // state do not sit on top of one another when they take two lines
        lineHeight = fontSize * 1.15f,
        textAlign = align,
        modifier = modifier,
        color = if (transparent) Color.Transparent else color,
    )
}

@Composable
fun ConnectionStatusBar(
    status: ConnectionStatus,
    onReconnectClick: () -> Unit,
    processing: Boolean,
    onOpenSettings: () -> Unit,
    updateWaiting: Boolean = false,
    gateClosed: Boolean = false,
    clock: ChurchClock.Anchor? = null,
    onOpenClock: () -> Unit = {},
) {
    var isButtonEnabled by remember { mutableStateOf(true) }

    // Note(yoochan.kim): 연결중 counts as down — a retry that never lands
    // looks the same as a hang, and waiting it out is not something to
    // force on someone.
    val linkDown = status is ConnectionStatus.Disconnected ||
        status is ConnectionStatus.Error ||
        status is ConnectionStatus.Connecting
    val connected = status is ConnectionStatus.Connected || status is ConnectionStatus.GracePeriod

    // Note(yoochan.kim): church time, the seconds smaller (backlog 1, 2026-12-11); a press
    // shows it alone, large, on black. Nothing until the server has said it, and nothing
    // while the link is down, when 다시 연결하기 needs the room.
    val ticking = rememberChurchTime(clock)
    val now = if (linkDown) null else ticking
    // Note(yoochan.kim): it is already large, so it follows the app's zoom at half pace, as the volume number does.
    val ui = LocalUiScale.current
    val clockSize = Layout.statusText / ui * (1f + (ui - 1f) / 2f)
    val clockKey: (@Composable (Boolean) -> Unit)? = now?.let { at ->
        { withSeconds ->
            Box(
                modifier = Modifier
                    .height(Layout.statusBarHeight)
                    .quietClickable { onOpenClock() }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    clockText(at, main = clockSize * 1.2f, seconds = clockSize * 0.85f, secondsColor = BAR_SECONDS, withSeconds = withSeconds),
                    color = Color.White,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    // Note(yoochan.kim): figures sit higher in their line than Hangul does, so
                    // the clock comes down a little to stand level with 연결됨 (measured).
                    modifier = Modifier.offset(y = clockSize.value.dp * 0.06f),
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Layout.statusBarHeight)
            .background(Color(0xff3B3A3A))
            .padding(start = Layout.statusBarPaddingH),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusLine(
            modifier = Modifier.weight(1f),
            words = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(Layout.statusDotSize)
                            .background(
                                when (status) {
                                    is ConnectionStatus.Connected, is ConnectionStatus.GracePeriod -> Color(0xFF4CAF50)
                                    is ConnectionStatus.Connecting -> Color(0xFFFFC107)
                                    is ConnectionStatus.Disconnected, is ConnectionStatus.Error,
                                    is ConnectionStatus.Outdated -> Color(0xFFF44336)
                                },
                                shape = CircleShape
                            )
                    )
                    Text(
                        text = when (status) {
                            is ConnectionStatus.Connected, is ConnectionStatus.GracePeriod -> "연결됨"
                            is ConnectionStatus.Connecting -> "연결 중"
                            is ConnectionStatus.Disconnected -> "연결 끊김"
                            is ConnectionStatus.Error -> "오류: ${status.message}"
                            is ConnectionStatus.Outdated -> "버전이 맞지 않습니다"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = Layout.statusText,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (gateClosed) {
                        Text(
                            text = "방송실 사용 중",
                            color = Color(0xFF1A1718),
                            fontWeight = FontWeight.Bold,
                            fontSize = Layout.statusText * 0.8f,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .background(Color(0xFFFFC107), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
            },
            more = if (connected && processing) {
                {
                    Text(
                        "(작업 처리 중)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = Layout.statusText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            } else null,
            clock = clockKey?.let { key -> { key(true) } },
            clockShort = clockKey?.let { key -> { key(false) } },
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (linkDown) {
                Button(
                    onClick = {
                        if (isButtonEnabled) {
                            onReconnectClick()
                            isButtonEnabled = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF302E2F)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 0.dp, horizontal = 8.dp),
                    enabled = isButtonEnabled
                ) {
                    Text("다시 연결하기", fontSize = Layout.reconnectText)
                }

                if (!isButtonEnabled) {
                    LaunchedEffect(Unit) {
                        delay(BUTTON_COOLDOWN_MS)
                        isButtonEnabled = true
                    }
                }
            }
            if (now != null) Spacer(Modifier.width(4.dp))
            // Note(yoochan.kim): the gear never leaves. It is how someone
            // reaches the panel's own settings, and hiding it while the link is
            // down would strand a device exactly when it needs attention.
            // Its box is the glyph plus the gap it needs, and no wider — a
            // square one would push the button beside it half a finger away.
            // The bar's end is part of it, so a press at the screen's edge counts.
            val gear = Layout.statusBarHeight * 0.62f
            Box(
                modifier = Modifier
                    .height(Layout.statusBarHeight)
                    .width(gear + GEAR_GAP + Layout.statusBarPaddingH)
                    .quietClickable { onOpenSettings() }
                    .padding(end = Layout.statusBarPaddingH),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "설정",
                    tint = Color(0xFF9E9894),
                    modifier = Modifier.size(gear),
                )
                if (updateWaiting) {
                    // Note(yoochan.kim): ringed in the bar's own colour, so it stands off the gear's teeth
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = gear * 0.12f, y = (Layout.statusBarHeight - gear) / 2 - gear * 0.06f)
                            .size(gear * 0.5f)
                            .background(Color(0xff3B3A3A), CircleShape)
                            .padding(gear * 0.065f)
                            .background(UPDATE_YELLOW, CircleShape)
                            .semantics { contentDescription = "새 버전 있음" },
                    )
                }
            }
        }
    }
}

/** The bar's seconds: the grip's grey, which reads on the bar where the panel's quieter grey does not. */
private val BAR_SECONDS = Color(0xFFB9B4B2)

/** Between the bar's words and its clock, at the least; the clock's own box adds 6 dp to it. */
private val CLOCK_GAP = 4.dp

/**
 * The bar's words and its clock, by priority.
 *
 * Note(yoochan.kim): the words come first and stay whole. What gives way when the
 * type is large, in order, is "(작업 처리 중)", then the clock's seconds, then the
 * clock itself. Before the clock was added, the words had the whole bar to themselves.
 */
@Composable
private fun StatusLine(
    words: @Composable () -> Unit,
    more: (@Composable () -> Unit)?,
    clock: (@Composable () -> Unit)?,
    clockShort: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val gap = with(LocalDensity.current) { CLOCK_GAP.roundToPx() }
    androidx.compose.ui.layout.Layout(
        modifier = modifier,
        content = {
            words()
            Box { more?.invoke() }
            Box { clock?.invoke() }
            Box { clockShort?.invoke() }
        },
    ) { parts, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val free = loose.copy(maxWidth = Constraints.Infinity)
        val said = parts[0].measure(loose)
        val extra = parts[1].measure(free)
        val full = parts[2].measure(free)
        val short = parts[3].measure(free)
        val room = constraints.maxWidth
        fun fits(vararg widths: Int): Boolean = said.width + widths.sum() <= room
        val shown: List<Placeable> = when {
            extra.width > 0 && full.width > 0 && fits(extra.width, gap, full.width) -> listOf(extra, full)
            full.width > 0 && fits(gap, full.width) -> listOf(full)
            short.width > 0 && fits(gap, short.width) -> listOf(short)
            extra.width > 0 && fits(extra.width) -> listOf(extra)
            else -> emptyList()
        }
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else maxOf(said.height, full.height)
        layout(room, height) {
            said.placeRelative(0, (height - said.height) / 2)
            if (extra in shown) extra.placeRelative(said.width, (height - extra.height) / 2)
            shown.filter { it !== extra }.forEach { clockPart ->
                clockPart.placeRelative(room - clockPart.width, (height - clockPart.height) / 2)
            }
        }
    }
}

@Composable
fun RecordVisualization(isPlaying: Boolean, processing: Boolean) {
    var rotationAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) rotationAngle %= 360f
    }

    LaunchedEffect(isPlaying, processing) {
        var lastUpdateTime = System.currentTimeMillis()
        while (isPlaying || processing) {
            val currentTime = System.currentTimeMillis()
            val elapsed = (currentTime - lastUpdateTime) / 1000f
            // Turning slowly while the device works is the one sign that a
            // fade is under way rather than the app having frozen.
            val speed = if (isPlaying) 45f else 10f
            rotationAngle += speed * elapsed
            lastUpdateTime = currentTime
            delay(33)
        }
    }

    // Note(yoochan.kim): it fills its cell whatever the app's zoom. It is not type, and
    // grown with the type it was drawn past its own cell (the user, 2026-12-18, on the
    // fader growing: "글자가 커진다 해서 페이더 막대가 커지는 게 좀 이상한데").
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.record),
            contentDescription = "Record",
            modifier = Modifier.graphicsLayer {
                rotationZ = rotationAngle
            }
        )
    }
}

/**
 * A button per song the server offers.
 *
 * The list is the server's, so its length is not known when this is written:
 * the column scrolls rather than assuming a count, which is what lets a song be
 * added to the manifest without anyone installing a new app.
 */
@Composable
fun SongSelection(
    currentSong: String,
    choices: List<Song>,
    songIsLive: Boolean,
    onSongChange: (String) -> Unit,
    processing: Boolean,
) {
    val tap = rememberTap()
    val scroll = rememberScrollState()
    // Note(yoochan.kim): the list is as tall as the songs make it, not as tall
    // as the space allows — what it leaves is the transport's. Past the share
    // its caller allows, it scrolls instead, and says so.
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.Center,
            // Note(yoochan.kim): their right edge is the console keys' (the user, 2026-12-26).
            horizontalAlignment = Alignment.End
        ) {
            choices.forEach { song ->
                // The tick means "this is what you are hearing". While a flow plays
                // its own track that is true of none of them, so none gets one.
                // Note(yoochan.kim): it keeps a column beside the button rather than
                // inside it, so the name has the button's whole width either way.
                val selected = songIsLive && currentSong == song.id
                Button(
                    onClick = {
                        tap()
                        onSongChange(song.id)
                    },
                    modifier = Modifier
                        .fillMaxWidth(SONG_KEY_SHARE)
                        .padding(vertical = Layout.songButtonPaddingV),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF302E2F),
                        disabledContainerColor = Color(0xFF302E2F),
                        disabledContentColor = Color.DarkGray,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    // Note(yoochan.kim): the framework's 24dp would hold the tick
                    // away from the edge it belongs on
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    enabled = !processing
                ) {
                    // Note(yoochan.kim): a button packs its content into the middle,
                    // so the row claims the whole width itself — otherwise the tick
                    // travels inward with the name instead of sitting at the edge.
                    // The tick is always drawn and merely turns invisible, which
                    // reserves exactly its own width and no more, at any type size.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "✓",
                            fontSize = Layout.songButtonText,
                            color = if (selected) Color.White else Color.Transparent,
                        )
                        Spacer(Modifier.width(8.dp))
                        // Every name begins at the same place: hard against the left
                        // of what the tick leaves. Centring the block would move
                        // that place whenever a name wrapped to another line.
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            // Note(yoochan.kim): a song button is as tall as its own
                            // name needs. Only the console pair holds a common
                            // height, where one saying more than the other would
                            // read as the two being different kinds of thing.
                            WrappingLabel(
                                song.title,
                                fontSize = Layout.songButtonText,
                                align = TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // Note(yoochan.kim): a cut-off button is a weak hint — someone has to
        // notice it. This is the ordinary sign for "there is more", and it also
        // says how much and where. It exists only while there is more.
        if (scroll.maxValue > 0) {
            val density = LocalDensity.current
            val content = maxHeight + with(density) { scroll.maxValue.toDp() }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    // Beside the keys, in the screen's own margin
                    .offset(x = SCROLL_HINT_WIDTH * 2, y = maxHeight * (with(density) { scroll.value.toDp() } / content))
                    .width(SCROLL_HINT_WIDTH)
                    .height(maxHeight * (maxHeight / content))
                    .background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(50)),
            )
        }
    }
}


@Composable
fun VolumeAndPlayback(
    volume: Int,
    isPlaying: Boolean,
    onPlaybackToggle: () -> Unit,
    processing: Boolean,
    canPlay: Boolean,
) {
    val tap = rememberTap()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val columnWidth = maxWidth
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Note(yoochan.kim): already enormous at 보통, so the number follows the
        // zoom at half speed — 1.3 on everything else is ~1.15 here
        val uiScale = LocalUiScale.current
        val damped = (1f + (uiScale - 1f) / 2f) / uiScale
        // Note(yoochan.kim): the key keeps pace with the number above it, at
        // four fifths of its growth, so the pair still reads as one control
        val transportScale = 1f + (uiScale - 1f) / 2f * 0.8f
        // Note(yoochan.kim): the number takes only the height of its figures, so the room
        // the font leaves above and below them goes to the key instead; and 100 is
        // measured, so at the largest type it shrinks to its column rather than
        // wrapping as 10 / 0.
        val wanted = MaterialTheme.typography.displayLarge.copy(
            fontSize = Layout.volumeText * damped,
            fontWeight = FontWeight.ExtraBold,
        )
        val widest = measurer.measure("100", wanted, maxLines = 1, softWrap = false).size.width
        val room = with(LocalDensity.current) { columnWidth.toPx() }
        val fit = if (widest > room) room / widest else 1f
        val style = wanted.copy(fontSize = wanted.fontSize * fit)
        Text(
            text = volume.toString(),
            style = style,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val figures = (style.fontSize.toPx() * FIGURE_HEIGHT).roundToInt()
                layout(placed.width, figures) { placed.placeRelative(0, figures - placed[FirstBaseline]) }
            },
        )
        Spacer(modifier = Modifier.height(Layout.transportGap))
        Button(
            onClick = {
                tap()
                onPlaybackToggle()
            },
            // Note(yoochan.kim): round whatever room is left. With the type at its largest
            // on a short phone the column can be shorter than the key, which pressed it
            // into a pill; it shrinks as a circle instead.
            modifier = Modifier
                .sizeIn(maxWidth = Layout.playButtonSize * transportScale, maxHeight = Layout.playButtonSize * transportScale)
                .aspectRatio(1f, matchHeightConstraintsFirst = true),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF302E2F),
                disabledContainerColor = Color(0xFF302E2F),
            ),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            // With no song available there is nothing to start, so the
            // transport goes quiet rather than sending a write that fails.
            enabled = canPlay && !processing
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                // Note(yoochan.kim): the same share of the key as always, so it shrinks with it.
                modifier = Modifier.fillMaxSize(Layout.playIconSize / Layout.playButtonSize),
                tint = if (canPlay && !processing) Color.White else Color.Gray
            )
        }
    }
    }
}
