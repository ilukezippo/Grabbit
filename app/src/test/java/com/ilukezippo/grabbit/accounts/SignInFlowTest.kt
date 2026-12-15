package com.ilukezippo.grabbit.accounts

import android.webkit.CookieManager
import android.webkit.WebView
import com.ilukezippo.grabbit.core.Sites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class SignInFlowTest {
    private val ig = Sites.byId("instagram")!!

    @Test fun signOutKeepsTheCookiesThatRecogniseThePhone() {
        for (s in Sites.all) for (device in listOf("mid", "ig_did", "datr", "csrftoken", "ig_nrcb"))
            assertFalse("${s.id} must keep $device", device in s.authCookies)
        assertTrue("sessionid" in ig.authCookies)
        for (s in Sites.all) assertTrue(s.sessionCookie in s.authCookies)
    }

    @Test fun onlyANewSignInCounts() {
        assertFalse(Sites.isNewSignIn(ig, null, "mid=a; csrftoken=b"))                 // not signed in yet
        assertFalse(Sites.isNewSignIn(ig, "sessionid=OLD; mid=a", "sessionid=OLD; mid=a")) // old, dead sign-in
        assertTrue(Sites.isNewSignIn(ig, "sessionid=OLD; mid=a", "sessionid=NEW; mid=a"))  // signed in again
        assertTrue(Sites.isNewSignIn(ig, null, "mid=a; sessionid=NEW"))                // first sign-in
        assertTrue(Sites.isNewSignIn(ig, "mid=a", "mid=a; sessionid=NEW"))
    }

    private fun webOf(a: SiteLoginActivity): WebView {
        fun find(v: android.view.View): WebView? = when (v) {
            is WebView -> v
            is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        return find(a.window.decorView)!!
    }

    @Test fun signInScreenIsAPhoneBrowserThatStartsAtTheLoginPage() {
        val a = Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(RuntimeEnvironment.getApplication(), "instagram")).setup().get()
        val web = webOf(a)
        assertFalse("must not pretend to be a computer", "Windows NT" in web.settings.userAgentString)
        assertFalse("; wv" in web.settings.userAgentString)
        assertEquals("https://www.instagram.com/accounts/login/", shadowOf(web).lastLoadedUrl)
    }

    @Test fun oldDeadSignInDoesNotCloseTheScreenButANewOneDoes() {
        val cm = CookieManager.getInstance()
        cm.setCookie("https://www.instagram.com", "sessionid=OLD")
        cm.setCookie("https://www.instagram.com", "mid=phone1")
        val a = Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(RuntimeEnvironment.getApplication(), "instagram")).setup().get()
        val web = webOf(a)
        val client = shadowOf(web).webViewClient
        client.onPageFinished(web, "https://www.instagram.com/accounts/login/")
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        assertFalse("an old sign-in must not close the screen", a.isFinishing)
        // The device cookie was not removed when the screen opened.
        assertTrue("mid=phone1" in (cm.getCookie("https://www.instagram.com") ?: ""))

        cm.setCookie("https://www.instagram.com", "sessionid=NEW")
        client.onPageFinished(web, "https://www.instagram.com/")
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue("a new sign-in closes the screen", a.isFinishing)
        assertNotNull(SiteSessions.header(RuntimeEnvironment.getApplication(), Sites.byId("instagram")!!))
    }
}
