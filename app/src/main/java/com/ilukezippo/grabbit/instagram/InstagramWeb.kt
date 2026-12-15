package com.ilukezippo.grabbit.instagram

import android.content.Context
import android.webkit.CookieManager
import com.ilukezippo.grabbit.engine.BrowserFetch
import org.json.JSONObject

/**
 * Instagram's web API, called through [BrowserFetch]: the same browser, cookies and user agent
 * the user signed in with. Instagram refuses these calls from plain HTTP clients.
 */
object InstagramWeb {
    private const val ORIGIN = "https://www.instagram.com/"
    private const val API_HEADERS = """{'X-IG-App-ID':'936619743392459','X-ASBD-ID':'359341','X-IG-WWW-Claim':'0',
        'X-Requested-With':'XMLHttpRequest','X-CSRFToken': csrf, 'Accept':'*/*'}"""

    class IgHttpError(val code: Int, val body: String) : Exception("Instagram answered $code: ${body.take(160)}")

    /** Instagram sent the request to its login (or security check) page: it no longer accepts this sign-in. */
    class IgLoginPage(val url: String) : Exception(if ("/challenge" in url) "security check" else "login page")

    /** GET https://www.instagram.com/api/v1/[path] as the signed-in browser. */
    suspend fun api(ctx: Context, path: String): JSONObject {
        val r = BrowserFetch.fetch(ctx, ORIGIN, ORIGIN + "api/v1/" + path, API_HEADERS)
        if ("/accounts/login" in r.url || "/challenge" in r.url) throw IgLoginPage(r.url)
        if (r.status !in 200..299 || !r.body.trimStart().startsWith("{")) throw IgHttpError(r.status, r.body)
        return JSONObject(r.body)
    }

    /** An Instagram web page's HTML, as the signed-in browser sees it. */
    suspend fun page(ctx: Context, path: String): String {
        val r = BrowserFetch.fetch(ctx, ORIGIN, ORIGIN + path.removePrefix("/"))
        if (r.status !in 200..299) throw IgHttpError(r.status, r.body)
        return r.body
    }

    /** Copies the browser's current Instagram cookies into the files yt-dlp uses. */
    fun syncCookies(ctx: Context) {
        val header = CookieManager.getInstance().getCookie("https://www.instagram.com") ?: return
        if ("sessionid=" in header) InstagramSession.save(ctx, header)
    }
}
