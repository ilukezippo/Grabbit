package com.ilukezippo.grabbit.reddit

import android.content.Context
import android.webkit.CookieManager
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.core.RedditLink
import com.ilukezippo.grabbit.core.RedditMedia
import com.ilukezippo.grabbit.core.RedditPage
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

/** Every way of reading the post failed; [steps] says what Reddit answered at each. */
class RedditSteps(val steps: List<String>) : Exception(steps.joinToString(" · "))

/**
 * Reads Reddit posts through the hidden browser (Reddit sends a bot check to yt-dlp on phones),
 * then downloads the video from Reddit's video server, which doesn't block.
 */
object RedditClient {
    private const val ORIGIN = "https://www.reddit.com/"

    /** [external] resolves a link post that points to another site (YouTube, Imgur…). */
    suspend fun resolve(ctx: Context, url: String, link: RedditLink, external: suspend (String) -> MediaInfo): MediaInfo {
        val steps = mutableListOf<String>()
        withContext(Dispatchers.Main) {
            // Opt in to age-restricted posts, as yt-dlp does.
            CookieManager.getInstance().setCookie(ORIGIN, "over18=1; Domain=.reddit.com; Path=/")
        }
        var pageHtml: String? = null
        val id = when (link) {
            is RedditLink.Post -> link.id
            is RedditLink.Share -> followShare(ctx, link.url) { html -> pageHtml = html }
        }
        if (id == null && pageHtml == null) { steps += "link: no post found"; throw RedditSteps(steps) }

        // 1. Reddit's data feed (.json): complete, but refused to some visitors who aren't signed in.
        if (id != null) try {
            val r = BrowserFetch.fetch(ctx, ORIGIN, "${ORIGIN}comments/$id/.json?raw_json=1")
            if (r.status in 200..299 && r.body.trimStart().startsWith("[")) return toInfo(ctx, url, RedditPost.parse(r.body), external)
            steps += "data: HTTP ${r.status}"
        } catch (e: ResolveException) { throw e } catch (e: Throwable) { steps += "data: ${e.message?.take(50)}" }

        // 2. The normal post page, as a browser shows it.
        try {
            val html = pageHtml ?: BrowserFetch.fetch(ctx, ORIGIN, "${ORIGIN}comments/$id/").let { r ->
                if (r.status !in 200..299) { steps += "page: HTTP ${r.status}"; null } else r.body
            }
            if (html != null) {
                val m = RedditPage.parse(html)
                if (m != null) return toInfo(ctx, url, m, external)
                steps += "page: no post on it"
            }
        } catch (e: ResolveException) { throw e } catch (e: Throwable) { steps += "page: ${e.message?.take(50)}" }

        // 3. Open the post as a real visit, so Reddit's bot check runs in the browser, then read it.
        try {
            var title = ""
            val target = if (id != null) "${ORIGIN}comments/$id/" else (link as RedditLink.Share).url
            val html = BrowserFetch.visit(ctx, target, "document.querySelector('shreddit-post')") { title = it }
            if (html != null) {
                RedditPage.parse(html)?.let { return toInfo(ctx, url, it, external) }
                steps += "view: no post on it"
            } else steps += "view: no post after 20 s" + (if (title.isNotBlank()) " (\"${title.take(40)}\")" else "")
        } catch (e: ResolveException) { throw e } catch (e: Throwable) { steps += "view: ${e.message?.take(50)}" }
        throw RedditSteps(steps)
    }

    private suspend fun toInfo(ctx: Context, url: String, m: RedditMedia, external: suspend (String) -> MediaInfo): MediaInfo = when (m) {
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
            m.items.map { DirectItem(it.url, it.isVideo, it.thumb, it.fallbacks) },
        )
        is RedditMedia.External -> external(m.url)
        RedditMedia.Nothing -> throw ResolveException(ctx.getString(R.string.err_reddit_text))
    }

    /** Share links (/s/…) and v.redd.it links redirect to the post; follow them to its id. [onPage] gets the post page if we landed on it. */
    private suspend fun followShare(ctx: Context, url: String, onPage: (String) -> Unit): String? {
        if (url.contains("reddit.com/", ignoreCase = true)) {
            runCatching { BrowserFetch.fetch(ctx, ORIGIN, url) }.getOrNull()?.let { r ->
                if (r.status in 200..299 && "<shreddit-post" in r.body) onPage(r.body)
                RedditLink.idIn(r.url)?.let { return it }
            }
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
