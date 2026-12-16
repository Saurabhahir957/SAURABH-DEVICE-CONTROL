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
    @After fun tearDown() { server.shutdown(); SampleServer.unlinked = false }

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

    @Test @Config(qualifiers = "+h800dp") fun parentSplashIntroSignIn() {
        rule.setContent { PremiumTheme { ParentFamilyApp() } }
        settle(400); shot("00_parent_splash")
        settle(2500); shot("01_parent_intro")
    }

    @Test @Config(qualifiers = "+h800dp") fun parentSignIn() {
        Store.welcomed = true
        rule.setContent { PremiumTheme { ParentFamilyApp() } }
        settle(); shot("02_parent_sign_in")
    }

    @Test @Config(qualifiers = "+h2000dp") fun parentHome() {
        Store.access = "sample-token"; Store.welcomed = true
        rule.setContent { PremiumTheme { ParentFamilyApp() } }
        settle(4500); shot("03_parent_home")
    }

    @Test @Config(qualifiers = "+h1200dp") fun parentScreens() {
        Store.access = "sample-token"; Store.welcomed = true
        val route = androidx.compose.runtime.mutableStateOf("rules")
        rule.setContent { PremiumTheme { ParentConsole(route.value) {} } }
        settle(4000)
        listOf("rules", "bedtime", "apps", "activity", "location", "health", "requests", "alerts", "checkins", "notifications", "invite", "family", "account").forEachIndexed { i, r ->
            route.value = r; settle(1200); shot("04_parent_" + String.format("%02d", i) + "_" + r)
        }
    }

    @Test @Config(qualifiers = "+h800dp") fun childIntroSignIn() {
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(400); shot("05_child_splash")
        settle(2500); shot("05_child_intro")
    }

    @Test @Config(qualifiers = "+h800dp") fun childSignIn() {
        Store.welcomed = true
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(); shot("05_child_sign_in")
    }

    @Test @Config(qualifiers = "+h1700dp") fun childHome() {
        Store.access = "sample-token"; Store.welcomed = true
        Store.deviceId = SampleServer.DEVICE; Store.guardianPolicy = SampleServer.strictPolicy
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(4500); shot("06_child_home_strict")
    }

    @Test @Config(qualifiers = "+h1400dp") fun childHomeNotLinked() {
        Store.access = "sample-token"; Store.welcomed = true
        SampleServer.unlinked = true
        rule.setContent { PremiumTheme { ChildFamilyApp() } }
        settle(4500); shot("07_child_home_new")
    }

    @Test @Config(qualifiers = "+h1200dp") fun childScreens() {
        Store.access = "sample-token"; Store.welcomed = true
        Store.deviceId = SampleServer.DEVICE; Store.guardianPolicy = SampleServer.strictPolicy
        val route = androidx.compose.runtime.mutableStateOf("rules")
        rule.setContent { PremiumTheme { ChildConsole(route.value) {} } }
        settle(4000)
        listOf("rules", "setup", "shared", "family", "device", "time", "account").forEachIndexed { i, r ->
            route.value = r; settle(1200); shot("08_child_" + String.format("%02d", i) + "_" + r)
        }
    }

    @Test @Config(qualifiers = "+h800dp") fun blockScreens() {
        val reason = androidx.compose.runtime.mutableStateOf("limit")
        rule.setContent { PremiumTheme { BlockScreen(reason.value, "Instagram") {} } }
        settle(); shot("09_block_limit")
        reason.value = "bedtime"; settle(); shot("09_block_bedtime")
        reason.value = "blocked"; settle(); shot("09_block_app")
    }
}

/** Same screens on a small 320dp phone to catch text and button overflow. */
@Config(qualifiers = "w320dp-h4200dp-xhdpi")
class SmallPhoneScreenshotTest : ScreenshotTest() { override val width = 320 }
