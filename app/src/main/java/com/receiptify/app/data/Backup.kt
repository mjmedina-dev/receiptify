package com.receiptify.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One file with every receipt, saved product and photo in it, and the way back. */
class Backup(private val context: Context, private val store: Store) {
    class Wrong(message: String) : Exception(message)
    class Restored(val trips: List<Trip>, val book: Map<String, Product>)

    fun write(out: OutputStream) = ZipOutputStream(out.buffered()).use { zip ->
        fun put(name: String, from: InputStream) { zip.putNextEntry(ZipEntry(name)); from.use { it.copyTo(zip) }; zip.closeEntry() }
        put(HEADER, JSONObject().put("app", "receiptify").put("version", 1).put("made", System.currentTimeMillis()).toString().byteInputStream())
        // One that can't be read would make the whole backup impossible to restore.
        store.tripFiles().filter { store.readTrip(it) != null }.forEach { put("trips/${it.name}", it.inputStream()) }
        if (store.readBook(store.bookFile) != null) put("pricebook.json", store.bookFile.inputStream())
        store.photosDir.listFiles { f -> f.name.endsWith(".jpg") }?.forEach { put("photos/${it.name}", it.inputStream()) }
    }

    /**
     * Adds a backup to what's here: nothing already on the phone is removed, and a receipt that's in both comes back as
     * it was in the backup. The whole file is checked before anything is changed.
     */
    fun read(from: InputStream): Restored {
        val dir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var known = false
            var total = 0L
            val book = File(dir, "pricebook.json")
            ZipInputStream(from.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    // Only names the app itself writes, so a file can never land anywhere else.
                    val to = when {
                        e.name == HEADER -> File(dir, HEADER)
                        e.name == "pricebook.json" -> book
                        TRIP.matches(e.name) || PHOTO.matches(e.name) -> File(dir, e.name).also { it.parentFile?.mkdirs() }
                        else -> continue
                    }
                    to.outputStream().use { o ->
                        val b = ByteArray(64 * 1024)
                        while (true) {
                            val n = zip.read(b); if (n < 0) break
                            total += n
                            if (total > MOST) throw Wrong("This backup is too large to restore.")
                            o.write(b, 0, n)
                        }
                    }
                    if (e.name == HEADER) known = runCatching { JSONObject(to.readText()).getString("app") == "receiptify" }.getOrDefault(false)
                }
            }
            if (!known) throw Wrong("This file isn't a Receiptify backup.")
            val trips = File(dir, "trips").listFiles().orEmpty().map { store.readTrip(it) ?: throw Wrong("This backup is damaged and can't be restored.") }.distinctBy { it.id }
            val products = if (book.exists()) store.readBook(book) ?: throw Wrong("This backup is damaged and can't be restored.") else emptyMap()
            // Moved in whole: a full disk can't leave half a photo where a good one was.
            File(dir, "photos").listFiles().orEmpty().forEach { f ->
                val to = File(store.photosDir, f.name)
                if (!f.renameTo(to)) {
                    val tmp = f.copyTo(File(store.photosDir, f.name + ".tmp"), overwrite = true)
                    if (!tmp.renameTo(to)) throw java.io.IOException("Couldn't restore ${f.name}")
                }
            }
            trips.forEach(store::saveTrip)
            return Restored(trips, products)
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Every item bought, a row each, for Excel or Google Sheets. */
    fun spreadsheet(out: OutputStream, trips: List<Trip>) = out.bufferedWriter().use { w ->
        // Excel only reads accents and currency signs correctly with this mark first.
        w.write("\uFEFF")
        fun row(vararg cells: Any?) = w.write(cells.joinToString(",", postfix = "\r\n") { cell(it) })
        fun money(cents: Long) = String.format(Locale.US, "%.2f", cents / 100.0)
        val day = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        row("Receipt", "Date", "Country", "Currency", "Item", "Quantity", "Weight (g)", "Unit price", "Discount", "Deposit", "Total", "Barcode")
        trips.forEach { t ->
            val country = Countries.of(t.country)
            t.items.forEach { i ->
                row(t.storeName, day.format(Date(t.startedAt)), country.name, country.sign, i.name, i.qty, i.grams, money(i.unitCents), money(i.discountCents), money(i.depositCents * i.qty), money(i.netCents), i.barcode?.takeIf { it.all(Char::isDigit) })
            }
            if (t.taxCents > 0) row(t.storeName, day.format(Date(t.startedAt)), country.name, country.sign, "Sales tax", "", "", "", "", "", money(t.taxCents), "")
        }
    }

    private fun cell(v: Any?): String {
        val s = v?.toString().orEmpty()
        // Text off a price tag must never run as a formula.
        val safe = if (v is String && s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
        return if (safe.any { it in ",\"\n\r" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private companion object {
        const val HEADER = "receiptify.json"
        const val MOST = 2_000_000_000L
        val TRIP = Regex("trips/\\d{1,19}\\.json")
        val PHOTO = Regex("photos/[A-Za-z0-9][A-Za-z0-9_-]*\\.jpg")
    }
}
