package net.harimurti.tv.player

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Pure time formatting extracted from PlayerActivity (no behavior change). */
object PlayerTimeFormat {
    fun timeToString(time: Double): String {
        val total = time.toInt().coerceAtLeast(0)
        val hour = total / 3600
        val rmin = (total % 3600) / 60
        val rsec = total % 60
        return (if (hour > 0) forceTwoDigit(hour) + ":" else "") +
                forceTwoDigit(rmin) + ":" + forceTwoDigit(rsec)
    }
    fun forceTwoDigit(inp: Int, length: Int = 2): String {
        val added = length - inp.toString().length
        return if (added > 0) "0".repeat(added) + inp.toString() else inp.toString()
    }
}

/** Stall detection extracted from PlayerActivity: buffering with no
 *  position progress for ~20 s triggers [onStall]. */
class StallWatchdog(
    private val playerProvider: () -> ExoPlayer?,
    private val onStall: () -> Unit
) {
    private var handler: Handler? = null
    private var lastPositionMs = -1L
    private var checks = 0

    fun start() {
        stop()
        handler = Handler(Looper.getMainLooper())
        lastPositionMs = -1L; checks = 0
        val check = object : Runnable {
            override fun run() {
                val exo = playerProvider() ?: return
                if (exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING) {
                    if (exo.currentPosition == lastPositionMs) checks++
                    else { checks = 0; lastPositionMs = exo.currentPosition }
                    if (checks >= 4) {
                        checks = 0
                        Log.w("PLAYER", "stall detected, reloading stream")
                        onStall(); return
                    }
                } else checks = 0
                handler?.postDelayed(this, 5_000)
            }
        }
        handler?.postDelayed(check, 5_000)
    }

    fun stop() {
        handler?.removeCallbacksAndMessages(null)
        handler = null
    }
}
