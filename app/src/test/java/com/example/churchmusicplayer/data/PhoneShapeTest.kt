package com.example.churchmusicplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneShapeTest {
    @Test
    fun aKoreanNumberIsShownWithItsDashes() {
        assertEquals("010-1234-5678", phoneShape("01012345678"))
        assertEquals("010-1234-5678", phoneShape("010-1234-5678"))
        assertEquals("02-123-4567", phoneShape("021234567"))
        assertEquals("02-1234-5678", phoneShape("0212345678"))
        assertEquals("031-123-4567", phoneShape("0311234567"))
        assertEquals("070-1234-5678", phoneShape("07012345678"))
        assertEquals("1588-1234", phoneShape("15881234"))
    }

    @Test
    fun anyOtherIsLeftAsItIs() {
        assertEquals("+82 10 1234 5678", phoneShape("+82 10 1234 5678"))
        assertEquals("내선 12", phoneShape("내선 12"))
        assertEquals("", phoneShape(""))
    }
}
