package com.example.churchmusicplayer.data

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/**
 * The last helpline the server gave, kept on the device with everybody's hours.
 *
 * The number arrives from the server, so a panel that cannot reach it would
 * have nothing to show — which is the moment someone most needs it. So it is
 * remembered from the last time the server was reachable, and whoever's hours
 * come round meanwhile is worked out from what was kept.
 */
object ContactStore {
    private const val PREFS = "contact"
    private const val NAME = "name"
    private const val PHONE = "phone"
    private const val CONTACT = "contact"
    private const val CONTACTS = "contacts"
    private const val AHEAD = "ahead"

    /** Under this the clocks count as where they were, so a heartbeat does not write each time. */
    private const val AHEAD_MOVED_MS = 1_000L

    fun remember(context: Context, contact: Helpline.Known) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(NAME, contact.name)
            .putString(PHONE, contact.phone)
            .apply()
    }

    /** The attributes as they came; a server from before them gives none, and what it says once is all there is. */
    fun rememberRoster(context: Context, contacts: JSONObject?, contact: JSONObject?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(CONTACTS, contacts?.toString())
            .putString(CONTACT, contact?.toString())
            .apply()
    }

    fun rememberAhead(context: Context, ahead: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(AHEAD) && abs(prefs.getLong(AHEAD, 0) - ahead) < AHEAD_MOVED_MS) return
        prefs.edit().putLong(AHEAD, ahead).apply()
    }

    /** Whoever is on duty now by what was kept, with the server out of reach. */
    fun last(context: Context): Helpline {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val roster = DutyRoster.from(prefs.getString(CONTACTS, null).asJson(), prefs.getString(CONTACT, null).asJson())
        if (roster != null) return roster.onDuty(System.currentTimeMillis() + prefs.getLong(AHEAD, 0))
        val name = prefs.getString(NAME, null)
        val phone = prefs.getString(PHONE, null)
        return if (name.isNullOrBlank() || phone.isNullOrBlank()) Helpline.Unknown else Helpline.Known(name, phone)
    }

    private fun String?.asJson(): JSONObject? = try {
        this?.let(::JSONObject)
    } catch (_: JSONException) {
        null
    }
}
