package com.receiptify.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.receiptify.app.data.*
import com.receiptify.app.ui.Samples
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The two receipts a new user finds. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class SampleReceiptsTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    /** The test runtime can only set up its fonts and picture reading on this thread. */
    @org.junit.Before fun fonts() { androidx.core.content.res.ResourcesCompat.getFont(app, R.font.allo_bold); assertNotNull(android.graphics.BitmapFactory.decodeFile("../world-tags/Philippines/ph-sm.png")) }
    private fun save(name: String, b: Bitmap) { File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun everyCountryGetsTheTwoInItsOwnMoney() {
        for (at in Countries.all) {
            var n = 0
            val made = Samples.make(app, at, 1_760_000_000_000) { b -> if (at.code in setOf("PH", "US", "ID", "DE")) save("sample-${at.code}-${n}", b); b.recycle(); "s${n++}.jpg" }
            assertEquals(listOf("Sample Grocery", "Sample Shopping"), made.map { it.storeName }); assertEquals(8, n)
            made.forEach { t -> assertTrue(t.sample); assertEquals(at.code, t.country); assertTrue(at.code, t.items.all { it.unitCents > 0 }); assertTrue(t.budgetCents == 0L || t.totalCents <= t.budgetCents) }
        }
    }

    @Test fun shownFirstButNotCounted() {
        app.getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putString("country", "PH").commit()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            fun shot(name: String) { rule.waitForIdle(); a.onActivity { x -> val v = x.window.decorView; save(name, Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }) } }
            rule.waitUntil(20_000) { rule.onAllNodesWithText("Sample Grocery").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Sample Shopping").assertExists(); rule.onNodeWithText("No Receipts Yet").assertDoesNotExist()
            Thread.sleep(800); shot("samples-home")
            rule.onNodeWithContentDescription("Spending").performClick(); shot("samples-spending")
            rule.onNodeWithText("No spending data available").assertExists()
            rule.onNodeWithContentDescription("Receipts").performClick(); rule.onNodeWithText("Sample Grocery").performClick(); Thread.sleep(500); shot("samples-open")
            rule.onNodeWithText("SAMPLE · NOT COUNTED", substring = true).assertExists()
            // Kept as samples, and given only once.
            val store = Store(app); assertTrue(store.sampled); assertTrue(store.loadTrips().size == 2 && store.loadTrips().all { it.sample })
        }
    }
}
