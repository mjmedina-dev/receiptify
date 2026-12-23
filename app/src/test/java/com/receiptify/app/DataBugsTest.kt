package com.receiptify.app

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.receiptify.app.data.*
import com.receiptify.app.ui.Draft
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Ways receipts, products or photos could be lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataBugsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun settle(until: () -> Boolean) { val end = System.currentTimeMillis() + 5000; while (!until() && System.currentTimeMillis() < end) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; assertTrue(until()) }
    private fun item(id: Long, photo: String? = null, barcode: String? = null) = CartItem(id = id, barcode = barcode, format = null, promo = Promo.None, name = "ITEM $id", unitCents = 5500, qty = 1, photo = photo)
    private fun zip(vararg f: Pair<String, String>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> f.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } } }.toByteArray()

    @Test fun leavingRightAfterAChangeStillSavesIt() {
        val screens = ViewModelStore()
        val vm = ViewModelProvider(screens, ViewModelProvider.AndroidViewModelFactory(app))[AppViewModel::class.java]
        vm.start("Test", 0, java.time.LocalDate.now(), 0)
        (1L..15L).forEach { vm.add(item(it, barcode = "$it")) }
        screens.clear()
        // Opened again at once, it's all there.
        val again = AppViewModel(app)
        assertEquals(15, again.trips.single().items.size); assertEquals(15, again.book.size)
    }

    @Test fun manyReceiptsLoadInOrder() {
        val store = Store(app)
        (1L..40L).forEach { store.saveTrip(Trip(id = it, startedAt = it, items = listOf(item(it)))) }
        assertEquals((40L downTo 1L).toList(), store.loadTrips().map { it.id })
        File(app.filesDir, "trips/99.json").writeText("{oops"); File(store.photosDir, "x.jpg").writeText("x")
        assertEquals(40, store.loadTrips().size); store.prunePhotos(emptySet())
        assertTrue(File(store.photosDir, "x.jpg").exists())
    }

    @Test fun brokenSavedProductsAreKeptAsideWithTheirPhotos() {
        val store = Store(app)
        store.bookFile.writeText("[{oops"); File(store.photosDir, "x.jpg").writeText("x")
        assertTrue(store.loadBook().isEmpty())
        store.prunePhotos(emptySet()); assertTrue(File(store.photosDir, "x.jpg").exists())
        store.saveBook(mapOf("1" to Product("1", null, "MILK", 5500, null, 5)))
        assertEquals("[{oops", File(app.filesDir, "pricebook.json.bad").readText())
        assertEquals(setOf("1"), store.loadBook().keys)
        store.saveBook(emptyMap()); assertFalse(File(app.filesDir, "pricebook.json.bad").exists())
    }

    @Test fun oneBrokenReceiptDoesNotSpoilTheBackup() {
        val store = Store(app)
        store.saveTrip(Trip(id = 7, startedAt = 7, items = listOf(item(1))))
        File(app.filesDir, "trips/9.json").writeText("{oops"); store.bookFile.writeText("[{oops")
        val out = ByteArrayOutputStream(); Backup(app, store).write(out)
        assertEquals(listOf(7L), Backup(app, store).read(ByteArrayInputStream(out.toByteArray())).trips.map { it.id })
    }

    @Test fun aBackupWithBrokenProductsIsRefusedWhole() {
        val store = Store(app)
        val bad = zip("receiptify.json" to """{"app":"receiptify"}""", "trips/5.json" to """{"id":5,"items":[]}""", "pricebook.json" to "[{oops")
        assertThrows(Backup.Wrong::class.java) { Backup(app, store).read(ByteArrayInputStream(bad)) }
        assertTrue(store.loadTrips().isEmpty())
    }

    @Test fun aReceiptOnlyOnTheDiskKeepsItsPhotos() {
        val store = Store(app)
        listOf("a.jpg", "b.jpg", "c.jpg").forEach { File(store.photosDir, it).writeText("x") }
        store.saveTrip(Trip(id = 7, startedAt = 7, items = listOf(item(1, "a.jpg"))))
        store.prunePhotos(setOf("b.jpg"))
        assertEquals(setOf("a.jpg", "b.jpg"), store.photosDir.list()!!.toSet())
    }

    @Test fun undoAfterARestoreDoesNotDoubleTheReceipt() {
        val store = Store(app)
        store.saveTrip(Trip(id = 7, startedAt = 7, items = listOf(item(1))))
        val file = File(app.cacheDir, "b.zip"); file.outputStream().use { Backup(app, store).write(it) }
        val vm = AppViewModel(app)
        vm.delete(7); assertTrue(vm.trips.isEmpty())
        val uri = android.net.Uri.fromFile(file); org.robolectric.Shadows.shadowOf(app.contentResolver).registerInputStream(uri, file.inputStream())
        vm.restore(uri); settle { !vm.working && vm.trips.size == 1 }
        vm.undoDelete()
        assertEquals(listOf(7L), vm.trips.map { it.id }); assertNull(vm.deleted)
    }

    @Test fun deletingTheOpenReceiptGoesBackToTheChosenMoney() {
        app.getSharedPreferences("settings", 0).edit().putString("country", "PH").commit()
        Store(app).saveTrip(Trip(id = 7, startedAt = 7, country = "DE"))
        val vm = AppViewModel(app)
        vm.open(7); assertEquals("DE", Region.country.code)
        vm.delete(7); assertFalse(vm.isOpen); assertEquals("PH", Region.country.code)
    }

    @Test fun nonsensePromosNeverCrash() {
        for (p in listOf(Promo.BuyTake(0, 0), Promo.Bundle(0, 100), Promo.Wholesale(0, 100))) {
            assertEquals(0, piecesToUnlock(2, p)); assertTrue(promoDiscount(5500, 2, p) in 0L..11000L)
        }
        assertEquals(0L, promoDiscount(5500, -1, Promo.PercentOff(10)))
    }
}

/** Tapping Add twice while the sheet closes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
class DoubleTapTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @org.junit.Before fun pastTheIntroduction() {
        androidx.core.content.res.ResourcesCompat.getFont(app, R.font.allo_bold)
        app.getSharedPreferences("settings", 0).edit().putBoolean("welcomed", true).putBoolean("sampled", true).putString("country", "PH").commit()
        Store(app).saveTrip(Trip(id = 7, startedAt = 7, items = listOf(CartItem(1, "123", null, "MILK", 5500, 1, Promo.None, null))))
    }

    @Test fun addsThePiecesOnce() {
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            lateinit var vm: AppViewModel
            a.onActivity { vm = ViewModelProvider(it)[AppViewModel::class.java]; vm.open(7) }
            rule.waitForIdle()
            a.onActivity { vm.draft = Draft(barcode = "123", name = "MILK", priceText = "55") }
            rule.waitForIdle()
            rule.mainClock.autoAdvance = false
            repeat(2) { rule.onNodeWithText("Add to Cart", substring = true).performClick() }
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            a.onActivity { assertEquals(2, vm.trip.items.single().qty); assertNull(vm.draft) }
        }
    }
}
