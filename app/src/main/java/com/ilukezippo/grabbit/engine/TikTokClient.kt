package com.ilukezippo.grabbit.engine

import android.content.Context
import android.webkit.CookieManager
import com.ilukezippo.grabbit.core.TikTokPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * TikTok without yt-dlp: load the video's page as the phone's browser would, read the video address
 * from it, and keep the cookies TikTok set (its video address only works with them). The cookies go
 * into the app's browser cookie store, which the downloader sends with the file request.
 */
object TikTokClient {
    fun handles(url: String) = Regex("""^https?://([\w-]+\.)?(tiktok\.com|tiktokv\.com)/""").containsMatchIn(url)

    suspend fun resolve(ctx: Context, url: String): MediaInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .header("User-Agent", Http.browserUa(ctx))
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val (html, cookies) = Http.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@withContext null
            (r.body?.string() ?: "") to r.headers("Set-Cookie")
        }
        val v = TikTokPage.parse(html) ?: return@withContext null
        withContext(Dispatchers.Main) {
            val cm = CookieManager.getInstance()
            cookies.forEach { cm.setCookie("https://www.tiktok.com", it) }
            cm.flush()
        }
        val item = DirectItem(v.playUrl, true, v.cover)
        MediaInfo(url, v.caption ?: "${v.author ?: "tiktok"}_video", v.cover, v.duration, v.author, "TikTok",
            emptyList(), false, 1, listOf(item))
    }
}
