package com.example.churchmusicplayer.data

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val DAY_MS = 86_400_000L

/** HH:MM:SS.sss inside the wire's instant, 2026-12-18T19:42:05.123, with or without a zone after it. */
private val TIME_OF_DAY = Regex("""T(\d{2}):(\d{2}):(\d{2})\.(\d{3})""")

/** The wire's instant as milliseconds, its digits read as if they were UTC's; null when it is not one. */
fun wireTime(at: String): Long? = try {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(at)?.time
} catch (_: ParseException) {
    null
}

/**
 * The clock this building runs on, as this device sees it.
 *
 * Never the device's own clock: the media server keeps church time, the wall
 * clock in the sanctuary, and the whole point of it is that clocks disagree.
 * What is kept is the time of day the server last said, and when this device
 * heard it on its monotonic clock, so a phone whose own time is wrong, or is
 * changed meanwhile, still shows the church's.
 *
 * Note(yoochan.kim): the wire's digits are the wall's, so they are read as they
 * are and never through this device's zone.
 */
class ChurchClock {
    private val _anchor = MutableStateFlow<Anchor?>(null)

    /** Null until the server has said what time it is, when there is nothing honest to show. */
    val anchor: StateFlow<Anchor?> = _anchor

    /**
     * Church time less this device's own clock, date and all: what is left to go
     * by once the server cannot be asked, even after the device has restarted.
     */
    private val _ahead = MutableStateFlow<Long?>(null)
    val ahead: StateFlow<Long?> = _ahead

    private var offsetSec: Double? = null

    /**
     * Church time [at] as the server stamped it, heard at [heardAt] on
     * `SystemClock.elapsedRealtime()`, with the correction in force then.
     */
    fun sync(at: String, offsetSec: Double, heardAt: Long = SystemClock.elapsedRealtime()) {
        val msOfDay = msOfDay(at) ?: return
        this.offsetSec = offsetSec
        _anchor.value = Anchor(msOfDay, heardAt)
        wireTime(at)?.let { _ahead.value = it - (System.currentTimeMillis() - (SystemClock.elapsedRealtime() - heardAt)) }
    }

    /**
     * The correction as the state says it. A heartbeat is up to 30s away, and a
     * correction made on the wall clock's flip has to show at once.
     */
    fun setOffset(offsetSec: Double) {
        val before = this.offsetSec
        this.offsetSec = offsetSec
        val anchor = _anchor.value ?: return
        if (before == null || before == offsetSec) return
        val moved = ((offsetSec - before) * 1000).toLong()
        _anchor.value = anchor.copy(msOfDay = anchor.msOfDay + moved)
        _ahead.value = _ahead.value?.plus(moved)
    }

    data class Anchor(val msOfDay: Long, val heardAt: Long) {
        /** Church time of day now, in milliseconds since midnight. */
        fun now(): Long = Math.floorMod(msOfDay + SystemClock.elapsedRealtime() - heardAt, DAY_MS)
    }

    private fun msOfDay(at: String): Long? {
        val match = TIME_OF_DAY.find(at) ?: return null
        val (h, m, s, ms) = match.destructured
        return ((h.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1000 + ms.toLong()
    }
}
