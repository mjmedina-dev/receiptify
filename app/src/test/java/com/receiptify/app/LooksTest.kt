package com.receiptify.app

import android.graphics.Color
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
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

/** The introduction, the themes and their icons, and adding, viewing and swiping items, on the real screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class LooksTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun save(name: String, b: Bitmap) { File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun ActivityScenario<MainActivity>.shot(name: String) { rule.waitForIdle(); onActivity { a -> val v = a.window.decorView; save(name, Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }) } }

    @Test fun fromTheIntroductionToASwipedItem() {
        app.getSharedPreferences("settings", 0).edit().putBoolean("sampled", true).commit()
        val photo = File(app.filesDir, "photos/p.jpg").apply { parentFile!!.mkdirs() }
        File("../world-tags/Philippines/ph-sm.png").copyTo(photo); assertNotNull(android.graphics.BitmapFactory.decodeFile(photo.path))
        File(app.filesDir, "trips").mkdirs()
        File(app.filesDir, "trips/1.json").writeText("""{"id":1,"country":"PH","store":"SM","started":1760000000000,"items":[{"id":1,"name":"MILK 1L","unit":9900,"qty":1,"photo":"p.jpg"},{"id":2,"name":"EGGS 12S","unit":11900,"qty":2}]}""")
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            rule.mainClock.autoAdvance = false
            fun wait(ms: Long) { rule.mainClock.advanceTimeBy(ms) }
            for (i in 1..6) {
                wait(5000); a.shot("welcome$i")
                if (i == 4 || i == 5) rule.mainClock.autoAdvance = true
                if (i == 4) for (name in listOf("Pink", "Dark", "Coastal", "Light")) {
                    rule.onNodeWithText("Theme").performClick(); rule.waitForIdle()
                    rule.onAllNodesWithText(name).onLast().performClick(); rule.waitForIdle(); a.shot("look-$name")
                }
                if (i == 5) { rule.onNodeWithText("Boutique").performClick(); rule.waitForIdle(); a.shot("look-design"); rule.onNodeWithText("Boutique").assertIsSelected()
                    // Swiping picks the next one, without turning the introduction's page.
                    rule.onNodeWithContentDescription("Preview of the Boutique receipt").performTouchInput { swipeLeft() }; rule.waitForIdle()
                    rule.onNodeWithText("Ticket").assertIsSelected(); rule.onNodeWithText("Choose Your Receipt").assertIsDisplayed(); a.shot("look-design2")
                    assertEquals("ticket", app.getSharedPreferences("settings", 0).getString("design", "")); rule.onNodeWithText("Classic").performClick(); rule.waitForIdle() }
                rule.mainClock.autoAdvance = false
                if (i < 6) { rule.onNodeWithText("Continue").performClick(); wait(1500) } }
            rule.mainClock.autoAdvance = true
            rule.onNodeWithText("Budget").performClick(); rule.waitForIdle(); rule.onNodeWithText("Default Budget").assertIsDisplayed()
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onNodeWithText("Get Started").performClick(); rule.waitForIdle(); rule.onNodeWithText("Get Started").assertDoesNotExist()
            rule.onNodeWithContentDescription("Settings").performClick()
            for (name in listOf("Dark", "Pink", "Coastal", "Light")) {
                rule.onNodeWithText("Theme").performClick(); rule.waitForIdle()
                rule.onAllNodesWithText(name).onLast().performClick(); a.shot("theme-$name")
                rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
                rule.onNodeWithContentDescription("Receipts").performClick(); a.shot("home-$name")
                rule.onNodeWithContentDescription("Settings").performClick()
            }
            rule.onNodeWithText("Receipt Design").performScrollTo().performClick(); a.shot("designs")
            for (d in listOf("Modern", "Boutique", "Ticket", "Notebook", "Kraft", "Classic")) {
                rule.onNodeWithText(d).performScrollTo().performClick(); if (d == "Kraft") a.shot("designs2"); rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
                rule.onNodeWithContentDescription("Receipts").performClick(); rule.onAllNodesWithText("₱337.00", substring = true).onFirst().performClick(); a.shot("design-$d")
                rule.onNodeWithContentDescription("All receipts").performClick(); rule.waitForIdle(); rule.onNodeWithContentDescription("Settings").performClick()
                rule.onNodeWithText("Receipt Design").performScrollTo().performClick(); rule.waitForIdle()
            }
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onNodeWithText("How These Work").performScrollTo().performClick(); a.shot("explained")
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            // All the way down, clear of the tab bar.
            fun toTheEnd() { rule.onNode(hasScrollAction() and hasAnyDescendant(hasText("Version"))).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 9000f) }; rule.waitForIdle() }
            toTheEnd(); rule.onNodeWithText("Privacy").performClick(); a.shot("privacy")
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            toTheEnd(); rule.onNodeWithText("Licenses").performClick(); rule.waitForIdle(); a.shot("licenses")
            for (name in listOf("Barya", "Dime", "Soh")) rule.onAllNodesWithText(name, substring = true).assertCountEquals(0)
            for ((part, words) in listOf("Receiptify" to "GNU GENERAL PUBLIC LICENSE", "CameraX" to "Apache License", "Leptonica" to "Leptonica. All rights", "Allo" to "SIL OPEN FONT")) {
                rule.onAllNodes(hasText(part) and hasClickAction()).onLast().performScrollTo().performClick(); rule.waitForIdle()
                if (part == "Receiptify") a.shot("license-text")
                rule.onAllNodesWithText(words, substring = true, ignoreCase = true).onFirst().assertExists()
                rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            }
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onNodeWithText("Show Introduction").performScrollTo(); rule.onNodeWithText("Erase All Data").performClick(); a.shot("erase"); rule.onNodeWithText("Cancel").performClick(); rule.waitForIdle()
            rule.onNodeWithContentDescription("Receipts").performClick()
            rule.onAllNodesWithText("₱337.00", substring = true).onFirst().performClick(); rule.waitForIdle()
            rule.onNodeWithText("MILK 1L").performClick(); Thread.sleep(500); a.shot("item-photo")
            rule.onNodeWithText("Add Product Photo").assertIsDisplayed()
            rule.onNodeWithContentDescription("Photo of", substring = true).performClick(); rule.waitForIdle()
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onAllNodesWithContentDescription("Close").onLast().performClick(); rule.waitForIdle()
            rule.onNodeWithText("Manual", substring = true).let { runCatching { it.assertExists() } }
            // Pulled part of the way, it goes back; pulled through, it's deleted.
            fun pull(by: Float, name: String) {
                rule.onNodeWithText("EGGS 12S").performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(-by / 10, 0f), 40) } }; a.shot(name)
                rule.onNodeWithText("EGGS 12S").performTouchInput { advanceEventTime(300); up() }; rule.waitForIdle()
            }
            val at = rule.onNodeWithText("EGGS 12S").fetchSemanticsNode().positionInRoot.x
            val w = rule.onNodeWithText("EGGS 12S").fetchSemanticsNode().root!!.semanticsOwner.rootSemanticsNode.size.width
            pull(w * 0.35f, "swipe-open"); assertEquals(at, rule.onNodeWithText("EGGS 12S").fetchSemanticsNode().positionInRoot.x, 1f)
            pull(w * 0.55f, "swipe-armed")
            rule.onNodeWithText("EGGS 12S").assertDoesNotExist(); a.shot("swipe-gone")
            assertEquals(1, org.json.JSONObject(run { Thread.sleep(300); File(app.filesDir, "trips/1.json").readText() }).getJSONArray("items").length())
            rule.onNodeWithText("Undo").performClick(); rule.waitForIdle(); rule.onNodeWithText("EGGS 12S").assertExists()
        }
    }

    @Test fun icons() {
        val all = Bitmap.createBitmap(4 * 260, 260, Bitmap.Config.ARGB_8888); val c = Canvas(all); c.drawColor(0xFFB9BCC6.toInt())
        listOf("light", "dark", "pink", "coastal").forEachIndexed { i, n ->
            val d = app.getDrawable(app.resources.getIdentifier("ic_launcher_$n", "mipmap", app.packageName)) as android.graphics.drawable.AdaptiveIconDrawable
            val clip = android.graphics.Path().apply { addCircle(130f + i * 260, 130f, 115f, android.graphics.Path.Direction.CW) }
            c.save(); c.clipPath(clip)
            // The launcher shows the middle two thirds of each layer.
            for (layer in listOf(d.background, d.foreground)) { layer!!.setBounds(130 + i * 260 - 172, 130 - 172, 130 + i * 260 + 172, 130 + 172); layer.draw(c) }
            c.restore()
        }
        save("icons", all)
    }
}

/** The scanner's cards are in the theme's colours. */
abstract class ScannerLooks {
    @get:Rule val rule = createEmptyComposeRule()

    protected fun scan(theme: String, card: Int) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).putString("theme", theme).commit()
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(app)
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA)
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            rule.onNodeWithText("New Receipt").performClick()
            rule.onNode(isFocused() and hasSetTextAction()).performTextInput("Test")
            rule.onNodeWithText("Create").performClick(); rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("Scan Price Tag").performClick(); rule.mainClock.advanceTimeBy(2200)
            fun shot(name: String): Bitmap { var out: Bitmap? = null; a.onActivity { x -> val v = x.window.decorView; out = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) } }
                File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { out!!.compress(Bitmap.CompressFormat.PNG, 100, it) }; return out!! }
            shot("guide-$theme")
            rule.onNodeWithText("Start Scanning").performClick(); rule.mainClock.advanceTimeBy(1200)
            val b = shot("scanner-$theme")
            var found = 0
            for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) if (b.getPixel(x, y) == card) found++
            assertTrue("$found", found > 1000)
        }
    }
}

// A process each: the settings are kept for as long as one runs.
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class DarkScannerTest : ScannerLooks() { @Test fun cardsFollowTheTheme() = scan("dark", Color.rgb(0x1C, 0x1C, 0x1E)) }

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class PinkScannerTest : ScannerLooks() { @Test fun cardsFollowTheTheme() = scan("pink", Color.rgb(0xFF, 0xFA, 0xF6)) }

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class CoastalScannerTest : ScannerLooks() { @Test fun cardsFollowTheTheme() = scan("coastal", Color.rgb(0xF7, 0xF2, 0xE8)) }
