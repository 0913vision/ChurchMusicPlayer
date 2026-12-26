package com.example.churchmusicplayer.ui.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import com.example.churchmusicplayer.ConsoleInput
import com.example.churchmusicplayer.ui.Layout
import com.example.churchmusicplayer.ui.LocalUiScale
import com.example.churchmusicplayer.ui.weldWords
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** The admin web's X32 tab draws the same stretch, so both read alike: everything under −60 is the desk's −∞. */
const val LEVEL_FLOOR_DB = -60.0
const val LEVEL_CEIL_DB = 10.0
/** What the desk calls −∞, sent when the fader is at the bottom. */
private const val SILENT_DB = -90.0

/** How long the hand's level is shown after letting go, if the desk has not answered with it by then. */
private const val SETTLE_MS = 2_000L
/** How long a press of 켜기 waits for the desk to say on before the key can be pressed again. */
private const val PENDING_MS = 6_000L

private val SHEET = Color(0xFF2A2829)
// Note(yoochan.kim): darker than the mockup's 0.55, so the panel's number cut by the
// sheet's edge reads as behind it rather than as part of it (the reviews, 2026-12-18).
private val SCRIM = Color.Black.copy(alpha = 0.75f)
private val RAIL = Color(0xFF444444)
private val RAIL_FILL = Color(0xFF6D6A6B)
private val GRIP = Color(0xFFB9B4B2)
private val MUTED_TEXT = Color(0xFF9E9894)
private val KEY_ALERT = Color(0xFF3B0404)
private val KEY_PLAIN = Color(0xFF3B3A3A)
// Note(yoochan.kim): the panel's sunken key is a step below the panel; on the sheet it is the same step below the sheet, or it vanishes into it.
private val KEY_SUNK = Color(0xFF1E1C1D)

/** A level as the desk prints it, whole decibels: −∞ at the bottom, a sign on everything but 0. */
fun levelText(db: Double): String {
    if (db <= LEVEL_FLOOR_DB) return "−∞"
    val whole = db.roundToInt()
    return when {
        whole > 0 -> "+$whole"
        whole < 0 -> "−${-whole}"
        else -> "0"
    }
}

/**
 * An adjustable input's level, in a sheet over the panel (the user picked 가,
 * 2026-12-18): the level large, a fader across, and the input's own switch.
 *
 * Note(yoochan.kim): the fader moves by how far the finger travels, wherever it
 * lands on the row — a touch never jumps the level, since this one is heard in
 * the room the moment it changes.
 */
@Composable
fun LevelSheet(
    input: ConsoleInput,
    onLevel: (Double) -> Unit,
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val s = Layout.sheetScale
    val ui = LocalUiScale.current
    // Note(yoochan.kim): the number is already large, so it follows the app's zoom at half
    // pace, as the panel's own number does; words keep full pace.
    val grow = 1f + (ui - 1f) / 2f
    val view = LocalView.current

    // Note(yoochan.kim): the system bars go down with the rest of the screen: the status
    // bar dimmed like the panel's own bar, the navigation bar the sheet's colour, so the
    // sheet runs to the bottom edge as drawn.
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowInsetsControllerCompat(it, view) }
        val status = window?.statusBarColor
        val navigation = window?.navigationBarColor
        val lightNavigation = bars?.isAppearanceLightNavigationBars
        if (status != null) window.statusBarColor = SCRIM.compositeOver(Color(status)).toArgb()
        window?.navigationBarColor = SHEET.toArgb()
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            if (status != null) window.statusBarColor = status
            if (navigation != null) window.navigationBarColor = navigation
            if (lightNavigation != null) bars.isAppearanceLightNavigationBars = lightNavigation
        }
    }

    // What the hand set, shown until the desk says the same or SETTLE_MS have passed.
    var held by remember { mutableStateOf<Double?>(null) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(dragging, input.db, held) {
        val hand = held ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        if (abs(input.db - hand) < 0.5 || (hand <= LEVEL_FLOOR_DB && input.db <= LEVEL_FLOOR_DB)) {
            held = null
        } else {
            delay(SETTLE_MS)
            held = null
        }
    }
    val shown = held ?: input.db

    var pending by remember { mutableStateOf(false) }
    LaunchedEffect(input.on) { if (input.on) pending = false }
    LaunchedEffect(pending) {
        if (pending) {
            delay(PENDING_MS)
            pending = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SCRIM)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Note(yoochan.kim): the sheet runs edge to edge; what is on it keeps to the panel's
        // own margins, so on a tablet it lines up with the X32 row it came from rather than
        // stretching across the screen.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(SHEET, RoundedCornerShape(topStart = 20.dp * s, topEnd = 20.dp * s))
                // A touch on the sheet is not a touch on the scrim behind it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = Layout.contentMaxWidth)
                .fillMaxWidth()
                .padding(start = Layout.screenPaddingH, end = Layout.screenPaddingH, top = 22.dp * s, bottom = 26.dp * s),
        ) {
            Text(weldWords(input.label), color = Color.White, fontSize = 22.sp * s * ui, fontWeight = FontWeight.Bold)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 25.dp * s, bottom = 7.dp * s),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Bottom,
            ) {
                // Note(yoochan.kim): while a hand is on the fader, as wide as its widest
                // reading and set to the right, so dB stays where it is as the number is
                // dragged from −12 to −9; at rest, centred.
                Box(modifier = Modifier.alignByBaseline(), contentAlignment = Alignment.CenterEnd) {
                    if (dragging || held != null) {
                        Text("−60", color = Color.Transparent, fontSize = 64.sp * s * grow, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(
                        if (input.known) levelText(shown) else "−",
                        color = Color.White,
                        fontSize = 64.sp * s * grow,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Text(
                    "dB",
                    color = MUTED_TEXT,
                    fontSize = 26.sp * s * grow,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = 4.dp * s),
                )
            }

            LevelFader(
                db = shown,
                enabled = input.known,
                // Note(yoochan.kim): the fader is not type, so it keeps its size whatever the zoom, as the panel's does.
                scale = s,
                onDragging = { dragging = it },
                onLevel = { db ->
                    held = db
                    onLevel(if (db <= LEVEL_FLOOR_DB) SILENT_DB else db)
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp * s)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(14.dp * s),
            ) {
                val canEnable = input.known && !input.on && !pending
                SheetKey(
                    text = if (input.on) "켜져 있음" else "켜기",
                    background = when {
                        canEnable -> KEY_ALERT
                        else -> KEY_SUNK
                    },
                    textColor = if (canEnable) Color.White else MUTED_TEXT,
                    scale = s,
                    modifier = Modifier.weight(1f),
                    onClick = if (canEnable) {
                        {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            pending = true
                            onEnable()
                        }
                    } else null,
                )
                SheetKey(
                    text = "닫기",
                    background = KEY_PLAIN,
                    textColor = Color.White,
                    scale = s,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
            }
        }
        }
    }
}

@Composable
private fun SheetKey(
    text: String,
    background: Color,
    textColor: Color,
    scale: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?,
) {
    // Note(yoochan.kim): taller with larger type, at half its pace, as the panel's keys are.
    val grow = 1f + (LocalUiScale.current - 1f) / 2f
    Box(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 56.dp * scale * grow)
            // Note(yoochan.kim): the panel's keys' corner, on a tablet too
            .background(background, RoundedCornerShape(10.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                } else Modifier,
            )
            // A little more under the words than over them, so they sit in the middle to the eye.
            .padding(start = 8.dp * scale, end = 8.dp * scale, top = 7.dp * scale, bottom = 9.dp * scale),
        contentAlignment = Alignment.Center,
    ) {
        Text(weldWords(text), color = textColor, fontSize = 20.sp * scale * LocalUiScale.current, textAlign = TextAlign.Center)
    }
}

/** A fader across: the rail filled to the level, and a key on it as the panel's own fader has. */
@Composable
private fun LevelFader(
    db: Double,
    enabled: Boolean,
    scale: Float,
    onDragging: (Boolean) -> Unit,
    onLevel: (Double) -> Unit,
) {
    val density = LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    // Where the finger has taken the key, in pixels along the rail, while it is down.
    var travel by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val span = LEVEL_CEIL_DB - LEVEL_FLOOR_DB
    val fraction = (((db - LEVEL_FLOOR_DB) / span).coerceIn(0.0, 1.0)).toFloat()

    val knobW: Dp = 36.dp * scale
    val knobH: Dp = 50.dp * scale
    // Note(yoochan.kim): the key's centre runs half a key in from each end of the rail,
    // so at −∞ and +10 the whole key is still on the row it is dragged by, and clear of
    // the screen edge where a swipe means back.
    val half = with(density) { knobW.toPx() } / 2
    val run = (width - 2 * half).coerceAtLeast(1f)
    val at = if (dragging) travel else half + fraction * run
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp * scale)
            .systemGestureExclusion()
            .draggable(
                enabled = enabled,
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    if (width == 0) return@rememberDraggableState
                    travel = (travel + delta).coerceIn(half, half + run)
                    val next = (LEVEL_FLOOR_DB + (travel - half) / run * span).roundToInt().toDouble()
                    if (next != db.roundToInt().toDouble() || (db > LEVEL_FLOOR_DB) != (next > LEVEL_FLOOR_DB)) onLevel(next)
                },
                onDragStarted = {
                    travel = half + fraction * run
                    dragging = true
                    onDragging(true)
                },
                onDragStopped = {
                    dragging = false
                    onDragging(false)
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(15.dp * scale)
                .background(RAIL)
                .onSizeChanged { width = it.width },
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(with(density) { at.toDp() })
                    .background(RAIL_FILL),
            )
        }
        Box(
            Modifier
                .offset { IntOffset((at - with(density) { knobW.toPx() } / 2).roundToInt(), 0) }
                .size(knobW, knobH)
                .shadow(8.dp, RoundedCornerShape(9.dp * scale), clip = false)
                .background(if (enabled) Color.White else Color.Gray, RoundedCornerShape(9.dp * scale)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(4.dp * scale)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp * scale)
                    .background(GRIP, RoundedCornerShape(2.dp)),
            )
        }
    }
}
