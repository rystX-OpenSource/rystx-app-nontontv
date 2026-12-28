package net.harimurti.tv.extra

import net.harimurti.tv.App
import net.harimurti.tv.model.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class HealthStatus { UNKNOWN, OK, SLOW, DEAD, GEO_BLOCKED }

data class HealthResult(val status: HealthStatus, val latencyMs: Long = -1, val httpCode: Int = -1, val checkedAtMs: Long = System.currentTimeMillis())

object HealthClassify {
    const val SLOW_MS = 2500L
    fun classify(httpCode: Int, latencyMs: Long): HealthStatus = when {
        httpCode == 403 || httpCode == 451 -> HealthStatus.GEO_BLOCKED
        httpCode in 200..399 -> if (latencyMs > SLOW_MS) HealthStatus.SLOW else HealthStatus.OK
        httpCode == 401 -> HealthStatus.GEO_BLOCKED
        else -> HealthStatus.DEAD
    }
    fun badge(status: HealthStatus): String = when (status) {
        HealthStatus.OK -> "● OK"
        HealthStatus.SLOW -> "● SLOW"
        HealthStatus.DEAD -> "● DEAD"
        HealthStatus.GEO_BLOCKED -> "● GEO"
        HealthStatus.UNKNOWN -> ""
    }
}

/** Bounded-concurrency stream prober with a 30-minute result cache. */
object ChannelHealth {
    const val TTL_MS = 30 * 60_000L
    private val cache = ConcurrentHashMap<String, HealthResult>()
    private val executor = Executors.newFixedThreadPool(3)
    @Volatile private var running = false
    private val clientCache = ConcurrentHashMap<String, OkHttpClient>()
    private fun clientFor(channel: Channel): OkHttpClient {
        val key = (channel.proxy ?: "") + "|" + Preferences().dohEnabled
        return clientCache.getOrPut(key) {
            GeoHttp.builder(channel.proxy, Preferences().dohEnabled)
                .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).build()
        }
    }

    fun cached(channel: Channel?): HealthResult? {
        val url = channel?.streamUrl ?: return null
        val r = cache[url] ?: return null
        return if (System.currentTimeMillis() - r.checkedAtMs < TTL_MS) r else null
    }
    fun isRunning() = running

    fun checkAll(channels: List<Channel>, force: Boolean = false, onUpdate: () -> Unit) {
        if (running) return
        val todo = channels.filter { ch ->
            val url = ch.streamUrl ?: return@filter false
            (url.startsWith("http://") || url.startsWith("https://")) && (force || cached(ch) == null)
        }.distinctBy { it.streamUrl }
        if (todo.isEmpty()) { onUpdate(); return }
        running = true
        var done = 0
        for (ch in todo) executor.execute {
            val result = probe(ch)
            ch.streamUrl?.let { cache[it] = result }
            synchronized(this) { done++ }
            if (done % 10 == 0 || done == todo.size) {
                if (done == todo.size) running = false
                App.runOnUiThread { onUpdate() }
            }
        }
    }

    fun probe(channel: Channel): HealthResult {
        val url = channel.streamUrl ?: return HealthResult(HealthStatus.UNKNOWN)
        if (!url.startsWith("http")) return HealthResult(HealthStatus.UNKNOWN)
        val start = System.currentTimeMillis()
        return try {
            var code = request(url, channel, head = true)
            if (code == 405 || code == 501) code = request(url, channel, head = false)
            val latency = System.currentTimeMillis() - start
            HealthResult(HealthClassify.classify(code, latency), latency, code)
        } catch (e: Exception) {
            HealthResult(HealthStatus.DEAD, System.currentTimeMillis() - start, -1)
        }
    }

    private fun request(url: String, channel: Channel, head: Boolean): Int {
        val builder = Request.Builder().url(url)
        val headers = HeaderSpec.merge(
            HeaderSpec.parse(channel.headers),
            mapOf("User-Agent" to (channel.userAgent ?: "NontonTV-rystX"),
                  "Referer" to channel.referer, "Origin" to channel.origin,
                  "X-Forwarded-For" to channel.forwardedFor))
        HeaderSpec.apply(builder, headers)
        if (head) builder.head() else builder.header("Range", "bytes=0-1023").get()
        clientFor(channel).newCall(builder.build()).execute().use { return it.code }
    }
}
