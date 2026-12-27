package com.example.churchmusicplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.churchmusicplayer.BuildConfig
import com.example.churchmusicplayer.data.AppRelease
import com.example.churchmusicplayer.data.Helpline
import com.example.churchmusicplayer.quietClickable
import com.example.churchmusicplayer.ui.Layout
import com.example.churchmusicplayer.ui.LocalUiScale
import com.example.churchmusicplayer.ui.unbreakable
import com.example.churchmusicplayer.ui.weldAddress
import com.example.churchmusicplayer.ui.weldWords
import com.example.churchmusicplayer.update.UpdateStep
import kotlin.math.abs
import kotlin.math.roundToInt

internal val PAGE = Color(0xFF1A1718)
private val BAR = Color(0xFF3B3A3A)
internal val QUIET = Color(0xFFB9B2AE)
internal val KEY = Color(0xFF302E2F)
internal val KEY_WORDS = Color(0xFFD8D3D0)
internal val RULE = Color(0xFF3F3B3C)
private val TRACK = Color(0xFF4A4647)
val UPDATE_YELLOW = Color(0xFFFFC107)

/** One step of the type size: its name, the zoom, and how large its own 가 is drawn, whatever the zoom. */
private class TypeSize(val name: String, val scale: Float, val glyph: Float)

// Note(yoochan.kim): the top step is for eyes that need it, not a nudge — half
// again as large as normal
private val TYPE_SIZES = listOf(
    TypeSize("작게", 0.9f, 21f),
    TypeSize("보통", 1f, 25f),
    TypeSize("크게", 1.2f, 31f),
    TypeSize("아주 크게", 1.5f, 39f),
)

/**
 * This device's settings, a page of its own over the panel: how large the type
 * is, who is on duty now, the app's version, and where the server is.
 *
 * Note(yoochan.kim): the phone's drawing on every device, [Layout.sheetScale]
 * times over and gathered to the middle of a wide one.
 */
@Composable
fun SettingsPage(
    uiScale: Float,
    onUiScale: (Float) -> Unit,
    release: AppRelease,
    step: UpdateStep,
    onUpdate: () -> Unit,
    helpline: Helpline,
    /** Null on a device that cannot call anyone. */
    onContact: (() -> Unit)?,
    address: String,
    onChangeAddress: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val s = Layout.sheetScale

    Column(Modifier.fillMaxSize().background(PAGE).quietClickable {}) {
        PageBar("설정", onBack)

        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = (PHONE_WIDTH * s).dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = (24 * s).dp, vertical = (28 * s).dp),
        ) {
            TypeSizes(uiScale, onUiScale)
            Rule()
            if (helpline is Helpline.Known) {
                Item(
                    "현재 담당자",
                    "${weldWords(helpline.name)} ${weldWords(helpline.phone)}",
                    if (onContact == null) Modifier else Modifier.quietClickable(onClick = onContact),
                )
                Rule()
            }
            Version(release, step, onUpdate)
            Rule()
            Item("서버 주소", weldAddress(address),Modifier.quietClickable(onClick = onChangeAddress)) {
                Line("바꾸기", LABEL, bold = true)
            }
        }
    }
}

/** The bar over a page of its own: the way back, and what the page is. */
@Composable
internal fun PageBar(title: String, onBack: () -> Unit) {
    val s = Layout.sheetScale
    val ui = LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(((44 + 12 * ui) * s).dp)
            .background(BAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .quietClickable(onClick = onBack)
                .padding(horizontal = (20 * s).dp),
            horizontalArrangement = Arrangement.spacedBy((14 * s).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size((28 * s).dp).semantics { contentDescription = "뒤로" }) {
                val unit = size.width / 24
                val arrow = Path().apply {
                    moveTo(20 * unit, 12 * unit)
                    lineTo(4 * unit, 12 * unit)
                    moveTo(11 * unit, 5 * unit)
                    lineTo(4 * unit, 12 * unit)
                    lineTo(11 * unit, 19 * unit)
                }
                drawPath(arrow, Color.White, style = Stroke(2.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Line(title, 24f, bold = true, modifier = Modifier.centred(24f * s * ui))
        }
    }
}

@Composable
private fun TypeSizes(current: Float, onPick: (Float) -> Unit) {
    val s = Layout.sheetScale
    val chosen = TYPE_SIZES.minBy { abs(it.scale - current) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Line("글자 크기", LABEL, bold = true, modifier = Modifier.alignByBaseline())
        Line(chosen.name, SECONDARY, color = QUIET, modifier = Modifier.alignByBaseline())
    }
    Spacer(Modifier.height((14 * s).dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((10 * s).dp)) {
        TYPE_SIZES.forEach { size ->
            val on = size === chosen
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height((76 * s).dp)
                    .background(if (on) Color.White else KEY, RoundedCornerShape((12 * s).dp))
                    .quietClickable { onPick(size.scale) }
                    .semantics {
                        contentDescription = "글자 ${size.name}"
                        selected = on
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "가",
                    modifier = Modifier.centred(size.glyph * s),
                    color = if (on) PAGE else KEY_WORDS,
                    fontSize = (size.glyph * s).sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    style = TRIMMED,
                )
            }
        }
    }
}

/**
 * The app's version and, when the server has a newer one, the way to it. A
 * server that cannot say leaves the version alone: "최신 버전" would be a guess.
 */
@Composable
private fun Version(release: AppRelease, step: UpdateStep, onUpdate: () -> Unit) {
    val s = Layout.sheetScale
    val newer = (release as? AppRelease.Known)?.takeIf { it.isNewer }
    when {
        step is UpdateStep.Downloading -> Column(Modifier.fillMaxWidth()) {
            Item("새 버전", if (step.percent == null) "받는 중" else "받는 중 ${step.percent}%")
            Progress((step.percent ?: 0) / 100f)
        }
        step is UpdateStep.Ready || step is UpdateStep.Installing || step is UpdateStep.Confirm -> Column(Modifier.fillMaxWidth()) {
            // Note(yoochan.kim): Android ends the app to install it, and from Android 10 does not let it open itself again
            Item("설치 중", unbreakable(weldWords("앱이 닫히면")) + " " + unbreakable(weldWords("다시 열어 주십시오")))
            Progress(1f)
        }
        newer != null -> Item("새 버전", newer.versionName) {
            Box(
                modifier = Modifier
                    .height(((36 + 18 * LocalUiScale.current) * s).dp)
                    .background(UPDATE_YELLOW, RoundedCornerShape((12 * s).dp))
                    .quietClickable(onClick = onUpdate)
                    .padding(horizontal = (18 * s).dp),
                contentAlignment = Alignment.Center,
            ) {
                Line("업데이트", LABEL, bold = true, color = PAGE, modifier = Modifier.centred(LABEL * s * LocalUiScale.current))
            }
        }
        else -> Item("앱 버전", BuildConfig.VERSION_NAME) {
            if (release is AppRelease.Known) Line("최신 버전", SECONDARY, color = QUIET)
        }
    }
}

@Composable
private fun Progress(share: Float) {
    val s = Layout.sheetScale
    val shape = RoundedCornerShape((4 * s).dp)
    Box(Modifier.padding(top = (12 * s).dp).fillMaxWidth().height((8 * s).dp).background(TRACK, shape)) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(UPDATE_YELLOW, shape))
    }
}

/** A name over what it is now, and what can be done about it at the right. */
@Composable
private fun Item(name: String, now: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    val s = Layout.sheetScale
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = (56 * s).dp),
        horizontalArrangement = Arrangement.spacedBy((12 * s).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy((4 * s).dp)) {
            Line(name, LABEL, bold = true)
            Line(now, SECONDARY, color = QUIET, wraps = true)
        }
        action()
    }
}

@Composable
private fun Rule() {
    val s = Layout.sheetScale
    Box(Modifier.padding(vertical = (24 * s).dp).fillMaxWidth().height(1.dp).background(RULE))
}

@Composable
internal fun Line(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    color: Color = Color.White,
    wraps: Boolean = false,
    align: TextAlign? = null,
) {
    val fontSize = (size * Layout.sheetScale * LocalUiScale.current).sp
    val lineHeight = fontSize * 1.25f
    Text(
        text,
        modifier = modifier.linesOf(lineHeight),
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        softWrap = wraps,
        textAlign = align,
        style = TRIMMED,
    )
}

/**
 * Every line as tall as it was asked to be. Note(yoochan.kim): Hangul comes from a
 * fallback font, and Android makes room for that font's own height whatever the line
 * height says, so a line of figures and one of words would stand differently.
 */
private fun Modifier.linesOf(lineHeight: TextUnit) = layout { measurable, constraints ->
    val text = measurable.measure(constraints.copy(minHeight = 0))
    val line = lineHeight.toPx()
    val height = (maxOf(1, (text.height / line + 0.2f).toInt()) * line).roundToInt()
    layout(text.width, height) { text.place(0, (height - text.height) / 2) }
}

/** Hangul is drawn a little below the middle of its line (measured), so words alone in a key or bar come up by that much. */
internal fun Modifier.centred(fontSize: Float) = offset(y = (-0.05f * fontSize).dp)

private const val LABEL = 21f
private const val SECONDARY = 18f

/** The width the page was drawn at. */
private const val PHONE_WIDTH = 411

/** The font's own padding left out, so a line stands in the middle of its height. */
internal val TRIMMED = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
