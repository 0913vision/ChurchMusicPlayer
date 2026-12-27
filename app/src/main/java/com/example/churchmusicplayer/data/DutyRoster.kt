package com.example.churchmusicplayer.data

import org.json.JSONObject

private const val MINUTE_MS = 60_000L
private const val DAY_MS = 24 * 60 * MINUTE_MS
private const val WEEK_MS = 7 * DAY_MS
private val WEEKDAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

/**
 * Everyone who may be called and their hours, as the server last told them, so
 * a device out of its reach still names whoever is on duty now (the user, 2026-12-27).
 *
 * Note(yoochan.kim): the server's own rule (Contacts.ts), asked only while it
 * cannot be. Times are church time as if it were UTC, in milliseconds, since
 * the wire's digits are the wall's and no zone of this device's belongs in them.
 */
data class DutyRoster(
    val lead: Helpline.Known,
    val services: List<Service>,
    /** Whom an admin put on by hand, until the hours next change. */
    val chosen: Chosen? = null,
) {
    data class Service(val person: Helpline.Known, val hours: List<Hours>)

    /** One stretch of the week, from Monday's midnight; one past Sunday's runs on past the week. */
    data class Hours(val from: Long, val until: Long)

    data class Chosen(val person: Helpline.Known, val until: Long)

    fun onDuty(now: Long): Helpline.Known {
        if (chosen != null && now < chosen.until) return chosen.person
        // The epoch was a Thursday.
        val at = Math.floorMod(now + 3 * DAY_MS, WEEK_MS)
        return services.firstOrNull { service -> service.hours.any { at in it || at + WEEK_MS in it } }?.person ?: lead
    }

    private operator fun Hours.contains(at: Long) = at >= from && at < until

    companion object {
        /** From the contacts and contact attributes; null when they do not say, as from a server before them. */
        fun from(contacts: JSONObject?, contact: JSONObject?): DutyRoster? {
            val lead = Helpline.from(contacts?.optJSONObject("lead")) as? Helpline.Known ?: return null
            val list = contacts?.optJSONArray("services")
            val services = (0 until (list?.length() ?: 0)).mapNotNull { index ->
                val service = list?.optJSONObject(index)
                // One nobody has been given for cannot be called, so the lead is on through those hours.
                val person = Helpline.from(service?.optJSONObject("person")) as? Helpline.Known ?: return@mapNotNull null
                val hours = service?.optJSONArray("hours")
                Service(person, (0 until (hours?.length() ?: 0)).mapNotNull { hoursOf(hours?.optJSONObject(it)) })
            }
            val until = contact?.optJSONObject("chosen")?.optString("until")?.let(::wireTime)
            val person = Helpline.from(contact) as? Helpline.Known
            return DutyRoster(lead, services, if (until != null && person != null) Chosen(person, until) else null)
        }

        private fun hoursOf(hours: JSONObject?): Hours? =
            hoursOf(hours?.optString("weekday").orEmpty(), hours?.optString("from").orEmpty(), hours?.optString("until").orEmpty())

        /** An end at or before its start is the next day's. */
        fun hoursOf(weekday: String, from: String, until: String): Hours? {
            val day = WEEKDAYS.indexOf(weekday).takeIf { it >= 0 } ?: return null
            val opens = clockMs(from) ?: return null
            val closes = clockMs(until) ?: return null
            return Hours(day * DAY_MS + opens, day * DAY_MS + closes + if (closes <= opens) DAY_MS else 0)
        }

        private fun clockMs(clock: String): Long? {
            val (hour, minute) = clock.split(":").takeIf { it.size == 2 } ?: return null
            return ((hour.toLongOrNull() ?: return null) * 60 + (minute.toLongOrNull() ?: return null)) * MINUTE_MS
        }
    }
}
