package com.receiptify.app.data

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Everything is kept on the phone, as small JSON files and JPEGs in the app's private folder. */
class Store(context: Context) {
    /** The one receipt older versions kept. */
    private val oldTrip = File(context.filesDir, "trip.json")
    private val tripsDir = File(context.filesDir, "trips").apply { mkdirs() }
    val bookFile = File(context.filesDir, "pricebook.json")
    val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var country: String?
        get() = prefs.getString("country", null)
        set(v) { prefs.edit().putString("country", v).apply() }
    var memberPrice: Boolean
        get() = prefs.getBoolean("memberPrice", false)
        set(v) { prefs.edit().putBoolean("memberPrice", v).apply() }
    /** "light", "dark" or "system". */
    var theme: String
        get() = prefs.getString("theme", null) ?: if (prefs.getBoolean("dark", false)) "dark" else "light"
        set(v) { prefs.edit().putString("theme", v).apply() }
    /** The receipt design's id: see ReceiptStyle.kt. */
    var design: String
        get() = prefs.getString("design", null) ?: "classic"
        set(v) { prefs.edit().putString("design", v).apply() }
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(v) { prefs.edit().putBoolean("haptics", v).apply() }
    var keepAwake: Boolean
        get() = prefs.getBoolean("keepAwake", false)
        set(v) { prefs.edit().putBoolean("keepAwake", v).apply() }
    /** The budget new receipts start with, in the money it was set in. */
    var budget: Pair<Long, String>
        get() = prefs.getLong("budget", 0) to (prefs.getString("budgetSign", null) ?: "")
        set(v) { prefs.edit().putLong("budget", v.first).putString("budgetSign", v.second).apply() }
    var welcomed: Boolean
        get() = prefs.getBoolean("welcomed", false)
        set(v) { prefs.edit().putBoolean("welcomed", v).apply() }
    /** The sample receipts were given once; deleted, they stay away. */
    var sampled: Boolean
        get() = prefs.getBoolean("sampled", false)
        set(v) { prefs.edit().putBoolean("sampled", v).apply() }
    var backedUpAt: Long
        get() = prefs.getLong("backedUpAt", 0)
        set(v) { prefs.edit().putLong("backedUpAt", v).apply() }
    fun forgetSettings() { prefs.edit().clear().apply() }
    var quickAdd: Boolean
        get() = prefs.getBoolean("quickAdd", false)
        set(v) { prefs.edit().putBoolean("quickAdd", v).apply() }
    var hintsSeen: Boolean
        get() = prefs.getBoolean("hintsSeen", false)
        set(v) { prefs.edit().putBoolean("hintsSeen", v).apply() }

    /** A receipt's file couldn't be read: its photos are then left alone, as nothing says which are its. */
    private var unreadable = false
    /** The same for the saved products; what was in the file is kept in [badBook]. */
    private var bookUnreadable = false
    private val badBook = File(bookFile.path + ".bad")

    /** Every receipt and saved product, read side by side as the first page waits for them. */
    fun loadAll(): Pair<List<Trip>, Map<String, Product>> = runBlocking {
        val book = async(Dispatchers.Default) { loadBook() }
        loadTrips() to book.await()
    }

    /** Every receipt, newest first. */
    fun loadTrips(): List<Trip> {
        if (oldTrip.exists()) {
            val old = readTrip(oldTrip)
            // Gone only once it's safely in its new place.
            if (old == null || old.items.isEmpty() || runCatching { saveTrip(old) }.isSuccess && fileOf(old.id).exists()) oldTrip.renameTo(File(oldTrip.path + ".old"))
        }
        val files = tripFiles()
        val read = if (files.size < 8) files.map(::readTrip) else runBlocking { files.map { async(Dispatchers.Default) { readTrip(it) } }.awaitAll() }
        if (null in read) unreadable = true
        return read.filterNotNull().distinctBy { it.id }.sortedByDescending { it.startedAt }
    }

    fun tripFiles(): List<File> = tripsDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().toList()

    /** Bytes used by receipts, products and photos. */
    fun size(): Long = tripFiles().sumOf { it.length() } + bookFile.length() + photosDir.listFiles().orEmpty().sumOf { it.length() }

    fun deleteTrips() { tripFiles().forEach { it.delete() }; File(oldTrip.path + ".old").delete(); unreadable = false }

    private fun fileOf(id: Long) = File(tripsDir, "$id.json")

    fun deleteTrip(id: Long) { fileOf(id).delete() }

    fun readTrip(file: File): Trip? = runCatching {
        val o = JSONObject(file.readText())
        Trip(
            id = o.optLong("id", o.optLong("started", System.currentTimeMillis())),
            country = o.optString("country", "PH"),
            taxBp = o.optInt("tax", 0),
            sample = o.optBoolean("sample", false),
            storeName = o.optString("store", "MY GROCERY"),
            budgetCents = o.optLong("budget", 0),
            startedAt = o.optLong("started", System.currentTimeMillis()),
            items = o.optJSONArray("items")?.let { a -> (0 until a.length()).map { itemFrom(a.getJSONObject(it)) }.distinctBy { it.id } }.orEmpty(),
        )
    }.getOrNull()

    fun saveTrip(trip: Trip) {
        val o = JSONObject()
            .put("id", trip.id).put("country", trip.country).put("tax", trip.taxBp)
            .put("store", trip.storeName)
            .put("budget", trip.budgetCents)
            .put("started", trip.startedAt)
            .apply { if (trip.sample) put("sample", true) }
            .put("items", JSONArray().apply { trip.items.forEach { put(itemTo(it)) } })
        writeAtomically(fileOf(trip.id), o.toString())
    }

    fun loadBook(): Map<String, Product> {
        if (!bookFile.exists()) return emptyMap()
        // The next save replaces the file, so what's in it is put aside first.
        return readBook(bookFile) ?: emptyMap<String, Product>().also { bookUnreadable = true; runCatching { bookFile.copyTo(badBook, overwrite = true) } }
    }

    /** Null when it isn't there or can't be read. */
    fun readBook(file: File): Map<String, Product>? = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Product(
                barcode = o.getString("barcode"),
                format = o.optString("format").ifEmpty { null },
                name = o.optString("name"),
                unitCents = o.optLong("unit"),
                photo = o.optString("photo").ifEmpty { null },
                updatedAt = o.optLong("updated"),
                country = o.optString("country", "PH"),
            )
        }.associateBy { it.barcode }
    }.getOrNull()

    fun saveBook(book: Map<String, Product>) {
        val a = JSONArray()
        book.values.sortedByDescending { it.updatedAt }.forEach { p ->
            a.put(
                JSONObject()
                    .put("barcode", p.barcode)
                    .put("format", p.format ?: "")
                    .put("name", p.name)
                    .put("unit", p.unitCents)
                    .put("photo", p.photo ?: "")
                    .put("updated", p.updatedAt)
                    .put("country", p.country)
            )
        }
        writeAtomically(bookFile, a.toString())
        if (book.isEmpty()) { badBook.delete(); bookUnreadable = false }
    }

    /** A new photo's file name. */
    fun photoName(): String = UUID.randomUUID().toString() + ".jpg"

    /** Saves a smaller JPEG copy as [name]. Slow: off the main thread. */
    fun writePhoto(bitmap: Bitmap, name: String) {
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > 720) {
            val s = 720f / longest
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * s).toInt().coerceAtLeast(1), (bitmap.height * s).toInt().coerceAtLeast(1), true)
        } else bitmap
        val tmp = File(photosDir, "$name.tmp")
        // A full disk doesn't throw here: it only answers false.
        val whole = tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        if (!whole || !tmp.renameTo(File(photosDir, name))) { tmp.delete(); throw java.io.IOException("Couldn't save $name") }
    }

    /** Deletes photos nothing points to any more. */
    fun prunePhotos(keep: Set<String>) {
        if (unreadable || bookUnreadable) return
        val spare = photosDir.listFiles().orEmpty().filter { it.name !in keep }
        if (spare.isEmpty()) return
        // A receipt on the disk that isn't in the list, as after a restore that was cut short, keeps its photos.
        val saved = tripFiles().map { readTrip(it) ?: return }.flatMap { it.items }.mapNotNull { it.photo }.toSet()
        spare.forEach { if (it.name !in saved) it.delete() }
    }

    private fun writeAtomically(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        // On the disk before it takes the old one's place: a flat battery can't leave an empty receipt.
        java.io.FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (!tmp.renameTo(file)) throw java.io.IOException("Couldn't save ${file.name}")
    }

    private fun itemTo(i: CartItem) = JSONObject()
        .put("id", i.id)
        .put("barcode", i.barcode ?: "")
        .put("format", i.format ?: "")
        .put("name", i.name)
        .put("unit", i.unitCents)
        .put("qty", i.qty)
        .put("promo", promoTo(i.promo))
        .put("photo", i.photo ?: "")
        .apply { i.grams?.let { put("grams", it) }; if (i.depositCents > 0) put("deposit", i.depositCents) }

    private fun itemFrom(o: JSONObject) = CartItem(
        id = o.getLong("id"),
        barcode = o.optString("barcode").ifEmpty { null },
        format = o.optString("format").ifEmpty { null },
        name = o.optString("name"),
        unitCents = o.optLong("unit"),
        qty = o.optInt("qty", 1),
        promo = promoFrom(o.optJSONObject("promo")),
        photo = o.optString("photo").ifEmpty { null },
        grams = if (o.has("grams")) o.optInt("grams").takeIf { it > 0 } else null,
        depositCents = o.optLong("deposit", 0),
    )

    private fun promoTo(p: Promo): JSONObject = when (p) {
        Promo.None -> JSONObject().put("t", "none")
        is Promo.PercentOff -> JSONObject().put("t", "pct").put("a", p.percent)
        is Promo.BuyTake -> JSONObject().put("t", "bt").put("a", p.buy).put("b", p.take)
        is Promo.Bundle -> JSONObject().put("t", "bundle").put("a", p.count).put("b", p.priceCents)
        is Promo.AmountOff -> JSONObject().put("t", "off").put("a", p.cents)
        is Promo.Wholesale -> JSONObject().put("t", "whole").put("a", p.min).put("b", p.eachCents)
    }

    private fun promoFrom(o: JSONObject?): Promo = when (o?.optString("t")) {
        "pct" -> Promo.PercentOff(o.optInt("a"))
        "bt" -> Promo.BuyTake(o.optInt("a"), o.optInt("b"))
        "bundle" -> Promo.Bundle(o.optInt("a"), o.optLong("b"))
        "whole" -> Promo.Wholesale(o.optInt("a"), o.optLong("b"))
        "off" -> Promo.AmountOff(o.optLong("a"))
        else -> Promo.None
    }
}
