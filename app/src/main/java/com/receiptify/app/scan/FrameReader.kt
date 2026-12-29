package com.receiptify.app.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.receiptify.app.data.Names
import com.receiptify.app.data.Region
import kotlin.math.abs
import kotlin.math.hypot

/** Why a tag can't be read yet, and so what to tell the person. */
enum class Hint { CUT, FAR, GLARE }

/**
 * From one picture of a tag to what the tag says. Everything about a single frame is here, away from the camera, so a
 * saved photo can be read exactly as the live scanner would. [ocr] finds the text in a picture, and may block.
 *
 * A tag held or stuck on at an angle is turned upright before it's read. The angle is learned from its own lines of
 * text and kept from frame to frame, so it costs no extra reading.
 */
class FrameReader(private val ocr: (Bitmap) -> List<OcrLine>, private val names: ((Bitmap) -> List<OcrLine>)? = null) {
    /** How far the tag leans, in degrees clockwise. */
    var tilt = 0f
        private set
    private var blanks = 0
    /** How the tag is turned on top of [tilt], in quarter turns clockwise: 1 on its side, 2 upside down. */
    private var quarters = 0
    /** The names [names] gave for a price, so its slow look is taken once or twice, not every frame. */
    private val named = HashMap<Long, Pair<String?, Int>>()
    /** The names [closer] gave for a price: its look is taken once or twice too. */
    private val closed = HashMap<Long, Pair<Pair<String, Box>?, Int>>()

    /**
     * [upright] is the picture the boxes in [reading] are in; [cut] says text ran over the edge of the search area. The
     * tag leans [turned] degrees clockwise on the frame given, on top of [quarters] quarter turns.
     */
    class Result(val reading: FrameReading, val cut: Boolean, val upright: Bitmap, val turned: Float, val hint: Hint? = null, val quarters: Int = 0)

    /** Off the tag: the next number read, even the same one, gets its own closer look. */
    fun forget() { settled.clear(); named.clear(); closed.clear() }

    fun reset() { tilt = 0f; blanks = 0; quarters = 0; forget() }

    /**
     * What reading the big and small print apart gave for a number read this way, once it gave the same twice: after
     * that the closer look isn't repeated every frame.
     */
    private val settled = HashMap<String, Pair<Long, Int>>()

    /**
     * The tag under the middle of [frame]; [box] is the search area in it, and [last] where the price was a moment ago,
     * in shares (0..1) of the picture it was read in.
     */
    fun read(frame: Bitmap, box: Box, last: Box?): Result {
        val straight = if (quarters == 0) frame else turnBack(frame, quarters)
        val crop = lit(straight)
        val inner = turnBack(box, frame.width, frame.height, quarters)
        val prefer = last?.let { Box(it.l * crop.width, it.t * crop.height, it.r * crop.width, it.b * crop.height) }
        val turned = tilt
        val up = if (abs(turned) < 1.5f) crop else turn(crop, -turned)
        val seen = ocr(up)
        // The tag turned out to be on its side or upside down: it's read from the next frame on, the right way up.
        if (learnTilt(seen, inner)) return Result(FrameReading(), false, up, 0f, quarters = quarters)
        // Print running up the side of a tag is no part of its lines, and looks as tall as it's long.
        val all = seen.filterNot { it.quarter % 2 == 1 && it.text.length >= 3 }
        val whole = if (up === crop) all else all.filter { onPicture(it, crop, turned) }
        val inside = TagReader.inside(TagText.oneSign(whole), inner)
        val read = TagReader.read(
            inside.lines, up.width, up.height, aimX = inner.cx, aimY = inner.cy, prefer = prefer,
            shapeOf = { price, others -> shapeOf(up, price, others) },
            // In the dark the paper's own shade changes too much across a tag to go by.
            paperOf = if (crop === straight) { b -> paperOf(up, b) } else null,
        ).let { r ->
            // Prices in Arabic digits, which only the slow reader knows.
            if (r.price != null || names == null || Region.country.script != com.receiptify.app.data.Script.ARABIC) r
            else TagReader.read(names.invoke(up).also { slow -> named.clear(); if (slow.isNotEmpty()) blanks = 0 }, up.width, up.height, aimX = inner.cx, aimY = inner.cy, prefer = prefer, shapeOf = { p, o -> shapeOf(up, p, o) })
        }
        // Only the tag under the middle of the box counts.
        val reading = if (TagReader.inMiddle(read, up.width, up.height)) settle(read, up) else FrameReading()
        val cut = inside.cut || whole.size < all.size
        val size = reading.price?.line?.size ?: 0f
        val hint = when {
            // Print this small is read wrong too often to trust.
            reading.price != null && size < TINY -> Hint.FAR
            reading.price == null && TagText.hiddenPrice(inside.lines) -> Hint.GLARE
            cut -> Hint.CUT
            else -> null
        }
        val clear = if (hint == Hint.FAR) FrameReading() else named(closer(reading, up), inside.lines, up, inner)
        return Result(clear, cut, up, if (up === crop) 0f else turned, hint, quarters)
    }

    /**
     * The name off a long tag, such as a clothes tag. To fit in the box it's held far off, and its small print is easily
     * missed: the tag alone is enlarged and read again. The price stays as it was read.
     */
    private fun closer(r: FrameReading, up: Bitmap): FrameReading {
        val p = r.price ?: return r
        if (names != null || p.line.size >= SMALL) return r
        val tag = (r.shape?.bounds ?: r.tag?.pad(p.box.h * 0.6f)) ?: return r
        if (tag.h < p.box.h * 8) return r
        val had = closed[p.cents]
        // Another garment at the same price: what the last one was called says nothing about it.
        val other = had?.first != null && r.name != null && had.first!!.first.split(' ').none { w -> w.length >= 3 && w in r.name.split(' ') }
        val found = if (had != null && !other && (had.first != null || had.second >= 2)) had.first else {
            enlarged(tag, p, r.shape, up).also { closed[p.cents] = it to (if (other) 0 else had?.second ?: 0) + 1 }
        } ?: return r
        fun letters(s: String?) = s?.count(Char::isLetter) ?: 0
        return if (letters(found.first) > letters(r.name)) r.copy(name = found.first, nameBox = found.second) else r
    }

    /** The name of the tag at [tag] and where it is in [up], from a bigger copy of just the tag. */
    private fun enlarged(tag: Box, price: PriceHit, shape: Quad?, up: Bitmap): Pair<String, Box>? {
        val l = tag.l.toInt().coerceIn(0, up.width - 1); val t = tag.t.toInt().coerceIn(0, up.height - 1)
        val w = (tag.r.toInt() - l).coerceIn(1, up.width - l); val h = (tag.b.toInt() - t).coerceIn(1, up.height - t)
        val k = minOf(3f, LARGE / maxOf(w, h))
        if (k < 1.3f) return null
        val big = Bitmap.createBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(big).drawBitmap(up, Matrix().apply { setTranslate(-l.toFloat(), -t.toFloat()); postScale(k, k) }, smooth)
        val at = Box((price.box.l - l) * k, (price.box.t - t) * k, (price.box.r - l) * k, (price.box.b - t) * k)
        val edges = shape?.map { x, y -> (x - l) * k to (y - t) * k } ?: Quad.of(Box(0f, 0f, big.width.toFloat(), big.height.toFloat()))
        val lines = ocr(big).filter { it.quarter == 0 }
        val r = TagReader.read(lines, big.width, big.height, aimX = at.cx, aimY = at.cy, prefer = at, shapeOf = { _, _ -> edges })
        big.recycle()
        val name = r.name ?: return null; val box = r.nameBox ?: return null
        return name to Box(box.l / k + l, box.t / k + t, box.r / k + l, box.b / k + t)
    }

    /** The name in the country's own letters, where the quick reader can't read them; and shortened words written out. */
    private fun named(r: FrameReading, lines: List<OcrLine>, up: Bitmap, inner: Box): FrameReading {
        val cents = r.price?.cents ?: return r
        if (names == null) return if (Region.country.comma) r else r.copy(name = r.name?.let(Names::full))
        if (r.name != null && r.name.any { it in '\u0600'..'\u06FF' }) return r
        val had = named[cents]
        val name = if (had != null && (had.first != null || had.second >= 2)) had.first else {
            // Brands in Latin letters among Thai or Arabic ones are read right by the quick reader; Cyrillic only looks Latin.
            val latin = if (Region.country.script == com.receiptify.app.data.Script.CYRILLIC) emptyList() else lines.filter { TagText.isNameLike(it.text) }
            val own = names.invoke(up).filter { o -> latin.none { l -> l.box.cx in o.box.l..o.box.r && l.box.cy in o.box.t..o.box.b } }
            // What the quick reader made of the same lines is nonsense, unless it's an amount.
            val kept = lines.filter { l -> l.text.any(Char::isDigit) && TagText.priceHits(listOf(l)).isNotEmpty() || own.none { o -> l.box.cx in o.box.l..o.box.r && l.box.cy in o.box.t..o.box.b } }
            val found = if (own.isEmpty()) null else TagReader.read(
                kept + own.filter { o -> kept.none { k -> k.box.cx in o.box.l..o.box.r && k.box.cy in o.box.t..o.box.b } },
                up.width, up.height, aimX = inner.cx, aimY = inner.cy, shapeOf = { price, others -> shapeOf(up, price, others) },
            ).name
            found.also { named[cents] = it to (had?.second ?: 0) + 1 }
        }
        return if (name == null) r else r.copy(name = name)
    }

    /** A dark frame, brightened, so faint points and small centavos can be read. */
    private fun lit(b: Bitmap): Bitmap {
        var sum = 0L; var n = 0
        for (y in b.height / 24 until b.height step maxOf(1, b.height / 12)) for (x in b.width / 24 until b.width step maxOf(1, b.width / 12)) {
            val c = b.getPixel(x, y); sum += maxOf(c shr 16 and 255, c shr 8 and 255, c and 255); n++
        }
        val mean = if (n == 0) 255f else sum.toFloat() / n
        if (mean > 85) return b
        val gain = (150f / maxOf(mean, 1f)).coerceIn(1f, 4f)
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val m = android.graphics.ColorMatrix().apply { setScale(gain, gain, gain, 1f) }
        Canvas(out).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(m) })
        return out
    }

    /** [b], with a tag that's turned [quarters] quarters clockwise in it turned upright. */
    private fun turnBack(b: Bitmap, quarters: Int): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(-90f * quarters) }, false)

    /**
     * Follows the lean of the lines of text: their middle angle, letting single odd ones be. True when most of them, the
     * ones near the middle of [inner] counting most, run some other way altogether: then the next frames are turned.
     */
    private fun learnTilt(lines: List<OcrLine>, inner: Box): Boolean {
        val long = lines.filter { it.text.length >= 4 && it.corners != null }
        val votes = FloatArray(4); val count = IntArray(4)
        val near = minOf(inner.w, inner.h) / 4
        for (l in long) {
            val d = hypot(l.box.cx - inner.cx, l.box.cy - inner.cy) / near
            votes[l.quarter] += 1 / (1 + d * d); count[l.quarter]++
        }
        val way = votes.indices.maxBy { votes[it] }
        if (way != 0 && count[way] >= 2 && votes[way] * 2 > votes.sum()) {
            quarters = (quarters + way) % 4; tilt = 0f; forget(); return true
        }
        val angles = long.map { it.angle }.filter { abs(it) < 45f }.sorted()
        if (angles.isEmpty()) { if (++blanks > 5) { tilt = 0f; quarters = 0 }; return false }
        blanks = 0
        val lean = angles[angles.size / 2]
        if (abs(lean) > 2f) tilt = (tilt + lean).coerceIn(-45f, 45f)
        if (abs(tilt) < 1.5f) tilt = 0f
        return false
    }

    private fun turn(b: Bitmap, degrees: Float): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, Matrix().apply { setRotate(degrees, b.width / 2f, b.height / 2f) }, smooth)
        return out
    }

    /** Whether the line, turned back, is wholly on the picture it came from: not cut by the turned picture's edge. */
    private fun onPicture(l: OcrLine, crop: Bitmap, turned: Float): Boolean {
        val pts = floatArrayOf(l.box.l, l.box.t, l.box.r, l.box.t, l.box.r, l.box.b, l.box.l, l.box.b)
        Matrix().apply { setRotate(turned, crop.width / 2f, crop.height / 2f) }.mapPoints(pts)
        val slack = -2f
        return (0 until 4).all { pts[it * 2] in -slack..crop.width + slack && pts[it * 2 + 1] in -slack..crop.height + slack }
    }

    /**
     * Settles pesos and centavos. Read with a point, or agreeing with the tag's unit price or barcode number, the price
     * stands. Otherwise ("₱9500" for ₱95⁰⁰) the ink shows where the print gets smaller, and the big and the small print
     * are read again, apart and at the same size. If that doesn't add up either, the likelier price is taken with the
     * other one to offer.
     */
    private fun settle(r: FrameReading, up: Bitmap): FrameReading {
        val p = r.price ?: return r
        if (r.priceSure || Region.country.decimals == 0) return r
        fun doubt(): FrameReading {
            // The same digits stand elsewhere on the tag with a point: "399" by "3,99 zł/l".
            if (r.echoed) return r.copy(price = p.copy(cents = p.cents / 100, sure = true), priceSure = true)
            val (cents, alt) = TagText.unsure(p.cents); return r.copy(price = p.copy(cents = cents), alt = alt)
        }
        val raw = TagText.numberIn(p.line.text)
        val known = settled[raw]
        if (known != null && known.second >= 2) return r.copy(price = p.copy(cents = known.first, sure = true), priceSure = true)
        val patch = pricePatch(p.line, up) ?: return doubt()
        val b = patch.bitmap
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val split = PriceInk.split(px, b.width, b.height, patch.textEnd) ?: return doubt()
        if (!split.hasSmall) {
            // All one size: pesos, as read. With no comma, from ₱1,000 the other reading is still offered.
            return if (p.cents >= 100_000 && ',' !in p.line.text) r.copy(alt = p.cents / 100) else r
        }
        val signed = TagText.signed(p.line.text)
        val (big, small, wide) = readApart(b, px, split)
        // Two or three digits alone can be taken upside down ("99" for "66"): then they're read once more with a word in front.
        val cents = TagText.compose(raw, big, small, wide, signed)
            ?: readApart(b, px, split, word = true).let { (g, m, _) -> TagText.compose(raw, g, m, wide, signed) }
            ?: return TagText.smallAtEnd(raw)?.takeIf { wide }?.let { r.copy(price = p.copy(cents = it), alt = it * 100) } ?: doubt()
        settled[raw] = cents to if (known?.first == cents) known.second + 1 else 1
        return r.copy(price = p.copy(cents = cents, sure = true), priceSure = true)
    }

    private class Patch(val bitmap: Bitmap, val textEnd: Int)

    /** The price on its own, upright and [PATCH] pixels tall, with room to its right for centavos that weren't read. */
    private fun pricePatch(line: OcrLine, up: Bitmap): Patch? {
        val c = line.corners ?: line.box.let { listOf(it.l, it.t, it.r, it.t, it.r, it.b, it.l, it.b) }
        val tw = hypot(c[2] - c[0], c[3] - c[1]); val th = hypot(c[6] - c[0], c[7] - c[1])
        if (tw < 8 || th < 8) return null
        val s = PATCH / th
        val left = 0.08f * PATCH; val above = 0.12f * PATCH; val below = 0.05f * PATCH; val right = 1.2f * PATCH
        val w = (left + tw * s + right).toInt(); val h = (above + PATCH + below).toInt()
        if (w > 2400) return null
        val m = Matrix()
        m.setPolyToPoly(
            floatArrayOf(c[0], c[1], c[2], c[3], c[6], c[7]), 0,
            floatArrayOf(left, above, left + tw * s, above, left, above + PATCH), 0, 3,
        )
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Past the picture's edge there's paper, as far as this goes.
        out.eraseColor(up.getPixel((c[0] - th * 0.1f).toInt().coerceIn(0, up.width - 1), ((c[1] + c[7]) / 2).toInt().coerceIn(0, up.height - 1)))
        Canvas(out).drawBitmap(up, m, smooth)
        return Patch(out, (left + tw * s + 0.05f * PATCH).toInt())
    }

    /**
     * The big and the small print, one under the other at the same size, read together in one go. With [word], each has
     * a printed word in front that shows which way is up.
     */
    private fun readApart(b: Bitmap, px: IntArray, s: PriceInk.Split, word: Boolean = false): Triple<String, String, Boolean> {
        val gap = ((s.smallStart - s.bigEnd) / 2).coerceIn(0, 6)
        // The small print's own top and bottom, from its darkest-against-paper rows.
        val (st, sb) = PriceInk.rows(px, b.width, b.height, s.smallStart, s.smallEnd) ?: (0 to b.height)
        val sh = (sb - st).coerceAtLeast(1)
        val k = (b.height * 0.8f / sh).coerceIn(1f, 3f)
        val pad = 24
        val bigW = s.bigEnd + gap
        val sl = (s.smallStart - gap).coerceAtLeast(0); val sr = (s.smallEnd + 4).coerceAtMost(b.width)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = b.height * 0.62f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        val x0 = if (word) pad + (pen.measureText(TagText.UPRIGHT) + b.height * 0.3f).toInt() else pad
        val w = maxOf(bigW, ((sr - sl) * k).toInt()) + x0 + pad
        val y2 = b.height + pad * 2
        val sheet = Bitmap.createBitmap(w, y2 + (sh * k).toInt() + pad * 2, Bitmap.Config.ARGB_8888)
        val paper = PriceInk.paper(px)
        sheet.eraseColor(paper)
        val canvas = Canvas(sheet)
        if (word) {
            pen.color = if ((paper shr 16 and 255) + (paper shr 8 and 255) * 2 + (paper and 255) > 510) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            canvas.drawText(TagText.UPRIGHT, pad.toFloat(), pad + b.height * 0.86f, pen)
            canvas.drawText(TagText.UPRIGHT, pad.toFloat(), y2 + sh * k * 0.5f + pen.textSize * 0.36f, pen)
        }
        canvas.drawBitmap(b, android.graphics.Rect(0, 0, bigW, b.height), android.graphics.Rect(x0, pad, x0 + bigW, pad + b.height), smooth)
        canvas.drawBitmap(
            b, android.graphics.Rect(sl, (st - 3).coerceAtLeast(0), sr, (sb + 3).coerceAtMost(b.height)),
            android.graphics.RectF(x0.toFloat(), y2.toFloat(), x0 + (sr - sl) * k, y2 + (sh + 6) * k), smooth,
        )
        val found = ocr(sheet).filterNot { it.upsideDown }.map { if (word) it.copy(text = TagText.afterUpright(it.text)) else it }
        val mid = b.height + pad * 1.5f
        val upper = found.filter { it.box.cy < mid }.sortedBy { it.left }
        // A raised digit touching the big ones can stay with them: its height gives it away.
        val tall = upper.maxOfOrNull { it.size } ?: 0f
        val stray = upper.lastOrNull()?.takeIf { upper.size > 1 && it.size < tall * 0.75f && it.text.trim().length == 1 && it.text.any(Char::isDigit) }
        val big = upper.filter { it !== stray }.joinToString("") { it.text }
        val lower = found.filter { it.box.cy >= mid }.sortedBy { it.top }
        // Under raised centavos there may be a "/PC": the centavos are the line with the digits, the top one.
        val small = lower.firstOrNull { l -> l.text.count(Char::isDigit) >= 2 }?.text ?: lower.firstOrNull()?.text.orEmpty().let { if (stray != null && it.trim().length == 1) stray.text.trim() + it.trim() else it }
        return Triple(big, small, s.smallEnd - s.smallStart > sh * 0.8f)
    }

    /** The small copy's pixels, kept from frame to frame. */
    private var shapePx = IntArray(0)

    /**
     * The edges of the tag whose price is at [price] (pixels of [up]), found on a small copy of the frame: colour
     * edges don't need detail, and the small copy is quick and smooths out noise.
     */
    private fun shapeOf(up: Bitmap, price: Box, others: List<Box>): Quad? {
        val s = minOf(1f, SHAPE_WIDTH / up.width)
        val w = maxOf(8, (up.width * s).toInt()); val h = maxOf(8, (up.height * s).toInt())
        val small = Bitmap.createScaledBitmap(up, w, h, true)
        if (shapePx.size != w * h) shapePx = IntArray(w * h)
        val px = shapePx
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== up) small.recycle()
        val sx = w.toFloat() / up.width; val sy = h.toFloat() / up.height
        fun Box.small() = Box(l * sx, t * sy, r * sx, b * sy)
        return TagShape.find(px, w, h, price.small(), others.map { it.small() })?.scale(1 / sx, 1 / sy)
    }

    /** The colour of the paper a line is printed on. */
    private fun paperOf(up: Bitmap, line: Box): Int {
        // With a margin, or bold print would cover more than the paper does.
        val b = line.pad(line.h * 0.3f)
        val l = b.l.toInt().coerceIn(0, up.width - 1); val t = b.t.toInt().coerceIn(0, up.height - 1)
        val w = (b.r.toInt() - l).coerceIn(1, up.width - l); val h = (b.b.toInt() - t).coerceIn(1, up.height - t)
        val px = IntArray(w * h).also { up.getPixels(it, 0, w, l, t, w, h) }
        // A few hundred pixels say enough.
        val step = maxOf(1, px.size / 600)
        return PriceInk.paper(IntArray(px.size / step) { px[it * step] })
    }

    companion object {
        /** Prices printed smaller than this, in pixels, are too far away to read. */
        private const val TINY = 13f
        /** On a long tag with its price smaller than this, the name's print is too small to be read well as it is. */
        private const val SMALL = 26f
        /** How long, in pixels, the longer side of an enlarged tag gets at most. */
        private const val LARGE = 1600f
        private const val SHAPE_WIDTH = 320f
        private const val PATCH = 72f
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        /** Where [b], in a [w]×[h] picture, is once a tag turned [quarters] quarters clockwise has been turned upright. */
        fun turnBack(b: Box, w: Int, h: Int, quarters: Int): Box = when (quarters) {
            1 -> Box(b.t, w - b.r, b.b, w - b.l)
            2 -> Box(w - b.r, h - b.b, w - b.l, h - b.t)
            3 -> Box(h - b.b, b.l, h - b.t, b.r)
            else -> b
        }

        /**
         * The part of [from] inside [quad], flattened to a straight rectangle, the way a document scanner does, with a
         * thin margin around it.
         */
        fun flatten(from: Bitmap, quad: Quad): Bitmap? {
            val w = (hypot(quad.trx - quad.tlx, quad.try_ - quad.tly) + hypot(quad.brx - quad.blx, quad.bry - quad.bly)) / 2
            val h = (hypot(quad.blx - quad.tlx, quad.bly - quad.tly) + hypot(quad.brx - quad.trx, quad.bry - quad.try_)) / 2
            if (w < 24 || h < 24) return null
            val m = maxOf(w, h) * 0.02f
            val matrix = Matrix()
            val ok = matrix.setPolyToPoly(
                floatArrayOf(quad.tlx, quad.tly, quad.trx, quad.try_, quad.brx, quad.bry, quad.blx, quad.bly), 0,
                floatArrayOf(m, m, m + w, m, m + w, m + h, m, m + h), 0, 4,
            )
            if (!ok) return null
            val out = Bitmap.createBitmap((w + 2 * m).toInt(), (h + 2 * m).toInt(), Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(from, matrix, smooth)
            return out
        }
    }
}
