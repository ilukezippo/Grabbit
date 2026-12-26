package com.ilukezippo.grabbit.engine

import com.ilukezippo.grabbit.core.LinkExtractor
import android.content.Context
import com.ilukezippo.grabbit.R
import com.ilukezippo.grabbit.core.InstagramIds
import com.ilukezippo.grabbit.core.IgTarget
import com.ilukezippo.grabbit.instagram.InstagramClient
import com.ilukezippo.grabbit.instagram.IgNoStories
import com.ilukezippo.grabbit.instagram.IgStepsError
import com.ilukezippo.grabbit.instagram.InstagramSession
import com.ilukezippo.grabbit.accounts.SiteSessions
import com.ilukezippo.grabbit.core.RedditLink
import com.ilukezippo.grabbit.core.Sites
import com.ilukezippo.grabbit.reddit.RedditClient
import com.ilukezippo.grabbit.instagram.InstagramWeb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A message for the user; [signInSite] is a site id when signing in to it would help. */
/** [viewPost]: an Instagram shortcode the user can open in Grabbit's visible browser to grab it from there. */
class ResolveException(message: String, val signInSite: String? = null, val viewPost: String? = null) : Exception(message)

/** Turns any link into something downloadable, trying the best source for each site. */
object Resolver {
    suspend fun resolve(ctx: Context, url: String): MediaInfo = withContext(Dispatchers.IO) {
        val ig = InstagramIds.parse(url)
        val loggedIn = InstagramSession.isLoggedIn(ctx)
        var igError: Throwable? = null
        // Posts are tried without a sign-in too (public posts); stories need one.
        if (ig is IgTarget.Post || (ig != null && loggedIn)) {
            try {
                return@withContext InstagramClient(ctx).resolve(ig, url)
            } catch (e: Throwable) {
                igError = e
            }
            // Stories only exist behind the sign-in; yt-dlp can't do better than the browser did.
            if (ig is IgTarget.Story) throw ResolveException(igMessage(ctx, igError, ig.username), "instagram".takeIf { needsSignIn(igError) })
            if (loggedIn) withContext(Dispatchers.Main) { InstagramWeb.syncCookies(ctx) }
        }
        if (ig is IgTarget.Story && !loggedIn) throw ResolveException(ctx.getString(R.string.err_ig_login_stories), "instagram")

        // Reddit: read the post through the browser; yt-dlp gets a bot check on phones.
        var redditError: Throwable? = null
        RedditLink.parse(url)?.let { link ->
            try {
                return@withContext RedditClient.resolve(ctx, url, link) { other -> resolve(ctx, other) }
            } catch (e: ResolveException) { throw e } catch (e: Throwable) { redditError = e /* fall back to yt-dlp below */ }
        }
        Sites.forUrl(url)?.let { s -> if (SiteSessions.isSignedIn(ctx, s)) withContext(Dispatchers.Main) { SiteSessions.syncFromBrowser(ctx, s) } }

        // X posts with pictures: read the post itself (yt-dlp only knows videos, and the page's
        // preview picture on X is the author's profile picture).
        val isX = LinkExtractor.tweetId(url) != null
        val xPost = if (isX) runCatching { Fallbacks.twitter(url) }.getOrNull()
            // Age-restricted or protected posts: only a signed-in browser sees them.
            ?: Sites.byId("x")?.takeIf { SiteSessions.isSignedIn(ctx, it) }?.let { runCatching { Fallbacks.xInBrowser(ctx, url) }.getOrNull() }
        else null
        if (xPost != null && xPost.direct.any { !it.isVideo }) return@withContext xPost

        val ytError = try {
            return@withContext Engine.info(ctx, url)
        } catch (e: Throwable) { e }
        xPost?.let { return@withContext it }

        // TikTok often refuses yt-dlp ("Unexpected response from webpage request"): read its page instead.
        if (TikTokClient.handles(url)) runCatching { TikTokClient.resolve(ctx, url) }.getOrNull()?.let { return@withContext it }
        runCatching { Fallbacks.directFile(url) }.getOrNull()?.let { return@withContext it }
        // Facebook pictures: the page only shows them to a browser with the sign-in, so read it in Grabbit's browser.
        if (Fallbacks.isFacebook(url)) {
            runCatching { Fallbacks.openGraphInBrowser(ctx, url) }.getOrNull()?.let { return@withContext it }
            // Share links can fail to open in the browser; the engine already found the post's number.
            Regex("""\[facebook\] (\d{6,})""").find(ytError.message.orEmpty())?.groupValues?.get(1)?.let { id ->
                runCatching { Fallbacks.openGraphInBrowser(ctx, "https://www.facebook.com/$id") }.getOrNull()?.let { return@withContext it.copy(url = url) }
            }
        }
        // The page preview is only a last resort for small sites: on YouTube, X and the like it is the
        // cover picture or a player page, never the video (YouTube "downloads" came out as 158 KB pages).
        if (ig == null && !isX && !Fallbacks.isBigVideoSite(url)) runCatching { Fallbacks.openGraph(url) }.getOrNull()?.let { return@withContext it }

        if (ig != null && igError != null) throw ResolveException(igMessage(ctx, igError, null), "instagram".takeIf { needsSignIn(igError) },
            (ig as? IgTarget.Post)?.shortcode?.takeIf { !needsSignIn(igError) })
        if (ig != null && !loggedIn) throw ResolveException(ctx.getString(R.string.err_ig_login), "instagram")
        val raw = ytError.message ?: ctx.getString(R.string.err_unsupported)
        if (redditError != null) {
            val reddit = Sites.byId("reddit")!!
            val details = "\n\n(" + (redditError?.message ?: "") + " · yt-dlp: " + cleanError(raw).take(60) + ")"
            if (SiteSessions.isSignedIn(ctx, reddit)) throw ResolveException(ctx.getString(R.string.err_still_blocked, reddit.name) + details)
            throw ResolveException(ctx.getString(R.string.err_reddit_blocked) + details, reddit.id)
        }
        if (Sites.isLoginError(raw)) {
            val site = Sites.forUrl(url)
            if (site == null) throw ResolveException(ctx.getString(R.string.err_needs_login_generic))
            if (SiteSessions.isSignedIn(ctx, site)) throw ResolveException(ctx.getString(R.string.err_still_blocked, site.name))
            if (site.id == "youtube") throw ResolveException(ctx.getString(R.string.err_youtube_bot))
            throw ResolveException(ctx.getString(R.string.err_needs_login, site.name), site.id)
        }
        if (com.ilukezippo.grabbit.BuildConfig.EMULATOR_TEST && Fallbacks.isFacebook(url)) throw ResolveException(cleanError(raw) + "\n\nFB: " + Fallbacks.fbNote)
        throw ResolveException(cleanError(raw))
    }

    private fun needsSignIn(e: Throwable?) = (e is IgStepsError && (e.signedOut || e.notSignedIn || e.rejected)) ||
        (e is InstagramWeb.IgHttpError && (e.code == 401 || e.code == 403))

    private fun igMessage(ctx: Context, e: Throwable?, user: String?): String = when {
        e is IgStepsError && e.rejected -> ctx.getString(R.string.err_ig_rejected) + "\n\n(" + e.steps.joinToString(" · ") + ")"
        e is IgStepsError && e.signedOut -> ctx.getString(R.string.err_ig_signed_out)
        e is IgStepsError && e.notSignedIn -> ctx.getString(R.string.err_ig_login) + "\n\n(" + e.steps.joinToString(" · ") + ")"
        e is IgStepsError && e.isPost -> ctx.getString(R.string.err_ig_post_steps, e.steps.joinToString(" · "))
        e is IgStepsError -> ctx.getString(R.string.err_ig_story_steps, e.steps.joinToString(" · "))
        e is IgNoStories -> ctx.getString(R.string.err_ig_no_story, e.user)
        e is InstagramWeb.IgHttpError && e.code == 429 -> ctx.getString(R.string.err_ig_busy)
        e is InstagramWeb.IgHttpError && (e.code == 401 || e.code == 403 || "login_required" in (e.message ?: "")) ->
            ctx.getString(R.string.err_ig_session)
        e is InstagramWeb.IgHttpError && e.code == 404 -> ctx.getString(R.string.err_ig_gone) + "\n(post: HTTP 404)"
        else -> ctx.getString(R.string.err_ig_failed, (e?.message ?: "").take(160))
    }

    private fun cleanError(msg: String): String {
        val main = msg.lines().firstOrNull { it.contains("ERROR") }?.substringAfter("ERROR:")?.trim()?.take(200)
            ?: msg.lines().first().take(200)
        val diag = msg.lines().firstOrNull { it.startsWith("diag:") }
        return if (diag != null) main + "\n\n" + diag else main
    }
}
