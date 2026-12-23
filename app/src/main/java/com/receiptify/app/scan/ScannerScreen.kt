package com.receiptify.app.scan

import com.receiptify.app.ui.Receiptify
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.receiptify.app.R
import com.receiptify.app.data.Product
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Trip
import com.receiptify.app.data.Weight
import com.receiptify.app.data.label
import com.receiptify.app.data.pesos
import com.receiptify.app.ui.CapsuleButton
import com.receiptify.app.ui.GlassIconButton
import com.receiptify.app.ui.font
import com.receiptify.app.ui.mono
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import androidx.compose.ui.geometry.Size as GSize

enum class ScanMode { TAG, PHOTO }

/** Behind the camera, and on the lit flashlight button: the same in every theme. */
private val Night = Color(0xFF0E0E10)
/** A fresh, natural green, like a leaf: the box once a tag is captured. */
private val Leaf = Color(0xFF3BAF6A)
private val Amber = Color(0xFFFDCC41)

// The cards over the camera are in the theme's own colours.
private val Card: Color @Composable get() = Receiptify.colors.card
private val Ink: Color @Composable get() = Receiptify.colors.text
private val Sub: Color @Composable get() = Receiptify.colors.subtitle
private val Red: Color @Composable get() = Receiptify.colors.red
/** The main button, with white words on it. */
private val Main: Color @Composable get() = Receiptify.colors.scan
/** Prices and links on a card. */
private val MainInk: Color @Composable get() = Receiptify.colors.scanInk
/** Quiet fills on a card: secondary buttons, notes, chips. */
private val Wash: Color @Composable get() = Receiptify.colors.text.copy(alpha = 0.06f)

/** What was just added from this screen, so it can be undone or added again. */
private data class Added(val key: String, val id: Long, val name: String, val cents: Long, val at: Long)

/**
 * The camera. In [ScanMode.TAG] it reads the name and price off the tag being aimed at, live, and adds it to the
 * receipt with one tap, then keeps scanning. In [ScanMode.PHOTO] it only takes a picture of the product.
 */
@Composable
fun ScannerScreen(
    mode: ScanMode,
    trip: Trip,
    quickAdd: Boolean,
    showHints: Boolean,
    closing: Boolean,
    covered: Boolean,
    onHintsSeen: () -> Unit,
    lookup: (Scan) -> Product?,
    onAdd: (Scan) -> Long,
    onMore: (Long) -> Unit,
    onUndo: (Long) -> Unit,
    onEdit: (Scan) -> Unit,
    onPhoto: (Bitmap) -> Unit,
    onTypeInstead: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val c = com.receiptify.app.ui.Receiptify.colors
    BackHandler(onBack = onClose)

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    // Back from the phone's settings.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize().background(if (granted) Night else c.page)) {
        if (granted) {
            LightStatusIcons()
            val owner = LocalLifecycleOwner.current
            val rig = remember { CameraRig(context) }
            DisposableEffect(rig) { rig.start(owner); onDispose { rig.release() } }
            // Behind a sheet the camera stops, once the sheet has slid in: all of the phone goes to the sheet.
            LaunchedEffect(covered) { if (covered) { delay(420); rig.rest() } else rig.start(owner) }
            // Fades in with its first picture, and stays: after a rest the last picture holds until the next.
            var seen by remember { mutableStateOf(false) }
            if (rig.streaming) seen = true
            val lit by animateFloatAsState(if (seen) 1f else 0f, tween(180), label = "lit")
            AndroidView({ rig.view }, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - lit }.background(Night))
            key(mode) { CameraContent(mode, trip, quickAdd, showHints, rig, closing, covered, onHintsSeen, lookup, onAdd, onMore, onUndo, onEdit, onPhoto, onTypeInstead, onClose) }
            if (rig.failed) Column(
                Modifier.align(Alignment.Center).padding(32.dp).clip(RoundedCornerShape(28.dp)).background(Card).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Camera Unavailable", style = font(20, FontWeight.Bold), color = Ink)
                Text("Another app may be using the camera. Close it, then try again.", style = font(15), color = Sub, textAlign = TextAlign.Center)
                CapsuleButton("Try Again", { rig.start(owner) }, background = Receiptify.colors.button, foreground = Receiptify.colors.onButton)
            }
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Camera Access Required", style = font(22, FontWeight.SemiBold), color = c.text)
                Text(
                    "Receiptify uses your camera to capture shelf price tags. All processing stays on your device.",
                    style = font(16), color = c.subtitle, textAlign = TextAlign.Center,
                )
                // Refused twice, Android no longer asks: only the phone's settings can allow it.
                val activity = context as? android.app.Activity
                val blocked = asked && activity != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                if (asked) CapsuleButton(if (blocked) "Open Phone Settings" else "Allow Camera Access", {
                    if (blocked) runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))) }
                    else launcher.launch(Manifest.permission.CAMERA)
                })
                CapsuleButton("Enter Item Manually", onTypeInstead, background = c.glass, foreground = c.text)
            }
            GlassIconButton(R.drawable.ic_sf_xmark, "Close", onClose, modifier = Modifier.statusBarsPadding().padding(16.dp))
        }
    }
}

@Composable
private fun CameraContent(
    mode: ScanMode,
    trip: Trip,
    quickAdd: Boolean,
    showHints: Boolean,
    rig: CameraRig,
    closing: Boolean,
    covered: Boolean,
    onHintsSeen: () -> Unit,
    lookup: (Scan) -> Product?,
    onAdd: (Scan) -> Long,
    onMore: (Long) -> Unit,
    onUndo: (Long) -> Unit,
    onEdit: (Scan) -> Unit,
    onPhoto: (Bitmap) -> Unit,
    onTypeInstead: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val previewView = rig.view
    val analyzer = remember {
        TagAnalyzer(context, readText = mode == ScanMode.TAG, focused = { rig.focused }).also { if (mode == ScanMode.PHOTO) it.frame = RectF(0f, 0f, 1f, 1f) }
    }
    val camera = rig.camera
    var torch by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var previewBounds by remember { mutableStateOf(Rect.Zero) }
    var added by remember { mutableStateOf<Added?>(null) }
    var takingPhoto by remember { mutableStateOf(false) }

    fun zoomTo(ratio: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value
        val clamped = ratio.coerceIn(state?.minZoomRatio ?: 1f, state?.maxZoomRatio ?: 4f)
        zoom = clamped
        cam.cameraControl.setZoomRatio(clamped)
    }

    /** Focus and expose on a point of the preview, in its own pixels. */
    fun focus(x: Float, y: Float, show: Boolean) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
        if (show) focusAt = Offset(x, y)
    }

    DisposableEffect(analyzer) {
        rig.read(analyzer)
        onDispose { rig.read(null); analyzer.close() }
    }

    // The box: most of the width, a little wider than tall, above the card. Fixed for the screen's shape.
    // Where tags are looked for: a little room around the box, so it can grow to a tag bigger than itself. Only
    // the tag under the middle of the box counts, and text crossing this area's edge is never read.
    val area = remember(previewBounds.width, previewBounds.height) {
        if (mode == ScanMode.PHOTO || previewBounds.height <= 0f) analyzer.frame
        else reachArea(previewBounds.width, previewBounds.height).also { analyzer.frame = it }
    }
    // The box while looking, as a share of that area.
    val idle = remember(previewBounds.width, previewBounds.height) {
        if (previewBounds.height <= 0f) GSize(0.7f, 0.6f) else idleBox(previewBounds.width, previewBounds.height, area)
    }
    /** Focus on the middle, where the box is. */
    fun focusMiddle() {
        if (previewBounds.width > 0f) focus(previewBounds.width * area.centerX(), previewBounds.height * area.centerY(), show = false)
    }
    LaunchedEffect(previewBounds, camera) {
        if (camera == null || previewBounds.width <= 0f) return@LaunchedEffect
        // Back from a rest, as it was left.
        if (zoom != 1f) zoomTo(zoom)
        if (torch) camera.cameraControl.enableTorch(true)
        focusMiddle()
    }
    LaunchedEffect(focusAt) { if (focusAt != null) { delay(900); focusAt = null } }

    var captured by remember { mutableStateOf<Captured?>(null) }
    // Nothing is captured behind the first-time guide, or while closing.
    val guide = mode == ScanMode.TAG && showHints
    LaunchedEffect(guide, closing, covered) { if (guide || closing || covered) analyzer.paused = true else if (captured == null) analyzer.paused = false }
    val live by analyzer.live.collectAsState()
    val lowLight by analyzer.dark.collectAsState()
    val smudged by analyzer.smudged.collectAsState()
    val t = live.tracked
    // A photo of the product, taken from the snapshot before adding; and whether the camera is taking it now.
    var productPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var shooting by remember { mutableStateOf(false) }
    // For a per-kilo tag, how much is being bought; and whether a "LESS %" is already in the price shown.
    val oneUnit = if (com.receiptify.app.data.Region.country.pounds) 454 else 1000
    var grams by remember { mutableStateOf(oneUnit) }
    // The barcode in the product photo is another product's than the tag's.
    var mismatch by remember { mutableStateOf(false) }
    var promoIncluded by remember { mutableStateOf(false) }
    // Quick add waits for no one, unless the person touches the card: then it's theirs to finish.
    var touched by remember { mutableStateOf(false) }
    // The tag just added (or edited): not captured again until the camera moves off it.
    var skip by remember { mutableStateOf<Tracked?>(null) }
    val onSkipped = skip?.let { sameTag(it, t) } == true
    val known = remember(t.key, live.barcode) { t.cents?.let { lookup(Scan(t.name, it, t.promo, live.barcode, null)) } }
    val again = added?.takeIf { onSkipped && it.key == skip?.key }
    /** How many pieces are on a receipt line now: repeat scans add to the same line. */
    fun qtyOf(id: Long) = trip.items.firstOrNull { it.id == id }?.qty ?: 1

    /** Back to the live camera, starting fresh. */
    fun resume() {
        captured = null
        productPhoto = null
        shooting = false
        grams = oneUnit
        mismatch = false
        promoIncluded = false
        touched = false
        analyzer.reset()
        analyzer.paused = false
        focusMiddle()
    }

    // Sure of the tag in the box: capture it, cropped like a screenshot, and hold it until Add or Retake.
    LaunchedEffect(t.ready, t.key, captured == null, onSkipped, covered) {
        if (mode != ScanMode.TAG || !t.ready || covered || captured != null || onSkipped) return@LaunchedEffect
        val cents = t.cents ?: return@LaunchedEffect
        analyzer.paused = true
        // The receipt keeps a tight shot of the tag; the box shows exactly what was in it.
        val shot = analyzer.tagShot(t)
        var scan = Scan(t.name, cents, t.promo, live.barcode, shot?.bitmap, perKilo = t.perKilo, alt = t.alt, choice = t.choice, deposit = t.deposit)
        // Some shelf barcodes carry the price itself: that settles it.
        live.barcode?.let { TagText.byShelfCode(scan.cents, listOf(it.value)) }?.let { scan = scan.copy(cents = it, alt = null) }
        val known0 = lookup(scan)
        // Centavos or thousands still in doubt: what it cost last time settles it.
        val alt = scan.alt
        if (alt != null && known0 != null) {
            TagText.byLastTime(scan.cents, alt, known0.unitCents)?.let { scan = scan.copy(cents = it, alt = null) }
        }
        touched = false
        captured = Captured(scan, t, known0, shot)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    // Off the tag just added (onto another tag, or onto none for a moment): it may be captured again.
    LaunchedEffect(t.key, skip, covered) {
        val s = skip ?: return@LaunchedEffect
        if (covered) return@LaunchedEffect
        if (t.cents != null) { if (!sameTag(s, t)) skip = null; return@LaunchedEffect }
        delay(2500)
        skip = null
    }
    // The "added" note fades after a while.
    LaunchedEffect(added?.at) {
        val at = added?.at ?: return@LaunchedEffect
        delay(4000)
        if (added?.at == at) added = null
    }
    // Going over the budget: a double buzz, felt without looking.
    val over = trip.budgetCents > 0 && trip.leftCents < 0
    var wasOver by remember { mutableStateOf(over) }
    LaunchedEffect(over) {
        if (over && !wasOver) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            delay(180)
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
        }
        wasOver = over
    }
    BackHandler(enabled = captured != null) { resume() }
    BackHandler(enabled = shooting) { shooting = false }

    /** Where the snapshot sits on screen, in pixels: the middle of the area, sized like the tag shot. */
    fun snapRect(c: Captured): Rect {
        val W = previewBounds.width; val H = previewBounds.height
        val sw = (c.shot?.w ?: idle.width).coerceAtMost(1f); val sh = (c.shot?.h ?: idle.height).coerceAtMost(1f)
        val bw = W * area.width() * sw; val bh = H * area.height() * sh
        val cx = W * area.centerX(); val cy = H * area.centerY()
        return Rect(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
    }

    /** Throw the snapshot away and scan again. */
    fun discard() {
        if (captured == null) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        resume()
    }

    /** "₱55.00" or "₱5,500.00": take the other reading of the price. */
    fun swapAlt() {
        val c = captured ?: return
        val alt = c.scan.alt ?: return
        captured = Captured(c.scan.copy(cents = alt, alt = c.scan.cents), c.tracked, c.known, c.shot)
    }

    /** With the store's card or without, tax in or out: take the tag's other price. */
    fun swapChoice() {
        val c = captured ?: return
        val o = c.scan.choice ?: return
        captured = Captured(c.scan.copy(cents = o.cents, choice = Choice(o.now, c.scan.cents, o.label)), c.tracked, c.known, c.shot)
    }

    /** The scan as it goes on the receipt: with the product photo, the weight, and the promo as decided. */
    fun final(c: Captured) = c.scan.copy(
        productPhoto = productPhoto,
        grams = if (c.scan.perKilo) grams else null,
        promo = if (promoIncluded && c.scan.promo is Promo.PercentOff) null else c.scan.promo,
    )

    fun add() {
        val c = captured ?: return
        val scan = final(c)
        skip = c.tracked
        if (c.tracked.name == null && c.known == null) {
            // No name read: let the person type it rather than add a nameless "ITEM".
            onEdit(scan)
            resume()
            return
        }
        val id = onAdd(scan)
        val piece = scan.grams?.let { Math.round(scan.cents * it / 1000.0) } ?: scan.cents
        added = Added(c.tracked.key ?: "", id, c.known?.name ?: c.tracked.name ?: "ITEM", piece, System.currentTimeMillis())
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (showHints) onHintsSeen()
        resume()
    }

    fun more() {
        val a = added ?: return
        onMore(a.id)
        added = a.copy(at = System.currentTimeMillis())
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    fun edit() {
        val c = captured ?: return
        skip = c.tracked
        onEdit(final(c))
        resume()
    }

    // Quick add: a sure reading that needs nothing from the person goes in by itself after a moment.
    val autoAdd = quickAdd && !shooting && !touched && captured?.needsNothing() == true
    val countdown = remember { Animatable(0f) }
    // Read only while drawing, so counting down doesn't rebuild the screen every frame.
    val counted = remember { { countdown.value } }
    LaunchedEffect(captured, autoAdd) {
        countdown.snapTo(0f)
        if (!autoAdd) return@LaunchedEffect
        countdown.animateTo(1f, tween(1500, easing = LinearEasing))
        add()
    }

    Box(Modifier.fillMaxSize().onSizeChanged { previewBounds = Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) }) {
        // Pinch to zoom, tap to focus; with a snapshot up, a tap outside it throws it away.
        Box(
            Modifier.fillMaxSize()
                .pointerInput(camera) { detectTransformGestures { _, _, scale, _ -> if (scale != 1f) zoomTo(zoom * scale) } }
                .pointerInput(camera) {
                    detectTapGestures { at ->
                        val c = captured
                        when {
                            c == null -> focus(at.x, at.y, show = true)
                            !snapRect(c).contains(at) -> discard()
                        }
                    }
                }
        )
        if (mode == ScanMode.TAG && !shooting) {
            TagOverlay(t, live.tilt, captured, area, idle, Modifier.fillMaxSize()) {
                PhotoOffer(productPhoto) { if (captured != null) { touched = true; shooting = true } }
            }
        }
        focusAt?.let { FocusRing(it) }

        // The running total, centred above the scanner. It holds still, clear of the tallest tag the box can grow to.
        if (mode == ScanMode.TAG && previewBounds.height > 0f) {
            val gap = with(LocalDensity.current) { 10.dp.toPx() }
            val bar = with(LocalDensity.current) { 72.dp.toPx() } + WindowInsets.statusBars.getTop(LocalDensity.current)
            AnimatedVisibility(
                !shooting && !guide, enter = fadeIn(tween(200)), exit = fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.TopCenter).layout { m, c ->
                    val it = m.measure(c)
                    val y = (previewBounds.height * area.top - gap - it.height).coerceAtLeast(bar)
                    layout(it.width, it.height + y.toInt()) { it.place(0, y.toInt()) }
                },
            ) { TotalPill(trip, onClick = onClose) }
        }

        // Top: back, light.
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == ScanMode.TAG && !shooting) Row(
                Modifier.height(44.dp).press("Back to receipt", onClick = onClose).background(Color.White.copy(alpha = 0.18f)).padding(start = 12.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_sf_chevron_left), null, tint = Color.White, modifier = Modifier.size(9.dp, 16.dp))
                Text("Receipt", style = font(16, FontWeight.SemiBold), color = Color.White, maxLines = 1)
            } else GlassIconButton(
                R.drawable.ic_sf_xmark, if (shooting) "Cancel photo" else "Close", { if (shooting) shooting = false else onClose() },
                foreground = Color.White, tint = Color.White.copy(alpha = 0.16f),
            )
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                if (mode != ScanMode.TAG || shooting) {
                    Text(
                        "Product photo", style = font(15, FontWeight.SemiBold), color = Color.White,
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            GlassIconButton(
                R.drawable.ic_bolt, if (torch) "Turn off flashlight" else "Turn on flashlight",
                onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) },
                foreground = if (torch) Night else Color.White,
                tint = if (torch) Amber else Color.White.copy(alpha = 0.16f),
            )
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = mode == ScanMode.TAG && lowLight && !torch && captured == null && !shooting,
                enter = fadeIn(), exit = fadeOut(),
            ) {
                Pill(R.drawable.ic_bolt, "Low light · Enable flashlight") { torch = true; camera?.cameraControl?.enableTorch(true) }
            }
            // Low light comes first: in the dark there's no telling.
            AnimatedVisibility(
                visible = mode == ScanMode.TAG && smudged && !lowLight && captured == null && !shooting && !guide,
                enter = fadeIn(), exit = fadeOut(),
            ) {
                Pill(R.drawable.ic_camera, "Camera looks smudged · Wipe the lens", label = "Dismiss") { analyzer.dismissSmudge() }
            }
            AnimatedVisibility(
                visible = added != null && mode == ScanMode.TAG && captured == null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                added?.let { a -> AddedNote(a, qtyOf(a.id), onUndo = { onUndo(a.id); added = null }) }
            }
            AnimatedVisibility(
                captured == null || shooting,
                enter = fadeIn(tween(200, delayMillis = 80)) + expandVertically(spring(1f, 380f)), exit = fadeOut(tween(100)) + shrinkVertically(spring(1f, 380f)),
            ) { ZoomStops(zoom, max = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 4f, onZoom = ::zoomTo) }
            AnimatedContent(
                shooting, contentAlignment = Alignment.BottomCenter, label = "bottom",
                transitionSpec = {
                    (fadeIn(tween(200, delayMillis = 80)) + slideInVertically(spring(0.9f, 380f)) { it / 5 }) togetherWith
                        (fadeOut(tween(110)) + slideOutVertically(tween(160)) { it / 5 }) using SizeTransform(clip = false)
                },
            ) { photo ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (photo) {
                // The product photo, taken without leaving the snapshot; then back to it, photo attached.
                Shutter(enabled = camera != null && !takingPhoto) {
                    takingPhoto = true
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    analyzer.takePhoto(full = true) {
                        productPhoto = it; shooting = false; takingPhoto = false; mismatch = false
                        val tagCode = captured?.scan?.barcode?.takeIf { b -> b.format == BarcodeKinds.EAN_13 || b.format == BarcodeKinds.UPC_A }?.value
                        if (tagCode != null) analyzer.productCodes(it) { codes ->
                            fun same(a: String, b: String) = a.trimStart('0') == b.trimStart('0')
                            mismatch = captured != null && codes.isNotEmpty() && codes.none { c -> same(c, tagCode) }
                        }
                    }
                }
            } else if (guide) {
                Spacer(Modifier.fillMaxWidth())
            } else if (mode == ScanMode.TAG) {
                ReadingCard(
                    t = t, known = known, captured = captured,
                    againQty = again?.let { qtyOf(it.id) }, onSkipped = onSkipped,
                    grams = grams, onGrams = { grams = it },
                    promoIncluded = promoIncluded, onPromoIncluded = { promoIncluded = it },
                    countdown = counted.takeIf { autoAdd },
                    hint = live.hint, mismatch = mismatch,
                    onTouched = { if (captured != null) touched = true },
                    onAdd = ::add, onMore = ::more,
                    onRescan = { if (captured != null) discard() else skip = null },
                    onEdit = ::edit, onType = onTypeInstead, onSwapAlt = ::swapAlt, onSwapChoice = ::swapChoice,
                )
            } else {
                Shutter(enabled = camera != null && !takingPhoto) {
                    takingPhoto = true
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    analyzer.takePhoto { onPhoto(it) }
                }
            }
            }
            }
        }

        // Once the camera has finished opening.
        var opened by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(280); opened = true }
        AnimatedVisibility(guide && opened, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) { Guide(onHintsSeen) }
    }
}

/** The box while looking: 62% of the width, 1.35 times as wide as tall, in pixels. */
private fun idlePx(w: Float) = GSize(w * 0.62f, w * 0.62f / 1.35f)

/** Where tags are looked for, as fractions of a [w]×[h] preview: nearly the full width, 1.7 times the box's height. */
private fun reachArea(w: Float, h: Float): RectF {
    val bh = (idlePx(w).height * 1.7f / h).coerceIn(0.2f, 0.46f)
    val cy = 0.40f
    return RectF(0.04f, cy - bh / 2, 0.96f, cy + bh / 2)
}

/** The box while looking, as a share of [area]. */
private fun idleBox(w: Float, h: Float, area: RectF): GSize {
    val px = idlePx(w)
    return GSize(px.width / (w * area.width()), px.height / (h * area.height()))
}

/** The tag being read, as fractions of the frame: its colour edges, else its name and price with a margin. */
private fun tagBounds(t: Tracked): Box? = t.outline?.bounds

/** A tag captured off the camera, waiting for Add or Retake. */
private class Captured(val scan: Scan, val tracked: Tracked, val known: Product?, val shot: TagAnalyzer.Shot?) {
    /** Nothing to settle: a name, one price, no weight, no "LESS %" that may already be in the price. */
    fun needsNothing() = (known?.name ?: tracked.name) != null && !scan.perKilo && scan.promo !is Promo.PercentOff && scan.alt == null && scan.choice == null
}

/** The same price, and the same name or one of them unread: the same tag, misreads aside. */
private fun sameTag(a: Tracked, b: Tracked): Boolean {
    if (a.cents == null || a.cents != b.cents) return false
    val x = a.name?.let(TagText::nameKey)
    val y = b.name?.let(TagText::nameKey)
    return x == null || y == null || x == y
}

/**
 * The running total, with a ring and a percentage for how much of the budget it uses: green, amber from 80%, red once over, when the
 * pill gets a red edge too. A tap shows the receipt.
 */
@Composable
private fun TotalPill(trip: Trip, onClick: () -> Unit) {
    val budget = trip.budgetCents
    val over = budget > 0 && trip.leftCents < 0
    val share by animateFloatAsState(if (budget > 0) (trip.totalCents.toFloat() / budget).coerceIn(0f, 1f) else 0f, tween(450), label = "share")
    val ring by animateColorAsState(when { over -> Red; share >= 0.8f -> Color(0xFFF29A1F); else -> if (Receiptify.colors.isDark) Leaf else Color(0xFF1E8A4F) }, label = "ring")
    val items = "${trip.pieces} ${if (trip.pieces == 1) "item" else "items"}"
    Row(
        Modifier.heightIn(min = 48.dp).press("Show receipt", onClick = onClick).background(Card)
            .then(if (over) Modifier.border(2.dp, Red, CircleShape) else Modifier)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = if (budget > 0) 6.dp else 16.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (budget > 0) {
            Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val w = 6.5.dp.toPx()
                val inset = w / 2
                val arc = GSize(size.width - w, size.height - w)
                drawArc(ring.copy(alpha = 0.2f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
                drawArc(ring, -90f, 360f * share, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            }
                val used = Math.round(trip.totalCents * 100.0 / budget)
                Text(if (used > 999) "999%" else "$used%", style = font(if (used > 99) 11 else 13, FontWeight.Bold), color = if (over) Red else Ink, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
        }
        Column {
            Text(pesos(trip.totalCents), style = font(18, FontWeight.Bold), color = Ink)
            Text(
                when {
                    budget <= 0 -> items
                    over -> "${pesos(-trip.leftCents)} over budget"
                    else -> "${pesos(trip.leftCents)} remaining · $items"
                },
                style = font(12, FontWeight.SemiBold), color = if (over) Red else Sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Tappable, giving a little under the finger and springing back. */
@Composable
private fun Modifier.press(label: String? = null, enabled: Boolean = true, shape: Shape = CircleShape, onClick: () -> Unit): Modifier {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape)
        .clickable(touch, LocalIndication.current, enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** A white pill on the camera, with an icon: a tip with one action. */
@Composable
private fun Pill(icon: Int, text: String, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).press(label, onClick = onClick).background(Card).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = Ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = font(14, FontWeight.SemiBold), color = Ink)
    }
}

/** "Added CORN CHIPS · ₱55.00 — Undo" after a tap on Add. */
@Composable
private fun AddedNote(a: Added, qty: Int, onUndo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(Card)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Main), contentAlignment = Alignment.Center) {
            Text("✓", style = font(16, FontWeight.Bold), color = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            (if (qty > 1) "×$qty  " else "Added  ") + a.name,
            style = font(15, FontWeight.Bold), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(pesos(a.cents * qty), style = font(15, FontWeight.Bold), color = Ink, modifier = Modifier.padding(horizontal = 8.dp))
        Box(
            Modifier.heightIn(min = 40.dp).press("Undo adding ${a.name}", onClick = onUndo).background(Wash).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Undo", style = font(15, FontWeight.Bold), color = Ink)
        }
    }
}

/**
 * Under the snapshot: "Add product photo", quietly, to take one before adding. Once taken, a thumbnail of it, and the
 * option to retake.
 */
@Composable
private fun PhotoOffer(photo: Bitmap?, onClick: () -> Unit) {
    val image = remember(photo) { photo?.asImageBitmap() }
    Row(
        Modifier.heightIn(min = 48.dp).press(if (photo == null) "Take a photo of the product" else "Retake the product photo", onClick = onClick).background(Card)
            .padding(start = 7.dp, end = if (photo == null) 16.dp else 7.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (image != null) {
            Image(image, null, Modifier.size(34.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Wash), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_camera), null, tint = Ink, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(if (photo == null) "Add Product Photo" else "Product Photo Added", style = font(14, FontWeight.SemiBold), color = Ink)
        if (photo != null) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.height(34.dp).clip(CircleShape).background(Main).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("Retake", style = font(14, FontWeight.Bold), color = Color.White)
            }
        }
    }
}

/**
 * The white card at the bottom. While the camera is live it shows the reading coming in; once the tag is captured,
 * Add to cart puts it on the receipt and Retake throws the snapshot away. A tap on the reading edits it. The first
 * time, while nothing is read yet, it says how scanning works.
 */
@Composable
private fun ReadingCard(
    t: Tracked,
    known: Product?,
    captured: Captured?,
    againQty: Int?,
    onSkipped: Boolean,
    grams: Int,
    onGrams: (Int) -> Unit,
    promoIncluded: Boolean,
    onPromoIncluded: (Boolean) -> Unit,
    countdown: (() -> Float)?,
    hint: Hint?,
    mismatch: Boolean,
    onTouched: () -> Unit,
    onAdd: () -> Unit,
    onMore: () -> Unit,
    onRescan: () -> Unit,
    onEdit: () -> Unit,
    onType: () -> Unit,
    onSwapAlt: () -> Unit,
    onSwapChoice: () -> Unit,
) {
    val held = captured != null
    val product = if (captured != null) captured.known else known
    val now = CardFace(
        phase = when {
            captured != null || t.cents != null -> Phase.TAG
            hint == Hint.CUT -> Phase.CUT
            hint == Hint.FAR -> Phase.FAR
            hint == Hint.GLARE -> Phase.GLARE
            else -> Phase.LOOKING
        },
        held = held,
        cents = if (captured != null) captured.scan.cents else t.cents ?: 0,
        name = product?.name ?: if (captured != null) captured.tracked.name else t.name,
        promo = if (captured != null) captured.scan.promo else t.promo,
        perKilo = if (captured != null) captured.scan.perKilo else t.perKilo,
        alt = captured?.scan?.alt,
        choice = captured?.scan?.choice, deposit = if (captured != null) captured.scan.deposit else t.deposit, mismatch = mismatch && held,
        lastCents = product?.unitCents?.takeIf { it > 0 },
        sure = held || t.ready,
        progress = if (t.ready || held) 1f else t.confidence.coerceAtMost(0.9f),
        inCart = onSkipped && !held,
    )
    val cents = now.cents
    val any = now.phase == Phase.TAG
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f)).clip(shape).background(Card)
            // Any touch on the card stops quick add, and never reaches the camera behind it.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onTouched()
                }
            }
            .padding(16.dp),
    ) {
        // What the card says changes over with a short fade and a small rise, as the card grows or shrinks to it.
        AnimatedContent(
            now, contentKey = { it.phase }, label = "card", contentAlignment = Alignment.BottomStart,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 90)) + slideInVertically(spring(1f, 380f)) { it / 10 }) togetherWith fadeOut(tween(90)) using
                    SizeTransform(clip = false) { _, _ -> spring(0.9f, 380f) }
            },
        ) { face ->
            when (face.phase) {
                Phase.CUT -> Tip("Align the entire tag within the frame", "Move back or zoom out. Only the framed area is captured.")
                Phase.FAR -> Tip("Move closer to the tag", "Move closer or zoom in for an accurate reading.")
                Phase.GLARE -> Tip("Glare detected on the price", "Adjust the angle of your phone to reduce reflections.")
                Phase.LOOKING -> Tip("Position the price tag in the frame", "The product name and price are captured automatically.")
                Phase.TAG -> TagFace(face, grams, onGrams, promoIncluded, onPromoIncluded, onEdit, onSwapAlt, onSwapChoice)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                held,
                enter = fadeIn(tween(200, delayMillis = 60)) + expandHorizontally(spring(0.9f, 380f), clip = false),
                exit = fadeOut(tween(90)) + shrinkHorizontally(spring(1f, 420f), clip = false),
            ) { CardButton("Retake", onRescan, primary = false, modifier = Modifier.padding(end = 10.dp).width(112.dp)) }
            val (label, action) = when {
                held && now.name == null -> "Add Name" to onAdd
                held && now.perKilo -> "Add ${Weight.label(grams)} · ${pesos(Math.round(cents * grams / 1000.0))}" to onAdd
                held -> "Add to Cart" to onAdd
                againQty != null -> "Add Another  (×${againQty + 1})" to onMore
                onSkipped -> "Scan Again" to onRescan
                !any -> "Enter Item Manually" to onType
                hint == Hint.CUT -> "Move Back to Fit the Tag" to null
                else -> "Hold Steady…" to null
            }
            CardButton(label, action, primary = any, progress = countdown.takeIf { held }, modifier = Modifier.weight(1f))
        }
        AnimatedVisibility(held && countdown != null, Modifier.align(Alignment.CenterHorizontally)) {
            Text("Adding automatically · Tap to cancel", style = font(12, FontWeight.SemiBold), color = Sub, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

private enum class Phase { CUT, FAR, GLARE, LOOKING, TAG }

/** All the card shows at one moment, kept together so what's fading out keeps showing what it was. */
private data class CardFace(
    val phase: Phase, val held: Boolean, val cents: Long, val name: String?, val promo: Promo?, val perKilo: Boolean, val alt: Long?,
    val choice: Choice?, val deposit: Long, val mismatch: Boolean,
    val lastCents: Long?, val sure: Boolean, val progress: Float, val inCart: Boolean,
)

@Composable
private fun Tip(title: String, text: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = font(19, FontWeight.Bold), color = Ink)
        Text(text, style = font(14), color = Sub)
    }
}

/** The tag's name and price, and whatever is left to settle about them. */
@Composable
private fun TagFace(
    f: CardFace, grams: Int, onGrams: (Int) -> Unit, promoIncluded: Boolean, onPromoIncluded: (Boolean) -> Unit, onEdit: () -> Unit, onSwapAlt: () -> Unit, onSwapChoice: () -> Unit,
) {
    val alpha by animateFloatAsState(if (f.sure) 1f else 0.6f, tween(220), label = "a")
    val priceInk by animateColorAsState(if (f.sure) MainInk else Ink, tween(260), label = "price")
    Column(Modifier.fillMaxWidth()) {
        // The name on top, the price big under it; once captured, a round edit button at the side. A tap anywhere on
        // it edits. The corners are only rounded for the touch, so they never cut into the letters.
        Row(
            Modifier.fillMaxWidth().clickable(enabled = f.held, role = Role.Button, onClickLabel = "Edit name and price", onClick = onEdit,
                interactionSource = remember { MutableInteractionSource() }, indication = null)
                .semantics(mergeDescendants = true) { if (f.held) liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    f.name ?: "Product name not detected",
                    style = font(16, FontWeight.SemiBold), color = (if (f.name != null) Ink else Sub).copy(alpha = alpha),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row {
                    Text(pesos(if (f.perKilo) Weight.price(f.cents) else f.cents), style = font(34, FontWeight.Bold), maxLines = 1, color = priceInk.copy(alpha = alpha), modifier = Modifier.alignByBaseline())
                    if (f.perKilo) Text(" /${Weight.unit}", style = font(17, FontWeight.Bold), color = Sub, modifier = Modifier.alignByBaseline())
                }
            }
            AnimatedVisibility(f.held, enter = fadeIn(tween(200)) + scaleIn(spring(0.7f, 420f), initialScale = 0.7f), exit = fadeOut(tween(90))) {
                Box(Modifier.padding(start = 12.dp).size(44.dp).press("Edit name and price", onClick = onEdit).background(Wash), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_sf_pencil), null, tint = Ink, modifier = Modifier.size(18.dp))
                }
            }
        }
        val previously = f.lastCents?.takeIf { it != f.cents }
        Extra(f.promo != null || previously != null || f.inCart || f.deposit > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                f.promo?.let { Chip(it.label(), Amber) }
                previously?.let { Chip("Last price: ${pesos(it)}", Wash) }
                if (f.deposit > 0) Chip("+ ${pesos(f.deposit)} deposit", Wash)
                if (f.inCart) Chip("In Cart", Wash)
            }
        }
        Extra(f.held && f.choice != null) { f.choice?.let { Note(it.now, "${it.label} ${pesos(it.cents)}", onSwapChoice) } }
        Extra(f.mismatch) {
            Text("Barcode mismatch. Please verify that this tag belongs to the product.", style = font(13, FontWeight.SemiBold), color = Red,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Wash).padding(12.dp))
        }
        Extra(f.held && f.alt != null) { f.alt?.let { Note("Price read as ${pesos(f.cents)}", "Use ${pesos(it)}", onSwapAlt) } }
        Extra(f.held && f.perKilo) { WeightChips(grams, f.cents, onGrams) }
        Extra(f.held && f.promo is Promo.PercentOff) {
            (f.promo as? Promo.PercentOff)?.let { PercentNote(it, if (f.perKilo) Math.round(f.cents * grams / 1000.0) else f.cents, promoIncluded, onPromoIncluded) }
        }
        Extra(!f.held && !f.inCart) {
            // Fills up as frames agree on the reading; full, the tag is captured.
            val progress by animateFloatAsState(f.progress, tween(250), label = "p")
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Wash)) {
                Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(CircleShape).background(Ink))
            }
        }
    }
}

/** A part of the card that opens and closes smoothly, with its own space above. */
@Composable
private fun Extra(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn(tween(200, delayMillis = 70)) + expandVertically(spring(0.95f, 380f)),
        exit = fadeOut(tween(90)) + shrinkVertically(spring(1f, 420f)),
    ) { Box(Modifier.padding(top = 10.dp)) { content() } }
}

/** One numbered step of how scanning works. */
/** The first time: how scanning works, in the middle of the screen where the eye already is. */
@Composable
private fun Guide(onDone: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { } }.padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Card).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Receiptify.colors.button), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_barcode), null, tint = Receiptify.colors.onButton, modifier = Modifier.size(30.dp))
            }
            Text("Scan in Three Steps", style = font(24, FontWeight.Bold), color = Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp, bottom = 22.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Step(1, "Point", "Frame the shelf price tag")
                Step(2, "Verify", "Check the captured name and price")
                Step(3, "Add", "Send it to your receipt")
            }
            CardButton("Start Scanning", onDone, primary = true, modifier = Modifier.padding(top = 26.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun Step(n: Int, title: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Wash), contentAlignment = Alignment.Center) {
            Text("$n", style = font(18, FontWeight.Bold), color = Ink)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = font(17, FontWeight.Bold), color = Ink)
            Text(text, style = font(15), color = Sub)
        }
    }
}

/**
 * A full-height button on the card: green for the main action, grey for the other; dimmed while waiting. With
 * [progress], it fills from the left: quick add counting down.
 */
@Composable
private fun CardButton(label: String, onClick: (() -> Unit)?, primary: Boolean, modifier: Modifier = Modifier, progress: (() -> Float)? = null) {
    val enabled = onClick != null
    val bg by animateColorAsState(if (enabled && primary) Main else Wash, label = "bg")
    Box(
        modifier.height(54.dp).press(enabled = enabled) { onClick?.invoke() }.background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null) Canvas(Modifier.matchParentSize()) { drawRect(Color.White.copy(alpha = 0.22f), size = size.copy(width = size.width * progress())) }
        val ink by animateColorAsState(if (!enabled) Sub else if (primary) Color.White else Ink, tween(200), label = "ink")
        // The words change over softly; amounts on them just change.
        AnimatedContent(
            label, contentKey = { it.takeWhile { c -> !c.isDigit() } }, contentAlignment = Alignment.Center,
            transitionSpec = { fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false) }, label = "label",
        ) { Text(it, style = font(16, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink) }
    }
}

/** A line of advice on the card, with one action at its end. */
@Composable
private fun Note(text: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Wash).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = font(13, FontWeight.SemiBold), color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.heightIn(min = 44.dp).press(onClick = onAction).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(action, style = font(13, FontWeight.Bold), color = MainInk, maxLines = 1)
        }
    }
}

/** ¼ kg, ½ kg, 1 kg, 1½ kg, 2 kg: what's being bought of something priced per kilo. A tap on the reading takes any weight. */
@Composable
private fun WeightChips(grams: Int, perKilo: Long, onGrams: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Sold by weight · ${Weight.label(grams)} = ${pesos(Math.round(perKilo * grams / 1000.0))}",
            style = font(13, FontWeight.SemiBold), color = Sub,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Weight.steps.forEach { g ->
                val on = g == grams
                val bg by animateColorAsState(if (on) Main else Wash, tween(180), label = "bg")
                Box(
                    Modifier.weight(1f).height(44.dp).press(Weight.label(g)) { onGrams(g) }.background(bg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Weight.label(g), style = font(14, FontWeight.Bold), color = if (on) Color.White else Ink, maxLines = 1)
                }
            }
        }
    }
}

/**
 * "LESS 20%": whether it comes off the price shown at the counter, or is already in it, can't always be told from
 * the tag. Says what will be paid, and lets the person say it's already in the price.
 */
@Composable
private fun PercentNote(promo: Promo.PercentOff, piece: Long, included: Boolean, onIncluded: (Boolean) -> Unit) {
    val after = piece - Math.round(piece * promo.percent / 100.0)
    Note(
        if (included) "${promo.label()} already applied to ${pesos(piece)}" else "${promo.label()} · You pay ${pesos(after)}",
        if (included) "Undo" else "Already applied?",
    ) { onIncluded(!included) }
}

@Composable
private fun Chip(text: String, bg: Color) {
    Text(
        text, style = mono(12, FontWeight.Bold), color = Ink, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

/** 1×, 2×, 3× stops; pinch for anything between. */
@Composable
private fun ZoomStops(zoom: Float, max: Float, onZoom: (Float) -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val stops = listOf(1f, 2f, 3f).filter { it <= max }.ifEmpty { listOf(1f) }
        val nearest = stops.minBy { kotlin.math.abs(zoom - it) }
        stops.forEach { stop ->
            val on = stop == nearest
            val bg by animateColorAsState(Color.White.copy(alpha = if (on) 0.22f else 0f), tween(180), label = "bg")
            Box(
                Modifier.size(44.dp).press("Zoom ${stop.toInt()}x") { onZoom(stop) }.background(bg),
                contentAlignment = Alignment.Center,
            ) {
                val text = if (on && kotlin.math.abs(zoom - stop) > 0.05f) String.format(java.util.Locale.US, "%.1f", zoom) else "${stop.toInt()}×"
                Text(text, style = font(13, FontWeight.Bold), color = if (on) Amber else Color.White)
            }
        }
    }
}

/** A brief ring where the person tapped to focus. */
@Composable
private fun FocusRing(at: Offset) {
    val density = LocalDensity.current
    val size = 72.dp
    val half = with(density) { (size / 2).toPx() }
    val grow = remember(at) { Animatable(1.35f) }
    LaunchedEffect(at) { grow.animateTo(1f, spring(0.7f, 420f)) }
    Canvas(Modifier.offset { IntOffset((at.x - half).toInt(), (at.y - half).toInt()) }.size(size).graphicsLayer { scaleX = grow.value; scaleY = grow.value }) {
        drawCircle(Amber, radius = this.size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(bottom = 12.dp).size(78.dp).press("Take photo", enabled, onClick = onClick).border(4.dp, Color.White, CircleShape),
    ) {
        Box(Modifier.size(62.dp).clip(CircleShape).background(if (enabled) Color.White else Color.White.copy(alpha = 0.4f)))
    }
}

/** Where the box is: its middle and size in pixels, and how far it leans. */
private class Frame(val cx: Float, val cy: Float, val w: Float, val h: Float, val tilt: Float)

/**
 * The box, drawn over the camera. Small and in the middle while looking; on a tag it closes in on it, leaning with it.
 * Once captured, the still tag appears right where the box is and settles, straightened, in the middle, turning the box
 * green. Thrown away or added, the still fades as the box draws back.
 *
 * Everything moves on springs from wherever it is, so a change halfway never jumps.
 */
@Composable
private fun TagOverlay(t: Tracked, tilt: Float, captured: Captured?, area: RectF, idle: GSize, modifier: Modifier = Modifier, below: @Composable () -> Unit) {
    val held = captured != null
    val reading = t.priceBox != null
    BoxWithConstraints(modifier) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val aw = W * area.width(); val ah = H * area.height()
        val mx = W * area.centerX(); val my = H * area.centerY()
        val shot = captured?.shot
        val tag = tagBounds(t)
        val to = when {
            held -> Frame(mx, my, aw * (shot?.w ?: idle.width).coerceAtMost(1f), ah * (shot?.h ?: idle.height).coerceAtMost(1f), 0f)
            tag != null -> {
                // The tag's place, turned back to how it leans on screen.
                val dx = (tag.cx - 0.5f) * aw; val dy = (tag.cy - 0.5f) * ah
                val a = Math.toRadians(tilt.toDouble()); val cos = kotlin.math.cos(a).toFloat(); val sin = kotlin.math.sin(a).toFloat()
                Frame(
                    mx + dx * cos - dy * sin, my + dx * sin + dy * cos,
                    aw * (tag.w * 1.05f).coerceIn(0.22f, 1.04f), ah * (tag.h * 1.05f).coerceIn(0.14f, 1.04f), tilt,
                )
            }
            else -> Frame(mx, my, aw * idle.width, ah * idle.height, 0f)
        }
        // Soft while following a tag, so the hand's shake doesn't show; livelier, with a hint of give, when it lands.
        val spec = if (held) spring<Float>(0.78f, 260f) else spring(1f, 170f)
        val cx by animateFloatAsState(to.cx, spec, label = "cx")
        val cy by animateFloatAsState(to.cy, spec, label = "cy")
        val bw by animateFloatAsState(to.w, spec, label = "w")
        val bh by animateFloatAsState(to.h, spec, label = "h")
        val lean by animateFloatAsState(to.tilt, spec, label = "lean")
        val color by animateColorAsState(if (held) Leaf else Color.White, tween(320), label = "c")
        val dim by animateFloatAsState(if (held) 0.62f else if (reading) 0.44f else 0.32f, tween(320), label = "dim")
        val edge by animateFloatAsState(if (held) 1f else 0.5f, tween(320), label = "edge")
        val laser by animateFloatAsState(if (held || t.ready) 0f else 1f, tween(200), label = "laser")
        // The last still stays until it has faded, so letting go of it is as smooth as catching it.
        var image by remember { mutableStateOf<ImageBitmap?>(null) }
        if (shot != null) image = remember(shot) { shot.bitmap.asImageBitmap() }
        val still by animateFloatAsState(if (held) 1f else 0f, tween(if (held) 160 else 220), label = "still")
        val glow = remember { Animatable(0f) }
        LaunchedEffect(held) {
            if (!held) return@LaunchedEffect
            glow.snapTo(0.38f)
            glow.animateTo(0f, tween(520, easing = FastOutSlowInEasing))
        }
        val sweep = rememberInfiniteTransition(label = "laser")
        val p by sweep.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")

        // Kept, as the laser has this drawn again every frame.
        val box = remember { Path() }
        val around = remember { Path() }
        val bend = remember { Path() }

        Canvas(Modifier.fillMaxSize()) {
            rotate(lean, Offset(cx, cy)) {
                val l = cx - bw / 2; val top = cy - bh / 2; val r = cx + bw / 2; val b = cy + bh / 2
                val radius = minOf(14.dp.toPx(), bw / 5, bh / 4)
                val shape = RoundRect(l, top, r, b, CornerRadius(radius))
                box.reset(); box.addRoundRect(shape)
                // Dim everything around the box, so the tag stands out; well past the screen, as it may lean.
                val far = maxOf(size.width, size.height)
                around.reset(); around.fillType = PathFillType.EvenOdd
                around.addRect(Rect(-far, -far, 2 * far, 2 * far)); around.addRoundRect(shape)
                drawPath(around, Color.Black.copy(alpha = dim))
                val img = image
                if (img != null && still > 0.01f) clipPath(box) {
                    drawImage(
                        img, dstOffset = IntOffset(l.toInt(), top.toInt()),
                        dstSize = IntSize(bw.toInt().coerceAtLeast(1) + 1, bh.toInt().coerceAtLeast(1) + 1), alpha = still, filterQuality = FilterQuality.High,
                    )
                    if (glow.value > 0.01f) drawRect(Color.White.copy(alpha = glow.value))
                }

                // The edge, thin, and the corners, bold.
                drawPath(box, color.copy(alpha = edge), style = Stroke(2.dp.toPx()))
                val len = minOf(30.dp.toPx(), bw / 4, bh / 3)
                val bold = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                    val k = minOf(radius, len)
                    bend.reset()
                    bend.moveTo(x, y + dy * len)
                    bend.lineTo(x, y + dy * k)
                    bend.quadraticTo(x, y, x + dx * k, y)
                    bend.lineTo(x + dx * len, y)
                    drawPath(bend, color, style = bold)
                }
                corner(l, top, 1f, 1f); corner(r, top, -1f, 1f); corner(r, b, -1f, -1f); corner(l, b, 1f, -1f)

                if (laser > 0.01f) {
                    // The laser: a bright line with a soft glow, sweeping the box top to bottom.
                    val y = top + bh * (0.08f + p * 0.84f)
                    val inset = 10.dp.toPx()
                    drawLine(Color.White.copy(alpha = 0.18f * laser), Offset(l + inset, y), Offset(r - inset, y), 16.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.9f * laser), Offset(l + inset, y), Offset(r - inset, y), 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
        // Right under the box, moving with it.
        val gap = with(LocalDensity.current) { 14.dp.toPx() }
        Box(Modifier.fillMaxWidth().offset { IntOffset(0, (cy + bh / 2 + gap).toInt()) }, contentAlignment = Alignment.TopCenter) {
            AnimatedVisibility(
                held,
                enter = fadeIn(tween(220, delayMillis = 140)) + scaleIn(spring(0.8f, 400f), initialScale = 0.9f),
                exit = fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.95f),
            ) { below() }
        }
    }
}

/** The camera is dark, so the clock and icons above it are white. */
@Composable
private fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}
