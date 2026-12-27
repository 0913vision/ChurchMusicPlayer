package com.example.churchmusicplayer.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/** The media server's own limit on a message. */
const val CHAT_MAX_LENGTH = 500

/** How long a message may go unheard of before it counts as not sent. */
private const val SEND_TIMEOUT_MS = 8_000L

/** One message with 방송실. [at] is church time as the server stamped it. */
data class ChatMessage(
    val id: String,
    val text: String,
    val at: String,
    val fromRoom: Boolean,
    /** The other side has read it. */
    val confirmed: Boolean,
)

/** A message on its way, until it comes back in the conversation. */
data class Outgoing(val id: String, val text: String, val failed: Boolean)

/**
 * This device's conversation with 방송실, and what it has written that has not
 * reached it yet.
 *
 * Note(yoochan.kim): the server keeps a message sent twice under one id once, so
 * sending again after a bad connection never says anything twice.
 */
class Chat(
    private val context: Context,
    private val scope: CoroutineScope,
    /** Hands a message to the server; false when there is no connection to hand it to. */
    private val deliver: (id: String, text: String) -> Boolean,
    /** Tells 방송실 that its messages have been read, up to this one. */
    private val tellRead: (upTo: String) -> Unit,
) {
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _outgoing = MutableStateFlow<List<Outgoing>>(emptyList())
    val outgoing: StateFlow<List<Outgoing>> = _outgoing

    /** The last message of 방송실's this device has shown, kept across launches. */
    private val _seen = MutableStateFlow(prefs().getString(SEEN, "").orEmpty())
    val seen: StateFlow<String> = _seen

    private val timeouts = mutableMapOf<String, Job>()

    /**
     * The chat attribute as it arrives. Until this device has proven itself the
     * server gives no conversation, and the last one stays on the screen.
     */
    fun receive(chat: JSONObject?) {
        if (chat?.optString("kind") != "thread") return
        val list = chat.optJSONArray("messages") ?: return
        val messages = (0 until list.length()).mapNotNull { index ->
            val message = list.optJSONObject(index) ?: return@mapNotNull null
            ChatMessage(
                id = message.optString("id"),
                text = message.optString("text"),
                at = message.optString("at"),
                fromRoom = message.optString("from") == "room",
                confirmed = message.optBoolean("confirmed"),
            )
        }
        _messages.value = messages
        val arrived = messages.mapTo(mutableSetOf()) { it.id }
        _outgoing.value.filter { it.id in arrived }.forEach { timeouts.remove(it.id)?.cancel() }
        _outgoing.value = _outgoing.value.filterNot { it.id in arrived }
        // One read while the connection was away is told now.
        tellSeen()
    }

    fun send(text: String) {
        val message = Outgoing(UUID.randomUUID().toString(), text.trim(), failed = false)
        if (message.text.isEmpty()) return
        _outgoing.value = _outgoing.value + message
        attempt(message)
    }

    fun sendAgain(id: String) {
        val message = _outgoing.value.firstOrNull { it.id == id } ?: return
        mark(id, failed = false)
        attempt(message)
    }

    /** The server refused a message. It does not say which, so none still on its way is taken as sent. */
    fun refused() = _outgoing.value.forEach { fail(it.id) }

    /** The conversation is on the screen, so what 방송실 wrote last has been seen. */
    fun markSeen() {
        val last = _messages.value.lastOrNull { it.fromRoom }?.id ?: return
        if (last == _seen.value) return
        _seen.value = last
        prefs().edit().putString(SEEN, last).apply()
        tellSeen()
    }

    /** Until the server has it: what it has been told comes back confirmed. */
    private fun tellSeen() {
        val seen = _messages.value.firstOrNull { it.fromRoom && it.id == _seen.value } ?: return
        if (!seen.confirmed) tellRead(seen.id)
    }

    private fun attempt(message: Outgoing) {
        if (!deliver(message.id, message.text)) return fail(message.id)
        timeouts[message.id] = scope.launch {
            delay(SEND_TIMEOUT_MS)
            fail(message.id)
        }
    }

    private fun fail(id: String) {
        timeouts.remove(id)?.cancel()
        mark(id, failed = true)
    }

    private fun mark(id: String, failed: Boolean) {
        _outgoing.value = _outgoing.value.map { if (it.id == id) it.copy(failed = failed) else it }
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private companion object {
        const val PREFS = "chat"
        const val SEEN = "seen"
    }
}
