package com.ilukezippo.grabbit.core

import org.json.JSONArray
import org.json.JSONObject

sealed interface RedditLink {
    /** A post we can read directly by its id. */
    data class Post(val id: String) : RedditLink
    /** A share link (/s/…) or v.redd.it link: follow its redirect to find the post. */
    data class Share(val url: String) : RedditLink

    companion object {
        private val comments = Regex("""(?:^|[/.])reddit\.com/(?:r/[^/]+/)?comments/([a-z0-9]+)""", RegexOption.IGNORE_CASE)
        private val short = Regex("""^https?://(?:www\.)?redd\.it/([a-z0-9]+)""", RegexOption.IGNORE_CASE)
        private val share = Regex("""^https?://(?:[a-z]+\.)?reddit\.com/r/[^/]+/s/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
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

/** One file to fetch directly. */
data class RedditFile(val url: String, val isVideo: Boolean, val thumb: String?)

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
                when {
                    mp4 != null -> RedditFile(mp4, true, img)
                    img != null -> RedditFile(img, false, img)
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
