package com.ilukezippo.grabbit.accounts

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.ilukezippo.grabbit.core.Sites
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SiteSessionsTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val reddit get() = Sites.byId("reddit")!!
    private val ig get() = Sites.byId("instagram")!!

    @Test fun oldInstagramLoginCarriesOver() {
        File(ctx.filesDir, "ig_cookie_header.txt").writeText("sessionid=abc; csrftoken=t")
        File(ctx.filesDir, "ig_cookies.txt").writeText("old")
        assertTrue(SiteSessions.isSignedIn(ctx, ig))
        assertFalse(File(ctx.filesDir, "ig_cookie_header.txt").exists())
        assertTrue(SiteSessions.cookieFile(ctx)!!.readText().contains(".instagram.com\tTRUE\t/\tTRUE"))
    }

    @Test fun combinedFileHasEverySignedInSiteAndSignOutKeepsTheOthers() {
        SiteSessions.save(ctx, ig, "sessionid=abc")
        SiteSessions.save(ctx, reddit, "reddit_session=xyz; loid=1")
        val txt = SiteSessions.cookieFile(ctx)!!.readText()
        assertTrue(txt.startsWith("# Netscape HTTP Cookie File\n"))
        assertTrue(txt.contains("\tsessionid\tabc"))
        assertTrue(txt.contains(".reddit.com\tTRUE\t/\tTRUE"))
        assertTrue(txt.contains("\treddit_session\txyz"))
        assertEquals(1, Regex("# Netscape").findAll(txt).count())

        SiteSessions.signOut(ctx, reddit)
        assertFalse(SiteSessions.isSignedIn(ctx, reddit))
        assertTrue(SiteSessions.isSignedIn(ctx, ig))
        assertFalse(SiteSessions.cookieFile(ctx)!!.readText().contains("reddit_session"))

        SiteSessions.signOut(ctx, ig)
        assertNull(SiteSessions.cookieFile(ctx))
    }

    @Test fun notSignedInWithoutTheSessionCookie() {
        SiteSessions.save(ctx, reddit, "loid=1; csv=2")
        assertFalse(SiteSessions.isSignedIn(ctx, reddit))
    }
}
