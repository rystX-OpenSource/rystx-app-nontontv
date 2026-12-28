package net.harimurti.tv.extra

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Geo-block workarounds: custom request headers + user-supplied proxy.
 * Honest limit: headers only help when the server checks Referer/UA/Origin;
 * a true IP geo-block needs the user's own proxy/VPN in the target region.
 * The app cannot fake its source IP. Proxy credentials are never logged.
 */
object HeaderSpec {
    private val token = Regex("^[!#\$%&'*+.^_`|~0-9A-Za-z-]+$")

    /** Parse "Name: value" entries separated by newline or ';'. Invalid entries dropped. */
    fun parse(spec: String?): Map<String, String> {
        if (spec.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in spec.split('\n', ';')) {
            val line = part.trim()
            if (line.isEmpty()) continue
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val name = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            if (!token.matches(name) || value.isEmpty()) continue
            if (value.any { it == '\r' || it == '\n' || it.code < 0x20 }) continue
            out[canonical(name)] = value
        }
        return out
    }

    fun canonical(name: String): String = when (name.lowercase()) {
        "user-agent" -> "User-Agent"
        "referer", "referrer" -> "Referer"
        "origin" -> "Origin"
        "x-forwarded-for" -> "X-Forwarded-For"
        else -> name.split('-').joinToString("-") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    /** Later maps win. Null/blank values ignored. */
    fun merge(vararg maps: Map<String, String?>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (m in maps) for ((k, v) in m) if (!v.isNullOrBlank()) out[canonical(k)] = v.trim()
        return out
    }

    fun apply(builder: Request.Builder, headers: Map<String, String>) {
        for ((k, v) in headers) builder.header(k, v)
    }
}

data class ProxySpec(
    val type: Proxy.Type, val host: String, val port: Int,
    val username: String? = null, val password: String? = null
) {
    fun toProxy(): Proxy = Proxy(type, InetSocketAddress(host, port))
    /** Safe for logs/UI: never includes credentials. */
    fun redacted(): String =
        "${if (type == Proxy.Type.SOCKS) "socks5" else "http"}://$host:$port" +
            if (username != null) " (auth)" else ""
}

object ProxyParse {
    /**
     * Accepts: http://host:port, http://user:pass@host:port,
     * socks5://[user:pass@]host:port, socks://..., or bare host:port (http).
     * Returns null for blank/invalid input.
     */
    fun parse(spec: String?): ProxySpec? {
        var s = spec?.trim().orEmpty()
        if (s.isEmpty()) return null
        var type = Proxy.Type.HTTP
        val schemeIdx = s.indexOf("://")
        if (schemeIdx > 0) {
            when (s.substring(0, schemeIdx).lowercase()) {
                "http", "https" -> type = Proxy.Type.HTTP
                "socks5", "socks5h", "socks" -> type = Proxy.Type.SOCKS
                else -> return null
            }
            s = s.substring(schemeIdx + 3)
        }
        s = s.substringBefore('/')
        var user: String? = null
        var pass: String? = null
        val at = s.lastIndexOf('@')
        if (at >= 0) {
            val auth = s.substring(0, at)
            s = s.substring(at + 1)
            val colon = auth.indexOf(':')
            if (colon >= 0) {
                user = decode(auth.substring(0, colon)); pass = decode(auth.substring(colon + 1))
            } else user = decode(auth)
            if (user.isNullOrEmpty()) return null
        }
        // host:port, IPv6 in [brackets]
        val host: String; val portStr: String
        if (s.startsWith("[")) {
            val end = s.indexOf(']')
            if (end < 0 || end + 1 >= s.length || s[end + 1] != ':') return null
            host = s.substring(1, end); portStr = s.substring(end + 2)
        } else {
            val colon = s.lastIndexOf(':')
            if (colon <= 0) return null
            host = s.substring(0, colon); portStr = s.substring(colon + 1)
        }
        val port = portStr.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        if (host.isBlank() || host.any { it.isWhitespace() || it == '/' }) return null
        return ProxySpec(type, host, port, user, pass)
    }

    fun isValid(spec: String?): Boolean = spec.isNullOrBlank() || parse(spec) != null
    private fun decode(s: String): String =
        try { URLDecoder.decode(s, "UTF-8") } catch (e: Exception) { s }
}

/** Central OkHttp builder so proxy/DoH apply identically everywhere. */
object GeoHttp {
    fun builder(proxySpec: String? = null, doh: Boolean = false): OkHttpClient.Builder {
        val b = OkHttpClient.Builder()
            .followRedirects(true).followSslRedirects(true).retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        applyProxy(b, proxySpec)
        if (doh) {
            // Cloudflare DoH; helps ISP/DNS-level blocking, not IP geo-blocks.
            val bootstrap = OkHttpClient.Builder().build()
            b.dns(DnsOverHttps.Builder().client(bootstrap)
                .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
                .build())
        }
        return b
    }

    fun applyProxy(b: OkHttpClient.Builder, proxySpec: String?) {
        val p = ProxyParse.parse(proxySpec) ?: return
        b.proxy(p.toProxy())
        if (p.username != null) {
            // HTTP proxy auth via Proxy-Authorization. SOCKS5 auth is handled
            // by the JDK socket layer only with Authenticator; OkHttp does not
            // support SOCKS auth, so credentials there are best-effort/no-op.
            b.proxyAuthenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) null
                else response.request.newBuilder()
                    .header("Proxy-Authorization", Credentials.basic(p.username, p.password ?: ""))
                    .build()
            }
        }
    }
}
