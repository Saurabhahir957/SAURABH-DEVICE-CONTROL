package com.saurabh.sdc

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureScreenRoboImage
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Renders every main screen of both apps with sample data and saves PNGs to build/screenshots.
 * Phones: 393dp (typical) at full scroll length, plus 320dp (small phone) to catch overflow.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, sdk = [34], qualifiers = "w393dp-h4200dp-xhdpi")
open class ScreenshotTest {
    protected open val width = 393

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = SampleServer.start()
        rule.mainClock.autoAdvance = false
    }
    @After fun tearDown() { server.shutdown() }

    private fun settle(ms: Long = 2500) {
        var t = 0L
        while (t < ms) { Thread.sleep(40); rule.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper(); t += 100 }
    }
    private fun shot(name: String) = captureScreenRoboImage("build/screenshots/${name}_w$width.png")
    private fun click(text: String) {
        try { rule.onNodeWithText(text, substring = true).performScrollTo().performClick() }
        catch (e: AssertionError) { println("UI-TREE for '$text':\n" + rule.onRoot().printToString(maxDepth = 40)); throw e }
        settle()
    }

    @Test fun parentApp() {
        Store.access = null
        rule.setContent { PremiumTheme { ParentFamilyApp() } }
        settle(); shot("01_parent_sign_in")
    }

    @Test fun parentSignedIn() {
        Store.access = "sample-token"
        rule.setContent { PremiumTheme { ParentFamilyApp() } }
        settle(); shot("02_parent_welcome")
        click("Continue to dashboard"); shot("03_parent_dashboard")
        click("Open dashboard"); settle(3000)
        click("blocked apps ("); shot("04_parent_child_open")
    }

    @Test fun childSignedOut() {
        Store.access = null
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(); shot("05_child_sign_in")
    }

    @Test fun childSignedIn() {
        Store.access = "sample-token"; Store.deviceId = SampleServer.DEVICE; Store.guardianPolicy = SampleServer.strictPolicy
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(); click("Continue to dashboard"); settle(3000); shot("06_child_dashboard_strict")
        click("Delete account and data"); shot("07_child_delete_dialog")
    }

    @Test fun blockScreens() {
        val reason = androidx.compose.runtime.mutableStateOf("limit")
        rule.setContent { PremiumTheme { BlockScreen(reason.value, "Instagram") {} } }
        settle(); shot("08_block_limit")
        reason.value = "bedtime"; settle(); shot("09_block_bedtime")
        reason.value = "blocked"; settle(); shot("10_block_app")
    }
}

/** Same screens on a small 320dp phone to catch text and button overflow. */
@Config(qualifiers = "w320dp-h4200dp-xhdpi")
class SmallPhoneScreenshotTest : ScreenshotTest() { override val width = 320 }
