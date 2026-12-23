package com.receiptify.app

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.receiptify.app.data.*
import com.receiptify.app.scan.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StrayMarksTest {
    @Test fun aBigDigitWithSpecksIsStillANumber() {
        assertEquals("1,", TagText.native("1,\"")); assertEquals("€12.", TagText.native("€12. '")); assertEquals("5\" PIPE", TagText.native("5\" PIPE"))
        assertFalse(TagText.isNameLike("VAREJO (1 UN.) A PARTIR DE 6 UN.")); assertTrue(TagText.isNameLike("ARROZ TIPO 1 5KG"))
    }

    @Test fun raisedCentsMayOverlapTheComma() {
        val hits = TagText.priceHits(listOf(OcrLine(TagText.native("1,\""), 127, 214, 589, 0, 683), OcrLine("79", 53, 214, 634, 1, 700)))
        assertEquals(listOf(179L), hits.map { it.cents })
    }
}

/** When a tag is captured: not before it's whole, still and named, and never waiting forever. */
class CaptureTest {
    private val whole = Quad.of(Box(80f, 60f, 620f, 340f))
    private fun frame(name: String?, shape: Quad? = whole, dx: Float = 0f) = FrameReading(
        price = PriceHit(5500, Box(300f + dx, 135f, 400f + dx, 175f), 40f, PriceKind.MAIN, OcrLine("x", 40, 135, 300)),
        name = name, nameBox = name?.let { Box(100f + dx, 100f, 260f + dx, 114f) }, shape = shape,
    )
    /** When the tag is first ready, in ms, reading a frame every 120. */
    private fun readyAt(cut: Boolean = false, frame: (Int) -> FrameReading): Long? {
        val t = ReadingTracker()
        return (0..40).map { it * 120L }.firstOrNull { t.update(frame((it / 120).toInt()), 700, 400, it, cut).ready }
    }

    @Test fun aClearTagIsTakenQuickly() = assertTrue(readyAt { frame("CORN CHIPS") }!! <= 150)
    @Test fun aNeighbourCutOffDoesNotSlowIt() = assertTrue(readyAt(cut = true) { frame("CORN CHIPS") }!! <= 400)
    @Test fun aNameThatComesLateIsWaitedFor() { val at = readyAt { frame(if (it < 8) null else "CORN CHIPS") }!!; assertTrue("$at", at in 960..1300) }
    @Test fun aTagWithoutANameIsTakenInTheEnd() = assertTrue(readyAt { frame(null) }!! in 1000..1300)
    @Test fun halfATagIsWaitedFor() {
        val half = Quad.of(Box(0f, 60f, 620f, 340f))
        val at = readyAt { frame("CORN CHIPS", if (it < 9) half else whole) }!!
        assertTrue("$at", at in 1080..1400)
        assertTrue(readyAt { frame("CORN CHIPS", half) }!! in 1400..1700)
    }
    @Test fun nothingIsTakenWhileTheCameraMoves() { val at = readyAt { frame("CORN CHIPS", whole, if (it < 10) it * 40f else 400f) }!!; assertTrue("$at", at >= 1300) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun settle(until: () -> Boolean) { val end = System.currentTimeMillis() + 5000; while (!until() && System.currentTimeMillis() < end) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; assertTrue(until()) }
    private fun item(id: Long, name: String = "MILK", photo: String? = null) = CartItem(id = id, barcode = null, format = null, promo = Promo.None, name = name, unitCents = 5500, qty = 1, photo = photo)

    @Test fun absurdNumbersAreRefusedNotWrapped() {
        assertNull(parseCents("99999999999999999999999")); assertEquals(150_000_000L * 100, parseCents("150000000"))
        assertNull(parseGrams("99999999999")); assertEquals(1500, parseGrams("1.5"))
    }

    @Test fun aBackupComesBackWhole() {
        val store = Store(app)
        val photo = "abc-1.jpg"; File(store.photosDir, photo).writeBytes(byteArrayOf(1, 2, 3))
        store.saveTrip(Trip(id = 7, storeName = "SM", budgetCents = 100, startedAt = 7, items = listOf(item(1, "=SUM(A1)", photo), item(2).copy(promo = Promo.BuyTake(1, 1), grams = 500))))
        store.saveBook(mapOf("1" to Product("1", null, "MILK", 5500, null, 5, "PH")))
        val out = ByteArrayOutputStream(); Backup(app, store).write(out)
        val before = store.loadTrips()
        store.deleteTrips(); store.prunePhotos(emptySet()); assertFalse(File(store.photosDir, photo).exists())
        val r = Backup(app, store).read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(before, r.trips); assertEquals(before, store.loadTrips()); assertEquals(setOf("1"), r.book.keys)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(store.photosDir, photo).readBytes())
        val csv = ByteArrayOutputStream(); Backup(app, store).spreadsheet(csv, before)
        assertTrue(csv.toString("UTF-8").contains("'=SUM(A1)"))
    }

    @Test fun aWrongOrHostileFileChangesNothing() {
        val store = Store(app)
        fun zip(vararg f: Pair<String, String>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> f.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } } }.toByteArray()
        val head = "receiptify.json" to """{"app":"receiptify"}"""
        for (bad in listOf("not a zip".toByteArray(), zip("a.txt" to "x"), zip(head, "trips/5.json" to "{broken")))
            assertThrows(Backup.Wrong::class.java) { Backup(app, store).read(ByteArrayInputStream(bad)) }
        Backup(app, store).read(ByteArrayInputStream(zip(head, "trips/../../evil.json" to "x", "photos/../x.jpg" to "x")))
        assertFalse(File(app.filesDir, "evil.json").exists() || File(app.filesDir, "x.jpg").exists() || File(app.filesDir.parentFile, "evil.json").exists())
        assertTrue(store.loadTrips().isEmpty())
    }

    @Test fun aBrokenReceiptNeverCostsItsPhotos() {
        val store = Store(app)
        File(app.filesDir, "trips/9.json").writeText("{oops"); File(store.photosDir, "x.jpg").writeText("x")
        store.loadTrips(); store.prunePhotos(emptySet())
        assertTrue(File(store.photosDir, "x.jpg").exists())
    }

    @Test fun aSwipedItemComesBackWhereItWas() {
        val vm = AppViewModel(app)
        vm.start("Test", 0, java.time.LocalDate.now(), 0)
        (1L..3L).forEach { vm.add(item(it, "ITEM $it")) }
        vm.takeOff(2); assertEquals(listOf(1L, 3L), vm.trip.items.map { it.id })
        vm.putBack(); assertEquals(listOf(1L, 2L, 3L), vm.trip.items.map { it.id })
        vm.putBack(); assertEquals(3, vm.trip.items.size)
        vm.takeOff(3); vm.close(); vm.putBack(); assertEquals(2, vm.trips.single().items.size)
    }

    @Test fun afterAFailedSaveTheAppCarriesOn() {
        val vm = AppViewModel(app)
        val trips = File(app.filesDir, "trips"); trips.deleteRecursively(); trips.writeText("in the way")
        vm.start("Test", 0, java.time.LocalDate.now(), 0)
        settle { vm.notice != null }
        assertTrue(vm.isOpen)
    }

    @Test fun eachThemeHasItsOwnIconAndThereIsAlwaysOne() {
        val pm = app.packageManager
        val names = listOf("Light", "Dark", "Pink", "Coastal")
        for ((theme, want) in listOf("pink" to "Pink", "coastal" to "Coastal", "dark" to "Dark", "system" to "Light", "light" to "Light")) {
            AppIcon.show(app, theme)
            val on = names.filter { n -> pm.getComponentEnabledSetting(ComponentName(app, "com.receiptify.app.Icon$n")).let { it == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || it == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && n == "Light" } }
            assertEquals(listOf(want), on)
        }
    }
}
