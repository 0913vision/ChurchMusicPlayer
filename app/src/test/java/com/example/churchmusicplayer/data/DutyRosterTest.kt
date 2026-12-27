package com.example.churchmusicplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DutyRosterTest {
    private val lead = Helpline.Known("총괄", "010-0000-0000")
    private val wed = Helpline.Known("수요", "010-1111-1111")
    private val sun = Helpline.Known("주일", "010-2222-2222")
    private val roster = DutyRoster(
        lead,
        listOf(
            DutyRoster.Service(wed, listOf(DutyRoster.hoursOf("wed", "19:00", "21:30")!!)),
            DutyRoster.Service(sun, listOf(DutyRoster.hoursOf("sun", "22:00", "01:00")!!)),
        ),
    )

    private fun DutyRoster.at(wire: String) = onDuty(wireTime(wire)!!)

    @Test
    fun hoursOpenAndCloseToTheMoment() {
        // 2026-12-30 is a Wednesday.
        assertEquals(lead, roster.at("2026-12-30T18:59:59.999"))
        assertEquals(wed, roster.at("2026-12-30T19:00:00.000"))
        assertEquals(wed, roster.at("2026-12-30T21:29:59.999"))
        assertEquals(lead, roster.at("2026-12-30T21:30:00.000"))
        assertEquals(lead, roster.at("2026-12-31T20:00:00.000"))
    }

    @Test
    fun hoursPastSundayMidnightRunIntoMonday() {
        assertEquals(sun, roster.at("2026-12-27T23:00:00.000"))
        assertEquals(sun, roster.at("2026-12-28T00:59:59.000"))
        assertEquals(lead, roster.at("2026-12-28T01:00:00.000"))
    }

    @Test
    fun aChoiceByHandHoldsUntilTheHoursNextChange() {
        val picked = roster.copy(chosen = DutyRoster.Chosen(sun, wireTime("2026-12-30T19:00:00.000")!!))
        assertEquals(sun, picked.at("2026-12-30T12:00:00.000"))
        assertEquals(wed, picked.at("2026-12-30T19:00:00.000"))
    }

    @Test
    fun aTimeThatIsNotOneIsNothing() {
        assertNull(DutyRoster.hoursOf("someday", "19:00", "21:30"))
        assertNull(DutyRoster.hoursOf("wed", "", "21:30"))
        assertNull(wireTime("now"))
    }
}
