package app.shilex.android.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import app.shilex.android.control.ScreenElement

class FacebookReadPolicyTest {
    @Test
    fun chromeControlsAloneDoNotCountAsAccessibleFeedText() {
        val elements = listOf(
            ScreenElement(1, "button", "Home"),
            ScreenElement(2, "button", "Like"),
            ScreenElement(3, "text", "action_bar_root"),
            ScreenElement(4, "field", "Search", ""),
        )
        assertTrue(FacebookReadPolicy.accessibleFeedElements(elements).isEmpty())
        assertFalse(FacebookReadPolicy.canRead(false, false))
    }

    @Test
    fun visiblePostTextCountsWithoutRelyingOnScreenshot() {
        val elements = listOf(ScreenElement(1, "text", "The community garden opens on Saturday."))
        assertTrue(FacebookReadPolicy.accessibleFeedElements(elements).isNotEmpty())
        assertTrue(FacebookReadPolicy.canRead(true, false))
    }

    @Test
    fun imageOnlyFacebookPostsAreInspectableWhenScreenshotWasAttached() {
        assertTrue(FacebookReadPolicy.canRead(accessibleTextAvailable = false, screenshotAttached = true))
        assertTrue(FacebookReadPolicy.canRead(accessibleTextAvailable = true, screenshotAttached = false))
        assertFalse(FacebookReadPolicy.canRead(accessibleTextAvailable = false, screenshotAttached = false))
    }
}
