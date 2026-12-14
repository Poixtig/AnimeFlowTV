package com.animeflow.tv.core.scraper

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.animeflow.tv.core.model.SniffedVideoSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Lifecycle-safe headless Android WebView video stream sniffer:
 * - Serializes sniff requests via Mutex so TV box RAM stays bounded.
 * - Intercepts `.m3u8`, `.mp4`, `.mpd`, `.flv`, and video MIME stream requests with Referer/UA headers.
 * - Guarantees main-thread WebView destruction on result, timeout, or coroutine cancellation.
 */
class HeadlessWebViewSniffer(
    private val context: Context,
) {
    private val mutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun sniff(
        episodePageUrl: String,
        timeoutMs: Long = 15_000L,
    ): SniffedVideoSource? = mutex.withLock {
        val deferred = CompletableDeferred<SniffedVideoSource>()
        var webView: WebView? = null

        fun destroyWebView() {
            mainHandler.post {
                webView?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
                webView = null
            }
        }

        mainHandler.post {
            runCatching {
                val wv = createConfiguredWebView(episodePageUrl, deferred)
                webView = wv
                wv.loadUrl(episodePageUrl)
            }.onFailure { err ->
                deferred.completeExceptionally(err)
            }
        }

        try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            destroyWebView()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(
        pageReferer: String,
        result: CompletableDeferred<SniffedVideoSource>,
    ): WebView {
        val wv = WebView(context.applicationContext)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            blockNetworkImage = true
            userAgentString = DEFAULT_UA
        }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val url = request?.url?.toString().orEmpty()
                if (isVideoStreamUrl(url)) {
                    val headers = buildMap {
                        put("Referer", request?.requestHeaders?.get("Referer") ?: pageReferer)
                        put("User-Agent", request?.requestHeaders?.get("User-Agent") ?: DEFAULT_UA)
                    }
                    result.complete(SniffedVideoSource(videoUrl = url, headers = headers))
                }
                return super.shouldInterceptRequest(view, request)
            }
        }
        return wv
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

        private val VIDEO_EXTENSIONS = listOf(".m3u8", ".mp4", ".mpd", ".flv", ".mkv", ".webm")

        fun isVideoStreamUrl(url: String): Boolean {
            val lower = url.lowercase(Locale.ROOT)
            if (lower.startsWith("blob:") || lower.contains("google-analytics") || lower.contains(".js")) {
                return false
            }
            val withoutQuery = lower.substringBefore('?')
            return VIDEO_EXTENSIONS.any { ext -> withoutQuery.endsWith(ext) || lower.contains("$ext?") }
        }
    }
}
