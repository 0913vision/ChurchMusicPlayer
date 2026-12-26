package com.example.churchmusicplayer.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.churchmusicplayer.BuildConfig
import com.example.churchmusicplayer.data.ChurchClock
import kotlinx.coroutines.delay
import kotlin.math.min

/** How far past a second's turn a tick lands, so the second it reads is the new one. */
private const val TICK_PAST_MS = 10L

private val SECONDS_COLOUR = Color(0xFF9E9894)

/** The seconds are drawn this much smaller than the hours and minutes, as on the admin web's clock. */
private const val SECONDS_SHARE = 0.7f

/** The size the clock's width is measured at, to be scaled to the screen. */
private val PROBE_SIZE = 100.sp

/** Church time of day in milliseconds, ticking on each second's turn; null until the server has said it. */
@Composable
fun rememberChurchTime(anchor: ChurchClock.Anchor?): Long? {
    var now by remember { mutableStateOf(anchor?.now()) }
    LaunchedEffect(anchor) {
        if (anchor == null) {
            now = null
            return@LaunchedEffect
        }
        while (true) {
            val at = anchor.now()
            now = at
            delay(1000 - at % 1000 + TICK_PAST_MS)
        }
    }
    return now
}

/** 19:42 with :05 after it, smaller and quieter; without it where there is no room. */
fun clockText(
    msOfDay: Long,
    main: TextUnit,
    seconds: TextUnit,
    secondsColor: Color = SECONDS_COLOUR,
    withSeconds: Boolean = true,
): AnnotatedString {
    val total = msOfDay / 1000
    val hh = (total / 3600).toString().padStart(2, '0')
    val mm = (total / 60 % 60).toString().padStart(2, '0')
    val ss = (total % 60).toString().padStart(2, '0')
    return buildAnnotatedString {
        withStyle(SpanStyle(fontSize = main, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")) { append("$hh:$mm") }
        if (withSeconds) {
            withStyle(SpanStyle(fontSize = seconds, fontWeight = FontWeight.SemiBold, color = secondsColor, fontFeatureSettings = "tnum")) { append(":$ss") }
        }
    }
}

/**
 * The church clock and nothing else, as large as the screen allows, on black.
 *
 * Note(yoochan.kim): for reading the time across a room (the user, 2026-12-18:
 * "시계를 누르면 화면이 깜깜해지면서 시계만 크게"). Any touch or the back key
 * closes it. While it shows, the screen stays on, the phone's status bar steps
 * aside and its navigation bar turns black.
 */
@Composable
fun DarkClock(anchor: ChurchClock.Anchor?, onDismiss: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowInsetsControllerCompat(it, view) }
        val status = window?.statusBarColor
        val navigation = window?.navigationBarColor
        val lightStatus = bars?.isAppearanceLightStatusBars
        val lightNavigation = bars?.isAppearanceLightNavigationBars
        // Note(yoochan.kim): the clock turns with the device, landscape too, whatever its
        // rotation setting (the user, 2026-12-18: "시계는 가로회전도 가능해야 함"); the panel
        // behind it stays portrait.
        val activity = view.context as? Activity
        val orientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        view.keepScreenOn = true
        window?.statusBarColor = android.graphics.Color.BLACK
        window?.navigationBarColor = android.graphics.Color.BLACK
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        // Note(yoochan.kim): the phone's own time steps aside, since it may not be the
        // church's; the navigation bar stays, painted, as hiding it brings up Android's
        // "Viewing full screen" notice.
        bars?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose {
            if (orientation != null) activity.requestedOrientation = orientation
            view.keepScreenOn = false
            // The tablet keeps its bars hidden at all times; only a phone gets its status bar back.
            if (!BuildConfig.KIOSK) bars?.show(WindowInsetsCompat.Type.statusBars())
            if (status != null) window.statusBarColor = status
            if (navigation != null) window.navigationBarColor = navigation
            if (lightStatus != null) bars.isAppearanceLightStatusBars = lightStatus
            if (lightNavigation != null) bars.isAppearanceLightNavigationBars = lightNavigation
        }
    }
    BackHandler(onBack = onDismiss)

    val now = rememberChurchTime(anchor)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        // Note(yoochan.kim): how wide the clock is for its size is measured in the face
        // this device draws it in, not assumed (a phone's own font may run wider than
        // the emulator's); nine tenths of the width is left for it, and seven tenths
        // of the height.
        val perEm = remember(measurer, density) {
            val probe = measurer.measure(clockText(0, PROBE_SIZE, PROBE_SIZE * SECONDS_SHARE), maxLines = 1, softWrap = false)
            probe.size.width / with(density) { PROBE_SIZE.toPx() }
        }
        val main = with(density) { min(maxWidth.toPx() * 0.9f / perEm, maxHeight.toPx() * 0.7f).toSp() }
        if (now != null) {
            Text(clockText(now, main, main * SECONDS_SHARE), color = Color.White, maxLines = 1, softWrap = false)
        }
    }
}
