package com.ilukezippo.grabbit.accounts

import android.content.Context
import android.webkit.CookieManager
import com.ilukezippo.grabbit.core.NetscapeCookies
import com.ilukezippo.grabbit.core.Site
import com.ilukezippo.grabbit.core.Sites
import java.io.File

/**
 * Sign-ins to sites (Instagram, Reddit, X…), kept only in Grabbit's private storage.
 * Each site's cookies live in their own file; yt-dlp gets one combined cookies.txt.
 */
object SiteSessions {
    private fun dir(ctx: Context) = File(ctx.filesDir, "sites").apply { mkdirs() }
    private fun headerFile(ctx: Context, site: Site) = File(dir(ctx), "${site.id}.txt")
    private fun combinedFile(ctx: Context) = File(ctx.filesDir, "cookies.txt")

    /** Moves the 1.0 Instagram login files into the new place, once. */
    private fun migrate(ctx: Context) {
        val old = File(ctx.filesDir, "ig_cookie_header.txt")
        if (old.exists()) {
            val target = headerFile(ctx, Sites.byId("instagram")!!)
            if (!target.exists()) old.copyTo(target)
            old.delete(); File(ctx.filesDir, "ig_cookies.txt").delete()
            writeCombined(ctx)
        }
    }

    fun header(ctx: Context, site: Site): String? { migrate(ctx); return headerFile(ctx, site).takeIf { it.exists() }?.readText() }

    fun isSignedIn(ctx: Context, site: Site) = NetscapeCookies.value(header(ctx, site), site.sessionCookie) != null

    /** The combined cookies.txt for yt-dlp, or null when signed in nowhere. */
    fun cookieFile(ctx: Context): File? { migrate(ctx); return combinedFile(ctx).takeIf { it.exists() && it.length() > 40 } }

    fun save(ctx: Context, site: Site, header: String) {
        headerFile(ctx, site).writeText(header)
        writeCombined(ctx)
    }

    /** Copies the browser's current cookies for [site] (if still signed in) so yt-dlp gets fresh ones. */
    fun syncFromBrowser(ctx: Context, site: Site) {
        val h = CookieManager.getInstance().getCookie(site.cookieUrl) ?: return
        if ("${site.sessionCookie}=" in h) save(ctx, site, h)
    }

    /** True if the built-in browser currently holds this site's sign-in cookie. */
    fun browserSignedIn(site: Site): Boolean =
        CookieManager.getInstance().getCookie(site.cookieUrl)?.contains("${site.sessionCookie}=") == true

    /**
     * Puts the saved sign-in back into the built-in browser if the browser lost it (Android or
     * WebView updates sometimes clear its cookies). Returns true if the browser has it afterwards.
     */
    fun restoreToBrowser(ctx: Context, site: Site): Boolean {
        if (browserSignedIn(site)) return true
        val saved = header(ctx, site) ?: return false
        if (NetscapeCookies.value(saved, site.sessionCookie) == null) return false
        val cm = CookieManager.getInstance()
        saved.split(';').map { it.trim() }.filter { '=' in it }.forEach { pair ->
            cm.setCookie(site.cookieUrl, "$pair; Domain=${site.domains.first()}; Path=/; Secure")
        }
        cm.flush()
        return browserSignedIn(site)
    }

    fun signOut(ctx: Context, site: Site) {
        val cm = CookieManager.getInstance()
        // Expire only this site's cookies, so other sign-ins stay.
        val names = listOfNotNull(header(ctx, site), cm.getCookie(site.cookieUrl)).flatMap { h -> h.split(';').map { it.trim().substringBefore('=') } }
        names.filter { it.isNotBlank() }.distinct().forEach { name ->
            site.domains.forEach { d -> cm.setCookie(site.cookieUrl, "$name=; Max-Age=0; Path=/; Domain=$d") }
            cm.setCookie(site.cookieUrl, "$name=; Max-Age=0; Path=/")
        }
        cm.flush()
        headerFile(ctx, site).delete()
        writeCombined(ctx)
    }

    private fun writeCombined(ctx: Context) {
        val expiry = System.currentTimeMillis() / 1000 + 365L * 24 * 3600
        val body = Sites.all.mapNotNull { s -> headerFile(ctx, s).takeIf { it.exists() }?.readText()?.let { Sites.netscape(s, it, expiry) } }
        val f = combinedFile(ctx)
        if (body.isEmpty()) f.delete() else f.writeText("# Netscape HTTP Cookie File\n" + body.joinToString(""))
    }
}
