package com.ilukezippo.grabbit.instagram

import android.content.Context
import com.ilukezippo.grabbit.core.IgTarget
import com.ilukezippo.grabbit.core.InstagramIds
import com.ilukezippo.grabbit.engine.DirectItem
import com.ilukezippo.grabbit.engine.MediaInfo
import com.ilukezippo.grabbit.core.InstagramPage
import com.ilukezippo.grabbit.engine.BrowserFetch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class IgNoStories(val user: String) : Exception("No active stories for @$user")

/** Every way of reading a story or post failed; [steps] says what Instagram answered at each. */
class IgStepsError(val steps: List<String>, val isPost: Boolean = false, val signedOut: Boolean = false, val notSignedIn: Boolean = false, val rejected: Boolean = false) : Exception(steps.joinToString(" · "))

/** Uses the signed-in web session to read posts, carousels (photos + videos) and stories. */
class InstagramClient(private val ctx: Context) {
    private suspend fun api(path: String) = InstagramWeb.api(ctx, path)

    suspend fun resolve(target: IgTarget, url: String): MediaInfo = when (target) {
        is IgTarget.Post -> post(target.shortcode, url)
        is IgTarget.Story -> story(target.username, target.mediaId, url)
    }

    private suspend fun post(shortcode: String, url: String): MediaInfo {
        val steps = mutableListOf<String>()
        fun note(step: String, e: Throwable) {
            steps += "$step: " + when {
                e is InstagramWeb.IgLoginPage -> e.message
                e is InstagramWeb.IgHttpError && e.code in 200..299 -> "not post data (" + InstagramPage.hint(e.body) + ")"
                e is InstagramWeb.IgHttpError -> "HTTP ${e.code}"
                else -> e.message?.take(60) ?: e.javaClass.simpleName
            }
        }
        // 0. What the visible post viewer just found for this post (the user opened it there).
        PostHandoff.take(shortcode)?.let { html ->
            InstagramPage.webInfoItems(html)?.let { return postInfo(it.getJSONObject(0), shortcode, url) }
            InstagramPage.signedOutItem(html, shortcode)?.let { return postInfo(it, shortcode, url) }
        }
        // 1. The post's own page, loaded plainly without a sign-in: public posts carry their
        //    video/photo links there. One quick request, no browser, no account.
        try {
            val item = InstagramPage.signedOutItem(InstagramPublic.page(shortcode), shortcode)
            if (item != null) return postInfo(item, shortcode, url)
            steps += "post page: no post"
        } catch (e: Throwable) { note("post page", e) }
        // 1b. Instagram's signed-out web query: one quick request, no browser, no account (public posts).
        try {
            val p = InstagramPublic.post(ctx, shortcode)
            val items = p.files.map { DirectItem(it.url, it.isVideo, it.thumb) }
            return MediaInfo(url, p.caption ?: "${p.owner ?: "instagram"}_$shortcode", items.first().thumb, p.duration,
                p.owner, "Instagram", emptyList(), false, items.size, items)
        } catch (e: Throwable) { note("public", e) }
        val site = com.ilukezippo.grabbit.core.Sites.byId("instagram")!!
        val signedIn = InstagramSession.isLoggedIn(ctx)
        val inBrowser = signedIn && withContext(Dispatchers.Main) { com.ilukezippo.grabbit.accounts.SiteSessions.restoreToBrowser(ctx, site) }
        if (signedIn && !inBrowser) steps += "browser: not signed in"
        // 2. Instagram's own API, as the signed-in browser (private posts you can see).
        var rejected = false
        if (inBrowser) try {
            val item = api("media/${InstagramIds.shortcodeToMediaId(shortcode)}/info/").getJSONArray("items").getJSONObject(0)
            return postInfo(item, shortcode, url)
        } catch (e: Throwable) {
            note("api", e)
            rejected = e is InstagramWeb.IgLoginPage || (e is InstagramWeb.IgHttpError && (e.code == 401 || e.code == 403))
        }
        // 3. The post page itself, opened like a person would; it carries the same data.
        if (inBrowser && !rejected) try {
            var title = ""
            val caught = "(window.__grabbitCaps||[]).some(function(t){return t.indexOf('$shortcode')>=0})"
            val html = BrowserFetch.visit(ctx, "https://www.instagram.com/p/$shortcode/",
                "$caught || document.documentElement.innerHTML.indexOf('xdt_api__v1__media__shortcode__web_info')>=0 || location.pathname.indexOf('/accounts/login')==0 || (performance.now()>12000 && document.querySelector('img'))",
                25_000, BrowserFetch.IG_TAIL) { title = it }
            val items = html?.let { InstagramPage.webInfoItems(it) }
            if (items != null) return postInfo(items.getJSONObject(0), shortcode, url)
            html?.let { InstagramPage.signedOutItem(it, shortcode) }?.let { return postInfo(it, shortcode, url) }
            steps += "page: " + when { html == null -> "no post (${title.take(40)})"; "/accounts/login" in html.take(3000) -> "login"; else -> "no post data" }
        } catch (e: Throwable) { note("page", e) }
        // 4. The public embed page: works for public posts even without a sign-in.
        try {
            val r = BrowserFetch.fetch(ctx, "https://www.instagram.com/", "https://www.instagram.com/p/$shortcode/embed/captioned/")
            val files = if (r.status in 200..299) InstagramPage.embed(r.body) else emptyList()
            if (files.isNotEmpty()) {
                val owner = InstagramPage.embedOwner(r.body)
                val items = files.map { DirectItem(it.url, it.isVideo, it.thumb) }
                return MediaInfo(url, "${owner ?: "instagram"}_$shortcode", items.first().thumb, 0, owner, "Instagram",
                    emptyList(), false, items.size, items)
            }
            steps += "embed: " + if (r.status in 200..299) "nothing" else "HTTP ${r.status}"
        } catch (e: Throwable) { note("embed", e) }
        if (rejected) {
            // Instagram no longer takes this sign-in: clear it, so signing in again starts clean.
            withContext(Dispatchers.Main) { InstagramSession.logout(ctx) }
            throw IgStepsError(steps, isPost = true, rejected = true)
        }
        throw IgStepsError(steps, isPost = true, signedOut = signedIn && !inBrowser, notSignedIn = !signedIn)
    }

    private fun postInfo(item: JSONObject, shortcode: String, url: String): MediaInfo {
        val carousel = item.optJSONArray("carousel_media")
        val items = if (carousel != null) (0 until carousel.length()).map { toDirect(carousel.getJSONObject(it)) } else listOf(toDirect(item))
        val user = item.optJSONObject("user")?.optString("username")
        val caption = item.optJSONObject("caption")?.optString("text")?.lines()?.firstOrNull()?.take(70)
        return MediaInfo(url, caption?.ifBlank { null } ?: "${user ?: "instagram"}_$shortcode", items.first().thumb,
            item.optDouble("video_duration", 0.0).toInt(), user, "Instagram", emptyList(), false, items.size, items)
    }

    private suspend fun story(username: String, mediaId: String?, url: String): MediaInfo {
        val steps = mutableListOf<String>()
        fun note(step: String, e: Throwable) {
            steps += "$step: " + when {
                e is InstagramWeb.IgLoginPage -> e.message
                e is InstagramWeb.IgHttpError && e.code in 200..299 -> "not post data (" + InstagramPage.hint(e.body) + ")"
                e is InstagramWeb.IgHttpError -> "HTTP ${e.code}"
                else -> e.message?.take(60) ?: e.javaClass.simpleName
            }
        }
        val site = com.ilukezippo.grabbit.core.Sites.byId("instagram")!!
        if (!withContext(Dispatchers.Main) { com.ilukezippo.grabbit.accounts.SiteSessions.restoreToBrowser(ctx, site) })
            throw IgStepsError(listOf("browser: not signed in"), signedOut = true)
        // 1. A link to one story item: ask for that item directly.
        if (mediaId != null) {
            try {
                val items = api("media/$mediaId/info/").getJSONArray("items")
                val list = (0 until items.length()).map { toDirect(items.getJSONObject(it)) }
                if (list.isNotEmpty()) return storyInfo(username, url, list)
            } catch (e: Throwable) { note("item", e) }
        }
        // 2. The user's whole current story: user id, then their reel.
        val userId = try {
            api("users/web_profile_info/?username=$username").getJSONObject("data").getJSONObject("user").getString("id")
        } catch (e: Throwable) {
            note("profile", e)
            try {
                val html = InstagramWeb.page(ctx, "stories/$username/")
                Regex(""""(?:profile_id|owner_id|user_id)"\s*:\s*"(\d+)"""").find(html)?.groupValues?.get(1)
                    ?: Regex(""""user"\s*:\s*\{[^{}]*?"pk"\s*:\s*"?(\d+)""").find(html)?.groupValues?.get(1)
                    ?: error("no user id in page")
            } catch (e2: Throwable) { note("page", e2); throw IgStepsError(steps) }
        }
        val reels = try { api("feed/reels_media/?reel_ids=$userId") } catch (e: Throwable) { note("reel", e); throw IgStepsError(steps) }
        val reel = reels.optJSONObject("reels")?.optJSONObject(userId) ?: reels.optJSONArray("reels_media")?.optJSONObject(0)
            ?: throw IgNoStories(username)
        val arr = reel.getJSONArray("items")
        var list = (0 until arr.length()).map { arr.getJSONObject(it) }
        if (mediaId != null) list = list.filter { it.optString("pk") == mediaId || it.optString("id").startsWith(mediaId) }.ifEmpty { list }
        val items = list.map { toDirect(it) }
        if (items.isEmpty()) throw IgNoStories(username)
        return storyInfo(username, url, items)
    }

    private fun storyInfo(username: String, url: String, items: List<DirectItem>) =
        MediaInfo(url, "${username}_story", items.first().thumb, 0, username, "Instagram Story", emptyList(), false, items.size, items)

    private fun toDirect(m: JSONObject): DirectItem {
        val img = m.optJSONObject("image_versions2")?.optJSONArray("candidates")?.optJSONObject(0)?.optString("url")
        val vid = m.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url")
        return if (!vid.isNullOrBlank()) DirectItem(vid, true, img) else DirectItem(img ?: error("no media"), false, img)
    }
}
