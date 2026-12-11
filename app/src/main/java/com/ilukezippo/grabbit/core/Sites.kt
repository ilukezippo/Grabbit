package com.ilukezippo.grabbit.core

/** A site the user can sign in to inside Grabbit, so downloads that need an account work. */
data class Site(
    val id: String,
    val name: String,
    /** Cookie domains to store the login under (yt-dlp sends each only to matching hosts). */
    val domains: List<String>,
    val loginUrl: String,
    /** Cookie that only exists once signed in. */
    val sessionCookie: String,
    /** URL whose cookies the browser holds for this site. */
    val cookieUrl: String,
)

object Sites {
    val all = listOf(
        Site("instagram", "Instagram", listOf(".instagram.com"), "https://www.instagram.com/accounts/login/", "sessionid", "https://www.instagram.com"),
        Site("reddit", "Reddit", listOf(".reddit.com"), "https://www.reddit.com/login/", "reddit_session", "https://www.reddit.com"),
        Site("x", "X (Twitter)", listOf(".x.com", ".twitter.com"), "https://x.com/i/flow/login", "auth_token", "https://x.com"),
        Site("facebook", "Facebook", listOf(".facebook.com"), "https://m.facebook.com/login/", "c_user", "https://www.facebook.com"),
        Site("tiktok", "TikTok", listOf(".tiktok.com"), "https://www.tiktok.com/login/phone-or-email/email", "sessionid", "https://www.tiktok.com"),
    )

    private val hosts = mapOf(
        "instagram" to listOf("instagram.com", "instagr.am"),
        "reddit" to listOf("reddit.com", "redd.it"),
        "x" to listOf("x.com", "twitter.com", "t.co"),
        "facebook" to listOf("facebook.com", "fb.watch", "fb.com"),
        "tiktok" to listOf("tiktok.com"),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun forUrl(url: String): Site? {
        val host = Regex("""^https?://([^/?#:]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1)?.lowercase() ?: return null
        val id = hosts.entries.firstOrNull { (_, hs) -> hs.any { host == it || host.endsWith(".$it") } }?.key ?: return null
        return byId(id)
    }

    private val loginHints = listOf(
        "authentication is required", "log in", "login required", "login_required", "sign in", "--cookies",
        "registered users", "private video", "age-restricted", "confirm your age",
    )

    /** yt-dlp's message says the site wants a signed-in account. */
    fun isLoginError(message: String): Boolean {
        val m = message.lowercase()
        return loginHints.any { it in m } && "not found" !in m && "unsupported url" !in m
    }

    /** Netscape cookie lines (no header) for a site's login, under each of its domains. */
    fun netscape(site: Site, header: String, expiry: Long): String =
        site.domains.joinToString("") { d -> NetscapeCookies.fromHeader(d, header, expiry).substringAfter('\n') }
}
