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

/**
 * Makes YouTube serve videos on connections YouTube has flagged ("Sign in to confirm you're not a
 * bot"), without anyone signing in. A real browser proves it isn't a bot with a "proof of origin"
 * token (poToken); Grabbit produces the same token in a hidden WebView on a real youtube.com page
 * (see assets/youtube/pot_runner.js, using the open-source bgutils-js), then hands it to the engine.
 *
 * This is Grabbit's own token from the user's own device — not borrowed from any other app.
 */
object YoutubePoToken {
    data class Token(val poToken: String, val visitorData: String, val expiresAt: Long)

    private const val TRUSTED_TYPES_SHIM =
        "(function(){try{if(window.trustedTypes&&trustedTypes.createPolicy){trustedTypes.createPolicy('default',{createScript:function(s){return s},createScriptURL:function(s){return s},createHTML:function(s){return s}});}}catch(e){}})();"

    private val lock = Mutex()
    @Volatile private var cached: Token? = null
    /** When the last attempt failed, don't hammer YouTube; wait before trying again. */
    @Volatile private var nextRetryAt = 0L

    fun isYoutube(url: String) =
        Regex("""^https?://([a-z0-9-]+\.)*(youtube\.com|youtu\.be)(/|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /** The cached token if one is still valid, without generating a new one. */
    fun peek(): Token? = cached?.takeIf { it.expiresAt - 60_000 > System.currentTimeMillis() }

    /** A valid token, reusing the cached one until it is close to expiry. Null if generation fails. */
    suspend fun get(ctx: Context): Token? = lock.withLock {
        val now = System.currentTimeMillis()
        cached?.let { if (it.expiresAt - 60_000 > now) return it }
        if (now < nextRetryAt) return null
        val t = runCatching { withTimeout(45_000) { generate(ctx.applicationContext) } }.getOrNull()
        if (t == null) { nextRetryAt = now + 5 * 60_000; lastError = lastError ?: "timed out" }
        else { cached = t; lastError = null }
        t
    }

    /** For the engine's extractor-args: binds the token to the web client for both page and streams. */
    fun extractorArgs(t: Token): String =
        "youtube:player_client=web;visitor_data=${t.visitorData};po_token=web.gvs+${t.poToken},web.player+${t.poToken}"

    /** Last failure reason (shown in Settings on emulator test copies). */
    @Volatile var lastError: String? = null
        private set
    @Volatile var lastOk: String? = null
        private set

    private val main by lazy { Handler(Looper.getMainLooper()) }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun generate(ctx: Context): Token = withContext(Dispatchers.Main) {
        val bundle = ctx.assets.open("youtube/bg.bundle.js").use { it.readBytes().decodeToString() }
        val runner = ctx.assets.open("youtube/pot_runner.js").use { it.readBytes().decodeToString() }
        val result = CompletableDeferred<Token>()
        var web: WebView? = null
        val cleanup = { main.post { runCatching { web?.destroy() }; web = null } }

        val v = WebView(ctx)
        web = v
        v.settings.javaScriptEnabled = true
        v.settings.domStorageEnabled = true
        WebLook.asChrome(v)
        // youtube.com uses Trusted Types, which blocks running the BotGuard interpreter via eval
        // ("Evaluating a string as JavaScript violates this document's Trusted Type assignment
        // requirements"). A permissive default policy, installed before the page's scripts, lets it run.
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) runCatching {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(v, TRUSTED_TYPES_SHIM, setOf("https://www.youtube.com", "https://m.youtube.com"))
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(v, true)
        v.layout(0, 0, 1080, 2340)
        v.addJavascriptInterface(object {
            @JavascriptInterface fun done(json: String) {
                val o = runCatching { JSONObject(json) }.getOrNull()
                val po = o?.optString("poToken"); val vd = o?.optString("visitorData")
                if (o != null && !po.isNullOrEmpty() && !vd.isNullOrEmpty()) {
                    val ttl = o.optLong("ttlSeconds", 0).let { if (it in 1..86_400) it else 21_600 }
                    lastOk = "ok (ttl ${ttl}s)"
                    result.complete(Token(po, vd, System.currentTimeMillis() + ttl * 1000))
                } else { lastError = "empty result"; result.completeExceptionally(IllegalStateException("empty")) }
                cleanup()
            }
            @JavascriptInterface fun fail(message: String) {
                lastError = message
                result.completeExceptionally(IllegalStateException(message)); cleanup()
            }
        }, "GrabbitPOT")
        v.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) =
                request.url.scheme !in setOf("http", "https") // stay on the web; never hand off to an app
            override fun onPageFinished(view: WebView, url: String) {
                if (!url.contains("youtube.com")) return
                view.evaluateJavascript(bundle) { view.evaluateJavascript(runner, null) }
            }
        }
        v.loadUrl("https://www.youtube.com/")
        try { result.await() } finally { cleanup() }
    }
}
