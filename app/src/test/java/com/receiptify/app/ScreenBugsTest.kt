package com.receiptify.app

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Region
import com.receiptify.app.data.Trip
import com.receiptify.app.ui.Draft
import com.receiptify.app.ui.HomeScreen
import com.receiptify.app.ui.ItemSheet
import com.receiptify.app.ui.PageTitle
import com.receiptify.app.ui.ReceiptifyTheme
import com.receiptify.app.ui.SpendingScreen
import com.receiptify.app.ui.cachePhoto
import com.receiptify.app.ui.rememberPhoto
import com.receiptify.app.ui.sameMoney
import com.receiptify.app.ui.taxFrom
import com.receiptify.app.ui.usualSpend
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

private fun bought(id: Long, country: String, cents: Long, at: Long = 1_760_000_000_000) =
    Trip(id = id, storeName = "SHOP $id", country = country, startedAt = at, items = listOf(CartItem(1, null, null, "MILK", cents, 1, Promo.None, null)))

class ScreenRulesTest {
    @Test fun aTaxWithThreeDecimalsIsNotThousands() {
        assertEquals(888, taxFrom("8.875")); assertEquals(888, taxFrom("8,875"))
        assertEquals(825, taxFrom("8.25")); assertEquals(825, taxFrom("8,25%")); assertEquals(1200, taxFrom("12"))
        assertEquals(0, taxFrom("")); assertEquals(0, taxFrom("-5")); assertEquals(5000, taxFrom("99999999999999"))
    }

    @Test fun differentDollarsAreNotAddedUp() {
        val at = Countries::of
        assertFalse(sameMoney(at("US"), at("MX"))); assertFalse(sameMoney(at("JP"), at("CN"))); assertFalse(sameMoney(at("SE"), at("NO")))
        assertTrue(sameMoney(at("DE"), at("IE"))); assertTrue(sameMoney(at("US"), at("US")))
        assertEquals(1000L, usualSpend(listOf(bought(1, "US", 1000), bought(2, "MX", 90_000)), at("US")))
        assertEquals(2000L, usualSpend(listOf(bought(1, "DE", 1000), bought(2, "FR", 3000)), at("DE")))
    }
}

/** One screen at a time, in the app's own window. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class ScreenBugsTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Before fun pastTheIntroduction() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).commit()
    }

    private fun show(content: @Composable () -> Unit, test: (ActivityScenario<MainActivity>) -> Unit) = ActivityScenario.launch(MainActivity::class.java).use { a ->
        a.onActivity { it.setContent { ReceiptifyTheme { content() } } }
        rule.waitForIdle()
        test(a)
    }

    @Test fun swipingAYearGoesToTheYearBefore() {
        val today = LocalDate.now()
        val trips = listOf(bought(1, "PH", 5000, today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
        show({ SpendingScreen(trips, "PH") {} }) {
            rule.onNodeWithText("Month").performClick(); rule.onNodeWithText("Year").performClick(); rule.waitForIdle()
            // A bar for a month says which month.
            val month = today.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.US))
            rule.onNodeWithContentDescription("$month, ₱50.00").assertExists()
            rule.onNodeWithText("This year").performTouchInput { swipeRight() }; rule.waitForIdle()
            rule.onNodeWithText("${today.year - 1}").assertExists()
        }
    }

    @Test fun aDetectedPromoFillsItsField() {
        var draft by mutableStateOf(Draft(name = "MILK", priceText = "50", qty = 100, promo = Promo.AmountOff(1000), suggestedPromo = Promo.AmountOff(500)))
        show({ ItemSheet({ draft }, { draft = it }, {}, {}, {}, {}) }) {
            // Three digits stay on one line.
            rule.onNodeWithText("100", useUnmergedTree = true).fetchSemanticsNode().size.let { assertTrue("three digits are $it", it.height < 60) }
            rule.onNodeWithText("Apply").performScrollTo().performClick(); rule.waitForIdle()
            assertEquals(Promo.AmountOff(500), draft.promo)
            rule.onNode(hasSetTextAction() and hasText("5")).assertExists()
        }
    }

    @Test fun pricesReadByWeightAreOfferedPerPound() {
        val draft = Draft(name = "BEEF", priceText = "4.54", perKilo = true, weightText = "1", priceOptions = listOf(1000, 3000))
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            a.onActivity { Region.country = Countries.of("US"); it.setContent { ReceiptifyTheme { ItemSheet({ draft }, {}, {}, {}, {}, {}) } } }
            rule.waitForIdle()
            rule.onNodeWithText("$13.61").assertExists(); rule.onNodeWithText("$30.00").assertDoesNotExist()
            // The one already in the field isn't offered again.
            rule.onNode(hasText("$4.54") and !hasSetTextAction()).assertDoesNotExist()
        }
        Region.country = Countries.home
    }

    @Test fun deletingAnotherReceiptStartsTheWaitOver() {
        var trips by mutableStateOf((1L..3L).map { bought(it, "PH", 5000) })
        var deleted by mutableStateOf(false)
        var done = 0
        show({ HomeScreen(trips, "PH", 0, {}, { _, _, _, _ -> }, { _, _ -> }, {}, {}, deleted, {}, { done++ }) }) { a ->
            rule.mainClock.autoAdvance = false
            fun delete() { a.onActivity { trips = trips.drop(1); deleted = true; Snapshot.sendApplyNotifications() } }
            delete(); rule.mainClock.advanceTimeBy(5000)
            delete(); rule.mainClock.advanceTimeBy(3000); assertEquals(0, done)
            rule.mainClock.advanceTimeBy(4000); assertEquals(1, done)
            rule.mainClock.autoAdvance = true
        }
    }

    @Test fun anotherPhotoNeverShowsTheOneBefore() {
        cachePhoto("a", Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)); cachePhoto("b", Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888))
        var name by mutableStateOf("a")
        val seen = mutableListOf<Pair<String, Int?>>()
        show({ seen += name to rememberPhoto(name)?.width }) { a ->
            a.onActivity { name = "b" }; rule.waitForIdle()
            assertEquals(listOf("a" to 10, "b" to 20), seen.distinct())
        }
    }

    @Test fun aTitleInLargeLettersIsWhole() = show({
        CompositionLocalProvider(LocalDensity provides Density(2f, fontScale = 2f)) { PageTitle("Settings", Modifier) }
    }) {
        // Large text grows less than small text, but still past the 88 pixels it used to stop at.
        rule.onNodeWithText("Settings").fetchSemanticsNode().size.let { assertTrue("the title is $it", it.height > 88) }
    }
}
