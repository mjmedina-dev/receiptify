package com.receiptify.app

import android.app.Application
import android.content.Intent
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

private val app get() = ApplicationProvider.getApplicationContext<Application>()
private val coffee get() = app.getSharedPreferences("coffee", 0)
private val today = java.time.LocalDate.now().toEpochDay()

/** Opens the app past its introduction. A [regular] has used it for weeks, so it's time to ask. */
private fun launch(country: String, theme: String, regular: Boolean): ActivityScenario<MainActivity> {
    app.getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).putString("country", country).putString("theme", theme).commit()
    coffee.edit().clear().commit()
    if (regular) coffee.edit().putLong("first_opened", today - 20).putLong("last_opened", today - 1).putInt("days_opened", 9).commit()
    return ActivityScenario.launch(MainActivity::class.java)
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.waitFor(text: String) = waitUntil(10_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

private fun androidx.compose.ui.test.junit4.ComposeTestRule.shot(a: ActivityScenario<MainActivity>, name: String) {
    waitForIdle()
    a.onActivity {
        val v = it.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(b))
        File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 100, o) }
    }
}

/** The coffee pop-up and its QR code, on the real screens. One test a class: settings leak between screen tests that share a process. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class CoffeeSheetTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun noneAsked() {
        // The check itself runs on a real thread, then waits on the test's clock.
        repeat(5) { rule.mainClock.advanceTimeBy(1000); Thread.sleep(150) }; rule.waitForIdle()
        rule.onNodeWithText("Enjoying Receiptify?").assertDoesNotExist()
        assertTrue(coffee.contains("first_opened"))
    }

    @Test fun asksOnlyWhenItShouldAndShowsTheCode() {
        launch("PH", "light", regular = true).use { a ->
            rule.waitFor("Enjoying Receiptify?"); rule.shot(a, "coffee-ask")
            assertEquals(today, coffee.getLong("last_asked", 0))
            rule.onNodeWithText("Buy a Coffee").performClick()
            rule.onNodeWithContentDescription("GCash QR code").assertIsDisplayed(); rule.onNodeWithText("Save QR Code").assertIsDisplayed(); rule.shot(a, "coffee-qr")
            assertEquals(today, coffee.getLong("qr_opened", 0))
            rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
            rule.onNodeWithContentDescription("GCash QR code").assertDoesNotExist()
        }
        launch("PH", "dark", regular = true).use { a ->
            rule.waitFor("Enjoying Receiptify?"); rule.shot(a, "coffee-ask-dark")
            rule.onNodeWithText("Don't Ask Again").performClick(); rule.waitForIdle()
            rule.onNodeWithText("Enjoying Receiptify?").assertDoesNotExist(); assertTrue(coffee.getBoolean("off", false))
        }
        // Someone new isn't asked.
        launch("PH", "light", regular = false).use { noneAsked() }
        // Nor anyone abroad, where the QR code is of no use. It's still in Settings, scrolled to the end to clear the tab bar.
        launch("DE", "pink", regular = true).use { a ->
            noneAsked()
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithText("Version").performScrollTo(); rule.shot(a, "coffee-row"); rule.onNodeWithText("Buy Me a Coffee").performClick()
            rule.onNodeWithContentDescription("GCash QR code").assertIsDisplayed(); rule.shot(a, "coffee-qr-pink")
        }
        launch("PH", "dark", regular = false).use { a ->
            rule.onNodeWithContentDescription("Settings").performClick(); rule.onNodeWithText("Version").performScrollTo(); rule.onNodeWithText("Buy Me a Coffee").performClick(); rule.onNodeWithContentDescription("GCash QR code").assertIsDisplayed(); rule.shot(a, "coffee-qr-dark")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h533dp-xhdpi")
class CoffeeSmallScreenTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun fits() {
        launch("PH", "coastal", regular = true).use { a ->
            rule.waitFor("Enjoying Receiptify?"); rule.shot(a, "coffee-ask-small"); rule.onNodeWithText("Buy a Coffee").assertIsDisplayed().performClick()
            rule.onNodeWithText("Save QR Code").assertIsDisplayed(); rule.shot(a, "coffee-qr-small")
        }
    }
}
