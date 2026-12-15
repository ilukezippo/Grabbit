package com.ilukezippo.grabbit.core

import org.json.JSONArray
import org.json.JSONObject

/** One file found on an Instagram page. */
data class IgFile(val url: String, val isVideo: Boolean, val thumb: String?)

/** A post read from Instagram's signed-out web query. */
data class IgPost(val files: List<IgFile>, val owner: String?, val caption: String?, val duration: Int)

/**
 * Reads Instagram posts from web pages, for when the API refuses:
 * the post page (same items as the API, embedded in its scripts) and the public embed page.
 */
object InstagramPage {
    /** The API-shaped "items" array embedded in a post page, or null if the page has none (e.g. a login page). */
    fun webInfoItems(html: String): JSONArray? {
        val key = html.indexOf("\"xdt_api__v1__media__shortcode__web_info\"").takeIf { it >= 0 } ?: return null
        val items = html.indexOf("\"items\"", key).takeIf { it >= 0 } ?: return null
        val start = html.indexOf('[', items).takeIf { it >= 0 } ?: return null
        val end = matching(html, start) ?: return null
        return runCatching { JSONArray(html.substring(start, end + 1)) }.getOrNull()?.takeIf { it.length() > 0 }
    }

    /** The post in an answer to Instagram's signed-out web query (what instagram.com asks for when nobody is signed in), or null. */
    fun graphql(body: String): IgPost? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val data = json.optJSONObject("data") ?: return null
        val m = data.optJSONObject("xdt_shortcode_media") ?: data.optJSONObject("shortcode_media") ?: return null
        val files = filesOf(m).ifEmpty { return null }
        val caption = m.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")?.optJSONObject(0)
            ?.optJSONObject("node")?.optString("text")?.lines()?.firstOrNull()?.take(70)?.ifBlank { null }
        return IgPost(files, m.optJSONObject("owner")?.optString("username")?.ifBlank { null }, caption, m.optDouble("video_duration", 0.0).toInt())
    }

    /** The big picture the post page showed (put there by Grabbit's page reader), for photo posts. */
    fun shownImage(html: String): String? =
        Regex("""<meta name="grabbit-img" content="([^"]+)"""").find(html)?.groupValues?.get(1)?.replace("&amp;", "&")

    /** A short, readable hint of an unexpected answer, for the error details. */
    fun hint(body: String): String {
        val t = body.trim()
        if (!t.startsWith("<")) return t.take(30)
        val title = Regex("""<title>([^<]*)""").find(t)?.groupValues?.get(1)?.trim()
        return ("<html> " + (title ?: "")).trim().take(40)
    }

    /** The short-lived token Instagram's web pages carry ("LSD"), needed for the signed-out query. */
    fun lsd(html: String): String? =
        Regex(""""LSD",\[\],\{"token":"([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex(""""lsd":"([\w.-]+)"""").find(html)?.groupValues?.get(1)

    /** Files on the public embed page (…/p/<code>/embed/captioned/): video, photo or every part of a carousel. */
    fun embed(html: String): List<IgFile> {
        media(html)?.let { m -> filesOf(m).let { if (it.isNotEmpty()) return it } }
        val img = Regex("""<img[^>]*class="[^"]*EmbeddedMediaImage[^"]*"[^>]*\bsrc="([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex("""<img[^>]*\bsrc="([^"]+)"[^>]*class="[^"]*EmbeddedMediaImage""").find(html)?.groupValues?.get(1)
        return listOfNotNull(img?.replace("&amp;", "&")?.let { IgFile(it, false, it) })
    }

    /** Video, photo, or every part of a carousel, from a post in Instagram's web (GraphQL) shape. */
    private fun filesOf(m: JSONObject): List<IgFile> {
        val children = m.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
        val nodes = if (children != null) (0 until children.length()).mapNotNull { children.optJSONObject(it)?.optJSONObject("node") } else listOf(m)
        return nodes.mapNotNull { n ->
            val img = n.optString("display_url").ifBlank { null }
            val vid = n.optString("video_url").ifBlank { null }
            when { vid != null -> IgFile(vid, true, img); img != null -> IgFile(img, false, img); else -> null }
        }
    }

    fun embedOwner(html: String): String? = media(html)?.optJSONObject("owner")?.optString("username")?.ifBlank { null }

    /** The "media" object inside the embed page's contextJSON (a JSON string inside JSON). */
    private fun media(html: String): JSONObject? {
        val at = html.indexOf("\"contextJSON\"").takeIf { it >= 0 } ?: return null
        val q = html.indexOf('"', html.indexOf(':', at) + 1).takeIf { it >= 0 } ?: return null
        val end = stringEnd(html, q) ?: return null
        val ctx = runCatching { JSONArray("[" + html.substring(q, end + 1) + "]").getString(0) }.getOrNull() ?: return null
        return runCatching { JSONObject(ctx).optJSONObject("context")?.optJSONObject("media") }.getOrNull()
    }

    /** Index of the bracket closing the one at [open], skipping JSON strings. */
    private fun matching(s: String, open: Int): Int? {
        var depth = 0; var i = open
        while (i < s.length) {
            when (s[i]) {
                '"' -> i = stringEnd(s, i) ?: return null
                '[', '{' -> depth++
                ']', '}' -> { depth--; if (depth == 0) return i }
            }
            i++
        }
        return null
    }

    /** Index of the quote closing the JSON string that starts at [q]. */
    private fun stringEnd(s: String, q: Int): Int? {
        var i = q + 1
        while (i < s.length) { when (s[i]) { '\\' -> i++; '"' -> return i }; i++ }
        return null
    }
}
