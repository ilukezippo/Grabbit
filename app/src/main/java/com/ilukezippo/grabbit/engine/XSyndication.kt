package com.ilukezippo.grabbit.engine

import org.json.JSONObject

/** Reads X's embed answer (cdn.syndication.twimg.com/tweet-result): pictures in full size and the best MP4 of videos. */
object XSyndication {
    fun parse(url: String, id: String, json: String): MediaInfo? {
        val t = JSONObject(json)
        val media = t.optJSONArray("mediaDetails") ?: return null
        val items = (0 until media.length()).mapNotNull { i ->
            val m = media.getJSONObject(i)
            val thumb = m.optString("media_url_https").ifBlank { null }
            when (m.optString("type")) {
                "photo" -> thumb?.let { DirectItem(bigPhoto(it), false, it) }
                "video", "animated_gif" -> {
                    val variants = m.optJSONObject("video_info")?.optJSONArray("variants") ?: return@mapNotNull null
                    (0 until variants.length()).map { variants.getJSONObject(it) }
                        .filter { it.optString("content_type") == "video/mp4" }
                        .maxByOrNull { it.optInt("bitrate", 0) }?.optString("url")?.let { DirectItem(it, true, thumb) }
                }
                else -> null
            }
        }
        if (items.isEmpty()) return null
        val author = t.optJSONObject("user")?.optString("screen_name")
        return MediaInfo(url, t.optString("text").take(80).ifBlank { "X post $id" }, items.first().thumb, 0, author, "X", emptyList(), false, items.size, items)
    }

    /** pbs.twimg.com/media/ABC?format=jpg&name=small (as pages show it) → pbs.twimg.com/media/ABC.jpg */
    fun cleanThumb(u: String): String {
        if (!u.contains("pbs.twimg.com/media/") || !u.contains("format=")) return u
        val fmt = Regex("""[?&]format=([a-z0-9]+)""").find(u)?.groupValues?.get(1) ?: "jpg"
        return u.substringBefore('?') + "." + fmt
    }

    /** pbs.twimg.com/media/ABC.jpg → the original size. */
    fun bigPhoto(u: String): String {
        if (!u.contains("pbs.twimg.com/media/")) return u
        val base = u.substringBefore('?')
        val ext = base.substringAfterLast('.', "jpg")
        return base.substringBeforeLast('.') + "?format=$ext&name=orig"
    }
}
