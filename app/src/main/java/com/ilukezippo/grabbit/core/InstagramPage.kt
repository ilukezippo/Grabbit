package com.ilukezippo.grabbit.core

import org.json.JSONArray
import org.json.JSONObject

/** One file found on an Instagram page. */
data class IgFile(val url: String, val isVideo: Boolean, val thumb: String?)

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

    /** Files on the public embed page (…/p/<code>/embed/captioned/): video, photo or every part of a carousel. */
    fun embed(html: String): List<IgFile> {
        media(html)?.let { m ->
            val children = m.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
            val nodes = if (children != null) (0 until children.length()).mapNotNull { children.optJSONObject(it)?.optJSONObject("node") } else listOf(m)
            val files = nodes.mapNotNull { n ->
                val img = n.optString("display_url").ifBlank { null }
                val vid = n.optString("video_url").ifBlank { null }
                when { vid != null -> IgFile(vid, true, img); img != null -> IgFile(img, false, img); else -> null }
            }
            if (files.isNotEmpty()) return files
        }
        val img = Regex("""<img[^>]*class="[^"]*EmbeddedMediaImage[^"]*"[^>]*\bsrc="([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex("""<img[^>]*\bsrc="([^"]+)"[^>]*class="[^"]*EmbeddedMediaImage""").find(html)?.groupValues?.get(1)
        return listOfNotNull(img?.replace("&amp;", "&")?.let { IgFile(it, false, it) })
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
