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

    /** A file being written from the browser, piece by piece. */
    private class Sink(val out: java.io.OutputStream, val onProgress: (Long, Long) -> Unit) {
        val done = CompletableDeferred<Pair<Int, String>>()
        var written = 0L
    }
    private val sinks = ConcurrentHashMap<Int, Sink>()

    private class Bridge {
        @JavascriptInterface fun done(id: Int, status: Int, url: String, body: String) { pending.remove(id)?.complete(Response(status, url, body)) }
        @JavascriptInterface fun fail(id: Int, message: String) {
            pending.remove(id)?.completeExceptionally(IllegalStateException(message))
            sinks.remove(id)?.done?.completeExceptionally(IllegalStateException(message))
        }
        @JavascriptInterface fun chunk(id: Int, b64: String, total: Double) {
            val s = sinks[id] ?: return
            try {
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                s.out.write(bytes); s.written += bytes.size
                s.onProgress(s.written, total.toLong())
            } catch (e: Exception) { sinks.remove(id)?.done?.completeExceptionally(e) }
        }
        @JavascriptInterface fun end(id: Int, status: Int, contentType: String) { sinks.remove(id)?.done?.complete(status to contentType) }
    }

    /** Opens a tiny page on [newOrigin] (same origin = fetch() carries that site's cookies). [anyPage]: accept wherever it lands (some file servers redirect pages elsewhere). */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun goTo(ctx: Context, newOrigin: String, anyPage: Boolean = false) {
        if (origin == newOrigin) return
        val loaded = CompletableDeferred<Unit>()
        withContext(Dispatchers.Main) {
            val w = web ?: makeWeb(ctx)
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) { if (anyPage || url.startsWith(newOrigin)) loaded.complete(Unit) }
            }
            WebLook.forSite(w, newOrigin)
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

    /**
     * Opens [url] as a real page visit (its scripts run, including bot checks), then waits up to
     * [timeoutMs] for [readyJs] (a JavaScript expression) to be true and returns the page's HTML,
     * or null if it never became ready. [titleOut] gets the page title (useful when it fails).
     */
    suspend fun visit(ctx: Context, url: String, readyJs: String, timeoutMs: Long = 20_000, tailJs: String = "''", titleOut: (String) -> Unit = {}): String? = lock.withLock {
        withContext(Dispatchers.Main) {
            val w = web ?: run { goToBlank(ctx); web!! }
            w.webViewClient = object : WebViewClient() {
                // Pages that hand off to their app (intent://, fb://…) would show "Web page not available": stay on the web.
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                    request.url.scheme !in setOf("http", "https")
            }
            WebLook.forSite(w, url)
            w.loadUrl(url)
        }
        origin = null // the page is no longer robots.txt; the next fetch() reloads its origin
        val deadline = System.currentTimeMillis() + timeoutMs
        val probe = "(function(){try{return ($readyJs)?document.documentElement.outerHTML+($tailJs):'';}catch(e){return '';}})()"
        while (System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(700)
            val html = evalString(probe)
            if (!html.isNullOrEmpty()) return@withLock html
        }
        evalString("document.title")?.let(titleOut)
        null
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun makeWeb(ctx: Context): WebView {
        val v = WebView(ctx.applicationContext)
        v.settings.javaScriptEnabled = true
        v.settings.domStorageEnabled = true
        WebLook.asChrome(v)
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) runCatching {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(v, WebLook.DESKTOP_JS, WebLook.INSTAGRAM_ORIGINS)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(v, true)
        v.addJavascriptInterface(Bridge(), "GrabbitWeb")
        // Give the off-screen browser a phone-sized viewport, so pages lay out and run as usual.
        v.layout(0, 0, 1080, 2340)
        // On Instagram, keep a copy of the post answers its own web app receives (read by visit()).
        installCatcher(v)
        web = v
        return v
    }

    /** On Instagram pages in [v], keep a copy of the post answers Instagram's own web app receives. */
    fun installCatcher(v: WebView) {
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT))
            runCatching { androidx.webkit.WebViewCompat.addDocumentStartJavaScript(v, CATCH_JS, setOf("https://www.instagram.com")) }
    }

    /** Copies Instagram's own answers that carry media (photos/videos) into window.__grabbitCaps. */
    private val CATCH_JS = """
        (function(){ if (window.__grabbitHooked) return; window.__grabbitHooked = 1; window.__grabbitCaps = [];
          function keep(t){ try { if (typeof t === 'string' && t.length < 3000000 &&
              (t.indexOf('image_versions2') >= 0 || t.indexOf('video_versions') >= 0 || t.indexOf('xdt_shortcode_media') >= 0)) {
              window.__grabbitCaps.push(t); if (window.__grabbitCaps.length > 15) window.__grabbitCaps.shift(); } } catch (e) {} }
          var f = window.fetch;
          if (f) window.fetch = function(){ return f.apply(this, arguments).then(function(r){ try { r.clone().text().then(keep, function(){}); } catch (e) {} return r; }); };
          var send = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function(){ this.addEventListener('load', function(){ try { if (this.responseType === '' || this.responseType === 'text') keep(this.responseText); } catch (e) {} }); return send.apply(this, arguments); };
        })();
    """.trimIndent()

    /** Page text to add after the HTML on Instagram: the caught answers, and the biggest picture shown. */
    const val IG_TAIL = "(function(){var o='';var c=window.__grabbitCaps||[];for(var i=0;i<c.length;i++)o+='\\n<script type=\"application/json\" data-grabbit-cap>'+c[i]+'</script>';" +
        "var best=null,area=0;document.querySelectorAll('img').forEach(function(im){var s=im.currentSrc||im.src||'';if(!/cdninstagram|fbcdn/.test(s))return;" +
        "var a=im.naturalWidth*im.naturalHeight;if(im.naturalWidth>=400&&a>area){area=a;best=s;}});" +
        "if(best)o+='\\n<meta name=\"grabbit-img\" content=\"'+best.replace(/\"/g,'&quot;')+'\">';return o;})()"

    private suspend fun evalString(js: String): String? {
        val d = CompletableDeferred<String?>()
        withContext(Dispatchers.Main) {
            val w = web ?: return@withContext d.complete(null).let { }
            w.evaluateJavascript(js) { v -> d.complete(v) }
        }
        val raw = withTimeout(10_000) { d.await() } ?: return null
        // evaluateJavascript returns a JSON value: a quoted string, or null.
        return runCatching { org.json.JSONArray("[$raw]").optString(0, "") }.getOrNull()?.takeIf { it != "null" }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun goToBlank(ctx: Context) {
        val loaded = CompletableDeferred<Unit>()
        withContext(Dispatchers.Main) {
            if (web == null) makeWeb(ctx)
            loaded.complete(Unit)
        }
        loaded.await()
    }

    /**
     * Downloads [url] with the browser itself into [out], in pieces (for file servers that refuse
     * plain HTTP clients). Returns (HTTP status, content type).
     */
    suspend fun download(ctx: Context, url: String, out: java.io.File, onProgress: (Long, Long) -> Unit): Pair<Int, String> = lock.withLock {
        val u = android.net.Uri.parse(url)
        val fileOrigin = "${u.scheme}://${u.host}/"
        try { goTo(ctx, fileOrigin, anyPage = true) } catch (e: Exception) { this.origin = null; throw e }
        this.origin = null // we may have landed elsewhere; fetch() reloads its own origin next time
        val id = ids.incrementAndGet()
        val sink = Sink(out.outputStream().buffered(), onProgress)
        sinks[id] = sink
        val js = """
            (function(){
              fetch(${JSONObject.quote(url)}, {credentials:'same-origin'}).then(function(r){
                var total = +(r.headers.get('content-length') || 0), ct = r.headers.get('content-type') || '';
                if (!r.ok || !r.body) { GrabbitWeb.end($id, r.status, ct); return; }
                var rd = r.body.getReader();
                function pump(){ return rd.read().then(function(x){
                  if (x.done) { GrabbitWeb.end($id, r.status, ct); return; }
                  var a = x.value, s = '', CH = 0x8000;
                  for (var i = 0; i < a.length; i += CH) s += String.fromCharCode.apply(null, a.subarray(i, i + CH));
                  GrabbitWeb.chunk($id, btoa(s), total);
                  return pump();
                }); }
                return pump();
              }).catch(function(e){ GrabbitWeb.fail($id, String(e)); });
            })();
        """.trimIndent()
        try {
            withContext(Dispatchers.Main) { web?.evaluateJavascript(js, null) }
            withTimeout(10 * 60_000) { sink.done.await() }
        } finally { sinks.remove(id); runCatching { sink.out.close() } }
    }
}
