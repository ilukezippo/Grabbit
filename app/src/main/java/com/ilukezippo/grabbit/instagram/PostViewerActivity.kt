package com.ilukezippo.grabbit.instagram

import com.ilukezippo.grabbit.ui.keepClearOfSystemBars
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.core.InstagramPage
import com.ilukezippo.grabbit.engine.BrowserFetch

/**
 * Shows an Instagram post in a visible browser with the user's sign-in. Instagram's web app runs
 * fully here (it doesn't in a hidden one); as soon as the post's data or its big picture appears,
 * Grabbit keeps it ([PostHandoff]) and closes, and the grab continues.
 */
class PostViewerActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var web: WebView
    private val shortcode by lazy { intent.getStringExtra(EXTRA_CODE).orEmpty() }
    private var done = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val hint = TextView(this).apply {
            setText(R.string.viewer_hint)
            setTextColor(Color.WHITE); textSize = 14f; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#2A1F3D")); setPadding(32, 28, 32, 28)
        }
        web = WebView(this)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        // The same phone browser identity the sign-in used, so Instagram sees the same device.
        com.ilukezippo.grabbit.engine.WebLook.asDesktop(web, com.ilukezippo.grabbit.engine.WebLook.INSTAGRAM_ORIGINS)
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        BrowserFetch.installCatcher(web)
        web.webViewClient = object : WebViewClient() {
            // Stay here: ignore "open in the Instagram app" links (instagram://, intent://).
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                request.url.scheme !in setOf("http", "https")
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(hint, LinearLayout.LayoutParams(-1, -2))
            addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        }.keepClearOfSystemBars())
        web.loadUrl("https://www.instagram.com/p/$shortcode/")
        handler.postDelayed(::look, 1500)
    }

    /** Every second: did the post's data (or its big picture) show up? */
    private fun look() {
        if (done || isFinishing) return
        web.evaluateJavascript("document.documentElement.outerHTML+(${BrowserFetch.IG_TAIL})") { raw ->
            val html = runCatching { org.json.JSONArray("[$raw]").optString(0, "") }.getOrNull().orEmpty()
            val found = InstagramPage.webInfoItems(html) != null || InstagramPage.signedOutItem(html, shortcode) != null
            if (found && !done) {
                done = true
                PostHandoff.put(shortcode, html)
                Toast.makeText(this, R.string.viewer_found, Toast.LENGTH_SHORT).show()
                setResult(RESULT_OK); finish()
            } else handler.postDelayed(::look, 1000)
        }
    }

    override fun onDestroy() { handler.removeCallbacksAndMessages(null); web.destroy(); super.onDestroy() }

    companion object {
        private const val EXTRA_CODE = "code"
        fun intent(ctx: Context, shortcode: String) = Intent(ctx, PostViewerActivity::class.java).putExtra(EXTRA_CODE, shortcode)
    }
}

/** What the visible post viewer found, picked up by the next try of the same post. */
object PostHandoff {
    private val pages = HashMap<String, String>()
    @Synchronized fun put(code: String, html: String) { pages[code] = html }
    @Synchronized fun take(code: String): String? = pages.remove(code)
}
