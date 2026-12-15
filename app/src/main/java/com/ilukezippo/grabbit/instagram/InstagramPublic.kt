package com.ilukezippo.grabbit.instagram

import android.content.Context
import com.ilukezippo.grabbit.core.IgPost
import com.ilukezippo.grabbit.core.InstagramPage
import com.ilukezippo.grabbit.engine.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject

/**
 * Reads a public post the way instagram.com does for someone who isn't signed in:
 * one plain request, no browser, no account. The web page gives a short-lived token
 * (LSD) and a few cookies; then the post query returns the video and photo links.
 */
object InstagramPublic {
    private const val BASE = "https://www.instagram.com/"
    private const val APP_ID = "936619743392459"
    /** Query ids instagram.com has used for a signed-out post; the one that worked last is tried first. */
    private val DOC_IDS = listOf("8845758582119845", "28292416003781576", "27128499623469141", "24852649951017035", "9418111908221703")

    private var token: String? = null
    private var cookies: String = ""
    private var tokenAt = 0L

    class Refused(val step: String) : Exception(step)

    suspend fun post(ctx: Context, shortcode: String): IgPost = withContext(Dispatchers.IO) {
        val prefs = ctx.getSharedPreferences("ig_public", Context.MODE_PRIVATE)
        val lsd = lsd(shortcode)
        val last = prefs.getString("doc_id", null)
        val order = (listOfNotNull(last) + DOC_IDS).distinct()
        val answers = mutableListOf<String>()
        for (doc in order) {
            val (code, body) = query(shortcode, lsd, doc)
            val post = if (code in 200..299) InstagramPage.graphql(body) else null
            if (post != null) {
                if (doc != last) prefs.edit().putString("doc_id", doc).apply()
                return@withContext post
            }
            answers += if (code in 200..299) "empty" else "HTTP $code"
            if (code == 429 || code == 401) break // refusing everyone: no point asking again
        }
        throw Refused("query: " + answers.distinct().joinToString("/"))
    }

    /** The post's own web page, as someone not signed in gets it. */
    suspend fun page(shortcode: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("${BASE}p/$shortcode/")
            .header("User-Agent", Http.DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Mode", "navigate").header("Sec-Fetch-Site", "none").header("Sec-Fetch-Dest", "document")
            .build()
        Http.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Refused("HTTP ${r.code}")
            r.body?.string() ?: ""
        }
    }

    private fun lsd(shortcode: String): String {
        token?.let { if (System.currentTimeMillis() - tokenAt < 10 * 60_000) return it }
        val req = Request.Builder().url("${BASE}p/$shortcode/")
            .header("User-Agent", Http.DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Sec-Fetch-Mode", "navigate").header("Sec-Fetch-Site", "none").header("Sec-Fetch-Dest", "document")
            .build()
        Http.client.newCall(req).execute().use { r ->
            val got = r.headers("Set-Cookie").map { it.substringBefore(';') }.filter { '=' in it && !it.endsWith("=") }
            if (got.isNotEmpty()) cookies = got.joinToString("; ")
            val t = InstagramPage.lsd(r.body?.string() ?: "") ?: throw Refused("token: none (HTTP ${r.code})")
            token = t; tokenAt = System.currentTimeMillis()
            return t
        }
    }

    private fun query(shortcode: String, lsd: String, doc: String): Pair<Int, String> {
        val vars = JSONObject().put("shortcode", shortcode).put("fetch_tagged_user_count", JSONObject.NULL)
            .put("hoisted_comment_id", JSONObject.NULL).put("hoisted_reply_id", JSONObject.NULL)
            .put("child_comment_count", 3).put("fetch_comment_count", 40).put("parent_comment_count", 24)
            .put("has_threaded_comments", true)
        val form = FormBody.Builder()
            .add("av", "0").add("__d", "www").add("__user", "0").add("__a", "1").add("__req", "1")
            .add("dpr", "2").add("lsd", lsd).add("fb_api_caller_class", "RelayModern")
            .add("fb_api_req_friendly_name", "PolarisPostActionLoadPostQueryQuery")
            .add("variables", vars.toString()).add("server_timestamps", "true").add("doc_id", doc)
            .build()
        val csrf = Regex("""(?:^|; )csrftoken=([^;]+)""").find(cookies)?.groupValues?.get(1)
        val req = Request.Builder().url("${BASE}graphql/query").post(form)
            .header("User-Agent", Http.DESKTOP_UA)
            .header("Accept", "*/*").header("Accept-Language", "en-US,en;q=0.9")
            .header("X-FB-LSD", lsd).header("X-IG-App-ID", APP_ID).header("X-ASBD-ID", "129477")
            .header("X-FB-Friendly-Name", "PolarisPostActionLoadPostQueryQuery")
            .header("Origin", "https://www.instagram.com").header("Referer", "${BASE}p/$shortcode/")
            .header("Sec-Fetch-Mode", "cors").header("Sec-Fetch-Site", "same-origin").header("Sec-Fetch-Dest", "empty")
            .apply { if (cookies.isNotEmpty()) header("Cookie", cookies); if (csrf != null) header("X-CSRFToken", csrf) }
            .build()
        return Http.client.newCall(req).execute().use { r -> r.code to (r.body?.string() ?: "") }
    }
}
