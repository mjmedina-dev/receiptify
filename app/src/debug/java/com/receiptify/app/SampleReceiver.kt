package com.receiptify.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Store
import com.receiptify.app.data.Trip
import java.io.File
import java.util.Calendar

/**
 * Sample receipts for testing, in the debug app. With the app closed:
 *   adb shell am broadcast --include-stopped-packages -n com.receiptify.app.debug/com.receiptify.app.SampleReceiver            adds or resets them
 *   adb shell am broadcast --include-stopped-packages -n com.receiptify.app.debug/com.receiptify.app.SampleReceiver --ez clear true   removes them
 */
class SampleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        (0 until 100).forEach { store.deleteTrip(FIRST + it) }
        store.photosDir.listFiles { f -> f.name.startsWith("sample-") }?.forEach { it.delete() }
        if (intent.getBooleanExtra("clear", false)) { resultData = "samples removed"; return }
        context.assets.list("samples").orEmpty().forEach { n ->
            context.assets.open("samples/$n").use { i -> File(store.photosDir, "sample-$n").outputStream().use { i.copyTo(it) } }
        }
        val all = samples()
        all.forEach(store::saveTrip)
        resultData = "${all.size} samples added"
    }

    private fun samples(): List<Trip> {
        var n = 0
        var line = 0L
        fun item(name: String, price: Double, photo: String? = null, qty: Int = 1, promo: Promo = Promo.None, grams: Int? = null, deposit: Long = 0) =
            CartItem(++line, null, null, name, Math.round(price * 100), qty, promo, photo?.let { "sample-$it.jpg" }, grams, deposit)
        fun trip(store: String, daysAgo: Int, hour: Int, budget: Int, vararg items: CartItem, country: String = "PH", tax: Int = 0): Trip {
            val at = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                // Today's is from a little while ago, never later than now.
                if (daysAgo > 0) { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, (n * 17) % 60) } else add(Calendar.MINUTE, -5)
            }.timeInMillis
            return Trip(FIRST + n++, store, budget * 100L, at, items.toList(), country, tax)
        }
        return listOf(
            // Under budget, many photos, a weighed item and promos.
            trip("SM SUPERMARKET", 0, 0, 2000,
                item("SINANDOMENG RICE 5KG", 289.0, "rice"), item("FRESH MILK 1L", 98.5, "milk", 2), item("EGGS LARGE 12S", 124.0, "eggs"),
                item("LAKATAN BANANA", 95.0, "banana", grams = 1240), item("SARDINES IN TOMATO SAUCE 155G", 24.75, "sardines", 3, Promo.BuyTake(2, 1)), item("INSTANT NOODLES BEEF 60G", 12.5, "noodles", 6)),
            // Just under its budget.
            trip("PUREGOLD", 1, 18, 1000,
                item("WHOLE CHICKEN", 195.0, "chicken", grams = 1350), item("COOKING OIL 1L", 145.0, "oil"), item("INSTANT COFFEE 200G", 219.0, "coffee"), item("DETERGENT POWDER 1KG", 168.0, "soap"), item("GARLIC 250G", 45.0), item("RED ONION", 160.0, grams = 500)),
            // Over budget.
            trip("ROBINSONS SUPERMARKET", 4, 16, 800,
                item("CORN CHIPS BBQ 100G", 42.0, "chips", 3), item("COLA 1.5L", 78.0, "cola", 2), item("CEREAL HONEY 330G", 215.0, "cereal"), item("WHITE BREAD LOAF", 82.0, "bread"), item("INSTANT COFFEE 200G", 219.0, "coffee", promo = Promo.PercentOff(10)), item("CHEESE BLOCK 165G", 69.0, qty = 2)),
            // One photo, no budget.
            trip("7-ELEVEN", 6, 21, 0, item("COLA 1.5L", 85.0, "cola"), item("HOTDOG SANDWICH", 55.0)),
            // No photos.
            trip("PALENGKE", 9, 7, 500, item("TILAPIA", 140.0, grams = 1100), item("KANGKONG", 15.0, qty = 3), item("CALAMANSI", 80.0, grams = 250), item("TOMATO", 90.0, grams = 500), item("GINGER", 160.0, grams = 150)),
            // Two photos.
            trip("SAVEMORE", 14, 11, 600, item("FRESH MILK 1L", 97.0, "milk", 2), item("WHITE BREAD LOAF", 79.0, "bread"), item("PEANUT BUTTER 340G", 142.0)),
            // A long one.
            trip("S&R MEMBERSHIP SHOPPING", 23, 14, 8000,
                item("JASMINE RICE 25KG", 1549.0, "rice"), item("FRESH MILK 1L", 92.0, "milk", 12), item("EGGS LARGE 30S", 279.0, "eggs", 2), item("COOKING OIL 1L", 139.0, "oil", 4), item("DETERGENT POWDER 1KG", 155.0, "soap", 3),
                item("CEREAL HONEY 330G", 199.0, "cereal", 2, Promo.Bundle(2, 35000)), item("WHOLE CHICKEN", 185.0, "chicken", grams = 2600), item("PAPER TOWELS 6 ROLLS", 389.0), item("BOTTLED WATER 500ML 24S", 229.0), item("CHEDDAR CHEESE 1KG", 649.0),
                item("ALMONDS ROASTED 500G", 459.0), item("FROZEN MIXED BERRIES 1KG", 520.0, promo = Promo.AmountOff(5000)), item("BUTTER UNSALTED 225G", 189.0, qty = 2), item("TRASH BAGS LARGE 50S", 275.0)),
            trip("SM SUPERMARKET", 31, 17, 2500, item("SINANDOMENG RICE 5KG", 285.0, "rice"), item("WHOLE CHICKEN", 189.0, "chicken", grams = 1500), item("COOKING OIL 1L", 142.0, "oil"), item("EGGS LARGE 12S", 119.0, "eggs"), item("DETERGENT POWDER 1KG", 165.0, "soap", 2), item("INSTANT NOODLES BEEF 60G", 12.0, "noodles", 10)),
            // Other countries: sales tax added at the counter, and money without cents.
            trip("WALMART", 48, 13, 60, item("WHOLE MILK 1 GAL", 3.42, "milk"), item("LARGE EGGS 12 CT", 2.97, "eggs"), item("POTATO CHIPS 8 OZ", 3.49, "chips", 2), item("COLA 2 L", 2.28, "cola", deposit = 10), country = "US", tax = 825),
            trip("AEON", 62, 19, 3000, item("MILK 1L", 238.0, "milk"), item("BREAD 6 SLICES", 158.0, "bread"), item("INSTANT NOODLES", 128.0, "noodles", 4), country = "JP"),
            trip("PUREGOLD", 75, 10, 1500, item("SINANDOMENG RICE 5KG", 279.0, "rice"), item("SARDINES IN TOMATO SAUCE 155G", 23.5, "sardines", 6), item("INSTANT COFFEE 200G", 209.0, "coffee"), item("CORN CHIPS BBQ 100G", 39.0, "chips", 2)),
            trip("LANDERS SUPERSTORE", 118, 15, 4000, item("CEREAL HONEY 330G", 205.0, "cereal", 3), item("FRESH MILK 1L", 94.0, "milk", 6), item("SALMON FILLET", 1190.0, grams = 820), item("OLIVE OIL 1L", 689.0)),
            // Last year.
            trip("SM SUPERMARKET", 380, 12, 3000, item("CHRISTMAS HAM 1KG", 699.0), item("QUESO DE BOLA 750G", 545.0), item("COLA 1.5L", 72.0, "cola", 4), item("FRUIT COCKTAIL 836G", 132.0, qty = 2)),
            // Nothing in it yet.
            trip("WALTERMART", 2, 9, 1200),
        )
    }

    private companion object { const val FIRST = 9_000_000_000_000_000L }
}
