package net.harimurti.tv.extra

import net.harimurti.tv.App
import net.harimurti.tv.model.Source
import okhttp3.Call
import okhttp3.Cache
import okhttp3.Request
import java.io.File

/**
 * OkHttp with platform default TLS (trust-all removed in fork).
 * Optional per-source headers + proxy + global DoH for geo-block workaround.
 */
class HttpClient(
    private val useCache: Boolean,
    private val source: Source? = null
) {
    fun create(request: Request): Call {
        val builder = GeoHttp.builder(source?.proxy, Preferences().dohEnabled)
        if (useCache) builder.cache(Cache(File(App.context.cacheDir, "HttpClient"), 10L * 1024 * 1024))
        val headers = HeaderSpec.parse(source?.headers)
        val finalRequest = if (headers.isEmpty()) request else
            request.newBuilder().apply { HeaderSpec.apply(this, headers) }.build()
        return builder.build().newCall(finalRequest)
    }
}
