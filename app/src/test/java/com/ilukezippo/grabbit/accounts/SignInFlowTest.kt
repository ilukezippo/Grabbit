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
        val a = Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(RuntimeEnvironment.getApplication(), "reddit")).setup().get()
        val web = webOf(a)
        assertFalse("must not pretend to be a computer", "Windows NT" in web.settings.userAgentString)
        assertFalse("; wv" in web.settings.userAgentString)
        assertEquals("https://www.reddit.com/login/", shadowOf(web).lastLoadedUrl)
    }

    /** Instagram's phone site sends app browsers to the Instagram app; its computer site signs in. */
    @Test fun instagramSignsInThroughItsComputerWebsite() {
        val a = Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(RuntimeEnvironment.getApplication(), "instagram")).setup().get()
        val web = webOf(a)
        assertTrue("Windows NT" in web.settings.userAgentString)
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

@RunWith(RobolectricTestRunner::class)
class SignInAppLinkTest {
    // The link Instagram's "Open Instagram" button uses (shortened), with its fallback web address.
    private val link = "intent://instagram.com/_n/mainfeed?ig_mid=E7A4&utm_source=instagramweb#Intent;package=com.instagram.android;scheme=https;" +
        "S.browser_fallback_url=https%3A%2F%2Fwww.instagram.com%2F%3Fig_mid%3DE7A4;end"

    private fun open(): Pair<SiteLoginActivity, WebView> {
        val a = Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(RuntimeEnvironment.getApplication(), "instagram")).setup().get()
        fun find(v: android.view.View): WebView? = when (v) {
            is WebView -> v
            is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        return a to find(a.window.decorView)!!
    }

    private fun tap(web: WebView, url: String): Boolean {
        val req = object : android.webkit.WebResourceRequest {
            override fun getUrl() = android.net.Uri.parse(url)
            override fun isForMainFrame() = true
            override fun isRedirect() = false
            override fun hasGesture() = true
            override fun getMethod() = "GET"
            override fun getRequestHeaders() = emptyMap<String, String>()
        }
        return shadowOf(web).webViewClient.shouldOverrideUrlLoading(web, req)
    }

    @Test fun openInstagramOpensTheInstagramAppOnly() {
        val pm = shadowOf(RuntimeEnvironment.getApplication().packageManager)
        pm.installPackage(android.content.pm.PackageInfo().apply { packageName = "com.instagram.android" })
        val launch = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage("com.instagram.android")
        pm.addResolveInfoForIntent(launch, android.content.pm.ResolveInfo().apply {
            activityInfo = android.content.pm.ActivityInfo().apply { packageName = "com.instagram.android"; name = "Main" } })
        val (a, web) = open()
        assertTrue(tap(web, link))
        val started = shadowOf(a).nextStartedActivity
        assertEquals("com.instagram.android", started?.`package`)
        assertEquals(null, started?.component)
    }

    @Test fun withoutTheAppItFollowsInstagramsWebAddress() {
        val (a, web) = open()
        assertTrue(tap(web, link))
        assertEquals(null, shadowOf(a).nextStartedActivity)
        assertEquals("https://www.instagram.com/?ig_mid=E7A4", shadowOf(web).lastLoadedUrl)
    }

    @Test fun otherAppsAreNeverOpened() {
        val (a, web) = open()
        assertTrue(tap(web, "intent://x#Intent;package=com.evil.app;S.browser_fallback_url=javascript%3Aalert(1);end"))
        assertEquals(null, shadowOf(a).nextStartedActivity)
        assertEquals("https://www.instagram.com/accounts/login/", shadowOf(web).lastLoadedUrl)
        assertTrue(tap(web, "market://details?id=com.instagram.android"))
        assertFalse(tap(web, "https://www.instagram.com/accounts/login/"))
    }
}
