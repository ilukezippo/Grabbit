package com.ilukezippo.grabbit.core

import org.json.JSONObject

/** A TikTok video as its own web page describes it. */
data class TikTokVideo(val playUrl: String, val cover: String?, val author: String?, val caption: String?, val duration: Int)

/**
 * Reads a TikTok video from its web page (the "api-data" script), for when yt-dlp is refused.
 * The play address only works with the cookies TikTok set while serving that page.
 */
object TikTokPage {
    fun parse(html: String): TikTokVideo? {
        val body = Regex("""<script id="api-data"[^>]*>([\s\S]*?)</script>""").find(html)?.groupValues?.get(1) ?: return null
        val item = runCatching { JSONObject(body.trim()) }.getOrNull()
            ?.optJSONObject("videoDetail")?.optJSONObject("itemInfo")?.optJSONObject("itemStruct") ?: return null
        val video = item.optJSONObject("video") ?: return null
        val play = video.optString("playAddr").ifBlank { video.optString("downloadAddr") }.ifBlank { return null }
        val author = item.optJSONObject("author")?.optString("uniqueId")?.ifBlank { null }
        return TikTokVideo(play, video.optString("cover").ifBlank { null }, author,
            item.optString("desc").lines().firstOrNull()?.take(70)?.ifBlank { null }, video.optInt("duration"))
    }
}
