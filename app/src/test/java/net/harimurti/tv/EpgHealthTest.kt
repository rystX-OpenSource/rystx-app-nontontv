package net.harimurti.tv

import net.harimurti.tv.extra.*
import org.junit.Assert.*
import org.junit.Test
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class EpgHealthTest {
    private val now = EpgMatch.parseXmltvTime("20261228080000 +0700")!!
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
<tv>
 <channel id="RCTI.id"><display-name>RCTI</display-name></channel>
 <channel id="SCTV.id"><display-name>SCTV</display-name></channel>
 <programme start="20261228070000 +0700" stop="20261228090000 +0700" channel="RCTI.id"><title>Morning News</title><desc>News</desc></programme>
 <programme start="20261228090000 +0700" stop="20261228110000 +0700" channel="RCTI.id"><title>Drama</title></programme>
 <programme start="20261220070000 +0700" stop="20261220090000 +0700" channel="SCTV.id"><title>Old Show</title></programme>
</tv>"""

    private fun parse(bytes: ByteArray) = XmltvParser.parse(
        XmltvParser.maybeGzip(ByteArrayInputStream(bytes)),
        XmlPullParserFactory.newInstance().newPullParser(), now)

    @Test fun parsesAndMatchesByIdAndName() {
        val index = parse(xml.toByteArray())
        val byId = index[EpgMatch.normalize("RCTI.id")]!!
        assertEquals(2, byId.size)
        assertNotNull(index[EpgMatch.normalize("RCTI")])
        // programme outside window dropped
        assertNull(index[EpgMatch.normalize("SCTV.id")])
        val (n, next) = EpgMatch.nowNext(byId, now)
        assertEquals("Morning News", n!!.title)
        assertEquals("Drama", next!!.title)
    }

    @Test fun gzipDetected() {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(xml.toByteArray()) }
        assertEquals(2, parse(out.toByteArray())[EpgMatch.normalize("RCTI.id")]!!.size)
    }

    @Test fun timeParsing() {
        val a = EpgMatch.parseXmltvTime("20261228080000 +0700")!!
        val b = EpgMatch.parseXmltvTime("20261228010000 +0000")!!
        assertEquals(a, b)
        assertNull(EpgMatch.parseXmltvTime("garbage"))
        assertEquals("rcti", EpgMatch.normalize("RCTI HD"))
    }

    @Test fun healthClassification() {
        assertEquals(HealthStatus.OK, HealthClassify.classify(200, 300))
        assertEquals(HealthStatus.SLOW, HealthClassify.classify(200, 4000))
        assertEquals(HealthStatus.GEO_BLOCKED, HealthClassify.classify(403, 100))
        assertEquals(HealthStatus.GEO_BLOCKED, HealthClassify.classify(451, 100))
        assertEquals(HealthStatus.DEAD, HealthClassify.classify(404, 100))
        assertEquals(HealthStatus.DEAD, HealthClassify.classify(500, 100))
        assertEquals("● GEO", HealthClassify.badge(HealthStatus.GEO_BLOCKED))
    }

    @Test fun m3uTvgAndEpgHeader() {
        val m3u = "#EXTM3U x-tvg-url=\"https://example.com/epg.xml.gz\"\n" +
            "#EXTINF:-1 tvg-id=\"RCTI.id\" tvg-name=\"RCTI\" group-title=\"ID\",RCTI\nhttps://example.com/rcti.m3u8\n"
        val playlist = M3uTool().parse(m3u)
        assertEquals(listOf("https://example.com/epg.xml.gz"), playlist.epgUrls)
        val ch = playlist.categories[0].channels!![0]
        assertEquals("RCTI.id", ch.tvgId)
        assertEquals("RCTI", ch.tvgName)
    }
}
