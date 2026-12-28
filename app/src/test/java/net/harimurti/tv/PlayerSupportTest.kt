package net.harimurti.tv

import net.harimurti.tv.player.PlayerTimeFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSupportTest {
    @Test fun timeFormat() {
        assertEquals("00:00", PlayerTimeFormat.timeToString(0.0))
        assertEquals("01:05", PlayerTimeFormat.timeToString(65.0))
        assertEquals("1:01:01", PlayerTimeFormat.timeToString(3661.0))
        assertEquals("07", PlayerTimeFormat.forceTwoDigit(7))
    }
}
