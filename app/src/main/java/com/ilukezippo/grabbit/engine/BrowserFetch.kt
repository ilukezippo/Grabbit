package com.ilukezippo.grabbit.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fetches pages and API answers from inside a hidden WebView: a real browser, with the
 * user's cookies for that site. Sites like Instagram and Reddit refuse these requests from
 * plain HTTP clients (yt-dlp on a phone, OkHttp) but answer a browser.
 */
object BrowserFetch {
    data class Response(val status: Int, val url: String, val body: String)

    private val main = Handler(Looper.getMainLooper())
    private val lock = Mutex()
    private var web: WebView? = null
    private var origin: String? = null
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Response>>()
    private val ids = AtomicInteger()

    private class Bridge {
        @JavascriptInterface fun done(id: Int, status: Int, url: String, body: String) { pending.remove(id)?.complete(Response(status, url, body)) }
        @JavascriptInterface fun fail(id: Int, message: String) { pending.remove(id)?.completeExceptionally(IllegalStateException(message)) }
    }

    /** Opens a tiny page on [newOrigin] (same origin = fetch() carries that site's cookies). */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun goTo(ctx: Context, newOrigin: String) {
        if (origin == newOrigin) return
        val loaded = CompletableDeferred<Unit>()
        withContext(Dispatchers.Main) {
            val w = web ?: WebView(ctx.applicationContext).also { v ->
                v.settings.javaScriptEnabled = true
                v.settings.domStorageEnabled = true
                v.settings.userAgentString = v.settings.userAgentString.replace("; wv", "")
                CookieManager.getInstance().setAcceptThirdPartyCookies(v, true)
                v.addJavascriptInterface(Bridge(), "GrabbitWeb")
                web = v
            }
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) { if (url.startsWith(newOrigin)) loaded.complete(Unit) }
            }
            w.loadUrl(newOrigin + "robots.txt")
        }
        withTimeout(30_000) { loaded.await() }
        origin = newOrigin
    }

    /**
     * GET [url] from a page on [origin] ("https://www.reddit.com/"). [headers] is a JavaScript
     * object literal; it may use `csrf` (the csrftoken cookie, if the page can read it).
     */
    suspend fun fetch(ctx: Context, origin: String, url: String, headers: String = "{}"): Response = lock.withLock {
        try { goTo(ctx, origin) } catch (e: Exception) { this.origin = null; throw e }
        val id = ids.incrementAndGet()
        val result = CompletableDeferred<Response>()
        pending[id] = result
        val js = """
            (function(){
              var m = document.cookie.match(/(?:^|; )csrftoken=([^;]+)/); var csrf = m ? m[1] : '';
              fetch(${JSONObject.quote(url)}, {credentials:'include', redirect:'follow', headers:$headers})
              .then(function(r){ return r.text().then(function(t){ GrabbitWeb.done($id, r.status, r.url, t); }); })
              .catch(function(e){ GrabbitWeb.fail($id, String(e)); });
            })();
        """.trimIndent()
        withContext(Dispatchers.Main) { web?.evaluateJavascript(js, null) }
        try { withTimeout(30_000) { result.await() } } finally { pending.remove(id) }
    }
}
