package net.harimurti.tv

import net.harimurti.tv.extra.BufferProfile
import net.harimurti.tv.extra.ReconnectBackoff
import net.harimurti.tv.extra.ResolutionCap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTuningTest {
    private val ram2Gb = 2_000_000_000L
    private val ram8Gb = 8_000_000_000L

    @Test fun lowRamDefaultOn2Gb() {
        assertEquals(BufferProfile.LOW_RAM, BufferProfile.defaultForRam(ram2Gb))
        assertEquals(BufferProfile.BALANCED, BufferProfile.defaultForRam(ram8Gb))
        assertEquals(720, ResolutionCap.defaultForRam(ram2Gb))
        assertEquals(0, ResolutionCap.defaultForRam(ram8Gb))
    }

    @Test fun bufferBytesCappedOn2Gb() {
        // 2% of 2 GB = 40 MB, at the LOW_RAM ceiling — far below upstream's
        // unbounded ~64 s buffer.
        assertEquals(40_000_000, BufferProfile.LOW_RAM.targetBufferBytes(ram2Gb))
        val balanced = BufferProfile.BALANCED.targetBufferBytes(ram2Gb)
        assertTrue(balanced in (24 * 1024 * 1024)..(64 * 1024 * 1024))
        // Unknown RAM falls back to the profile floor, never unbounded.
        assertEquals(BufferProfile.BALANCED.minTargetBytes,
            BufferProfile.BALANCED.targetBufferBytes(0))
    }

    @Test fun profilesAreSaneAndOrdered() {
        for (p in BufferProfile.values()) {
            assertTrue(p.minBufferMs < p.maxBufferMs)
            assertTrue(p.bufferForPlaybackMs <= p.bufferForPlaybackAfterRebufferMs)
            // Patient after rebuffer: at least 4 s, vs upstream's 1 s.
            assertTrue(p.bufferForPlaybackAfterRebufferMs >= 4_000)
        }
        assertTrue(BufferProfile.LOW_RAM.maxBufferMs < BufferProfile.BALANCED.maxBufferMs)
        assertTrue(BufferProfile.BALANCED.maxBufferMs < BufferProfile.SMOOTH.maxBufferMs)
    }

    @Test fun fromNameFallsBack() {
        assertEquals(BufferProfile.SMOOTH, BufferProfile.fromName("SMOOTH"))
        assertEquals(BufferProfile.BALANCED, BufferProfile.fromName("nope"))
        assertEquals(BufferProfile.BALANCED, BufferProfile.fromName(null))
    }

    @Test fun backoffGrowsAndCaps() {
        val d0 = ReconnectBackoff.delayMs(0, 0.5)
        val d1 = ReconnectBackoff.delayMs(1, 0.5)
        val d2 = ReconnectBackoff.delayMs(2, 0.5)
        assertTrue(d0 < d1 && d1 < d2)
        // Capped near MAX_MS even for large attempts (jitter <= 1.2x).
        assertTrue(ReconnectBackoff.delayMs(20, 1.0) <= (ReconnectBackoff.MAX_MS * 1.2).toLong())
        assertTrue(ReconnectBackoff.delayMs(0, 0.0) >= 250)
        assertTrue(ReconnectBackoff.shouldRetry(ReconnectBackoff.MAX_ATTEMPTS - 1))
        assertFalse(ReconnectBackoff.shouldRetry(ReconnectBackoff.MAX_ATTEMPTS))
    }

    @Test fun resolutionWidths() {
        assertEquals(854, ResolutionCap.widthForHeight(480))
        assertEquals(1280, ResolutionCap.widthForHeight(720))
        assertEquals(1920, ResolutionCap.widthForHeight(1080))
        assertEquals(Int.MAX_VALUE, ResolutionCap.widthForHeight(0))
    }
}
