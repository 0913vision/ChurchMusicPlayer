package com.example.churchmusicplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.churchmusicplayer.data.CHAT_MAX_LENGTH
import com.example.churchmusicplayer.data.ChatMessage
import com.example.churchmusicplayer.data.Outgoing
import com.example.churchmusicplayer.quietClickable
import com.example.churchmusicplayer.ui.Layout
import com.example.churchmusicplayer.ui.LocalUiScale
import com.example.churchmusicplayer.ui.weldMessage
import com.example.churchmusicplayer.ui.weldWords
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val FAILED = Color(0xFFFF8A80)
private val KEY_OFF = Color(0xFF8B8582)

private const val WORDS = 20f
private const val UNDER = 16f

/** The most of the page's width one message takes. */
private const val BUBBLE_SHARE = 0.86f

/** The room after a run of messages, over the little there is between two of one run. */
private const val TURN_GAP = 13f

/** The reply box grows to this many lines, and then its words scroll. */
private const val REPLY_LINES = 4

/** How wide the conversation gets on a tablet, the phone's drawing standing in the middle. */
private val WIDE_MAX = 740.dp

private sealed interface Entry {
    val key: String

    data class Day(val label: String, override val key: String) : Entry

    /** [under] is null where the next message goes on from this one, the same side in the same minute. */
    data class Said(val message: ChatMessage, val under: String?) : Entry { override val key get() = message.id }
    data class Going(val message: Outgoing) : Entry { override val key get() = message.id }
}

/** The conversation with 방송실, a page of its own over the panel. */
@Composable
fun ChatPage(
    messages: List<ChatMessage>,
    outgoing: List<Outgoing>,
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onSendAgain: (String) -> Unit,
    onSeen: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val z = Layout.sheetScale * LocalUiScale.current
    val entries = entriesOf(messages, outgoing)

    Column(Modifier.fillMaxSize().background(PAGE).quietClickable {}.imePadding()) {
        PageBar("방송실 채팅", onBack)
        if (entries.isEmpty()) {
            Empty(Modifier.weight(1f).fillMaxWidth())
        } else {
            val list = rememberLazyListState()
            // Note(yoochan.kim): what is written here goes to the end wherever the page
            // stood; what arrives follows only a person already reading the end.
            val atEnd = !list.canScrollBackward
            LaunchedEffect(entries.last().key) {
                if (entries.last() is Entry.Going || atEnd) list.scrollToItem(0)
            }
            // An answer is seen once it is on the screen, not once the page is open.
            val answer = messages.lastOrNull { it.fromRoom }?.id
            LaunchedEffect(answer) {
                snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.key == answer } }.first { it }
                onSeen()
            }
            LazyColumn(
                modifier = Modifier.weight(1f).align(Alignment.CenterHorizontally).widthIn(max = WIDE_MAX).fillMaxWidth(),
                state = list,
                reverseLayout = true,
                contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = (18 - TURN_GAP * z).coerceAtLeast(0f).dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
            ) {
                items(entries.asReversed(), key = { it.key }) { entry ->
                    when (entry) {
                        is Entry.Day -> Line(entry.label, UNDER, Modifier.fillMaxWidth().padding(bottom = (TURN_GAP * z).dp), color = QUIET, align = TextAlign.Center)
                        is Entry.Said -> Said(entry)
                        is Entry.Going -> Going(entry.message, onAgain = { onSendAgain(entry.message.id) })
                    }
                }
            }
        }
        Reply(draft, onDraft, onSend)
    }
}

@Composable
private fun Empty(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Line("방송실에 할 말을\n적어 주십시오", 21f, bold = true, wraps = true, align = TextAlign.Center)
        Line(weldWords("방송실에서만 볼 수 있습니다"), 18f, color = QUIET, wraps = true, align = TextAlign.Center)
    }
}

@Composable
private fun Said(entry: Entry.Said) {
    Bubble(entry.message.text, mine = !entry.message.fromRoom, under = entry.under?.let { { Line(it, UNDER, color = QUIET) } })
}

@Composable
private fun Going(message: Outgoing, onAgain: () -> Unit) {
    Bubble(message.text, mine = true) {
        if (!message.failed) {
            Line("보내는 중", UNDER, color = QUIET)
        } else {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).quietClickable(onClick = onAgain),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Line("보내지 못했습니다", UNDER, color = FAILED)
                Line("다시 보내기", UNDER, bold = true)
            }
        }
    }
}

/** One message, at the right in white when this device wrote it, with what is known of it underneath. */
@Composable
private fun Bubble(text: String, mine: Boolean, under: (@Composable ColumnScope.() -> Unit)?) {
    val z = Layout.sheetScale * LocalUiScale.current
    val side = if (mine) Alignment.End else Alignment.Start
    val corner = 16.dp
    val tail = 4.dp
    Column(Modifier.fillMaxWidth().padding(bottom = if (under == null) 0.dp else (TURN_GAP * z).dp), horizontalAlignment = side) {
        Box(Modifier.fillMaxWidth(BUBBLE_SHARE), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
            Text(
                weldMessage(text),
                modifier = Modifier
                    .background(
                        if (mine) Color.White else KEY,
                        RoundedCornerShape(corner, corner, if (mine) tail else corner, if (mine) corner else tail),
                    )
                    .padding(horizontal = (10 + 6 * z).dp, vertical = (6 + 5 * z).dp),
                color = if (mine) PAGE else Color.White,
                style = wordsStyle(z),
            )
        }
        if (under != null) {
            Spacer(Modifier.height(6.dp))
            under()
        }
    }
}

@Composable
private fun ColumnScope.Reply(draft: String, onDraft: (String) -> Unit, onSend: () -> Unit) {
    val s = Layout.sheetScale
    val z = s * LocalUiScale.current
    val ready = draft.isNotBlank()
    // Note(yoochan.kim): one line of words and the key beside it stand exactly as tall, so
    // the room round the words is what is left of this rather than what makes it.
    val least = maxOf(36 * s + 14 * z, 12 + 37 * z).dp
    if (s == 1f) Box(Modifier.fillMaxWidth().height(1.dp).background(RULE))
    Row(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .widthIn(max = WIDE_MAX)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { onDraft(it.take(CHAT_MAX_LENGTH)) },
            modifier = Modifier.weight(1f).semantics { contentDescription = "메시지" },
            textStyle = wordsStyle(z).copy(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            maxLines = REPLY_LINES,
            visualTransformation = WELDED,
            decorationBox = { field ->
                Box(
                    modifier = Modifier
                        .heightIn(min = least)
                        .background(KEY, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = (4 + 4 * z).dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(Modifier.centred(WORDS * z), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text("메시지", color = QUIET, style = wordsStyle(z))
                        field()
                    }
                }
            },
        )
        Box(
            modifier = Modifier
                .height(least)
                .background(if (ready) Color.White else KEY, RoundedCornerShape(12.dp))
                .quietClickable(enabled = ready, onClick = onSend)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Line("보내기", 19f, Modifier.centred(19f * z), bold = true, color = if (ready) PAGE else KEY_OFF)
        }
    }
}

/** Words stay whole while they are being written too; the joiners are only drawn, never sent. */
private val WELDED = VisualTransformation { typed ->
    val shown = weldMessage(typed.text)
    // Where each typed character stands among the joiners, and the end after the last.
    val places = IntArray(typed.text.length + 1)
    var at = 0
    typed.text.forEachIndexed { index, char ->
        while (shown[at] != char) at += 1
        places[index] = at
        at += 1
    }
    places[typed.text.length] = shown.length
    TransformedText(
        AnnotatedString(shown, typed.spanStyles.map { it.copy(start = places[it.start], end = places[it.end]) }),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = places[offset]
            override fun transformedToOriginal(offset: Int) = places.indexOfFirst { it >= offset }
        },
    )
}

private fun wordsStyle(z: Float) = TRIMMED.merge(TextStyle(fontSize = (WORDS * z).sp, lineHeight = (WORDS * 1.35f * z).sp))

/**
 * The way to the conversation, along the bottom of the panel: what 방송실 wrote
 * last stands in it until it has been read.
 */
@Composable
fun ChatFooter(unread: ChatMessage?, onOpen: () -> Unit) {
    val z = Layout.footerScale * LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .quietClickable(onClick = onOpen)
            .height((36 + 12 * z).dp)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size((18 + 5 * z).dp)) {
            val unit = size.width / 24
            val bubble = Path().apply {
                moveTo(21 * unit, 15 * unit)
                quadraticBezierTo(21 * unit, 17 * unit, 19 * unit, 17 * unit)
                lineTo(8 * unit, 17 * unit)
                lineTo(3 * unit, 21 * unit)
                lineTo(3 * unit, 5 * unit)
                quadraticBezierTo(3 * unit, 3 * unit, 5 * unit, 3 * unit)
                lineTo(19 * unit, 3 * unit)
                quadraticBezierTo(21 * unit, 3 * unit, 21 * unit, 5 * unit)
                close()
            }
            drawPath(bubble, Color.White, style = Stroke(2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val size = 18f * z
        val style = TRIMMED.merge(TextStyle(fontSize = size.sp))
        Text(
            if (unread == null) "방송실 채팅" else "방송실",
            modifier = Modifier.centred(size),
            color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, style = style,
        )
        if (unread != null) {
            Text(
                unread.text.replace('\n', ' '),
                modifier = Modifier.weight(1f).centred(size),
                color = KEY_WORDS, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style,
            )
            Box(Modifier.size(12.dp).background(UPDATE_YELLOW, CircleShape).semantics { contentDescription = "새 메시지" })
        }
    }
}

/** The conversation oldest first, a day named where it turns; with today alone there is no day to name. */
private fun entriesOf(messages: List<ChatMessage>, outgoing: List<Outgoing>): List<Entry> {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val named = messages.any { it.at.take(10) != today }
    val read = messages.lastOrNull { !it.fromRoom && it.confirmed }
    var day = ""
    return buildList {
        messages.forEachIndexed { index, message ->
            val on = message.at.take(10)
            if (named && on != day) add(Entry.Day(if (on == today) "오늘" else dateText(on), "day ${message.id}"))
            day = on
            val next = messages.getOrNull(index + 1)
            val goesOn = next != null && next.fromRoom == message.fromRoom && next.at.take(16) == message.at.take(16)
            val time = message.at.drop(11).take(5)
            add(Entry.Said(message, if (message === read) "$time  읽음" else if (goesOn) null else time))
        }
        outgoing.forEach { add(Entry.Going(it)) }
    }
}

/** 12월 20일 (주일) */
private fun dateText(day: String): String {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day) ?: return day
    val weekday = SimpleDateFormat("E", Locale.KOREAN).format(date).replace("일", "주일")
    return "${SimpleDateFormat("M월 d일", Locale.KOREAN).format(date)} ($weekday)"
}
