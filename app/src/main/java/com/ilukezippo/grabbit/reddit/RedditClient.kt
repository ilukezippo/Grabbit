package com.ilukezippo.grabbit.reddit

import android.content.Context
import android.webkit.CookieManager
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.core.RedditLink
import com.ilukezippo.grabbit.core.RedditMedia
import com.ilukezippo.grabbit.core.RedditPost
import com.ilukezippo.grabbit.engine.BrowserFetch
import com.ilukezippo.grabbit.engine.DirectItem
import com.ilukezippo.grabbit.engine.Engine
import com.ilukezippo.grabbit.engine.Http
import com.ilukezippo.grabbit.engine.MediaInfo
import com.ilukezippo.grabbit.engine.ResolveException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

class RedditBlocked(val code: Int) : Exception("Reddit answered $code")

/**
 * Reads Reddit posts through the hidden browser (Reddit sends a bot check to yt-dlp on phones),
 * then downloads the video from Reddit's video server, which doesn't block.
 */
object RedditClient {
    private const val ORIGIN = "https://www.reddit.com/"

    /** [external] resolves a link post that points to another site (YouTube, Imgur…). */
    suspend fun resolve(ctx: Context, url: String, link: RedditLink, external: suspend (String) -> MediaInfo): MediaInfo {
        val id = when (link) {
            is RedditLink.Post -> link.id
            is RedditLink.Share -> followShare(ctx, link.url)
        } ?: throw RedditBlocked(0)
        withContext(Dispatchers.Main) {
            // Opt in to age-restricted posts, as yt-dlp does.
            CookieManager.getInstance().setCookie(ORIGIN, "over18=1; Domain=.reddit.com; Path=/")
        }
        val r = BrowserFetch.fetch(ctx, ORIGIN, "${ORIGIN}comments/$id/.json?raw_json=1")
        if (r.status !in 200..299 || !r.body.trimStart().startsWith("[")) throw RedditBlocked(r.status)
        return when (val m = RedditPost.parse(r.body)) {
            is RedditMedia.Video -> {
                // Let yt-dlp read the HLS playlist so the usual quality choices appear.
                val info = runCatching { Engine.info(ctx, m.streamUrl) }.getOrNull()
                MediaInfo(
                    url = m.streamUrl, title = m.title, thumbnail = m.thumbnail ?: info?.thumbnail,
                    durationSec = if (m.durationSec > 0) m.durationSec else info?.durationSec ?: 0,
                    uploader = m.author?.let { "u/$it" }, site = "Reddit",
                    heights = info?.heights ?: emptyList(), isLive = false, entryCount = 1,
                )
            }
            is RedditMedia.Files -> MediaInfo(
                url, m.title, m.items.first().thumb, 0, m.author?.let { "u/$it" }, "Reddit", emptyList(), false, m.items.size,
                m.items.map { DirectItem(it.url, it.isVideo, it.thumb) },
            )
            is RedditMedia.External -> external(m.url)
            RedditMedia.Nothing -> throw ResolveException(ctx.getString(R.string.err_reddit_text))
        }
    }

    /** Share links (/s/…) and v.redd.it links redirect to the post; follow them to its id. */
    private suspend fun followShare(ctx: Context, url: String): String? {
        if (url.contains("reddit.com/", ignoreCase = true)) {
            runCatching { BrowserFetch.fetch(ctx, ORIGIN, url) }.getOrNull()?.let { r -> RedditLink.idIn(r.url)?.let { return it } }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                Http.client.newCall(Request.Builder().url(url).header("User-Agent", Http.MOBILE_UA).head().build()).execute().use { resp ->
                    RedditLink.idIn(resp.request.url.toString())
                }
            }.getOrNull()
        }
    }
}
