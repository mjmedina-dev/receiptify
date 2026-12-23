package com.receiptify.app.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.TaskExecutors
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class FoundBarcode(val value: String, val format: String)

/** What the scanner shows right now. */
data class LiveState(
    val tracked: Tracked = Tracked(),
    val barcode: FoundBarcode? = null,
    /** Text runs over the box's edge and no price is read: the tag doesn't fit in the box. */
    val hint: Hint? = null,
    /** How far the tag leans, in degrees clockwise. The boxes in [tracked] are as if it were upright. */
    val tilt: Float = 0f,
)

/**
 * Reads the text in the search area of every frame it can keep up with, and votes over them (see [ReadingTracker]).
 * The name and the price are what matter; a barcode is only a bonus, read every few frames, to remember a product
 * by its code.
 */
class TagAnalyzer(
    context: android.content.Context,
    private val readText: Boolean,
    /** Whether the camera has found its focus. */
    private val focused: () -> Boolean = { false },
) : ImageAnalysis.Analyzer {
    private val barcodes = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build()
    )
    private val text = TextReader(context.applicationContext, com.receiptify.app.data.Region.country.script)
    private val tracker = ReadingTracker()
    private val reader = FrameReader(text::read, text.names)
    /** Works out each reading off the main thread, one frame at a time. */
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    /** Hands work to [worker], dropping it once the scanner has closed. */
    private val post = java.util.concurrent.Executor { r -> runCatching { worker.execute(r) }.onFailure { busy = false } }

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live

    private val _dark = MutableStateFlow(false)
    /** The frames are too dark to read well: time to suggest the flashlight. */
    val dark: StateFlow<Boolean> = _dark

    private val lens = LensCheck()
    /** The lens looks smudged: time to suggest wiping it. Never while it's [dark]. */
    val smudged: StateFlow<Boolean> = lens.smudged

    /** The person has seen that the lens is smudged. */
    fun dismissSmudge() = lens.dismiss(SystemClock.elapsedRealtime())

    /** The search area, as fractions of the camera preview (0..1). The box sits fixed in its middle. */
    @Volatile var frame: RectF = RectF(0.06f, 0.25f, 0.94f, 0.55f)

    /** The frame the shown reading came from, so a capture matches the box exactly; and where the box is in it. */
    @Volatile private var readCrop: Bitmap? = null
    @Volatile private var readInner: Box? = null

    /** While a capture is on screen, frames are dropped: nothing changes under it, and the phone stays cool. */
    @Volatile var paused = false

    /** A cropped shot of the tag; [w] and [h] are its size as fractions of the search area. */
    class Shot(val bitmap: Bitmap, val w: Float, val h: Float)

    @Volatile private var photoCallback: ((Bitmap) -> Unit)? = null
    @Volatile private var photoFull = false
    @Volatile private var busy = false
    @Volatile private var resetAsked = false
    private var frames = 0
    private var startedAt = 0L
    private var darkFrames = 0
    private var barcodeAt = 0L
    private var barcodeFor: String? = null

    /** Hands the next frame to [onPhoto] on the main thread: all of what the preview shows when [full], else the search area. */
    fun takePhoto(full: Boolean = false, onPhoto: (Bitmap) -> Unit) { photoFull = full; photoCallback = onPhoto }

    /** Forget what was read, so the next tag starts fresh. */
    fun reset() = synchronized(tracker) { resetAsked = true; _live.value = LiveState() }

    override fun analyze(proxy: ImageProxy) {
        val photo = photoCallback
        // While the last frame is still being read, drop this one: the newest frame matters, not a backlog.
        if ((busy || paused) && photo == null) { proxy.close(); return }
        // Nothing on screen to read: a few frames a second are plenty, and keep the phone cool.
        val now0 = SystemClock.elapsedRealtime()
        if (photo == null && _live.value.tracked.cents == null && now0 - startedAt < IDLE_GAP_MS) { proxy.close(); return }
        if (photo == null && readText) runCatching { lookAtLens(proxy, now0) }
        // A little more than the box is read, so letters right at its edge are read whole; then only text wholly
        // inside the box is kept.
        val cut = runCatching { cropToFrame(proxy, if (photo != null && photoFull) WHOLE else frame, if (photo == null) EDGE else 0f) }.getOrNull()
        proxy.close()
        if (cut == null) return
        val (crop, inner) = cut
        if (photo != null) {
            photoCallback = null
            TaskExecutors.MAIN_THREAD.execute { photo(crop) }
            return
        }
        if (!readText) return

        busy = true
        startedAt = now0
        if (frames % 8 == 0) _dark.value = isDark(crop)
        // A barcode only helps once there's a tag being read: until then, spare the work.
        val wantBarcode = frames++ % 3 == 0 && _live.value.tracked.cents != null
        post.execute {
            try {
                if (resetAsked) { resetAsked = false; tracker.reset(); reader.reset() }
                val before = _live.value.tracked.priceBox
                val prefer = before?.let { Box(it.l * crop.width, it.t * crop.height, it.r * crop.width, it.b * crop.height) }
                val result = reader.read(crop, inner, prefer)
                val up = result.upright
                val now = SystemClock.elapsedRealtime()
                val tracked = tracker.update(result.reading, up.width, up.height, now, result.cut)
                if (tracked.cents == null) reader.forget()
                if (tracked.locked) lens.readWell(now)
                if (result.reading.price != null) { readCrop = up; readInner = inner }

                // A barcode only counts when it sits on the tag being read, never a neighbour's.
                var barcode = _live.value.barcode.takeIf { tracked.key != null && tracked.key == barcodeFor }
                val tag = listOfNotNull(tracked.priceBox, tracked.nameBox).reduceOrNull(Box::union)
                val found = if (tag == null || !wantBarcode) null
                    else runCatching { Tasks.await(barcodes.process(InputImage.fromBitmap(up, 0))) }.getOrNull()?.let { onTag(it, tag, up.width, up.height) }
                if (found != null) { barcode = found; barcodeAt = now; barcodeFor = tracked.key }
                else if (now - barcodeAt > 2500) barcode = null
                // Nothing changes under a capture, or after the scanner was told to start over.
                synchronized(tracker) { if (!paused && !resetAsked) _live.value = LiveState(tracked, barcode, hint = if (tracked.partial) Hint.CUT else result.hint.takeIf { tracked.cents == null }, tilt = result.turned) }
            } catch (e: Throwable) {
                // One bad frame (or no memory for it) is skipped; the next may be fine.
                android.util.Log.w("Receiptify", "Frame not read", e)
            } finally {
                busy = false
            }
        }
    }

    /**
     * A still of just the tag being read, flattened straight when its edges were found, else cut around what's printed
     * on it.
     */
    fun tagShot(t: Tracked): Shot? {
        val crop = readCrop ?: return null
        val cw = crop.width; val ch = crop.height
        val inner = readInner ?: Box(0f, 0f, cw.toFloat(), ch.toFloat())
        val flat = t.shape?.let { FrameReader.flatten(crop, it.scale(cw.toFloat(), ch.toFloat())) }
        if (flat != null) return Shot(flat, flat.width / inner.w, flat.height / inner.h)
        // Its edges weren't found: leave room around the print, so nothing of the tag is cut away.
        val box = t.outline?.bounds?.let { it.pad(minOf(it.w, it.h) * 0.2f) } ?: return null
        val l = (box.l * cw).toInt().coerceIn(0, cw - 1); val top = (box.t * ch).toInt().coerceIn(0, ch - 1)
        val r = (box.r * cw).toInt().coerceIn(l + 1, cw); val b = (box.b * ch).toInt().coerceIn(top + 1, ch)
        val shot = Bitmap.createBitmap(crop, l, top, r - l, b - top)
        return Shot(shot, shot.width / inner.w, shot.height / inner.h)
    }

    /**
     * The camera frame, cut to the search area and turned upright. It's cut first and only the cut is turned: turning
     * the whole frame would copy all of it again, every frame.
     */
    private fun cropToFrame(proxy: ImageProxy, f: RectF, edge: Float): Pair<Bitmap, Box> {
        val rotation = (proxy.imageInfo.rotationDegrees % 360 + 360) % 360
        val full = proxy.toBitmap()
        val sideways = rotation == 90 || rotation == 270
        val uw = if (sideways) full.height else full.width
        val uh = if (sideways) full.width else full.height
        // The part of the frame the preview shows (the view port), turned upright.
        val visible = rotate(proxy.cropRect, full.width, full.height, rotation)
        val il = visible.left + f.left * visible.width(); val itop = visible.top + f.top * visible.height()
        val ir = visible.left + f.right * visible.width(); val ib = visible.top + f.bottom * visible.height()
        val m = edge * visible.width()
        val left = (il - m).toInt().coerceIn(0, uw - 1)
        val top = (itop - m).toInt().coerceIn(0, uh - 1)
        val right = (ir + m).toInt().coerceIn(left + 1, uw)
        val bottom = (ib + m).toInt().coerceIn(top + 1, uh)
        val inner = Box(il - left, itop - top, ir - left, ib - top)
        if (rotation == 0) return cutOf(full, Bitmap.createBitmap(full, left, top, right - left, bottom - top)) to inner
        // The same area in the frame as the camera gave it, then turned upright in the one copy.
        val src = rotate(Rect(left, top, right, bottom), uw, uh, 360 - rotation)
        val turn = Matrix().apply { postRotate(rotation.toFloat()) }
        return cutOf(full, Bitmap.createBitmap(full, src.left, src.top, src.width(), src.height(), turn, true)) to inner
    }

    /** [cut], with the whole frame it came from let go at once: at several megabytes each, they pile up fast. */
    private fun cutOf(full: Bitmap, cut: Bitmap): Bitmap { if (cut !== full) full.recycle(); return cut }

    /** Checks the whole picture for the haze of a smudged lens, on the camera's own brightness plane. */
    private fun lookAtLens(proxy: ImageProxy, now: Long) {
        if (!lens.due(now)) return
        val y = proxy.planes[0]
        if (y.pixelStride != 1) return
        val r = proxy.cropRect
        lens.look(y.buffer, y.rowStride, r.left, r.top, r.width(), r.height(), now, focused(), _dark.value)
    }

    /** Whether [crop] is dark overall, from a coarse grid of its pixels; dark for a few checks running. */
    private fun isDark(crop: Bitmap): Boolean {
        var sum = 0L; var n = 0
        val stepX = maxOf(1, crop.width / 24); val stepY = maxOf(1, crop.height / 24)
        var y = stepY / 2
        while (y < crop.height) {
            var x = stepX / 2
            while (x < crop.width) {
                val c = crop.getPixel(x, y)
                sum += ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
                n++; x += stepX
            }
            y += stepY
        }
        val mean = if (n == 0) 255 else (sum / n).toInt()
        darkFrames = if (mean < DARK_LUMA) darkFrames + 1 else 0
        return darkFrames >= 2
    }

    /** [r] in a [w]×[h] image, after the image is turned [degrees] clockwise. */
    private fun rotate(r: Rect, w: Int, h: Int, degrees: Int): Rect = when ((degrees % 360 + 360) % 360) {
        90 -> Rect(h - r.bottom, r.left, h - r.top, r.right)
        180 -> Rect(w - r.right, h - r.bottom, w - r.left, h - r.top)
        270 -> Rect(r.top, w - r.right, r.bottom, w - r.left)
        else -> Rect(r)
    }

    fun close() {
        barcodes.close()
        // After the frame being read, never under it.
        runCatching { worker.execute { text.close() } }
        worker.shutdown()
    }

    /** The product barcodes in a photo, handed to [onCodes] on the main thread. */
    fun productCodes(photo: Bitmap, onCodes: (List<String>) -> Unit) {
        barcodes.process(InputImage.fromBitmap(photo, 0)).addOnSuccessListener { found ->
            onCodes(found.filter { it.format == Barcode.FORMAT_EAN_13 || it.format == Barcode.FORMAT_UPC_A || it.format == Barcode.FORMAT_EAN_8 }.mapNotNull { it.rawValue?.trim() })
        }
    }

    /** The barcode whose middle lies on the tag (fractions of the frame), nearest the tag's middle. */
    private fun onTag(found: List<Barcode>, tag: Box, w: Int, h: Int): FoundBarcode? {
        val reach = tag.pad(maxOf(tag.w, tag.h) * 0.35f)
        return found.filter { !it.rawValue.isNullOrBlank() && it.boundingBox != null }
            .map { it to Box(it.boundingBox!!.exactCenterX() / w, it.boundingBox!!.exactCenterY() / h, 0f, 0f) }
            .filter { (_, c) -> c.l in reach.l..reach.r && c.t in reach.t..reach.b }
            .minByOrNull { (_, c) -> kotlin.math.hypot(c.l - tag.cx, c.t - tag.cy) }
            ?.let { (b, _) -> FoundBarcode(b.rawValue!!.trim(), formatName(b.format)) }
    }

    companion object {
        /** How much more than the box is read on each side, as a share of the preview's width. */
        private const val EDGE = 0.04f
        /** While nothing is read, the least time between frames read. */
        private const val IDLE_GAP_MS = 90L
        /** Mean brightness (0–255) under which frames count as dark. */
        private const val DARK_LUMA = 62
        private val WHOLE = RectF(0f, 0f, 1f, 1f)

        fun formatName(format: Int): String = when (format) {
            Barcode.FORMAT_EAN_13 -> BarcodeKinds.EAN_13
            Barcode.FORMAT_EAN_8 -> "EAN-8"
            Barcode.FORMAT_UPC_A -> BarcodeKinds.UPC_A
            Barcode.FORMAT_UPC_E -> "UPC-E"
            Barcode.FORMAT_CODE_128 -> "CODE 128"
            Barcode.FORMAT_CODE_39 -> "CODE 39"
            Barcode.FORMAT_CODE_93 -> "CODE 93"
            Barcode.FORMAT_CODABAR -> "CODABAR"
            Barcode.FORMAT_ITF -> "ITF"
            Barcode.FORMAT_QR_CODE -> "QR"
            Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
            Barcode.FORMAT_PDF417 -> "PDF417"
            Barcode.FORMAT_AZTEC -> "AZTEC"
            else -> "BARCODE"
        }
    }
}
