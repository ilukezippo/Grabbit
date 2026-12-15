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
        web.settings.userAgentString = web.settings.userAgentString.replace("; wv", "")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                openAppLink(view, request.url.toString())
            override fun onPageFinished(view: WebView, url: String) = check()
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = check()
        }
        setContentView(android.widget.FrameLayout(this).apply { addView(web, -1, -1) }.keepClearOfSystemBars())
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

    private var webView: WebView? = null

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
