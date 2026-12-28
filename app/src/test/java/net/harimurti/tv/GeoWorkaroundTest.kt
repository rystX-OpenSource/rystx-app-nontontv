package net.harimurti.tv

import net.harimurti.tv.extra.HeaderSpec
import net.harimurti.tv.extra.M3uTool
import net.harimurti.tv.extra.ProxyParse
import org.junit.Assert.*
import org.junit.Test
import java.net.Proxy

class GeoWorkaroundTest {
    @Test fun headerParse() {
        val h = HeaderSpec.parse("Referer: https://a.example/; origin: https://a.example\nX-Forwarded-For: 1.2.3.4\nBadLine\n: novalue\nX-Bad: a\rb")
        assertEquals("https://a.example/", h["Referer"])
        assertEquals("https://a.example", h["Origin"])
        assertEquals("1.2.3.4", h["X-Forwarded-For"])
        assertEquals(3, h.size)
        assertTrue(HeaderSpec.parse(null).isEmpty())
        assertTrue(HeaderSpec.parse("  ").isEmpty())
    }

    @Test fun headerMergeChannelWins() {
        val m = HeaderSpec.merge(
            HeaderSpec.parse("Referer: https://source.example/; User-Agent: SourceUA"),
            mapOf("Referer" to "https://channel.example/", "Origin" to null))
        assertEquals("https://channel.example/", m["Referer"])
        assertEquals("SourceUA", m["User-Agent"])
        assertNull(m["Origin"])
    }

    @Test fun proxyParseHttpAuth() {
        val p = ProxyParse.parse("http://user:p%40ss@proxy.example:8080")!!
        assertEquals(Proxy.Type.HTTP, p.type)
        assertEquals("proxy.example", p.host); assertEquals(8080, p.port)
        assertEquals("user", p.username); assertEquals("p@ss", p.password)
        assertFalse(p.redacted().contains("p@ss"))
        assertFalse(p.redacted().contains("user"))
    }

    @Test fun proxyParseSocksAndBare() {
        assertEquals(Proxy.Type.SOCKS, ProxyParse.parse("socks5://127.0.0.1:1080")!!.type)
        assertEquals(Proxy.Type.HTTP, ProxyParse.parse("proxy.example:3128")!!.type)
        assertEquals("::1", ProxyParse.parse("http://[::1]:8080")!!.host)
    }

    @Test fun proxyParseInvalid() {
        assertNull(ProxyParse.parse(""))
        assertNull(ProxyParse.parse("http://host"))
        assertNull(ProxyParse.parse("http://host:0"))
        assertNull(ProxyParse.parse("http://host:70000"))
        assertNull(ProxyParse.parse("ftp://host:21"))
        assertNull(ProxyParse.parse("http://ho st:8080"))
        assertTrue(ProxyParse.isValid(""))
        assertFalse(ProxyParse.isValid("http://host"))
    }

    @Test fun m3uVlcOptAndPipeHeaders() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="a",Channel A
            #EXTVLCOPT:http-user-agent=UA1
            #EXTVLCOPT:http-referrer=https://ref.example/
            #EXTVLCOPT:http-origin=https://origin.example
            #EXTVLCOPT:http-x-forwarded-for=5.6.7.8
            https://stream.example/a.m3u8
            #EXTINF:-1,Channel B
            https://stream.example/b.m3u8|referer=https://r2.example/|origin=https://o2.example
        """.trimIndent()
        val channels = M3uTool().parse(m3u).categories.flatMap { it.channels ?: emptyList() }
        val a = channels.first { it.name?.contains("Channel A") == true }
        assertEquals("UA1", a.userAgent)
        assertEquals("https://ref.example/", a.referer)
        assertEquals("https://origin.example", a.origin)
        assertEquals("5.6.7.8", a.forwardedFor)
        val b = channels.first { it.name?.contains("Channel B") == true }
        assertEquals("https://r2.example/", b.referer)
        assertEquals("https://o2.example", b.origin)
    }
}
