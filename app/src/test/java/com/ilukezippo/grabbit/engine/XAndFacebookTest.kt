package com.ilukezippo.grabbit.engine

import com.ilukezippo.grabbit.core.RedditLink
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // org.json is Android's
class XAndFacebookTest {
    private fun fx(n: String) = javaClass.classLoader!!.getResource("x/$n.json")!!.readText()

    @Test fun photoPostGivesThePhotoNotTheProfilePicture() {
        val info = XSyndication.parse("https://x.com/TheEllenShow/status/440322224407314432", "440322224407314432", fx("synd_photo"))!!
        assertEquals(1, info.direct.size)
        assertFalse(info.direct[0].isVideo)
        assertEquals("https://pbs.twimg.com/media/BhxWutnCEAAtEQ6?format=jpg&name=orig", info.direct[0].url)
        assertFalse(info.direct[0].url.contains("profile_images"))
    }

    @Test fun videoPostGivesTheBestMp4() {
        val info = XSyndication.parse("https://x.com/captainamerica/status/719944021058060289", "719944021058060289", fx("synd_video"))!!
        assertTrue(info.direct.single().isVideo)
        assertTrue(info.direct.single().url.contains(".mp4"))
    }

    @Test fun facebookLinks() {
        assertTrue(Fallbacks.isFacebook("https://www.facebook.com/share/p/1AbC/"))
        assertTrue(Fallbacks.isFacebook("https://m.facebook.com/photo.php?fbid=1"))
        assertTrue(Fallbacks.isFacebook("https://fb.watch/abc/"))
        assertFalse(Fallbacks.isFacebook("https://notfacebook.com/x"))
    }

    @Test fun redditShareLinksFromProfilesToo() {
        assertTrue(RedditLink.parse("https://www.reddit.com/r/videos/s/tmCeHeLtVe") is RedditLink.Share)
        assertTrue(RedditLink.parse("https://www.reddit.com/u/someone/s/tmCeHeLtVe") is RedditLink.Share)
        assertTrue(RedditLink.parse("https://www.reddit.com/user/someone/s/tmCeHeLtVe") is RedditLink.Share)
        assertTrue(RedditLink.parse("https://reddit.com/s/tmCeHeLtVe") is RedditLink.Share)
        // Posts on a user's profile (where those share links lead)
        assertEquals("1y77nx4", RedditLink.idIn("https://www.reddit.com/user/No-Damage871/comments/1y77nx4/title/?share_id=x"))
        assertEquals(RedditLink.Post("1y77nx4"), RedditLink.parse("https://www.reddit.com/u/someone/comments/1y77nx4/"))
    }

    /** YouTube's page preview: a player page and a cover picture, never the video (saved 158 KB "videos"). */
    @Test fun youtubePlayerPageIsNotADownload() {
        val html = """<meta property="og:type" content="video.other"><meta property="og:image" content="https://i.ytimg.com/vi/abc/maxresdefault.jpg">
            <meta property="og:video:url" content="https://www.youtube.com/embed/abc"><meta property="og:video:type" content="text/html">"""
        assertNull(Fallbacks.openGraph("https://www.youtube.com/watch?v=abc", html))
        assertTrue(Fallbacks.isBigVideoSite("https://www.youtube.com/shorts/abc"))
        assertTrue(Fallbacks.isBigVideoSite("https://youtu.be/abc"))
        assertFalse(Fallbacks.isBigVideoSite("https://example.com/video"))
    }

    @Test fun realVideoFilesInPagePreviewsStillWork() {
        val html = """<meta property="og:type" content="video.other"><meta property="og:video" content="https://cdn.example.com/clip.mp4"><meta property="og:image" content="https://cdn.example.com/c.jpg">"""
        assertEquals("https://cdn.example.com/clip.mp4", Fallbacks.openGraph("https://example.com/v/1", html)!!.direct.single().url)
    }

    @Test fun youtubeBotCheckAsksForYoutubeSignIn() {
        val m = "ERROR: [youtube] jNQXAC9IVRw: Sign in to confirm you’re not a bot. This helps protect our community."
        assertTrue(com.ilukezippo.grabbit.core.Sites.isLoginError(m))
        assertEquals("youtube", com.ilukezippo.grabbit.core.Sites.forUrl("https://www.youtube.com/watch?v=jNQXAC9IVRw")?.id)
        assertEquals("youtube", com.ilukezippo.grabbit.core.Sites.forUrl("https://youtu.be/jNQXAC9IVRw")?.id)
    }
}

class YoutubePoTokenTest {
    @Test fun detectsYoutube() {
        assertTrue(YoutubePoToken.isYoutube("https://www.youtube.com/watch?v=abc"))
        assertTrue(YoutubePoToken.isYoutube("https://youtu.be/abc"))
        assertTrue(YoutubePoToken.isYoutube("https://m.youtube.com/shorts/abc"))
        assertFalse(YoutubePoToken.isYoutube("https://notyoutube.com/x"))
        assertFalse(YoutubePoToken.isYoutube("https://vimeo.com/1"))
    }
    @Test fun extractorArgsBindTokenToVisitorDataForBothContexts() {
        val a = YoutubePoToken.extractorArgs(YoutubePoToken.Token("TOK", "VD", 0))
        assertTrue(a.contains("player_client=web"))
        assertTrue(a.contains("visitor_data=VD"))
        assertTrue(a.contains("po_token=web.gvs+TOK,web.player+TOK"))
    }
    @Test fun botCheckMessages() {
        assertTrue(Engine.isYoutubeBotCheck("ERROR: [youtube] x: Sign in to confirm you're not a bot. This helps protect our community."))
        assertTrue(Engine.isYoutubeBotCheck("Please confirm you're not a bot"))
        assertFalse(Engine.isYoutubeBotCheck("HTTP Error 403: Forbidden"))
        assertFalse(Engine.isYoutubeBotCheck(null))
    }
}

class BrokenEngineTest {
    @Test fun recognisesDamagedEngine() {
        val m = "CANNOT LINK EXECUTABLE \"/data/app/~~x==/com.ilukezippo.grabbit-y==/lib/arm64/libpython.so\": library \"libandroid-support.so\" not found: needed by main executable"
        assertTrue(Engine.isBrokenEngine(m))
        assertFalse(Engine.isBrokenEngine("ERROR: [youtube] x: Sign in to confirm you're not a bot"))
        assertFalse(Engine.isBrokenEngine(null))
    }
}
