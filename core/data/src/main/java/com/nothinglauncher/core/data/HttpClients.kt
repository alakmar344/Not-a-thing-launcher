package com.nothinglauncher.core.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp 4.12 LTS client (Apache-2.0) replacing raw `HttpURLConnection` loops across the
 * launcher (Open-Meteo weather, opt-in community debloat catalog).
 *
 * Security & privacy contract:
 * - HTTPS only (rejects non-HTTPS URLs before opening any socket).
 * - Redirects disabled by default (`followRedirects = false`) and `followSslRedirects(false)` always.
 * - Strict bounded response reads (`maxBytes`) with early `Content-Length` rejection.
 * - Rethrows coroutine `CancellationException` and JVM `VirtualMachineError`.
 * - Zero telemetry headers; generic versioned User-Agent only.
 */
object HttpClients {

    const val DEFAULT_MAX_BYTES = 1024 * 1024L // 1 MB
    @Volatile var appVersion: String = "1.5"
    val USER_AGENT: String get() = "NotAThingLauncher/$appVersion (Android)"

    @Volatile private var shared: OkHttpClient? = null
    @Volatile private var hasDiskCache: Boolean = false

    fun client(context: Context? = null): OkHttpClient {
        val existing = shared
        val cacheDir = context?.applicationContext?.cacheDir
        if (existing != null && (hasDiskCache || cacheDir == null)) return existing
        return synchronized(this) {
            val current = shared
            if (current != null && (hasDiskCache || cacheDir == null)) {
                current
            } else {
                val baseBuilder = current?.newBuilder() ?: OkHttpClient.Builder()
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .writeTimeout(8, TimeUnit.SECONDS)
                    .followRedirects(false)
                    .followSslRedirects(false)
                if (cacheDir != null && !hasDiskCache) {
                    val httpDir = File(cacheDir, "nt_http_cache")
                    baseBuilder.cache(Cache(httpDir, 4L * 1024L * 1024L))
                    hasDiskCache = true
                }
                baseBuilder.build().also { shared = it }
            }
        }
    }

    /** Executes a bounded HTTPS GET request and returns UTF-8 text or `null` on failure. */
    fun getUtf8Bounded(
        url: String,
        context: Context? = null,
        maxBytes: Long = DEFAULT_MAX_BYTES,
        followHttpsRedirects: Boolean = false,
    ): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        val base = client(context)
        val effective = if (followHttpsRedirects) {
            // Keep followSslRedirects(false) so intermediate HTTPS -> HTTP downgrades never go out over plaintext.
            base.newBuilder().followRedirects(true).followSslRedirects(false).build()
        } else {
            base
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            effective.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                if (followHttpsRedirects && !resp.request.url.isHttps) return null
                val body = resp.body ?: return null
                val declaredLen = body.contentLength()
                if (declaredLen > maxBytes) return null
                val source = body.source()
                val buf = Buffer()
                var total = 0L
                while (true) {
                    val read = source.read(buf, 8192L)
                    if (read == -1L) break
                    total += read
                    if (total > maxBytes) return null
                }
                buf.readUtf8()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            null
        }
    }
}
