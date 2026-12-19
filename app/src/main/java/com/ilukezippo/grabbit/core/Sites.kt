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
    /**
     * The cookies that make up a sign-in. Signing out removes only these; the site's other cookies
     * (the ones it uses to recognise this phone) stay, so signing in again doesn't look like a new device.
     */
    val authCookies: List<String> = listOf(sessionCookie),
    /** The site's own Android app, which its sign-in page may ask to open (to confirm an unusual sign-in). */
    val appPackage: String? = null,
)

object Sites {
    val all = listOf(
        Site("instagram", "Instagram", listOf(".instagram.com"), "https://www.instagram.com/accounts/login/", "sessionid", "https://www.instagram.com",
            listOf("sessionid", "ds_user_id", "rur", "shbid", "shbts"), "com.instagram.android"),
        Site("reddit", "Reddit", listOf(".reddit.com"), "https://www.reddit.com/login/", "reddit_session", "https://www.reddit.com",
            listOf("reddit_session", "token_v2", "loid"), "com.reddit.frontpage"),
        Site("x", "X (Twitter)", listOf(".x.com", ".twitter.com"), "https://x.com/i/flow/login", "auth_token", "https://x.com",
            listOf("auth_token", "ct0", "twid", "kdt"), "com.twitter.android"),
        Site("facebook", "Facebook", listOf(".facebook.com"), "https://m.facebook.com/login/", "c_user", "https://www.facebook.com",
            listOf("c_user", "xs", "fr", "presence"), "com.facebook.katana"),
        Site("tiktok", "TikTok", listOf(".tiktok.com"), "https://www.tiktok.com/login/phone-or-email/email", "sessionid", "https://www.tiktok.com",
            listOf("sessionid", "sessionid_ss", "sid_tt", "uid_tt", "uid_tt_ss", "sid_guard", "sid_ucp_v1", "ssid_ucp_v1"), "com.zhiliaoapp.musically"),
        // YouTube asks some internet connections to "confirm you're not a bot"; a signed-in account gets past that.
        Site("youtube", "YouTube", listOf(".youtube.com"),
            "https://accounts.google.com/ServiceLogin?service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F",
            "LOGIN_INFO", "https://www.youtube.com",
            listOf("LOGIN_INFO", "SID", "HSID", "SSID", "APISID", "SAPISID", "__Secure-1PSID", "__Secure-3PSID", "__Secure-1PAPISID", "__Secure-3PAPISID", "SIDCC", "__Secure-1PSIDTS", "__Secure-3PSIDTS"),
            "com.google.android.youtube"),
    )

    /** Sites whose sign-in page refuses a phone app's browser, so Grabbit signs in through their computer website. */
    val desktopSignIn = setOf("instagram")

    /**
     * Sites that can't be signed in to inside an app at all (Google refuses every app browser:
     * "This browser or app may not be secure"): the sign-in is imported from a cookies.txt file instead.
     */
    val fileSignIn = setOf("youtube")

    /** True when [now] holds a sign-in that wasn't there (or was different) when the sign-in screen opened. */
    fun isNewSignIn(site: Site, before: String?, now: String?): Boolean {
        val value = now?.let { NetscapeCookies.value(it, site.sessionCookie) } ?: return false
        return value != before?.let { NetscapeCookies.value(it, site.sessionCookie) }
    }

    private val hosts = mapOf(
        "instagram" to listOf("instagram.com", "instagr.am"),
        "reddit" to listOf("reddit.com", "redd.it"),
        "x" to listOf("x.com", "twitter.com", "t.co"),
        "facebook" to listOf("facebook.com", "fb.watch", "fb.com"),
        "tiktok" to listOf("tiktok.com"),
        "youtube" to listOf("youtube.com", "youtu.be"),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun forUrl(url: String): Site? {
        val host = Regex("""^https?://([^/?#:]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1)?.lowercase() ?: return null
        val id = hosts.entries.firstOrNull { (_, hs) -> hs.any { host == it || host.endsWith(".$it") } }?.key ?: return null
        return byId(id)
    }

    private val loginHints = listOf(
        "authentication is required", "log in", "login required", "login_required", "sign in", "--cookies",
        "registered users", "private video", "age-restricted", "confirm your age", "not a bot",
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
