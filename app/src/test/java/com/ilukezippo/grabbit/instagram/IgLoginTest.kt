package com.ilukezippo.grabbit.instagram

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.ilukezippo.grabbit.accounts.SiteLoginActivity
import com.ilukezippo.grabbit.ui.ErrorCard
import com.ilukezippo.grabbit.ui.GrabState
import com.ilukezippo.grabbit.ui.GrabbitTheme
import com.ilukezippo.grabbit.ui.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class IgLoginTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.appcompat.app.AppCompatActivity>()

    @Test fun accountsListsEverySiteAndSignInOpensItsPage() {
        rule.setContent { GrabbitTheme { SettingsScreen() } }
        listOf("Instagram", "Reddit", "X (Twitter)", "Facebook", "TikTok").forEach { rule.onNodeWithText(it).performScrollTo() }
        rule.onAllNodesWithText("Sign in")[1].performScrollTo().performClick() // second row = Reddit
        val next = shadowOf(rule.activity).nextStartedActivity
        assertEquals(SiteLoginActivity::class.java.name, next?.component?.className)
        assertEquals("reddit", next?.getStringExtra(SiteLoginActivity.EXTRA_SITE))
    }

    @Test fun errorCardOffersSignInAndWholeButtonIsTappable() {
        rule.setContent { GrabbitTheme { ErrorCard(GrabState.Error("Reddit wants you to be signed in", "reddit")) {} } }
        val b = rule.onNodeWithText("Sign in to Reddit").fetchSemanticsNode().boundsInRoot
        val w = rule.onRoot().fetchSemanticsNode().size.width
        rule.onRoot().performTouchInput { click(Offset(w * 0.08f, b.center.y)) } // near the edge, away from the label
        val next = shadowOf(rule.activity).nextStartedActivity
        assertEquals(SiteLoginActivity::class.java.name, next?.component?.className)
        assertEquals("reddit", next?.getStringExtra(SiteLoginActivity.EXTRA_SITE))
    }

    @Test fun errorCardWithoutSiteHasNoButton() {
        rule.setContent { GrabbitTheme { ErrorCard(GrabState.Error("Not found")) {} } }
        rule.onNodeWithText("Sign in", substring = true).assertDoesNotExist()
    }

    @Test fun errorCardOpensThePostInGrabbit() {
        rule.setContent { GrabbitTheme { ErrorCard(GrabState.Error("Instagram didn't give Grabbit this post", viewPost = "DPriv1")) {} } }
        rule.onNodeWithText("Open the post in Grabbit").performClick()
        val next = shadowOf(rule.activity).nextStartedActivity
        assertEquals(com.ilukezippo.grabbit.instagram.PostViewerActivity::class.java.name, next?.component?.className)
        assertEquals("DPriv1", next?.getStringExtra("code"))
    }

    @Test fun postViewerStarts() {
        Robolectric.buildActivity(com.ilukezippo.grabbit.instagram.PostViewerActivity::class.java,
            com.ilukezippo.grabbit.instagram.PostViewerActivity.intent(org.robolectric.RuntimeEnvironment.getApplication(), "DPriv1")).setup()
    }

    @Test fun loginActivityStarts() {
        Robolectric.buildActivity(SiteLoginActivity::class.java, SiteLoginActivity.intent(org.robolectric.RuntimeEnvironment.getApplication(), "reddit")).setup()
    }
}
