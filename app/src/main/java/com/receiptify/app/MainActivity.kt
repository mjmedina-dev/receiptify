package com.receiptify.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Region
import com.receiptify.app.data.Weight
import com.receiptify.app.ui.HomeScreen
import com.receiptify.app.ui.SettingsScreen
import com.receiptify.app.ui.SpendingScreen
import com.receiptify.app.ui.Tab
import com.receiptify.app.ui.TabBar
import com.receiptify.app.ui.paperTable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.LaunchedEffect
import com.receiptify.app.ui.WelcomeScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.receiptify.app.ui.LocalSheets
import com.receiptify.app.ui.Receiptify
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import com.receiptify.app.data.plainAmount
import com.receiptify.app.scan.BarcodeKinds
import com.receiptify.app.scan.Scan
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.CoffeeReminder
import com.receiptify.app.data.CoffeeStore
import com.receiptify.app.data.Product
import com.receiptify.app.scan.ScanMode
import com.receiptify.app.scan.ScannerScreen
import com.receiptify.app.ui.Draft
import com.receiptify.app.ui.ItemSheet
import com.receiptify.app.ui.ReceiptScreen
import com.receiptify.app.ui.ReceiptifyTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        fastestScreen()
        val theme = vm.theme
        kotlin.concurrent.thread(name = "warm") { com.receiptify.app.ui.palette(theme, false).let { if (!it.isDark) com.receiptify.app.ui.warmPaper(it.page) } }
        setContent {
            val colors = com.receiptify.app.ui.palette(vm.theme, androidx.compose.foundation.isSystemInDarkTheme())
            // Haptics can be turned off in Settings, everywhere at once.
            val haptics = if (vm.haptics) androidx.compose.ui.platform.LocalHapticFeedback.current else NoHaptics
            CompositionLocalProvider(androidx.compose.ui.platform.LocalHapticFeedback provides haptics, com.receiptify.app.ui.LocalReceiptStyle provides com.receiptify.app.ui.receiptStyle(vm.design)) { ReceiptifyTheme(colors) { App(vm) } }
        }
    }

    /** Changed on the way out, as the home screen redraws its icons then. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppIcon.show(applicationContext, vm.theme)
    }

    /** Runs at the highest refresh rate the screen has at its current size: 90, 120, 144 Hz… */
    private fun fastestScreen() {
        val screen = androidx.core.content.ContextCompat.getDisplayOrDefault(this)
        val now = screen.mode
        val best = screen.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
        if (android.os.Build.VERSION.SDK_INT >= 35) window.isFrameRatePowerSavingsBalanced = false
    }
}

private object NoHaptics : androidx.compose.ui.hapticfeedback.HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) {}
}

@Composable
private fun App(vm: AppViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.RECEIPTS) }
    val pages = rememberSaveableStateHolder()
    var scanner by rememberSaveable { mutableStateOf<ScanMode?>(null) }
    // Where to go back to after a product photo: the tag scanner or the receipt.
    var afterPhoto by rememberSaveable { mutableStateOf<ScanMode?>(null) }
    val editing by remember { androidx.compose.runtime.derivedStateOf { vm.draft != null && scanner != ScanMode.PHOTO } }

    fun known(scan: Scan): Product? = scan.barcodeKey?.let(vm::lookup) ?: scan.tagKey?.let(vm::lookup)

    // Only whether one is open: an item added to it redraws the receipt, not the whole app.
    val open by remember { androidx.compose.runtime.derivedStateOf { vm.isOpen } }
    if (!open) scanner = null
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheets = remember { mutableStateListOf<@Composable () -> Unit>() }
    val scanning = scanner
    // The mode it closes in, while it fades out.
    var shown by remember { mutableStateOf(scanning) }
    if (scanning != null) shown = scanning
    // Gets the camera library ready when a receipt opens; the camera itself starts only with the scanner.
    LaunchedEffect(open) {
        if (open && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            delay(500); runCatching { androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context) }
        }
    }
    val window = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(vm.keepAwake, open) { window.keepScreenOn = vm.keepAwake && open }
    // The coffee pop-up: at most once per launch, and only in the Philippines, as the QR code works with banks there.
    var coffee by rememberSaveable { mutableStateOf(false) }
    var coffeeChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm.welcomed) {
        if (!vm.welcomed || coffeeChecked) return@LaunchedEffect
        val today = java.time.LocalDate.now().toEpochDay()
        val state = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CoffeeStore.recordOpened(context, today) }
        // The debug app asks when started with `--ez coffee true`.
        val testing = context.packageName.endsWith(".debug") && (context as? android.app.Activity)?.intent?.getBooleanExtra("coffee", false) == true
        if (testing || vm.country == "PH" && CoffeeReminder.shouldAsk(state, today)) {
            delay(1200)
            // Someone already doing something isn't interrupted; it can wait for another launch.
            if (vm.welcomed && tab == Tab.RECEIPTS && !vm.isOpen && vm.draft == null && sheets.isEmpty()) { coffee = true; CoffeeStore.saveAsked(context, today) }
        }
        coffeeChecked = true
    }
    Box(Modifier.fillMaxSize().background(Receiptify.colors.page)) {
    CompositionLocalProvider(LocalSheets provides sheets) {
    run {
        // Light pages get dark status bar icons, whatever the phone's own theme.
        val view = androidx.compose.ui.platform.LocalView.current
        val dark = Receiptify.colors.isDark
        val covered = scanning != null
        androidx.compose.runtime.SideEffect {
            if (covered) return@SideEffect
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        BackHandler(enabled = open || tab != Tab.RECEIPTS) { if (vm.isOpen) vm.close() else tab = Tab.RECEIPTS }
        AnimatedContent(
            vm.openId, label = "screen",
            transitionSpec = {
                // Opening: the receipt comes up off the table. Closing: it's put back.
                val opening = targetState != null
                (fadeIn(tween(220)) + scaleIn(spring(0.9f, 420f), initialScale = if (opening) 0.9f else 1.06f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = if (opening) 1.06f else 0.9f))
            },
        ) { id ->
            val trip = vm.trips.firstOrNull { it.id == id }
            if (id == null) {
                Box(Modifier.fillMaxSize().paperTable()) {
                    // Pages switch at once; each keeps its place.
                    pages.SaveableStateProvider(tab.name) { when (tab) {
                        Tab.RECEIPTS -> HomeScreen(
                            trips = vm.trips, country = vm.country, budget = vm.defaultBudget,
                            onOpen = vm::open, onStart = vm::start, onRename = vm::rename, onDelete = vm::delete,
                            onCountry = vm::chooseCountry,
                            deleted = vm.deleted != null, onUndoDelete = vm::undoDelete, onDeleteDone = vm::deleteDone,
                        )
                        Tab.SPENDING -> SpendingScreen(vm.trips, vm.country, vm::open)
                        Tab.SETTINGS -> SettingsScreen(vm)
                    } }
                    TabBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
                }
            } else if (trip != null) {
                // The same list while only this receipt changes, so the usual isn't worked out again for every item.
                val others by remember(id) { androidx.compose.runtime.derivedStateOf { vm.trips.filter { it.id != id } } }
                ReceiptScreen(
                    trip = trip,
                    usual = remember(others, Region.country) { com.receiptify.app.ui.usualSpend(others, Region.country, id) },
                    onScan = { scanner = ScanMode.TAG },
                    onType = { vm.draft = Draft() },
                    onEdit = { vm.draft = Draft.of(it) },
                    onRemove = vm::takeOff, removed = vm.takenOff, onPutBack = vm::putBack, onRemoveDone = vm::takeOffDone,
                    onBudget = vm::setBudget,
                    onStoreName = vm::setStoreName,
                    onDelete = { vm.delete(id) },
                    onBack = vm::close,
                    onTax = vm::setTax,
                    onCountry = vm::chooseCountry,
                )
            }
        }
    }

    }
    AnimatedVisibility(
        scanning != null,
        enter = fadeIn(tween(220)) + scaleIn(spring(0.9f, 420f), initialScale = 0.94f),
        exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.94f),
    ) {
        val mode = shown ?: return@AnimatedVisibility
        BackHandler { scanner = null }
        // Nothing underneath can be tapped meanwhile.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
        ScannerScreen(
            closing = scanning == null,
            covered = editing,
            mode = mode,
            trip = vm.trip,
            quickAdd = vm.quickAdd,
            showHints = !vm.hintsSeen,
            onHintsSeen = vm::hintsDone,
            lookup = ::known,
            onAdd = { scan -> vm.add(itemFrom(scan, known(scan), vm), newPhoto = scan.productPhoto != null) },
            onMore = vm::addOne,
            onUndo = vm::removeOrLess,
            onEdit = { scan -> vm.draft = draftFrom(scan, known(scan), vm) },
            onPhoto = { bitmap ->
                vm.draft = vm.draft?.copy(photo = vm.savePhoto(bitmap))
                scanner = afterPhoto
            },
            onTypeInstead = { vm.draft = Draft() },
            onClose = {
                if (mode == ScanMode.PHOTO) scanner = afterPhoto else scanner = null
            },
        )
    }
    sheets.forEach { sheet -> key(sheet) { sheet() } }

    // The draft itself is read inside the sheet: typing in it never redraws the pages behind.
    if (editing) {
        // A second tap while the sheet closes must not add the pieces twice.
        var saved by remember { mutableStateOf(false) }
        ItemSheet(
            draft = { vm.draft },
            onChange = { vm.draft = it },
            onTakePhoto = { afterPhoto = scanner; scanner = ScanMode.PHOTO },
            onSave = { item -> if (!saved) { saved = true; if (vm.trip.items.any { it.id == item.id }) vm.save(item) else vm.add(item, newPhoto = true) } },
            onDelete = vm::takeOff,
            onDismiss = { vm.draft = null },
        )
    }
    if (coffee) com.receiptify.app.ui.CoffeeSheet(ask = true) { coffee = false }
    Notice(vm.notice, vm::noticeSeen, Modifier.align(Alignment.BottomCenter))
    AnimatedVisibility(!vm.welcomed, enter = fadeIn(tween(200)), exit = fadeOut(tween(320)) + scaleOut(tween(320), targetScale = 1.04f)) {
        WelcomeScreen(vm.country, vm::chooseCountry, vm.defaultBudget, vm::chooseDefaultBudget, vm.theme, vm::chooseTheme, vm.design, vm::chooseDesign, vm::welcomeDone, canLeave = vm.beenWelcomed)
    }
    }
}

/** What just happened, above the navigation bar for a few seconds. */
@Composable
private fun Notice(text: String?, onDone: () -> Unit, modifier: Modifier) {
    LaunchedEffect(text) { if (text != null) { delay(3500); onDone() } }
    // Keeps its words while it fades.
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(text != null, modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 88.dp), enter = fadeIn() + scaleIn(spring(0.8f, 500f), initialScale = 0.9f), exit = fadeOut(tween(160))) {
        Text(
            last, style = com.receiptify.app.ui.font(15, FontWeight.SemiBold), color = Receiptify.colors.onButton, textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Receiptify.colors.button).padding(horizontal = 20.dp, vertical = 13.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** A weighed-goods sticker's own price, when the tag's printed price wasn't read the same. */
private fun weighed(scan: Scan) = scan.barcode?.let { BarcodeKinds.weighed(it.value) }

/**
 * The price of one piece. A sign that says "3 FOR ₱100" with ₱100 as its big price means ₱33.33 each, and the promo
 * makes three come to exactly ₱100.
 */
private fun unitCents(scan: Scan): Long {
    val promo = scan.promo
    return if (promo is Promo.Bundle && promo.priceCents == scan.cents) Math.round(scan.cents.toDouble() / promo.count) else scan.cents
}

/** The receipt line for a tag added with one tap. */
private fun itemFrom(scan: Scan, known: Product?, vm: AppViewModel): CartItem {
    val weighed = weighed(scan)
    return CartItem(
        id = System.currentTimeMillis(),
        barcode = scan.key,
        format = if (weighed != null) "WEIGHED" else scan.barcode?.format ?: if (scan.tagKey != null) "TAG" else null,
        name = (known?.name ?: scan.tagName ?: "ITEM").uppercase(),
        unitCents = unitCents(scan),
        qty = 1,
        promo = scan.promo ?: Promo.None,
        // A product photo just taken beats the saved one, which beats a photo of its tag.
        photo = scan.productPhoto?.let(vm::savePhoto) ?: known?.photo ?: scan.photo?.let(vm::savePhoto),
        grams = if (scan.perKilo) scan.grams ?: 1000 else null,
        depositCents = scan.deposit,
    )
}

/** The sheet to check a tag over before adding it, filled in from what was read and what's remembered. */
private fun draftFrom(scan: Scan, known: Product?, vm: AppViewModel): Draft {
    val weighed = weighed(scan)
    val names = (listOfNotNull(known?.name, scan.tagName)).distinct()
    return Draft(
        barcode = scan.key,
        format = if (weighed != null) "WEIGHED" else scan.barcode?.format ?: if (scan.tagKey != null) "TAG" else null,
        name = names.firstOrNull().orEmpty(),
        priceText = plainAmount(unitCents(scan).let { if (scan.perKilo) Weight.price(it) else it }),
        depositCents = scan.deposit,
        qty = 1,
        promo = scan.promo ?: Promo.None,
        photo = scan.productPhoto?.let(vm::savePhoto) ?: known?.photo ?: scan.photo?.let(vm::savePhoto),
        nameOptions = names,
        priceOptions = listOfNotNull(unitCents(scan), scan.cents, weighed?.priceCents, scan.alt, scan.choice?.cents, known?.unitCents?.takeIf { it > 0 }).distinct(),
        suggestedPromo = scan.promo,
        // Weighed packs differ every time, so "last time" means nothing for them.
        savedPrice = known?.unitCents?.takeIf { it > 0 && it != unitCents(scan) && weighed == null },
        nameFromBook = known != null,
        perKilo = scan.perKilo,
        weightText = if (scan.perKilo) Weight.text(scan.grams ?: 1000) else "",
    )
}
