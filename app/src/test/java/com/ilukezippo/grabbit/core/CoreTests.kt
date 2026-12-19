package com.ilukezippo.grabbit.core

import org.junit.Assert.*
import org.junit.Test

class LinkExtractorTest {
    @Test fun extractsUrlFromSharedText() {
        assertEquals(
            "https://www.instagram.com/reel/Cx1AbC/?igsh=abc",
            LinkExtractor.extract("Check this out! https://www.instagram.com/reel/Cx1AbC/?igsh=abc")
        )
    }
    @Test fun stripsTrailingPunctuation() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ", LinkExtractor.extract("(see https://youtu.be/dQw4w9WgXcQ)."))
    }
    @Test fun returnsNullWithoutUrl() {
        assertNull(LinkExtractor.extract("no links here"))
    }
    @Test fun tweetId() {
        assertEquals("1790000000000000001", LinkExtractor.tweetId("https://x.com/user/status/1790000000000000001?s=20"))
        assertEquals("42", LinkExtractor.tweetId("https://twitter.com/a/status/42"))
        assertNull(LinkExtractor.tweetId("https://youtube.com/watch?v=1"))
    }
}

class FormatSelectorTest {
    @Test fun videoWithHeightMp4() {
        val args = FormatSelector.args(Choice.Video(720, VideoContainer.MP4))
        assertEquals("bv*[height<=720]+ba/b[height<=720]/bv*+ba/b", args[args.indexOf("-f") + 1])
        assertEquals("mp4", args[args.indexOf("--merge-output-format") + 1])
        assertEquals("mp4", args[args.indexOf("--remux-video") + 1])
        assertTrue(args.contains("-S"))
    }
    @Test fun bestVideoHasNoHeightFilter() {
        val args = FormatSelector.args(Choice.Video(null, VideoContainer.MKV))
        assertEquals("bv*+ba/b", args[args.indexOf("-f") + 1])
        assertEquals("mkv", args[args.indexOf("--merge-output-format") + 1])
    }
    @Test fun audioMp3() {
        val args = FormatSelector.args(Choice.Audio(AudioFormat.MP3))
        assertEquals(listOf("-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0"), args)
    }
    @Test fun heightsSortedDistinctPositive() {
        assertEquals(listOf(2160, 1080, 720, 360), FormatSelector.heights(listOf(360, 0, 1080, 720, 1080, 2160, -1)))
    }
}

class NetscapeCookiesTest {
    @Test fun convertsHeader() {
        val txt = NetscapeCookies.fromHeader(".instagram.com", "sessionid=abc%3A1; csrftoken=xyz", 2000000000L)
        val lines = txt.trim().lines()
        assertEquals("# Netscape HTTP Cookie File", lines[0])
        assertEquals(".instagram.com\tTRUE\t/\tTRUE\t2000000000\tsessionid\tabc%3A1", lines[1])
        assertEquals(".instagram.com\tTRUE\t/\tTRUE\t2000000000\tcsrftoken\txyz", lines[2])
    }
    @Test fun valueLookup() {
        assertEquals("xyz", NetscapeCookies.value("a=1; csrftoken=xyz", "csrftoken"))
        assertNull(NetscapeCookies.value("a=1", "sessionid"))
        assertNull(NetscapeCookies.value(null, "sessionid"))
    }
}

class InstagramIdsTest {
    @Test fun shortcodeMath() {
        assertEquals("1", InstagramIds.shortcodeToMediaId("B"))
        assertEquals("64", InstagramIds.shortcodeToMediaId("BA"))
        assertEquals("4095", InstagramIds.shortcodeToMediaId("__"))
    }
    @Test fun parsesPostsReelsStories() {
        assertEquals(IgTarget.Post("Cx1AbC"), InstagramIds.parse("https://www.instagram.com/p/Cx1AbC/?img_index=1"))
        assertEquals(IgTarget.Post("Cx1AbC"), InstagramIds.parse("https://instagram.com/reel/Cx1AbC"))
        assertEquals(IgTarget.Post("Cx1AbC"), InstagramIds.parse("https://www.instagram.com/someone/p/Cx1AbC/"))
        assertEquals(IgTarget.Story("nasa", "3456"), InstagramIds.parse("https://www.instagram.com/stories/nasa/3456/?utm=1"))
        assertEquals(IgTarget.Story("nasa", null), InstagramIds.parse("https://www.instagram.com/stories/nasa/"))
        assertNull(InstagramIds.parse("https://www.youtube.com/watch?v=1"))
    }
}

class FileNamesTest {
    @Test fun templateUsesTheShownTitle() {
        assertEquals("That small heart attack [%(id)s].%(ext)s", FileNames.ytDlpTemplate("That small heart attack."))
        assertEquals("100%% real [%(id)s].%(ext)s", FileNames.ytDlpTemplate("100% real"))
        assertEquals("%(title).70B [%(id)s].%(ext)s", FileNames.ytDlpTemplate(null))
        assertEquals("%(title).70B [%(id)s].%(ext)s", FileNames.ytDlpTemplate("  "))
        assertFalse(FileNames.ytDlpTemplate("a/b:c").substringBefore(" [").contains("/"))
    }

    @Test fun sanitizes() {
        assertEquals("a_b_c_ d", FileNames.sanitize("a/b:c?  d"))
        assertEquals("مرحبا بالعالم", FileNames.sanitize("مرحبا بالعالم"))
        assertEquals("grabbit", FileNames.sanitize("  "))
        assertEquals(80, FileNames.sanitize("x".repeat(200)).length)
    }
}

class VersionsTest {
    @Test fun comparesVersions() {
        assertTrue(Versions.isNewer("v1.0.2", "1.0.1"))
        assertTrue(Versions.isNewer("1.1", "1.0.9"))
        assertTrue(Versions.isNewer("2.0.0", "1.9.9"))
        assertFalse(Versions.isNewer("v1.0.1", "1.0.1"))
        assertFalse(Versions.isNewer("1.0.0", "1.0.1"))
        assertFalse(Versions.isNewer("1.0", "1.0.0"))
        assertFalse(Versions.isNewer("garbage", "1.0.1"))
    }
    @Test fun testBuilds() {
        assertTrue(Versions.isNewer("v1.2", "1.2-test4"))      // the release is newer than its tests
        assertTrue(Versions.isNewer("1.2-test5", "1.2-test4"))
        assertFalse(Versions.isNewer("v1.1", "1.2-test4"))     // testers aren't offered the older release
        assertFalse(Versions.isNewer("1.2-test4", "1.2"))
        assertTrue(Versions.isNewer("1.2-test1", "1.1"))
        assertEquals("1.2 test 4", Versions.display("1.2-test4"))
        assertEquals("1.1", Versions.display("1.1"))
    }
    @Test fun picksApkForAbi() {
        val names = listOf("Grabbit-1.0.2-armv7.apk", "Grabbit-1.0.2-arm64.apk", "source.zip")
        assertEquals("Grabbit-1.0.2-arm64.apk", Versions.pickApk(names, "arm64-v8a"))
        assertEquals("Grabbit-1.0.2-armv7.apk", Versions.pickApk(names, "armeabi-v7a"))
        assertEquals("only.apk", Versions.pickApk(listOf("only.apk"), "armeabi-v7a"))
        assertNull(Versions.pickApk(listOf("notes.txt"), "arm64-v8a"))
    }
}

class DefaultChoiceTest {
    private val hs = listOf(2160, 1080, 720, 360)
    @Test fun picksSavedHeightOrNextLower() {
        assertEquals(Choice.Video(1080, VideoContainer.MP4), DefaultChoice.pick(false, 1080, VideoContainer.MP4, AudioFormat.MP3, hs))
        assertEquals(Choice.Video(720, VideoContainer.MKV), DefaultChoice.pick(false, 900, VideoContainer.MKV, AudioFormat.MP3, hs))
        assertEquals(Choice.Video(360, VideoContainer.MP4), DefaultChoice.pick(false, 240, VideoContainer.MP4, AudioFormat.MP3, hs))
    }
    @Test fun bestWhenZeroOrUnknownHeights() {
        assertEquals(Choice.Video(null, VideoContainer.MP4), DefaultChoice.pick(false, 0, VideoContainer.MP4, AudioFormat.MP3, hs))
        assertEquals(Choice.Video(null, VideoContainer.WEBM), DefaultChoice.pick(false, 1080, VideoContainer.WEBM, AudioFormat.MP3, emptyList()))
    }
    @Test fun audioMode() {
        assertEquals(Choice.Audio(AudioFormat.OPUS), DefaultChoice.pick(true, 1080, VideoContainer.MP4, AudioFormat.OPUS, hs))
    }
    @Test fun labels() {
        assertEquals("1080p MP4", DefaultChoice.label(Choice.Video(1080, VideoContainer.MP4)))
        assertEquals("4K MKV", DefaultChoice.label(Choice.Video(2160, VideoContainer.MKV)))
        assertEquals("Best MP4", DefaultChoice.label(Choice.Video(null, VideoContainer.MP4)))
        assertEquals("MP3", DefaultChoice.label(Choice.Audio(AudioFormat.MP3)))
    }
}

class SinglePagePdfTest {
    @Test fun writesAValidLookingPdf() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
        val pdf = String(SinglePagePdf.withJpeg(jpeg, 640, 480), Charsets.ISO_8859_1)
        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue(pdf.contains("/MediaBox [0 0 640 480]"))
        assertTrue(pdf.contains("/Filter /DCTDecode /Length 7"))
        assertTrue(pdf.trimEnd().endsWith("%%EOF"))
        // every xref offset must point at "N 0 obj"
        val xref = pdf.substring(pdf.indexOf("xref\n"))
        val offsets = Regex("""(\d{10}) 00000 n""").findAll(xref).map { it.groupValues[1].toInt() }.toList()
        assertEquals(5, offsets.size)
        offsets.forEachIndexed { i, off -> assertTrue(pdf.startsWith("${i + 1} 0 obj", off)) }
        val start = Regex("""startxref\n(\d+)""").find(pdf)!!.groupValues[1].toInt()
        assertTrue(pdf.startsWith("xref", start))
    }
}

class SpeedArgsTest {
    @Test fun fastUsesAria2ForPlainFilesAndParallelFragments() {
        val a = SpeedArgs.args(fast = true, aria2Ready = true, live = false)
        assertEquals("8", a[a.indexOf("-N") + 1])
        assertTrue(a.containsAll(listOf("--downloader", "dash,m3u8:native", "libaria2c.so")))
        assertTrue(a.any { it.startsWith("aria2c:") && "-x 8" in it && "-s 8" in it })
    }
    @Test fun fastWithoutAria2StillSplitsFragments() {
        val a = SpeedArgs.args(fast = true, aria2Ready = false, live = false)
        assertEquals(listOf("-N", "8", "--http-chunk-size", "10M"), a)
    }
    @Test fun offOrLiveAddsNothing() {
        assertTrue(SpeedArgs.args(fast = false, aria2Ready = true, live = false).isEmpty())
        assertTrue(SpeedArgs.args(fast = true, aria2Ready = true, live = true).isEmpty())
    }
}

class RedditTest {
    private fun fixture(n: String) = javaClass.classLoader!!.getResource("reddit/$n.json")!!.readText()

    @Test fun recognisesRedditLinks() {
        assertEquals(RedditLink.Post("1yf9hp8"), RedditLink.parse("https://www.reddit.com/r/aww/comments/1yf9hp8/cat_learns/"))
        assertEquals(RedditLink.Post("1yf9hp8"), RedditLink.parse("https://old.reddit.com/comments/1yf9hp8"))
        assertEquals(RedditLink.Post("1yf9hp8"), RedditLink.parse("https://redd.it/1yf9hp8"))
        assertEquals(RedditLink.Post("1yf9hp8"), RedditLink.parse("https://www.reddit.com/r/aww/comments/1yf9hp8/comment/kx9/?utm_source=share"))
        assertEquals(RedditLink.Share("https://www.reddit.com/r/aww/s/AbC123xyz"), RedditLink.parse("https://www.reddit.com/r/aww/s/AbC123xyz"))
        assertEquals(RedditLink.Share("https://v.redd.it/abc123"), RedditLink.parse("https://v.redd.it/abc123"))
        assertNull(RedditLink.parse("https://www.youtube.com/watch?v=1"))
        assertNull(RedditLink.parse("https://www.reddit.com/r/aww/"))
    }

    @Test fun videoPostUsesHlsWithSound() {
        val m = RedditPost.parse(fixture("video")) as RedditMedia.Video
        assertEquals("https://v.redd.it/abc123/HLSPlaylist.m3u8?a=1&f=sd", m.streamUrl)
        assertEquals("Cat learns to open the fridge", m.title)
        assertEquals(31, m.durationSec)
        assertEquals("https://preview.redd.it/big.jpg", m.thumbnail)
    }

    @Test fun galleryKeepsOrderAndAnimatedAsVideo() {
        val m = RedditPost.parse(fixture("gallery")) as RedditMedia.Files
        assertEquals(listOf("https://i.redd.it/m2.png", "https://i.redd.it/m1.jpg", "https://i.redd.it/m3.gif?format=mp4"), m.items.map { it.url })
        assertEquals(listOf(false, false, true), m.items.map { it.isVideo })
    }

    @Test fun singleImage() {
        val m = RedditPost.parse(fixture("image")) as RedditMedia.Files
        assertEquals(listOf("https://i.redd.it/sunset.jpeg"), m.items.map { it.url })
    }

    @Test fun crosspostFollowsTheOriginal() {
        assertEquals("https://v.redd.it/abc123/HLSPlaylist.m3u8?a=1&f=sd", (RedditPost.parse(fixture("cross")) as RedditMedia.Video).streamUrl)
    }

    @Test fun linkPostPointsElsewhere() {
        assertEquals(RedditMedia.External("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), RedditPost.parse(fixture("link")))
    }

    @Test fun textPostHasNothing() {
        assertEquals(RedditMedia.Nothing, RedditPost.parse(fixture("text")))
    }
}

class SitesTest {
    @Test fun findsSiteForLinks() {
        assertEquals("reddit", Sites.forUrl("https://www.reddit.com/r/aww/comments/x/")?.id)
        assertEquals("reddit", Sites.forUrl("https://v.redd.it/abc")?.id)
        assertEquals("x", Sites.forUrl("https://twitter.com/a/status/1")?.id)
        assertEquals("x", Sites.forUrl("https://x.com/a/status/1")?.id)
        assertEquals("instagram", Sites.forUrl("https://www.instagram.com/p/x/")?.id)
        assertEquals("facebook", Sites.forUrl("https://fb.watch/abc/")?.id)
        assertEquals("facebook", Sites.forUrl("https://m.facebook.com/watch?v=1")?.id)
        assertEquals("tiktok", Sites.forUrl("https://vm.tiktok.com/ZS123/")?.id)
        assertEquals("youtube", Sites.forUrl("https://www.youtube.com/watch?v=1")?.id)
        assertNull(Sites.forUrl("https://notreddit.com/x"))
    }

    @Test fun spotsLoginErrors() {
        assertTrue(Sites.isLoginError("ERROR: [Reddit] 1yf9hp8: Account authentication is required. Use --cookies-from-browser or --cookies for the authentication."))
        assertTrue(Sites.isLoginError("[instagram:story] x: You need to log in to access this content"))
        assertTrue(Sites.isLoginError("This video is only available for registered users"))
        assertTrue(Sites.isLoginError("Sign in to confirm your age"))
        assertFalse(Sites.isLoginError("HTTP Error 404: Not Found"))
        assertFalse(Sites.isLoginError("Unsupported URL: https://example.com"))
    }

    @Test fun cookieFileCoversEverySiteDomain() {
        val x = Sites.byId("x")!!
        val txt = Sites.netscape(x, "auth_token=abc; ct0=def", 2000000000L)
        assertTrue(txt.contains(".x.com\tTRUE\t/\tTRUE\t2000000000\tauth_token\tabc"))
        assertTrue(txt.contains(".twitter.com\tTRUE\t/\tTRUE\t2000000000\tct0\tdef"))
        assertFalse(txt.contains("# Netscape")) // header is added once for the whole file
    }
}

class RedditPageTest {
    private fun page(n: String) = javaClass.classLoader!!.getResource("reddit/$n.html")!!.readText()

    @Test fun videoFromThePlayer() {
        val m = RedditPage.parse(page("page_video")) as RedditMedia.Video
        assertEquals("https://v.redd.it/abc123/HLSPlaylist.m3u8?a=1767&v=1&f=sd", m.streamUrl)
        assertEquals("Cat learns to open the fridge", m.title)
        assertEquals("catfan", m.author)
        assertEquals("https://external-preview.redd.it/poster.jpg?auto=webp&s=1", m.thumbnail)
    }

    @Test fun videoWithoutPlayerBuildsThePlaylistLink() {
        val m = RedditPage.parse(page("page_video_nosrc")) as RedditMedia.Video
        assertEquals("https://v.redd.it/zzz999/HLSPlaylist.m3u8", m.streamUrl)
        assertEquals("Clip & more", m.title)
    }

    @Test fun galleryGetsOriginalsOncePerPicture() {
        val m = RedditPage.parse(page("page_gallery")) as RedditMedia.Files
        assertEquals(listOf("https://i.redd.it/m2.png", "https://i.redd.it/m1.jpg", "https://i.redd.it/m3.gif?format=mp4"), m.items.map { it.url })
        assertEquals(listOf(false, false, true), m.items.map { it.isVideo })
    }

    @Test fun galleryOriginalsDropTheTitlePartAndKeepTheLargestPreviewAsBackup() {
        val m = RedditPage.parse(page("page_gallery_slug")) as RedditMedia.Files
        assertEquals(listOf("https://i.redd.it/k3j9x2abcd1e1.png", "https://i.redd.it/p9q8r7stuv2e1.jpg"), m.items.map { it.url })
        assertEquals(listOf("https://preview.redd.it/all-my-xbox-ports-v0-k3j9x2abcd1e1.png?width=1080&format=png&auto=webp&s=s1080"), m.items[0].fallbacks)
        assertEquals(listOf("https://preview.redd.it/all-my-xbox-ports-v0-p9q8r7stuv2e1.jpg?width=640&format=pjpg&auto=webp&s=bbb"), m.items[1].fallbacks)
    }

    @Test fun singleImageAndLinkPosts() {
        assertEquals(listOf("https://i.redd.it/sunset.jpeg"), (RedditPage.parse(page("page_image")) as RedditMedia.Files).items.map { it.url })
        assertEquals(RedditMedia.External("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), RedditPage.parse(page("page_link")))
    }

    @Test fun blockedPageIsNull() {
        assertNull(RedditPage.parse(page("page_blocked")))
    }
}

class NextTestBuildTest {
    @Test fun firstTestOfTheNextVersionIsNewerThanTheRelease() {
        assertTrue(Versions.isNewer("1.3-test1", "1.2"))
        assertTrue(Versions.isNewer("1.3", "1.3-test1"))
        assertFalse(Versions.isNewer("1.2", "1.3-test1"))
    }
}

class InstagramPageTest {
    private fun page(n: String) = javaClass.classLoader!!.getResource("instagram/$n.html")!!.readText()

    @Test fun postPageGivesTheSameItemsAsTheApi() {
        val items = InstagramPage.webInfoItems(page("page_post"))!!
        assertEquals(1, items.length())
        val m = items.getJSONObject(0)
        assertEquals("porter", m.getJSONObject("user").getString("username"))
        assertEquals("https://scontent.cdninstagram.com/o1/v/t16/video.mp4?efg=a&oh=b",
            m.getJSONArray("video_versions").getJSONObject(0).getString("url"))
    }

    @Test fun carouselPageWithTrickyStrings() {
        val items = InstagramPage.webInfoItems(page("page_carousel"))!!
        assertEquals(2, items.getJSONObject(0).getJSONArray("carousel_media").length())
    }

    @Test fun loginPageHasNoItems() {
        assertNull(InstagramPage.webInfoItems(page("page_login")))
        assertTrue(InstagramPage.embed(page("page_login")).isEmpty())
    }

    @Test fun embedVideo() {
        val e = InstagramPage.embed(page("embed_video"))
        assertEquals(listOf(IgFile("https://scontent.cdninstagram.com/v/emb.mp4?a=1&b=2", true, "https://scontent.cdninstagram.com/v/emb.jpg")), e)
        assertEquals("porter", InstagramPage.embedOwner(page("embed_video")))
    }

    @Test fun embedCarouselKeepsEveryPart() {
        val e = InstagramPage.embed(page("embed_sidecar"))
        assertEquals(listOf("https://x.cdninstagram.com/a.jpg", "https://x.cdninstagram.com/b.mp4"), e.map { it.url })
        assertEquals(listOf(false, true), e.map { it.isVideo })
    }

    @Test fun embedWithOnlyAPictureGivesNothing() {
        // A bare picture on the embed page may be a video's cover: never save it as the post.
        assertTrue(InstagramPage.embed(page("embed_image_only")).isEmpty())
    }
}

class InstagramGraphqlTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource("instagram/$n")!!.readText()

    @Test fun signedOutVideoAnswer() {
        val p = InstagramPage.graphql(res("graphql_video.json"))!!
        assertEquals(listOf(IgFile("https://scontent.cdninstagram.com/v/gq.mp4?a=1", true, "https://scontent.cdninstagram.com/v/gq.jpg")), p.files)
        assertEquals("porter", p.owner)
        assertEquals("Fridge tour", p.caption)
        assertEquals(21, p.duration)
    }

    @Test fun signedOutCarouselAnswer() {
        val p = InstagramPage.graphql(res("graphql_sidecar.json"))!!
        assertEquals(listOf("https://x/a.jpg", "https://x/b.mp4"), p.files.map { it.url })
        assertEquals("shop", p.owner)
        assertNull(p.caption)
    }

    @Test fun privateOrMissingPostGivesNothing() {
        assertNull(InstagramPage.graphql(res("graphql_null.json")))
        assertNull(InstagramPage.graphql("<html>login</html>"))
    }

    @Test fun tokenFromThePage() {
        assertEquals("AVq3_Xy-9zZ", InstagramPage.lsd(res("lsd_page.html")))
        assertEquals("Ab12_cd-EF", InstagramPage.lsd(res("lsd_page2.html")))
        assertNull(InstagramPage.lsd("<html></html>"))
    }
}

class InstagramCapturedTest {
    private fun page(n: String) = javaClass.classLoader!!.getResource("instagram/$n.html")!!.readText()

    @Test fun answerCaughtFromInstagramsOwnWebApp() {
        val items = InstagramPage.webInfoItems(page("page_captured"))!!
        assertEquals("mshy.4", items.getJSONObject(0).getJSONObject("user").getString("username"))
    }

    @Test fun shortHintOfAnUnexpectedAnswer() {
        assertEquals("<html> Page not found", InstagramPage.hint("<!DOCTYPE html><html><head><title>Page not found</title>"))
        assertEquals("for (;;);{\"error\":1}", InstagramPage.hint("for (;;);{\"error\":1}"))
    }
}

/** Real signed-out Instagram post pages (trimmed to the script that holds the post). */
class InstagramSignedOutPageTest {
    private fun page(n: String) = javaClass.classLoader!!.getResource("instagram/$n.html")!!.readText()

    @Test fun videoPostHasItsVideo() {
        val m = InstagramPage.signedOutItem(page("ig_video_CoLINANJtMV"), "CoLINANJtMV")!!
        assertEquals("nasa", m.getJSONObject("user").getString("username"))
        assertTrue(m.getJSONArray("video_versions").getJSONObject(0).getString("url").startsWith("https://"))
        assertTrue(".mp4" in m.getJSONArray("video_versions").getJSONObject(0).getString("url"))
    }

    @Test fun photoPostHasItsPicture() {
        val m = InstagramPage.signedOutItem(page("ig_photo_CUgPAtcvN0m"), "CUgPAtcvN0m")!!
        assertEquals("astrophysics_", m.getJSONObject("user").getString("username"))
        assertFalse(m.has("video_versions") && m.optJSONArray("video_versions")?.length() ?: 0 > 0)
        assertTrue(m.getJSONObject("image_versions2").getJSONArray("candidates").length() > 0)
    }

    @Test fun carouselPostHasEveryPart() {
        val m = InstagramPage.signedOutItem(page("ig_carousel_CUKrhxINjpu"), "CUKrhxINjpu")!!
        assertEquals("iss", m.getJSONObject("user").getString("username"))
        assertEquals(4, m.getJSONArray("carousel_media").length())
    }

    @Test fun otherPostsOrLoginPagesGiveNothing() {
        assertNull(InstagramPage.signedOutItem(page("ig_video_CoLINANJtMV"), "CUgPAtcvN0m"))
        assertNull(InstagramPage.signedOutItem(page("page_login"), "CoLINANJtMV"))
    }
}

class OpenGraphFallbackTest {
    @Test fun videoPageWithOnlyACoverPictureGivesNothing() {
        val html = """<meta property="og:type" content="video.other"><meta property="og:title" content="Big Buck Bunny"><meta property="og:image" content="https://i.ytimg.com/vi/x/maxresdefault.jpg">"""
        assertNull(com.ilukezippo.grabbit.engine.Fallbacks.openGraph("https://www.youtube.com/watch?v=x", html))
    }

    @Test fun videoPageWithAVideoLinkGivesTheVideo() {
        val html = """<meta property="og:type" content="video.other"><meta property="og:video" content="https://cdn.example.com/v.mp4"><meta property="og:image" content="https://cdn.example.com/c.jpg">"""
        val m = com.ilukezippo.grabbit.engine.Fallbacks.openGraph("https://example.com/v", html)!!
        assertEquals("https://cdn.example.com/v.mp4", m.direct.first().url)
        assertTrue(m.direct.first().isVideo)
    }

    @Test fun picturePageGivesThePicture() {
        val html = """<meta property="og:type" content="article"><meta property="og:image" content="https://cdn.example.com/p.jpg">"""
        val m = com.ilukezippo.grabbit.engine.Fallbacks.openGraph("https://example.com/a", html)!!
        assertEquals("https://cdn.example.com/p.jpg", m.direct.first().url)
    }
}

class EnginePolicyTest {
    private val day = 24L * 3600 * 1000
    @Test fun freshInstallUpdatesAtOnceThenEveryFewDays() {
        assertTrue(EnginePolicy.due(0, 10 * day))
        assertFalse(EnginePolicy.due(10 * day, 11 * day))
        assertTrue(EnginePolicy.due(10 * day, 13 * day))
    }

    @Test fun aRefusedDownloadUpdatesAndRetriesOnce() {
        val err = "ERROR: [download] unable to download video data: HTTP Error 403: Forbidden"
        assertTrue(EnginePolicy.retryAfterUpdate(err, 0, 10 * day))
        assertTrue(EnginePolicy.retryAfterUpdate(err, 9 * day, 10 * day))
        assertFalse("just updated: don't loop", EnginePolicy.retryAfterUpdate(err, 10 * day - 60_000, 10 * day))
        assertFalse(EnginePolicy.retryAfterUpdate("ERROR: Unsupported URL", 0, 10 * day))
        assertFalse(EnginePolicy.retryAfterUpdate(null, 0, 10 * day))
    }
}

class ProgressLineTest {
    @Test fun readsFastAndNormalProgress() {
        assertEquals(28f, ProgressLine.percent("[#2089b0 1.2MiB/4.2MiB(28%) CN:8 DL:3.1MiB ETA:1s]"))
        assertEquals(100f, ProgressLine.percent("[#a1 9.7MiB/9.7MiB(100%) CN:1 DL:12MiB]"))
        assertEquals(45.3f, ProgressLine.percent("[download]  45.3% of 9.73MiB at 12.8MiB/s ETA 00:00"))
        assertNull(ProgressLine.percent("[Merger] Merging formats into \"x.mp4\""))
        assertNull(ProgressLine.percent("[youtube] aqz-KE-bpKQ: Downloading webpage"))
    }
}

/** Real TikTok pages (trimmed to the api-data script). */
class TikTokPageTest {
    private fun page(n: String) = javaClass.classLoader!!.getResource("tiktok/$n.html")!!.readText()

    @Test fun videoPageGivesItsVideo() {
        val v = TikTokPage.parse(page("tt_video"))!!
        assertEquals("hankgreen1", v.author)
        assertEquals(21, v.duration)
        assertTrue(v.playUrl.startsWith("https://") && "tiktok" in v.playUrl)
    }

    @Test fun removedVideoGivesNothing() {
        assertNull(TikTokPage.parse(page("tt_gone")))
        assertNull(TikTokPage.parse("<html>challenge</html>"))
    }
}

class FfmpegErrorTextTest {
    @Test fun installPathIsShortened() {
        val raw = "CANNOT LINK EXECUTABLE \"/data/app/~~g_d6MPSG3wD0mXj31RNhBA==/com.ilukezippo.grabbit-N6r0vWDza_rXFd6iuY2Xyw==/lib/x86_64/libffmpeg.so\": library \"libfoo.so\" not found"
        assertEquals("CANNOT LINK EXECUTABLE ffmpeg: library \"libfoo.so\" not found", com.ilukezippo.grabbit.engine.FFmpegRunner.readable(raw))
    }
}

class PageSizeFixTest {
    @Test fun picksTheInstalledAbi() {
        assertEquals("arm64-v8a", PageSizeFix.assetAbi("/data/app/~~x==/com.ilukezippo.grabbit-y==/lib/arm64"))
        assertEquals("x86_64", PageSizeFix.assetAbi("/data/app/~~x==/com.ilukezippo.grabbit-y==/lib/x86_64/"))
        assertNull(PageSizeFix.assetAbi("/data/app/~~x==/com.ilukezippo.grabbit-y==/lib/arm"))
    }

    @Test fun everyLibraryIsShippedFor16KbPages() {
        for (abi in listOf("arm64-v8a", "x86_64")) for (name in PageSizeFix.LIBS) {
            val f = java.io.File("src/main/assets/webp16/$abi/$name")
            assertTrue("$abi/$name missing", f.isFile)
            // ELF program headers: every LOAD segment must be aligned to at least 16 KB.
            val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val phoff = b.getLong(0x20).toInt(); val phentsize = b.getShort(0x36).toInt(); val phnum = b.getShort(0x38).toInt()
            for (i in 0 until phnum) {
                val o = phoff + i * phentsize
                if (b.getInt(o) == 1) assertTrue("$abi/$name LOAD align", b.getLong(o + 0x30) >= 16384)
            }
        }
    }
}

class ChromeLookTest {
    @Test fun webViewBecomesChrome() {
        val wv = "Mozilla/5.0 (Linux; Android 16; SM-S928B Build/BP2A.250605.031.A3; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/143.0.7499.34 Mobile Safari/537.36"
        assertEquals("Mozilla/5.0 (Linux; Android 16; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.7499.34 Mobile Safari/537.36", ChromeLook.userAgent(wv))
    }
    @Test fun desktopKeepsTheChromeVersion() {
        assertEquals("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36",
            ChromeLook.desktop("Mozilla/5.0 (Linux; Android 16; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.7499.34 Mobile Safari/537.36"))
    }
    @Test fun chromeStaysChrome() {
        val c = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36"
        assertEquals(c, ChromeLook.userAgent(c))
    }
}

class CookieImportTest {
    @Test fun readsYoutubeCookiesFromAnExport() {
        val txt = "# Netscape HTTP Cookie File\n" +
            ".youtube.com\tTRUE\t/\tTRUE\t1800000000\tLOGIN_INFO\tAFmmF2s\n" +
            "#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t1800000000\t__Secure-3PSID\tg.a000\n" +
            ".google.com\tTRUE\t/\tTRUE\t1800000000\tSID\tother\n"
        val h = CookieImport.header(txt, ".youtube.com")!!
        assertEquals("LOGIN_INFO=AFmmF2s; __Secure-3PSID=g.a000", h)
        assertEquals("AFmmF2s", NetscapeCookies.value(h, "LOGIN_INFO"))
        assertNull(CookieImport.header(txt, ".tiktok.com"))
    }
}
