package com.ilukezippo.grabbit.core

import org.json.JSONArray
import org.json.JSONObject

sealed interface RedditLink {
    /** A post we can read directly by its id. */
    data class Post(val id: String) : RedditLink
    /** A share link (/s/…) or v.redd.it link: follow its redirect to find the post. */
    data class Share(val url: String) : RedditLink

    companion object {
        private val comments = Regex("""(?:^|[/.])reddit\.com/(?:(?:r|u|user)/[^/]+/)?comments/([a-z0-9]+)""", RegexOption.IGNORE_CASE)
        private val short = Regex("""^https?://(?:www\.)?redd\.it/([a-z0-9]+)""", RegexOption.IGNORE_CASE)
        // Share links come from communities (/r/x/s/…), profiles (/u/x/s/…, /user/x/s/…) or bare (/s/…).
        private val share = Regex("""^https?://(?:[a-z]+\.)?reddit\.com/(?:(?:r|u|user)/[^/]+/)?s/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
        private val vreddit = Regex("""^https?://v\.redd\.it/[a-z0-9]+""", RegexOption.IGNORE_CASE)

        fun parse(url: String): RedditLink? {
            comments.find(url)?.let { return Post(it.groupValues[1]) }
            short.find(url)?.let { return Post(it.groupValues[1]) }
            share.find(url)?.let { return Share(it.value) }
            vreddit.find(url)?.let { return Share(it.value) }
            return null
        }

        /** The post id inside a URL Reddit redirected to, if any. */
        fun idIn(url: String): String? = comments.find(url)?.groupValues?.get(1)
    }
}

/** One file to fetch directly; [fallbacks] are tried in order if [url] is refused. */
data class RedditFile(val url: String, val isVideo: Boolean, val thumb: String?, val fallbacks: List<String> = emptyList())

sealed interface RedditMedia {
    /** A Reddit-hosted video: [streamUrl] is the HLS playlist, which carries the sound. */
    data class Video(val streamUrl: String, val title: String, val author: String?, val thumbnail: String?, val durationSec: Int) : RedditMedia
    /** Pictures (single or gallery) and animated gallery items. */
    data class Files(val items: List<RedditFile>, val title: String, val author: String?) : RedditMedia
    /** A link post to another site (YouTube, Imgur…). */
    data class External(val url: String) : RedditMedia
    /** A text post. */
    data object Nothing : RedditMedia
}

/** Reads a post from Reddit's `…/comments/<id>/.json?raw_json=1` answer. */
object RedditPost {
    fun parse(json: String): RedditMedia {
        val root = JSONArray(json)
        val post = root.getJSONObject(0).getJSONObject("data").getJSONArray("children").getJSONObject(0).getJSONObject("data")
        return media(post)
    }

    private fun media(p: JSONObject): RedditMedia {
        p.optJSONArray("crosspost_parent_list")?.optJSONObject(0)?.let { parent ->
            val m = media(parent)
            if (m != RedditMedia.Nothing) return m
        }
        val title = p.optString("title").ifBlank { "reddit_${p.optString("id")}" }
        val author = p.optString("author").ifBlank { null }
        val preview = p.optJSONObject("preview")?.optJSONArray("images")?.optJSONObject(0)?.optJSONObject("source")?.optString("url")?.ifBlank { null }

        val rv = (p.optJSONObject("secure_media") ?: p.optJSONObject("media"))?.optJSONObject("reddit_video")
        if (rv != null) {
            val stream = rv.optString("hls_url").ifBlank { rv.optString("dash_url") }.ifBlank { rv.optString("fallback_url") }
            if (stream.isNotBlank()) return RedditMedia.Video(stream, title, author, preview ?: p.optString("thumbnail").takeIf { it.startsWith("http") }, rv.optInt("duration"))
        }

        val meta = p.optJSONObject("media_metadata")
        val order = p.optJSONObject("gallery_data")?.optJSONArray("items")
        if (meta != null && order != null) {
            val items = (0 until order.length()).mapNotNull { i ->
                val m = meta.optJSONObject(order.getJSONObject(i).optString("media_id")) ?: return@mapNotNull null
                if (m.optString("status") != "valid") return@mapNotNull null
                val s = m.optJSONObject("s") ?: return@mapNotNull null
                val mp4 = s.optString("mp4").ifBlank { null }
                val img = s.optString("u").ifBlank { s.optString("gif") }.ifBlank { null }
                val previews = m.optJSONArray("p")?.let { p -> (p.length() - 1 downTo 0).mapNotNull { p.optJSONObject(it)?.optString("u")?.ifBlank { null } } } ?: emptyList()
                when {
                    mp4 != null -> RedditFile(mp4, true, img, listOfNotNull(img))
                    img != null -> RedditFile(img, false, img, previews)
                    else -> null
                }
            }
            if (items.isNotEmpty()) return RedditMedia.Files(items, title, author)
        }

        val url = p.optString("url_overridden_by_dest").ifBlank { p.optString("url") }
        if (Regex("""^https?://i\.redd\.it/""").containsMatchIn(url) || p.optString("post_hint") == "image") {
            return RedditMedia.Files(listOf(RedditFile(url, false, url)), title, author)
        }
        if (p.optBoolean("is_self") || url.isBlank() || url.startsWith("/") || RedditLink.idIn(url) != null) return RedditMedia.Nothing
        return RedditMedia.External(url)
    }
}

/**
 * Reads a post from Reddit's normal web page (the `<shreddit-post>` markup a browser shows).
 * Used when Reddit refuses its `.json` answer to visitors who aren't signed in.
 * Returns null when the page isn't a post (a block page, a login wall).
 */
object RedditPage {
    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
    private fun attr(tag: String, name: String) = Regex("""\s$name="([^"]*)"""").find(tag)?.groupValues?.get(1)?.let(::unescape)

    fun parse(html: String): RedditMedia? {
        val post = Regex("""<shreddit-post\b[^>]*>""").find(html)?.value ?: return null
        val title = attr(post, "post-title")?.ifBlank { null }
            ?: Regex("""<meta property="og:title" content="([^"]*)"""").find(html)?.groupValues?.get(1)?.let(::unescape)?.substringBefore(" : r/")
            ?: "reddit"
        val author = attr(post, "author")?.ifBlank { null }
        val type = attr(post, "post-type") ?: ""
        val href = attr(post, "content-href") ?: ""
        val poster = Regex("""<shreddit-player[^>]*\sposter="([^"]+)"""").find(html)?.groupValues?.get(1)?.let(::unescape)
            ?: Regex("""<meta property="og:image" content="([^"]+)"""").find(html)?.groupValues?.get(1)?.let(::unescape)

        val vid = Regex("""^https?://v\.redd\.it/([A-Za-z0-9]+)""").find(href)?.groupValues?.get(1)
        if (type == "video" || vid != null) {
            val src = Regex("""<shreddit-player[^>]*\ssrc="([^"]+\.m3u8[^"]*)"""").find(html)?.groupValues?.get(1)?.let(::unescape)
                ?: Regex("""https://v\.redd\.it/[A-Za-z0-9]+/HLSPlaylist\.m3u8[^"'\s<]*""").find(html)?.value?.let(::unescape)
                ?: vid?.let { "https://v.redd.it/$it/HLSPlaylist.m3u8" }
            if (src != null) return RedditMedia.Video(src, title, author, poster, 0)
        }

        if (type == "gallery") {
            val carousel = Regex("""<gallery-carousel[\s\S]*?</gallery-carousel>""").find(html)?.value ?: html
            val seen = LinkedHashMap<String, RedditFile>()
            Regex("""<img\b[^>]*>""").findAll(carousel).forEach { tag ->
                val img = tag.value
                val src = attr(img, "src")?.takeIf { "preview.redd.it/" in it } ?: return@forEach
                val file = src.substringAfter("preview.redd.it/").substringBefore('?')
                // Preview names carry the title: "all-my-xbox-ports-v0-k3j9x2.png"; the original is "k3j9x2.png".
                val name = file.substringAfterLast("-v0-")
                if (name in seen) return@forEach
                // Largest picture this page offers (signed by Reddit, so it always opens): a backup for the original.
                val biggest = attr(img, "srcset")?.split(',')?.map { it.trim() }
                    ?.mapNotNull { e -> e.substringBeforeLast(' ').takeIf { it.startsWith("http") }?.let { it to (e.substringAfterLast(' ').removeSuffix("w").toIntOrNull() ?: 0) } }
                    ?.maxByOrNull { it.second }?.first ?: src
                val animated = "format=mp4" in src || name.endsWith(".gif", true)
                seen[name] = if (animated) RedditFile("https://i.redd.it/$name?format=mp4", true, "https://i.redd.it/$name", listOf(biggest))
                    else RedditFile("https://i.redd.it/$name", false, biggest, listOf(biggest))
            }
            if (seen.isNotEmpty()) return RedditMedia.Files(seen.values.toList(), title, author)
        }

        if (Regex("""^https?://i\.redd\.it/""").containsMatchIn(href)) return RedditMedia.Files(listOf(RedditFile(href, false, href)), title, author)
        if (type == "link" && href.startsWith("http") && RedditLink.idIn(href) == null) return RedditMedia.External(href)
        if (type == "image") {
            Regex("""<img[^>]*\sid="post-image"[^>]*\ssrc="([^"]+)"""").find(html)?.groupValues?.get(1)?.let(::unescape)?.let {
                return RedditMedia.Files(listOf(RedditFile(it, false, it)), title, author)
            }
        }
        return RedditMedia.Nothing
    }
}
