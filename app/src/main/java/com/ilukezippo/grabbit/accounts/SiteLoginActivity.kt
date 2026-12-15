package com.ilukezippo.grabbit.accounts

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
            override fun onPageFinished(view: WebView, url: String) = check()
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = check()
        }
        setContentView(web)
        // Done when a sign-in appears that wasn't here when the screen opened. (An old sign-in the
        // site no longer accepts is still in the browser, so "any sign-in cookie" isn't enough.)
        startCookies = cm.getCookie(site.cookieUrl)
        web.loadUrl(site.loginUrl)
    }

    private var startCookies: String? = null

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
