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
}
