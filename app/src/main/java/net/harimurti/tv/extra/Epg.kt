package net.harimurti.tv.extra

import android.util.Log
import android.util.Xml
import net.harimurti.tv.App
import net.harimurti.tv.model.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

data class Programme(val channelId: String, val startMs: Long, val stopMs: Long, val title: String, val desc: String = "")

object EpgMatch {
    private val drop = setOf("hd","fhd","uhd","4k","sd","tv","channel")
    fun normalize(s: String?): String = (s ?: "").lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ").split(Regex("\\s+"))
        .filter { it.isNotEmpty() && it !in drop }.joinToString("")
    fun parseXmltvTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        val m = Regex("""(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*([+-]\d{4})?""").find(s.trim()) ?: return null
        val g = m.groupValues
        val tz = if (g[7].isNotEmpty()) TimeZone.getTimeZone("GMT" + g[7].substring(0,3) + ":" + g[7].substring(3)) else TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        cal.set(g[1].toInt(), g[2].toInt()-1, g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].ifEmpty{"0"}.toInt())
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
    fun nowNext(list: List<Programme>?, nowMs: Long): Pair<Programme?, Programme?> {
        if (list.isNullOrEmpty()) return null to null
        val sorted = list.sortedBy { it.startMs }
        val now = sorted.lastOrNull { it.startMs <= nowMs && nowMs < it.stopMs }
        val next = sorted.firstOrNull { it.startMs > nowMs }
        return now to next
    }
}

/** Streaming XMLTV parser: no DOM, keeps only a bounded time window. */
object XmltvParser {
    fun parse(input: InputStream, parser: XmlPullParser, nowMs: Long = System.currentTimeMillis()): Map<String, List<Programme>> {
        val names = HashMap<String, MutableSet<String>>() // channel id -> display names
        val programmes = HashMap<String, MutableList<Programme>>()
        val windowStart = nowMs - 2*3600_000L
        val windowEnd = nowMs + 48*3600_000L
        var total = 0
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        var event = parser.eventType
        var curChannel: String? = null
        var curProg: Programme? = null
        var textFor: String? = null
        val buf = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> curChannel = parser.getAttributeValue(null, "id")
                    "display-name" -> if (curChannel != null) { textFor = "display-name"; buf.setLength(0) }
                    "programme" -> {
                        val start = EpgMatch.parseXmltvTime(parser.getAttributeValue(null, "start"))
                        val stop = EpgMatch.parseXmltvTime(parser.getAttributeValue(null, "stop"))
                        val ch = parser.getAttributeValue(null, "channel")
                        curProg = if (start != null && stop != null && ch != null && stop > windowStart && start < windowEnd && total < 200_000)
                            Programme(ch, start, stop, "") else null
                    }
                    "title" -> if (curProg != null) { textFor = "title"; buf.setLength(0) }
                    "desc" -> if (curProg != null) { textFor = "desc"; buf.setLength(0) }
                }
                XmlPullParser.TEXT -> if (textFor != null) buf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "display-name" -> { if (curChannel != null && textFor == "display-name")
                        names.getOrPut(curChannel) { mutableSetOf() }.add(buf.toString().trim()); textFor = null }
                    "title" -> { if (curProg != null && textFor == "title") curProg = curProg.copy(title = buf.toString().trim()); textFor = null }
                    "desc" -> { if (curProg != null && textFor == "desc") curProg = curProg.copy(desc = buf.toString().trim().take(300)); textFor = null }
                    "programme" -> { curProg?.let { p ->
                        if (p.title.isNotEmpty()) {
                            val list = programmes.getOrPut(p.channelId) { mutableListOf() }
                            if (list.size < 96) { list.add(p); total++ }
                        } }; curProg = null }
                    "channel" -> curChannel = null
                }
            }
            event = parser.next()
        }
        // Index by normalized id and display-name for tvg-id / name matching.
        val index = HashMap<String, List<Programme>>()
        for ((id, list) in programmes) {
            val sorted = list.sortedBy { it.startMs }
            index[EpgMatch.normalize(id)] = sorted
            names[id]?.forEach { index.putIfAbsent(EpgMatch.normalize(it), sorted) }
        }
        return index
    }
    fun maybeGzip(raw: InputStream): InputStream {
        val bis = BufferedInputStream(raw, 8192)
        bis.mark(2)
        val b0 = bis.read(); val b1 = bis.read(); bis.reset()
        return if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(bis) else bis
    }
}

object EpgStore {
    private const val TAG = "EpgStore"
    const val TTL_MS = 12 * 3600_000L
    @Volatile private var index: Map<String, List<Programme>> = emptyMap()
    @Volatile var lastError: String? = null; private set
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var refreshing = false

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    fun hasData() = index.isNotEmpty()

    fun nowNext(channel: Channel?, nowMs: Long = System.currentTimeMillis()): Pair<Programme?, Programme?> {
        if (channel == null || index.isEmpty()) return null to null
        val list = index[EpgMatch.normalize(channel.tvgId)]
            ?: index[EpgMatch.normalize(channel.tvgName)]
            ?: index[EpgMatch.normalize(channel.name?.substringBefore(" #"))]
        return EpgMatch.nowNext(list, nowMs)
    }

    /** Background refresh; cached file reused while younger than TTL. */
    fun refresh(urls: List<String>, force: Boolean = false, headersSpec: String? = null, proxySpec: String? = null) {
        val clean = urls.map { it.trim() }.filter { it.startsWith("http") }.distinct()
        if (clean.isEmpty() || refreshing) return
        refreshing = true
        executor.execute {
            try {
                val merged = HashMap<String, List<Programme>>()
                for (url in clean) {
                    try { merged.putAll(load(url, force, headersSpec, proxySpec)) }
                    catch (e: Exception) { lastError = e.message; Log.w(TAG, "EPG $url: ${e.message}") }
                }
                if (merged.isNotEmpty()) { index = merged; lastError = null }
                App.runOnUiThread { listeners.forEach { it() } }
            } finally { refreshing = false }
        }
    }

    private fun load(url: String, force: Boolean, headersSpec: String? = null, proxySpec: String? = null): Map<String, List<Programme>> {
        val cache = File(App.context.cacheDir, "epg-" + url.hashCode().toUInt().toString(16) + ".xml")
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < TTL_MS
        if (!fresh || force) {
            val client = GeoHttp.builder(proxySpec, Preferences().dohEnabled)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()
            val req = Request.Builder().url(url).header("User-Agent", "NontonTV-rystX")
            HeaderSpec.apply(req, HeaderSpec.parse(headersSpec))
            client.newCall(req.build())
                .execute().use { resp ->
                    if (!resp.isSuccessful) throw Exception("HTTP ${resp.code}")
                    val body = resp.body ?: throw Exception("empty body")
                    val tmp = File(cache.absolutePath + ".tmp")
                    body.byteStream().use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(16384); var total = 0L
                            while (true) { val n = input.read(buf); if (n < 0) break
                                total += n; if (total > 64L*1024*1024) throw Exception("EPG too large (>64MB)")
                                out.write(buf, 0, n) }
                        }
                    }
                    if (!tmp.renameTo(cache)) { tmp.copyTo(cache, overwrite = true); tmp.delete() }
                }
        }
        return cache.inputStream().use { XmltvParser.parse(XmltvParser.maybeGzip(it), Xml.newPullParser()) }
    }
}
