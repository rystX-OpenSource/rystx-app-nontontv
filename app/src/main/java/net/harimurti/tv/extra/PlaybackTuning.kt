package net.harimurti.tv.extra

import kotlin.math.min
import kotlin.math.pow

/**
 * Pure playback-tuning logic (no Android dependencies, unit-testable).
 *
 * Upstream used setBufferDurationsMs(32768, 65536, 1024, 1024) with an
 * unbounded target buffer: up to ~64 s of video in RAM and playback
 * resuming after only 1 s of rebuffer. On a 2 GB TV box that means GC/OOM
 * pressure (visible stutter) and a rebuffer loop on jittery IPTV servers.
 * These profiles cap both time and bytes and wait longer after a rebuffer.
 */
enum class BufferProfile(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    /** Fraction of total device RAM allowed for the media buffer. */
    val ramFraction: Double,
    val minTargetBytes: Int,
    val maxTargetBytes: Int
) {
    /** Low-RAM TV boxes (p291 class, 2 GB): small, byte-capped buffer. */
    LOW_RAM(12_000, 24_000, 1_500, 4_000, 0.02, 16 * 1024 * 1024, 40 * 1024 * 1024),

    /** Default: ~15 s min / 30 s max, patient after rebuffer. */
    BALANCED(15_000, 30_000, 2_000, 5_000, 0.03, 24 * 1024 * 1024, 64 * 1024 * 1024),

    /** Smooth: bigger buffer for unstable servers on capable devices. */
    SMOOTH(25_000, 50_000, 2_500, 8_000, 0.05, 32 * 1024 * 1024, 128 * 1024 * 1024);

    /** Target buffer bytes for a device with [totalRamBytes] of RAM. */
    fun targetBufferBytes(totalRamBytes: Long): Int {
        if (totalRamBytes <= 0) return minTargetBytes
        val byRam = (totalRamBytes * ramFraction).toLong()
        return byRam.coerceIn(minTargetBytes.toLong(), maxTargetBytes.toLong()).toInt()
    }

    companion object {
        fun fromName(name: String?): BufferProfile =
            values().firstOrNull { it.name == name } ?: BALANCED

        /** Default profile for a device: low-RAM boxes get LOW_RAM. */
        fun defaultForRam(totalRamBytes: Long): BufferProfile =
            if (totalRamBytes in 1..(2_600_000_000L)) LOW_RAM else BALANCED
    }
}

/** Exponential reconnect backoff with cap and deterministic jitter hook. */
object ReconnectBackoff {
    const val BASE_MS = 1_000L
    const val MAX_MS = 30_000L
    const val MAX_ATTEMPTS = 8

    /**
     * Delay before retry [attempt] (0-based). [jitterFraction] in [0,1]
     * (caller supplies randomness) scales the delay by 0.8..1.2.
     */
    fun delayMs(attempt: Int, jitterFraction: Double = 0.5): Long {
        val exp = BASE_MS * 2.0.pow(min(attempt, 10).toDouble())
        val capped = min(exp, MAX_MS.toDouble())
        val jitter = 0.8 + 0.4 * jitterFraction.coerceIn(0.0, 1.0)
        return (capped * jitter).toLong().coerceAtLeast(250L)
    }

    fun shouldRetry(attempt: Int): Boolean = attempt < MAX_ATTEMPTS
}

/** Max video size caps offered in settings (height in px, 0 = no cap). */
object ResolutionCap {
    val OPTIONS = intArrayOf(480, 720, 1080, 0)

    fun widthForHeight(height: Int): Int = when (height) {
        480 -> 854
        720 -> 1280
        1080 -> 1920
        else -> Int.MAX_VALUE
    }

    /** Default cap: 720p on low-RAM/TV-class devices, uncapped otherwise. */
    fun defaultForRam(totalRamBytes: Long): Int =
        if (totalRamBytes in 1..(2_600_000_000L)) 720 else 0
}
