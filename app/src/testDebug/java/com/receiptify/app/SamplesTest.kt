package com.receiptify.app

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.receiptify.app.data.Store
import com.receiptify.app.data.Trip
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class SamplesTest {
    @get:Rule val rule = createEmptyComposeRule()

    @org.junit.Before fun pastTheIntroduction() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).commit()
    }

    @Test fun samplesComeAndGoWithoutTouchingRealReceipts() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = Store(app)
        store.saveTrip(Trip(id = 5, storeName = "MINE")); File(store.photosDir, "mine.jpg").writeText("x")
        fun send(clear: Boolean) = SampleReceiver().onReceive(app, Intent().putExtra("clear", clear))
        // Twice over doesn't double them.
        runCatching { send(false) }; runCatching { send(false) }
        val all = store.loadTrips()
        assertEquals(15, all.size)
        assertTrue(all.all { it.startedAt <= System.currentTimeMillis() })
        all.flatMap { it.items }.mapNotNull { it.photo }.forEach { assertTrue(it, File(store.photosDir, it).exists()) }
        assertTrue(all.any { it.budgetCents > 0 && it.leftCents < 0 })
        assertNotNull(android.graphics.BitmapFactory.decodeFile(File(store.photosDir, "sample-milk.jpg").path))
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            fun shot(name: String) { rule.waitForIdle(); Thread.sleep(700); rule.waitForIdle(); s.onActivity { a ->
                val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
                File("build/shots").mkdirs(); File("build/shots/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } }
            shot("samples-home")
            rule.onAllNodesWithText("PUREGOLD").onFirst().performClick(); shot("samples-receipt")
            rule.onNodeWithText("Remaining").assertExists()
        }
        runCatching { send(true) }
        assertEquals(listOf("MINE"), store.loadTrips().map { it.storeName })
        assertTrue(store.photosDir.listFiles()!!.none { it.name.startsWith("sample-") })
    }
}
