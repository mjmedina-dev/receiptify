package com.receiptify.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app as someone updating from the one-receipt version sees it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class ScreensTest {
    private val NOW = java.time.LocalDate.now().withDayOfYear(200).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    @get:Rule val rule = createEmptyComposeRule()

    @org.junit.Before fun pastTheIntroduction() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).commit()
    }

    private fun ActivityScenario<MainActivity>.shot(name: String) {
        rule.waitForIdle()
        shotNow(name)
    }

    private fun ActivityScenario<MainActivity>.shotNow(name: String) {
        onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
            File("build/shots").mkdirs()
            File("build/shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private var screen = 0

    /** Tells the app a keyboard [height] pixels tall is up. */
    private fun ActivityScenario<MainActivity>.keyboard(height: Int) = onActivity { a ->
        val insets = androidx.core.view.WindowInsetsCompat.Builder()
            .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, height))
            .setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(), height > 0).build()
        androidx.core.view.ViewCompat.dispatchApplyWindowInsets(a.window.decorView, insets)
    }

    @Test fun oldReceiptIsKeptAndANewOneStarts() {
        val files = ApplicationProvider.getApplicationContext<Application>().filesDir
        fun item(id: Int, name: String, cents: Int, qty: Int = 1) = """{"id":$id,"name":"$name","unit":$cents,"qty":$qty,"promo":{"t":"none"}${if (id < 20) "" else ",\"photo\":\"p$id.jpg\""}}"""
        File(files, "photos").mkdirs()
        val pictures = listOf("Philippines/ph-handwritten", "Australia/au-woolworths", "Philippines/ph-sm", "Germany/de-lidl", "India/in-dmart", "Singapore/sg-fairprice")
        pictures.forEachIndexed { i, f -> File("../world-tags/$f.png").copyTo(File(files, "photos/p${20 + i}.jpg"), overwrite = true) }
        // Robolectric loads its image decoder on first use, and crashes if several threads are first at once.
        assertNotNull(android.graphics.BitmapFactory.decodeFile(File(files, "photos/p20.jpg").path))
        File(files, "trip.json").writeText("""{"store":"MY GROCERY","budget":200000,"started":$NOW,"items":[${item(1, "SM BONUS WASHED SUGAR 1KG", 7000, 2)},${item(2, "LUNCHEON MEAT 340G", 18900)}]}""")
        File(files, "trips").mkdirs()
        listOf("ROBINSONS" to 9, "S&R" to 3, "PUREGOLD" to 6).forEachIndexed { i, (s, n) ->
            File(files, "trips/${1000 + i}.json").writeText("""{"id":${1000 + i},"country":"PH","store":"$s","started":${NOW - (i + 1) * 100000000L},"items":[${(1..n).joinToString(",") { item(if (s == "ROBINSONS") (if (it < 6) 19 + it else it) else if (s == "S&R") (if (it < 3) 22 + it else it) else if (it == 2) 25 else it, listOf("CORN CHIPS BBQ 100G", "FRESH MILK 1L", "SARDINES 155G", "EGGS DOZEN")[it % 4], 3500 + it * 1310) }}]}""")
        }
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            rule.onAllNodesWithText("MY GROCERY", substring = true).onFirst().assertExists()
            Thread.sleep(600); app.shot("home")
            assertFalse(File(files, "trip.json").exists()); assertTrue(File(files, "trips/${NOW}.json").exists())
            rule.onAllNodes(hasSetTextAction())[0].performTextInput("puregold")
            rule.onNodeWithText("ROBINSONS").assertDoesNotExist(); rule.onAllNodesWithText("PUREGOLD").onFirst().assertExists()
            rule.onNodeWithContentDescription("Clear search").performClick()
            rule.onNodeWithContentDescription("Filter by date").performClick(); rule.onNodeWithText("Custom Range").performClick()
            app.shot("dates")
            rule.onNodeWithText("Apply").performClick(); rule.waitForIdle()
            rule.onNodeWithText("No matching receipts").assertExists()
            rule.onNodeWithContentDescription("Remove filter").performClick()
            rule.onNodeWithContentDescription("Spending").performClick()
            rule.onNodeWithText("Month").performClick(); rule.onNodeWithText("Year").performClick()
            rule.onNodeWithText("Highest Spending").assertExists()
            rule.mainClock.advanceTimeBy(3000)
            app.shot("spending")
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithText("Saved Products").assertExists()
            app.shot("settings")
            rule.onNodeWithText("Country").performClick(); rule.onNode(hasSetTextAction()).performTextInput("jap")
            rule.onNodeWithText("Japan").assertExists(); app.shot("country"); rule.onNodeWithText("Japan").assertIsDisplayed(); rule.onAllNodesWithContentDescription("Close").onFirst().performClick()
            rule.onNodeWithContentDescription("Receipts").performClick()
            rule.onNodeWithText("₱329.00", substring = true, useUnmergedTree = false).performClick()
            rule.onNodeWithText("Scan Price Tag").assertExists()
            app.shot("receipt")
            rule.onNodeWithContentDescription("More").performClick(); rule.onNodeWithText("Rename Receipt").assertExists(); rule.onNodeWithText("Delete Receipt").assertExists()
            rule.onNodeWithText("Country").performClick(); rule.onAllNodesWithContentDescription("Close").onFirst().performClick()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("All receipts").performClick()
            rule.onNodeWithText("New Receipt").performClick()
            app.keyboard(700)
            rule.onNode(isFocused() and hasSetTextAction()).performTextInput("Landers")
            rule.waitForIdle()
            // The button has to be wholly above the keyboard, and drawn, once a name is typed.
            app.onActivity { a -> screen = a.window.decorView.height }
            val button = rule.onNodeWithText("Create").fetchSemanticsNode().boundsInWindow
            println("BUTTON $button of $screen")
            assertTrue("covered: $button of $screen", button.height > 60 && button.bottom <= screen - 700)
            app.shot("new")
            rule.onNodeWithText("Date").performClick(); rule.onNodeWithText("Receipt Date").assertExists(); rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onNodeWithText("Create").assertIsDisplayed().performClick()
            app.keyboard(0)
            rule.waitUntil(5000) { rule.onAllNodesWithText("Scan Price Tag").fetchSemanticsNodes().isNotEmpty() }
            rule.onAllNodesWithText("LANDERS").onFirst().assertExists()
            app.shot("empty")
            rule.onNodeWithText("Not set").performClick(); rule.onNodeWithText("Shopping Budget").assertExists(); rule.waitForIdle(); app.shot("budget"); rule.onNodeWithContentDescription("Key 5").performClick(); rule.onNodeWithContentDescription("Key 0").performClick(); rule.onNodeWithContentDescription("Key 0").performClick(); rule.onNode(hasText("Set Budget") or hasText("Update Budget")).performClick()
            rule.waitForIdle(); rule.onNodeWithText("₱500.00").assertExists()
            rule.onNodeWithContentDescription("All receipts").performClick()
            rule.waitForIdle()
            rule.waitUntil(5000) { File(files, "trips").list()!!.size == 5 }
            rule.onNodeWithText("LANDERS").performTouchInput { longClick() }
            rule.onNodeWithText("Delete").performClick()
            rule.onNodeWithText("Undo").performClick()
            rule.onNodeWithText("LANDERS").assertExists()
        }
    }

    @Test fun firstScanIsExplainedInTheMiddle() {
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(android.Manifest.permission.CAMERA)
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            rule.onNodeWithText("New Receipt").performClick()
            rule.onNode(isFocused() and hasSetTextAction()).performTextInput("Test")
            rule.onNodeWithText("Create").performClick(); rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("Scan Price Tag").performClick()
            rule.mainClock.advanceTimeBy(120); app.shotNow("expand")
            rule.mainClock.advanceTimeBy(2000); app.shotNow("guide")
            rule.onNodeWithText("Start Scanning").assertIsDisplayed().performClick()
            rule.mainClock.advanceTimeBy(1000)
            rule.onNodeWithText("Start Scanning").assertDoesNotExist(); app.shotNow("scanner")
            // The total is centred, under the top buttons.
            val total = rule.onNodeWithText("0 items", substring = true).fetchSemanticsNode().boundsInRoot; val back = rule.onNodeWithText("Receipt").fetchSemanticsNode().boundsInRoot
            assertTrue(total.top > back.bottom + 40)
            rule.onNodeWithText("Receipt").performClick(); rule.mainClock.advanceTimeBy(1500)
            rule.onNodeWithText("Receipt").assertDoesNotExist(); rule.onNodeWithText("Scan Price Tag").assertExists()
        }
    }
}
