package net.harimurti.tv.extra

import net.harimurti.tv.App
import okhttp3.Call
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * OkHttp with the platform default TLS trust manager.
 * Upstream installed a trust-all X509TrustManager + always-true hostname
 * verifier globally; that is removed. Servers with broken/self-signed
 * certificates will now fail visibly instead of silently connecting.
 */
class HttpClient(private val useCache: Boolean) {
    fun create(request: Request): Call {
        val cacheFile = File(App.context.cacheDir, "HttpClient")
        val cacheSize = 10L * 1024L * 1024L
        val client = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)

        if (useCache) client.cache(Cache(cacheFile, cacheSize))
        return client.build().newCall(request)
    }
}
