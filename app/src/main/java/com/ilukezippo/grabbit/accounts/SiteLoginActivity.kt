package com.ilukezippo.grabbit.accounts

import com.ilukezippo.grabbit.ui.keepClearOfSystemBars
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.core.NetscapeCookies
import com.ilukezippo.grabbit.core.Sites

/** The site's own sign-in page; once its session cookie appears, the login is saved on the phone and the screen closes. */
class SiteLoginActivity : AppCompatActivity() {
    private val site by lazy { Sites.byId(intent.getStringExtra(EXTRA_SITE) ?: "instagram") ?: Sites.all.first() }
    private var done = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.sign_in_to, site.name)
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        val web = WebView(this)
        cm.setAcceptThirdPartyCookies(web, true)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        com.ilukezippo.grabbit.engine.WebLook.asChrome(web)
        if (site.id in com.ilukezippo.grabbit.core.Sites.desktopSignIn) {
            // Instagram's phone website won't finish a sign-in in an app (it sends people to the
            // Instagram app instead). Its computer website signs in normally, so use that one.
            com.ilukezippo.grabbit.engine.WebLook.asDesktop(web, com.ilukezippo.grabbit.engine.WebLook.DESKTOP_SIGN_IN_ORIGINS)
            web.settings.useWideViewPort = true
            web.settings.loadWithOverviewMode = true
            web.settings.builtInZoomControls = true
            web.settings.displayZoomControls = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                openAppLink(view, request.url.toString())
            override fun onPageFinished(view: WebView, url: String) = check()
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = check()
        }
        // "Continue with Google / Apple" opens a pop-up window that hands the sign-in back to the page
        // that opened it. Without real pop-ups the Google page replaced the site's page and ended white.
        web.settings.setSupportMultipleWindows(true)
        web.settings.javaScriptCanOpenWindowsAutomatically = true
        web.webChromeClient = popups
        val root = android.widget.FrameLayout(this).apply { addView(web, -1, -1) }
        frame = root
        if (com.ilukezippo.grabbit.BuildConfig.EMULATOR_TEST) addDebugBar(root, web)
        setContentView(root.keepClearOfSystemBars())
        webView = web
        // Done when a sign-in appears that wasn't here when the screen opened. (An old sign-in the
        // site no longer accepts is still in the browser, so "any sign-in cookie" isn't enough.)
        startCookies = cm.getCookie(site.cookieUrl)
        web.loadUrl(site.loginUrl)
    }

    private var startCookies: String? = null
    private var leftForApp = false

    /**
     * The site's "Open <app>" button (an intent:// link, e.g. to confirm an unusual sign-in) can't
     * open in a web page. Open the site's own app for it, or, if that isn't installed, the web
     * address the site gave for that case. Links to any other app are ignored.
     */
    private fun openAppLink(view: WebView, url: String): Boolean {
        if (url.startsWith("http://") || url.startsWith("https://")) return false
        if (!url.startsWith("intent:")) return true // instagram://, market:// …: stay here
        val link = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return true
        val pkg = site.appPackage
        if (pkg != null && link.`package` == pkg && packageManager.getLaunchIntentForPackage(pkg) != null) {
            // Only the site's own app, opened plainly: no component, selector or extras from the page.
            val open = Intent(Intent.ACTION_VIEW, link.data).setPackage(pkg).addCategory(Intent.CATEGORY_BROWSABLE)
            runCatching { startActivity(open) }.onFailure { runCatching { startActivity(packageManager.getLaunchIntentForPackage(pkg)) } }
            leftForApp = true
            Toast.makeText(this, getString(R.string.login_confirm_in_app, site.name), Toast.LENGTH_LONG).show()
            return true
        }
        link.getStringExtra("browser_fallback_url")?.takeIf { it.startsWith("https://") }?.let { view.loadUrl(it) }
        return true
    }

    override fun onResume() {
        super.onResume()
        // Back from the site's app (after confirming the sign-in there): start the sign-in page again.
        if (leftForApp) { leftForApp = false; webView?.loadUrl(site.loginUrl) }
    }

    /** Emulator test copies only: the page address and the cookie names (never values) the site set. */
    private fun addDebugBar(root: android.widget.FrameLayout, web: WebView) {
        val bar = android.widget.TextView(this).apply {
            setBackgroundColor(0x99000000.toInt()); setTextColor(0xFF7CFC00.toInt()); textSize = 8f; setPadding(8, 2, 8, 2)
            maxLines = 4; isClickable = false; isFocusable = false
        }
        root.addView(bar, android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP))
        val tick = object : Runnable {
            override fun run() {
                if (isFinishing) return
                val names = { u: String -> CookieManager.getInstance().getCookie(u).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.joinToString(",") }
                val top = windows.lastOrNull() ?: web
                val short = { u: String? -> u?.substringBefore('?')?.take(70) }
                bar.text = "url=" + short(top.url) + " win=" + windows.size + " done=" + done +
                    "\nck=" + names(site.cookieUrl) + "\ni.ig=" + names("https://i.instagram.com")
                bar.postDelayed(this, 1000)
            }
        }
        bar.post(tick)
    }

    private var webView: WebView? = null
    private var frame: android.widget.FrameLayout? = null
    private val windows = mutableListOf<WebView>()

    private val popups: android.webkit.WebChromeClient = object : android.webkit.WebChromeClient() {
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean {
            val host = frame ?: return false
            val child = WebView(this@SiteLoginActivity)
            CookieManager.getInstance().setAcceptThirdPartyCookies(child, true)
            child.settings.javaScriptEnabled = true
            child.settings.domStorageEnabled = true
            child.settings.setSupportMultipleWindows(true)
            child.settings.javaScriptCanOpenWindowsAutomatically = true
            com.ilukezippo.grabbit.engine.WebLook.asChrome(child)
            child.webChromeClient = this
            child.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: android.webkit.WebResourceRequest): Boolean =
                    openAppLink(v, request.url.toString())
                override fun onPageFinished(v: WebView, url: String) = check()
            }
            host.addView(child, -1, -1)
            windows += child
            (resultMsg.obj as WebView.WebViewTransport).webView = child
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) = closeWindow(window)
    }

    private fun closeWindow(w: WebView) {
        windows.remove(w)
        frame?.removeView(w)
        w.destroy()
        check()
    }

    @Deprecated("Back closes a sign-in pop-up first, then goes back in the page, then leaves.")
    override fun onBackPressed() {
        windows.lastOrNull()?.let { if (it.canGoBack()) it.goBack() else closeWindow(it); return }
        webView?.takeIf { it.canGoBack() }?.let { it.goBack(); return }
        @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun check() {
        if (done) return
        val header = CookieManager.getInstance().getCookie(site.cookieUrl) ?: return
        if (!Sites.isNewSignIn(site, startCookies, header)) return
        done = true
        // Give the site a moment to finish setting its cookies before saving.
        window.decorView.postDelayed({ finishLogin() }, 2500)
    }

    private fun finishLogin() {
        CookieManager.getInstance().flush()
        val header = CookieManager.getInstance().getCookie(site.cookieUrl) ?: return
        SiteSessions.save(this, site, header)
        Toast.makeText(this, getString(R.string.signed_in_to, site.name), Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK)
        finish()
    }

    companion object {
        const val EXTRA_SITE = "site"
        fun intent(ctx: Context, siteId: String) = Intent(ctx, SiteLoginActivity::class.java).putExtra(EXTRA_SITE, siteId)
    }
}
