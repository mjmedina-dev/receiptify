package com.receiptify.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.receiptify.app.data.Backup
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Region
import com.receiptify.app.data.Product
import com.receiptify.app.data.Store
import com.receiptify.app.data.Trip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** One writer at a time in the whole app, so saves land in order. */
private val io = Dispatchers.IO.limitedParallelism(1)
/** Saves still waiting. They outlive the screens: leaving right after a change doesn't lose it. */
private val saves = SupervisorJob()

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    /** A save that fails (a full disk) says so; the app carries on with what's in memory. */
    private val saving = CoroutineScope(saves + io + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.e("Receiptify", "Saving failed", e)
        viewModelScope.launch { notice = "Couldn't save. Your phone may be out of storage." }
    })

    /** Every receipt, newest first. */
    var trips by mutableStateOf<List<Trip>>(emptyList()); private set
    var openId by mutableStateOf<Long?>(null); private set
    private val blank = Trip(id = 0, country = "PH")
    /** The receipt that's open. Changing it changes it in the list. */
    var trip: Trip
        get() = trips.firstOrNull { it.id == openId } ?: blank
        private set(t) { trips = trips.map { if (it.id == t.id) t else it } }
    val isOpen: Boolean get() = trips.any { it.id == openId }
    var book by mutableStateOf<Map<String, Product>>(emptyMap()); private set

    init {
        // Opened again right after it was left: what's still being saved is read back too.
        if (saves.children.any()) runBlocking { withTimeoutOrNull(2000) { saves.children.toList().joinAll() } }
        val (t, b) = store.loadAll()
        trips = t; book = b
    }

    var theme by mutableStateOf(store.theme); private set
    var design by mutableStateOf(store.design); private set
    var haptics by mutableStateOf(store.haptics); private set
    var keepAwake by mutableStateOf(store.keepAwake); private set
    var welcomed by mutableStateOf(store.welcomed); private set
    var backedUpAt by mutableStateOf(store.backedUpAt); private set
    private var budget by mutableStateOf(store.budget)
    /** The budget new receipts start with; none in another country's money. Kept by country, as many share a "$"; only the euro is one money (older saves have the sign). */
    val defaultBudget: Long get() = Countries.of(country).let { if (budget.second == it.code || budget.second == it.sign) budget.first else 0 }
    /** The item being added or edited. Kept here so it outlives a change of theme, font size or language. */
    var draft by mutableStateOf<com.receiptify.app.ui.Draft?>(null)
    /** What just happened, shown for a moment. */
    var notice by mutableStateOf<String?>(null); private set
    /** A backup is being written or read. */
    var working by mutableStateOf(false); private set
    private val backup = Backup(app, store)
    var quickAdd by mutableStateOf(store.quickAdd); private set
    var hintsSeen by mutableStateOf(store.hintsSeen); private set
    /** The receipt just deleted, kept for a moment so it can be put back. */
    var deleted by mutableStateOf<Trip?>(null); private set

    /** An item taken off a receipt, and where it was, kept for a moment so it can be put back. */
    class TakenOff(val trip: Long, val at: Int, val item: CartItem)
    var takenOff by mutableStateOf<TakenOff?>(null); private set

    /** The country new receipts start in. */
    var country by mutableStateOf(store.country ?: guessCountry(app)); private set
    /** The sample receipts are being drawn. */
    private var sampling = false

    init { Region.country = Countries.of(country); Region.memberPrice = store.memberPrice; prune(); if (store.welcomed) giveSamples() }

    /** Where the phone is; the Philippines for anyone who already has receipts from before countries could be chosen. */
    private fun guessCountry(app: Application): String {
        if (trips.isNotEmpty() || book.isNotEmpty()) return trips.firstOrNull()?.country ?: Countries.home.code
        val phone = app.getSystemService(android.telephony.TelephonyManager::class.java)
        return listOfNotNull(phone?.networkCountryIso, phone?.simCountryIso, java.util.Locale.getDefault().country)
            .map { it.uppercase() }.firstOrNull { c -> Countries.all.any { it.code == c } } ?: Countries.home.code
    }

    fun open(id: Long) { openId = id; Region.country = Countries.of(trip.country) }
    fun close() { openId = null; Region.country = Countries.of(country) }
    fun rename(id: Long, name: String) {
        val t = trips.firstOrNull { it.id == id }?.copy(storeName = name.trim().ifBlank { "UNTITLED RECEIPT" }.uppercase()) ?: return
        trip = t
        saving.launch { store.saveTrip(t) }
    }

    /** Starts a receipt and opens it. One for an earlier day keeps the time of day it is now. */
    fun start(name: String, budgetCents: Long, day: java.time.LocalDate, taxBp: Int) {
        val at = if (day == java.time.LocalDate.now()) System.currentTimeMillis() else day.atTime(java.time.LocalTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val t = Trip(storeName = name.trim().ifBlank { "UNTITLED RECEIPT" }.uppercase(), budgetCents = budgetCents, startedAt = at, country = country, taxBp = taxBp.coerceIn(0, 5000))
        trips = (listOf(t) + trips).sortedByDescending { it.startedAt }
        open(t.id)
        persistTrip()
    }

    fun delete(id: Long) {
        val t = trips.firstOrNull { it.id == id } ?: return
        deleted = t
        trips = trips - t
        if (openId == id) close()
        saving.launch { store.deleteTrip(id) }
    }

    fun undoDelete() {
        val t = deleted ?: return
        deleted = null
        // A backup restored meanwhile brought it back already.
        if (trips.any { it.id == t.id }) return
        trips = (trips + t).sortedByDescending { it.startedAt }
        saving.launch { store.saveTrip(t) }
    }

    /** Too late to undo: the deleted receipt's photos can go. */
    fun deleteDone() { if (deleted != null) { deleted = null; prune() } }

    /** The country of the open receipt, and of the ones after it. */
    fun chooseCountry(code: String) {
        country = code; store.country = code
        if (isOpen) { trip = trip.copy(country = code, taxBp = if (Countries.of(code).taxOnTop) trip.taxBp else 0); persistTrip() }
        Region.country = Countries.of(code)
    }

    fun setTax(bp: Int) { trip = trip.copy(taxBp = bp.coerceIn(0, 5000)); persistTrip() }
    fun chooseMember(on: Boolean) { Region.memberPrice = on; store.memberPrice = on }

    fun chooseTheme(name: String) { theme = name; store.theme = name }
    fun chooseDesign(id: String) { design = id; store.design = id }
    fun chooseHaptics(on: Boolean) { haptics = on; store.haptics = on }
    fun chooseKeepAwake(on: Boolean) { keepAwake = on; store.keepAwake = on }
    fun chooseDefaultBudget(cents: Long) { budget = cents to Countries.of(country).let { if (it.sign == "€") it.sign else it.code }; store.budget = budget }
    fun welcomeDone() { welcomed = true; store.welcomed = true; giveSamples() }

    /** The two sample receipts, once, in the money of the country just chosen. */
    private fun giveSamples() {
        if (sampling || store.sampled) return
        sampling = true
        val at = Countries.of(country)
        viewModelScope.launch {
            val made = kotlinx.coroutines.withContext(io) {
                runCatching {
                    com.receiptify.app.ui.Samples.make(getApplication(), at, System.currentTimeMillis()) { b -> store.photoName().also { store.writePhoto(b, it) } }
                        .onEach(store::saveTrip).also { store.sampled = true }
                }.onFailure { android.util.Log.e("Receiptify", "No samples", it) }.getOrDefault(emptyList())
            }
            val ids = made.map { it.id }.toSet()
            trips = (trips.filterNot { it.id in ids } + made).sortedByDescending { it.startedAt }
            sampling = false
        }
    }
    /** Shows the introduction again, without changing anything. */
    fun welcomeAgain() { welcomed = false }
    /** The introduction has been finished before, so it can be left at any point. */
    val beenWelcomed: Boolean get() = store.welcomed
    fun noticeSeen() { notice = null }

    fun storageUsed(): Long = store.size()

    /** Runs [work] after every save still waiting, then shows what it returns. */
    private fun file(failed: String, work: () -> String) {
        if (working) return
        working = true
        viewModelScope.launch {
            notice = kotlinx.coroutines.withContext(io) {
                try { work() } catch (e: Backup.Wrong) { e.message } catch (e: Exception) { failed }
            }
            working = false
        }
    }

    /** Some cloud folders don't take "wt". */
    private fun openOut(to: Uri): java.io.OutputStream {
        val files = getApplication<Application>().contentResolver
        return runCatching { files.openOutputStream(to, "wt") }.getOrNull() ?: files.openOutputStream(to)!!
    }

    fun backUp(to: Uri) = file("The backup couldn't be saved. Check your free space and try again.") {
        openOut(to).use(backup::write)
        val now = System.currentTimeMillis()
        store.backedUpAt = now; backedUpAt = now
        "Backup saved"
    }

    fun restore(from: Uri) {
        file("This file couldn't be read. Choose a Receiptify backup.") {
            val r = getApplication<Application>().contentResolver.openInputStream(from)!!.use(backup::read)
            viewModelScope.launch {
                val back = r.trips.map { it.id }.toSet()
                trips = (trips.filterNot { it.id in back } + r.trips).sortedByDescending { it.startedAt }
                // The newer price wins.
                book = (book.values + r.book.values).groupBy { it.barcode }.mapValues { (_, p) -> p.maxBy { it.updatedAt } }
                persistBook()
            }
            "${r.trips.size} ${if (r.trips.size == 1) "receipt" else "receipts"} restored"
        }
    }

    fun exportSpreadsheet(to: Uri) {
        val all = trips.filterNot { it.sample }
        file("The spreadsheet couldn't be saved. Check your free space and try again.") {
            openOut(to).use { backup.spreadsheet(it, all) }
            "Spreadsheet saved"
        }
    }

    fun eraseReceipts() {
        trips = emptyList(); openId = null; deleted = null; takenOff = null
        saving.launch { store.deleteTrips() }
        prune()
        notice = "All receipts deleted"
    }

    fun eraseProducts() { book = emptyMap(); persistBook(); prune(); notice = "Saved products cleared" }

    /** Everything, as if just installed. */
    fun eraseAll() {
        eraseReceipts(); eraseProducts()
        store.forgetSettings()
        theme = store.theme; design = store.design; haptics = store.haptics; keepAwake = store.keepAwake
        quickAdd = store.quickAdd; hintsSeen = store.hintsSeen; backedUpAt = 0; budget = store.budget
        Region.memberPrice = store.memberPrice
        // Kept until chosen again in the introduction, so it doesn't change under the person.
        store.country = country
        welcomed = false; notice = null
    }
    fun chooseQuickAdd(on: Boolean) { quickAdd = on; store.quickAdd = on }
    fun hintsDone() { if (!hintsSeen) { hintsSeen = true; store.hintsSeen = true } }

    /** What's remembered about a product; its price only when it was in the same money. */
    fun lookup(barcode: String): Product? = book[barcode]?.let { if (it.country == trip.country) it else it.copy(unitCents = 0) }

    /**
     * Saves a photo and returns its name right away. It shows at once from memory; the JPEG is written off the main
     * thread, so adding an item never stutters.
     */
    fun savePhoto(bitmap: Bitmap): String {
        val name = store.photoName()
        com.receiptify.app.ui.cachePhoto(name, bitmap)
        saving.launch { store.writePhoto(bitmap, name) }
        return name
    }

    /** Replaces the line with the same id (or adds it), and remembers its barcode's name and price. */
    fun save(item: CartItem) {
        val items = trip.items
        trip = trip.copy(items = if (items.any { it.id == item.id }) items.map { if (it.id == item.id) item else it } else items + item)
        remember(item)
        persistTrip()
    }

    /**
     * Adds a new item. The same product at the same price already on the receipt gets the pieces added to its line
     * instead, so promos count across scans. Returns the line's id.
     */
    fun add(item: CartItem, newPhoto: Boolean = false): Long {
        val (next, id) = trip.adding(item, newPhoto)
        trip = next
        next.items.firstOrNull { it.id == id }?.let(::remember)
        persistTrip()
        return id
    }

    private fun remember(item: CartItem) {
        val key = item.barcode ?: return
        book = book + (key to Product(key, item.format, item.name, item.unitCents, item.photo, System.currentTimeMillis(), trip.country))
        persistBook()
    }

    /** A photo of the product for a line on the receipt, remembered for next time too. */
    fun setPhoto(id: Long, photo: String) {
        val item = trip.items.firstOrNull { it.id == id } ?: return
        trip = trip.copy(items = trip.items.map { if (it.id == id) it.copy(photo = photo) else it })
        persistTrip()
        val key = item.barcode ?: return
        book[key]?.let { book = book + (key to it.copy(photo = photo)); persistBook() }
    }

    /** One more of an item already on the receipt. */
    fun addOne(id: Long) {
        trip = trip.copy(items = trip.items.map { if (it.id == id) it.copy(qty = it.qty + 1) else it })
        persistTrip()
    }

    /** Takes back the last tap on Add: one fewer, or off the receipt when it was the only one. */
    fun removeOrLess(id: Long) {
        val item = trip.items.firstOrNull { it.id == id } ?: return
        if (item.qty > 1) {
            trip = trip.copy(items = trip.items.map { if (it.id == id) it.copy(qty = it.qty - 1) else it })
            persistTrip()
        } else remove(id)
    }

    fun remove(id: Long) {
        trip = trip.copy(items = trip.items.filterNot { it.id == id })
        persistTrip()
    }

    fun takeOff(id: Long) {
        val at = trip.items.indexOfFirst { it.id == id }
        if (at < 0) return
        takenOff = TakenOff(trip.id, at, trip.items[at])
        remove(id)
    }

    fun putBack() {
        val t = takenOff ?: return
        takenOff = null
        if (t.trip != trip.id || trip.items.any { it.id == t.item.id }) return
        trip = trip.copy(items = trip.items.toMutableList().apply { add(t.at.coerceAtMost(size), t.item) })
        persistTrip()
    }

    fun takeOffDone() { takenOff = null }

    fun setBudget(cents: Long) { trip = trip.copy(budgetCents = cents); persistTrip() }

    fun setStoreName(name: String) { trip = trip.copy(storeName = name.ifBlank { "UNTITLED RECEIPT" }.uppercase()); persistTrip() }

    fun forget(barcode: String) {
        book = book - barcode
        persistBook()
        prune()
    }

    private fun prune() {
        // A restore is still bringing photos in.
        if (working || sampling) return
        // What can still be undone, or is being added, keeps its photos too.
        val keep = ((trips + listOfNotNull(deleted)).flatMap { it.items }.mapNotNull { it.photo } + book.values.mapNotNull { it.photo } + listOfNotNull(takenOff?.item?.photo, draft?.photo)).toSet()
        saving.launch { store.prunePhotos(keep) }
    }

    private fun persistTrip() { val t = trip; if (t.id != 0L) saving.launch { store.saveTrip(t) } }
    private fun persistBook() { val b = book; saving.launch { store.saveBook(b) } }
}
