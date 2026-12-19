package com.ilukezippo.grabbit.engine

import com.ilukezippo.grabbit.core.LinkExtractor
import org.json.JSONObject

/** Image/video sources yt-dlp can't handle: X photo posts, direct file links, og:image/og:video pages. */
object Fallbacks {
    /** An X post's pictures and videos, from fxtwitter, or from X's own embed service if that fails. */
    fun twitter(url: String): MediaInfo? {
        val id = LinkExtractor.tweetId(url) ?: return null
        return runCatching { fxTwitter(url, id) }.getOrNull() ?: runCatching { syndication(url, id) }.getOrNull()
    }

    private fun fxTwitter(url: String, id: String): MediaInfo? {
        val tweet = JSONObject(Http.get("https://api.fxtwitter.com/status/$id")).optJSONObject("tweet") ?: return null
        val all = tweet.optJSONObject("media")?.optJSONArray("all") ?: return null
        val items = (0 until all.length()).map { all.getJSONObject(it) }.map {
            val type = it.optString("type")
            DirectItem(it.optString("url"), isVideo = type != "photo", thumb = it.optString("thumbnail_url").ifBlank { it.optString("url") })
        }.filter { it.url.isNotBlank() }
        if (items.isEmpty()) return null
        val author = tweet.optJSONObject("author")?.optString("screen_name")
        return MediaInfo(url, tweet.optString("text").take(80).ifBlank { "X post $id" }, items.first().thumb, 0, author, "X", emptyList(), false, items.size, items)
    }

    private fun syndication(url: String, id: String): MediaInfo? =
        XSyndication.parse(url, id, Http.get("https://cdn.syndication.twimg.com/tweet-result?id=$id&lang=en&token=4"))

    fun directFile(url: String): MediaInfo? {
        val ct = Http.contentType(url)?.lowercase() ?: return null
        val isImg = ct.startsWith("image/")
        val isVid = ct.startsWith("video/") || ct.startsWith("audio/")
        if (!isImg && !isVid) return null
        val name = url.substringBefore('?').substringAfterLast('/').ifBlank { "file" }
        return MediaInfo(url, name, if (isImg) url else null, 0, null, "Direct", emptyList(), false, 1, listOf(DirectItem(url, isVid, if (isImg) url else null)))
    }

    private val metaRegex = Regex("""<meta[^>]+(?:property|name)=["'](og:video:secure_url|og:video:url|og:video|og:image:secure_url|og:image|twitter:image)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val contentRegex = Regex("""content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val titleRegex = Regex("""<meta[^>]+property=["']og:title["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val typeRegex = Regex("""<meta[^>]+property=["']og:type["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun openGraph(url: String): MediaInfo? {
        val html = runCatching { Http.get(url) }.getOrNull() ?: return null
        return openGraph(url, html)
    }

    /**
     * The video or picture a web page offers through its og: tags. A video page (og:type video…)
     * that gives no video link returns null: its picture is only the video's cover, and offering
     * it as the download would be wrong.
     */
    fun openGraph(url: String, html: String): MediaInfo? {
        val found = linkedMapOf<String, Boolean>()
        metaRegex.findAll(html).forEach { m ->
            val content = contentRegex.find(m.value)?.groupValues?.get(1)?.replace("&amp;", "&") ?: return@forEach
            if (content.startsWith("http")) found.putIfAbsent(content, m.groupValues[1].contains("video", true))
        }
        if (found.isEmpty()) return null
        // og:video is often a player page (text/html, /embed/), not a file: only real media counts.
        val htmlPlayer = Regex("""<meta[^>]+property=["']og:video:type["'][^>]+content=["']text/html""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        val vids = found.filterValues { it }.keys.filter { isMediaUrl(it) || (!htmlPlayer && !isPlayerPage(it)) }
        val videoPage = typeRegex.find(html)?.groupValues?.get(1)?.startsWith("video", ignoreCase = true) == true
        if (videoPage && vids.isEmpty()) return null
        val items = if (vids.isNotEmpty()) listOf(DirectItem(vids.first(), true, found.filterValues { !it }.keys.firstOrNull()))
        else listOf(found.keys.first().let { DirectItem(it, false, it) })
        val title = titleRegex.find(html)?.groupValues?.get(1) ?: url.substringAfter("://").substringBefore('/')
        return MediaInfo(url, title.take(80), items.first().thumb, 0, null, "Web", emptyList(), false, 1, items)
    }

    private val mediaExt = Regex("""\.(mp4|m4v|mov|webm|mkv|m3u8|mpd|mp3|m4a)(\?|$)""", RegexOption.IGNORE_CASE)
    fun isMediaUrl(u: String) = mediaExt.containsMatchIn(u.substringBefore('#'))
    fun isPlayerPage(u: String) = Regex("""/(embed|player|v)/|youtube\.com|youtu\.be|vimeo\.com/video|dailymotion\.com/embed""", RegexOption.IGNORE_CASE).containsMatchIn(u)

    /** Sites yt-dlp knows well; if it fails there, the page preview is never the answer. */
    fun isBigVideoSite(url: String) = Regex("""^https?://([a-z0-9-]+\.)*(youtube\.com|youtu\.be|vimeo\.com|dailymotion\.com|twitch\.tv|tiktok\.com|soundcloud\.com)(/|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    fun isFacebook(url: String) = Regex("""^https?://([a-z0-9-]+\.)*(facebook\.com|fb\.watch|fb\.com)/""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /**
     * A Facebook post's pictures as Grabbit's signed-in browser shows them. Facebook gives signed-in
     * visitors no og: tags, so the post's big pictures are read from the page itself: Facebook's
     * picture server (fbcdn.net), post pictures only (t39.30808-6 / t1.6435-9), not profile pictures.
     */
    /** What the Facebook page showed last time (for emulator test copies' error messages). */
    @Volatile var fbNote = ""

    suspend fun openGraphInBrowser(ctx: android.content.Context, url: String): MediaInfo? {
        val js = "(function(){var s=[...document.images].filter(function(i){var u=i.currentSrc||i.src;" +
            "return /fbcdn\\.net/.test(u)&&!/t39\\.30808-1\\/|emoji|rsrc\\.php/.test(u)&&(i.naturalWidth>=300||i.width>=200)})" +
            ".sort(function(a,b){return b.naturalWidth*b.naturalHeight-a.naturalWidth*a.naturalHeight}).map(function(i){return i.currentSrc||i.src});" +
            "var og=document.querySelector('meta[property=\"og:image\"]');if(og&&!s.length)s=[og.content];" +
            "return s.length?JSON.stringify([...new Set(s)].slice(0,20)):'';})()"
        // Ready when pictures show, or 10 s after the page finished (then report what it showed).
        val diag = "JSON.stringify({u:location.href,t:document.title,n:document.images.length," +
            "i:[...document.images].slice(0,12).map(function(i){return (i.currentSrc||i.src).slice(0,90)+' '+i.naturalWidth+'x'+i.naturalHeight})})"
        val html = BrowserFetch.visit(ctx, url, "document.readyState==='complete'&&(($js)!==''||performance.now()>12000)", timeoutMs = 25_000,
            tailJs = "'\\n<!--GRABBIT-->'+($js||'[]')+'\\n<!--DIAG-->'+$diag")
        if (html == null) { fbNote = "page never finished"; return null }
        val list = org.json.JSONArray(html.substringAfter("<!--GRABBIT-->").substringBefore("<!--DIAG-->").trim())
        val pics = (0 until list.length()).map { list.getString(it) }.filterNot { FacebookLook.isPlaceholder(it) }
        fbNote = html.substringAfter("<!--DIAG-->", "").take(1200)
        if (pics.isEmpty()) return null
        val title = Regex("""<title>([^<]{1,120})</title>""").find(html)?.groupValues?.get(1)?.let { android.text.Html.fromHtml(it, 0).toString() }
            ?.takeIf { it.isNotBlank() && it != "Facebook" } ?: "Facebook photo"
        val items = pics.map { DirectItem(it, false, it) }
        return MediaInfo(url, title.take(80), items.first().thumb, 0, null, "Facebook", emptyList(), false, items.size, items)
    }
}


/** The pictures of an X post as the signed-in page shows them (for posts X's public services refuse). */
suspend fun Fallbacks.xInBrowser(ctx: android.content.Context, url: String): MediaInfo? {
    val id = LinkExtractor.tweetId(url) ?: return null
    val js = "(function(){var a=[...document.querySelectorAll('article')].find(x=>x.querySelector('a[href*=\"/status/$id\"]'))||document.querySelector('article');" +
        "if(!a)return '';var s=[...a.querySelectorAll('img[src*=\"pbs.twimg.com/media/\"]')].map(i=>i.src);return s.length?JSON.stringify(s):'';})()"
    val html = BrowserFetch.visit(ctx, url, "($js)!==''", timeoutMs = 20_000, tailJs = "'\\n<!--GRABBIT-->'+$js") ?: return null
    val list = org.json.JSONArray(html.substringAfter("<!--GRABBIT-->").trim())
    val items = (0 until list.length()).map { list.getString(it) }.distinct()
        .map { DirectItem(XSyndication.bigPhoto(XSyndication.cleanThumb(it)), false, it) }
    if (items.isEmpty()) return null
    return MediaInfo(url, "X post $id", items.first().thumb, 0, null, "X", emptyList(), false, items.size, items)
}

/** Facebook's own logo/placeholder pictures, which it shows instead of the post when it wants a sign-in. */
object FacebookLook {
    fun isPlaceholder(u: String) = u.contains("static.xx.fbcdn.net/rsrc.php") || u.contains("/images/fb_icon") || u.contains("facebook.com/images/")
}
