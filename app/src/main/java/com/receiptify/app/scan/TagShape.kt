package com.receiptify.app.scan

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Four corners, clockwise from the top left. */
data class Quad(
    val tlx: Float, val tly: Float, val trx: Float, val try_: Float,
    val brx: Float, val bry: Float, val blx: Float, val bly: Float,
) {
    val bounds: Box get() = Box(min(tlx, blx), min(tly, try_), max(trx, brx), max(bly, bry))
    fun map(f: (x: Float, y: Float) -> Pair<Float, Float>): Quad {
        val a = f(tlx, tly); val b = f(trx, try_); val c = f(brx, bry); val d = f(blx, bly)
        return Quad(a.first, a.second, b.first, b.second, c.first, c.second, d.first, d.second)
    }
    fun scale(sx: Float, sy: Float) = map { x, y -> x * sx to y * sy }
    fun lerp(o: Quad, t: Float) = Quad(
        tlx + (o.tlx - tlx) * t, tly + (o.tly - tly) * t, trx + (o.trx - trx) * t, try_ + (o.try_ - try_) * t,
        brx + (o.brx - brx) * t, bry + (o.bry - bry) * t, blx + (o.blx - blx) * t, bly + (o.bly - bly) * t,
    )
    /** Its area, by the shoelace rule. */
    val area: Float get() = abs(
        (tlx * try_ - trx * tly) + (trx * bry - brx * try_) + (brx * bly - blx * bry) + (blx * tly - tlx * bly)
    ) / 2
    /**
     * Whether it could be a rectangle seen a little from the side: edges near level and upright, opposite ones about
     * as long. A corner lost to glare or a cut-off edge makes it anything but.
     */
    val squarish: Boolean get() {
        fun level(x0: Float, y0: Float, x1: Float, y1: Float) = abs(y1 - y0) <= abs(x1 - x0) * 0.17f
        fun alike(a: Float, b: Float) = min(a, b) >= max(a, b) * 0.85f
        return level(tlx, tly, trx, try_) && level(blx, bly, brx, bry) && level(tly, tlx, bly, blx) && level(try_, trx, bry, brx) &&
            alike(trx - tlx, brx - blx) && alike(bly - tly, bry - try_)
    }
    /** The furthest any corner moved between this and [o]. */
    fun distance(o: Quad): Float = maxOf(
        maxOf(abs(tlx - o.tlx), abs(tly - o.tly), abs(trx - o.trx), abs(try_ - o.try_)),
        maxOf(abs(brx - o.brx), abs(bry - o.bry), abs(blx - o.blx), abs(bly - o.bly)),
    )
    companion object {
        fun of(b: Box) = Quad(b.l, b.t, b.r, b.t, b.r, b.b, b.l, b.b)
    }
}

/**
 * Finds the edges of the tag a price is printed on, by its colour: the paper right around the price is the tag's
 * colour (white, yellow, black…), and the tag ends where that colour stops — at the shelf, the gap to the next
 * label, or the label's border. Works on tilted tags too, since the four corners are found separately.
 */
object TagShape {
    /**
     * [px] is an ARGB image [w]×[h]; [price] is where the price is in it. Returns the tag's corners, or null when its
     * edges can't be told apart from what's around it (a white label on a white wall, a busy background).
     */
    fun find(px: IntArray, w: Int, h: Int, price: Box, others: List<Box> = emptyList()): Quad? {
        if (w < 8 || h < 8) return null
        val ring = ring(px, w, h, price) ?: return null
        val ph = max(price.h, 3f)
        // Where a shelf tag may reach: mostly left of and above its price, a little right of and below it.
        val near = Box(price.l - 16 * ph, price.t - 8 * ph, price.r + 8 * ph, price.b + 6 * ph)
        val all = Box(0f, 0f, w - 1f, h - 1f)
        val room = Room(w * h)
        // A pale tag on a pale shelf: when the colour runs on past the tag, look again more strictly.
        for (strict in STRICT) {
            var paper = spread(px, w, h, ring, strict, near, room)
            // The price may be small print at one end of a long tag, as on clothes: then the tag ends wherever it ends.
            val long = paper.ranOut
            if (long) paper = spread(px, w, h, ring, strict, all, room)
            val q = corners(paper, w, h, price, long) ?: continue
            val b = q.bounds
            // Another tag's price inside it: that's the shelf, not a tag.
            if (others.none { it.cx in b.l..b.r && it.cy in b.t..b.b }) return q
        }
        return null
    }

    /** The [paper]'s colour just around a price, and how much it wobbles (noise, lighting). */
    private class Ring(val inner: Box, val outer: Box, val paper: Int, val wobble: Int)

    private fun ring(px: IntArray, w: Int, h: Int, price: Box): Ring? {
        val ph = max(price.h, 3f)
        // The ring just outside the price's text: mostly bare paper.
        val inner = price.pad(0.12f * ph + 1)
        val outer = price.pad(0.45f * ph + 2)
        val red = IntArray(256); val green = IntArray(256); val blue = IntArray(256)
        var n = 0
        for (y in clampY(outer.t, h)..clampY(outer.b, h)) for (x in clampX(outer.l, w)..clampX(outer.r, w)) {
            if (x >= inner.l && x <= inner.r && y >= inner.t && y <= inner.b) continue
            val c = px[y * w + x]
            red[c shr 16 and 0xFF]++; green[c shr 8 and 0xFF]++; blue[c and 0xFF]++; n++
        }
        if (n < 12) return null
        val paper = (0xFF shl 24) or (nth(red, n / 2) shl 16) or (nth(green, n / 2) shl 8) or nth(blue, n / 2)
        val dists = IntArray(256)
        for (y in clampY(outer.t, h)..clampY(outer.b, h)) for (x in clampX(outer.l, w)..clampX(outer.r, w)) {
            if (x >= inner.l && x <= inner.r && y >= inner.t && y <= inner.b) continue
            dists[cheb(px[y * w + x], paper)]++
        }
        val near = (0..30).sumOf { dists[it] }
        if (near < n * 0.45f) return null
        return Ring(inner, outer, paper, nth(dists, n / 4))
    }

    /** The value at place [n] (from 0) if all those counted in [hist] were sorted. */
    private fun nth(hist: IntArray, n: Int): Int {
        var left = n; var v = 0
        while (left >= hist[v]) left -= hist[v++]
        return v
    }

    /** What [spread] works in, kept between its tries. */
    private class Room(size: Int) { val seen = BooleanArray(size); val queue = IntArray(size) }

    /** All the paper joined to a price: how far it reaches, the places of its four corners, and how much there is. */
    private class Paper(
        val minX: Int, val minY: Int, val maxX: Int, val maxY: Int,
        val tl: Int, val tr: Int, val br: Int, val bl: Int, val area: Int,
        /** It ran out to the limit, not to the edge of the picture: the colour didn't stop there. */
        val ranOut: Boolean,
    )

    /** Spreads out from the price over everything of the paper's colour, as far as [lim]. */
    private fun spread(px: IntArray, w: Int, h: Int, ring: Ring, strict: Float, lim: Box, room: Room): Paper {
        val inner = ring.inner; val outer = ring.outer; val paper = ring.paper; val wobble = ring.wobble
        // How far a colour may be and still be paper.
        val tol = ((wobble * 2.5f + 14).coerceIn(16f, 36f) * strict).toInt().coerceAtLeast(maxOf(5, wobble))
        val x0 = clampX(lim.l, w); val x1 = clampX(lim.r, w); val y0 = clampY(lim.t, h); val y1 = clampY(lim.b, h)

        val seen = room.seen.also { it.fill(false) }
        val queue = room.queue
        var head = 0; var tail = 0
        // Seed with the paper in the ring, and count the price itself as part of the tag.
        for (y in clampY(outer.t, h)..clampY(outer.b, h)) for (x in clampX(outer.l, w)..clampX(outer.r, w)) {
            val i = y * w + x
            val inPrice = x >= inner.l && x <= inner.r && y >= inner.t && y <= inner.b
            if (inPrice || cheb(px[i], paper) <= tol) { seen[i] = true; queue[tail++] = i }
        }
        var minX = w; var maxX = -1; var minY = h; var maxY = -1
        var tl = Int.MAX_VALUE; var br = Int.MIN_VALUE; var tr = Int.MIN_VALUE; var bl = Int.MAX_VALUE
        var tlP = 0; var brP = 0; var trP = 0; var blP = 0
        while (head < tail) {
            val i = queue[head++]
            val x = i % w; val y = i / w
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
            val s = x + y; val d = x - y
            if (s < tl) { tl = s; tlP = i }; if (s > br) { br = s; brP = i }
            if (d > tr) { tr = d; trP = i }; if (d < bl) { bl = d; blP = i }
            val c = px[i]
            // Spread to neighbours that are paper-coloured and not across a sharp edge.
            if (x > x0 && joins(i - 1, c, px, paper, tol, seen)) queue[tail++] = i - 1
            if (x < x1 && joins(i + 1, c, px, paper, tol, seen)) queue[tail++] = i + 1
            if (y > y0 && joins(i - w, c, px, paper, tol, seen)) queue[tail++] = i - w
            if (y < y1 && joins(i + w, c, px, paper, tol, seen)) queue[tail++] = i + w
        }
        val ranOut = (minX <= x0 && x0 > 0) || (maxX >= x1 && x1 < w - 1) || (minY <= y0 && y0 > 0) || (maxY >= y1 && y1 < h - 1)
        return Paper(minX, minY, maxX, maxY, tlP, trP, brP, blP, tail, ranOut)
    }

    /**
     * The corners of the tag that [p] is the paper of, or null when it's no tag. A [long] one, reaching further from its
     * price than shelf tags do, has to look more like a tag: a wall or a package can be the same colour.
     */
    private fun corners(p: Paper, w: Int, h: Int, price: Box, long: Boolean): Quad? {
        // Running off three sides of the picture, or filling most of it: that's a wall or a screen, not a tag.
        val sides = listOf(p.minX == 0, p.maxX == w - 1, p.minY == 0, p.maxY == h - 1).count { it }
        if (sides >= (if (long) 2 else 3) || (p.minX == 0 && p.maxX == w - 1) || p.area > w * h * 0.6f) return null
        // Hardly bigger than the price: not a tag around it.
        if (p.area < price.w * price.h * 1.6f) return null
        fun xy(i: Int) = (i % w).toFloat() to (i / w).toFloat()
        val (ax, ay) = xy(p.tl); val (bx, by) = xy(p.tr); val (cx, cy) = xy(p.br); val (dx, dy) = xy(p.bl)
        val quad = Quad(ax, ay, bx + 1, by, cx + 1, cy + 1, dx, dy + 1)
        // A tag fills its four corners. Much less, and the colour wandered off along the shelf; more, and it's round
        // (a sale sign), so its box is its shape.
        val fill = p.area / quad.area.coerceAtLeast(1f)
        val box = Box(p.minX.toFloat(), p.minY.toFloat(), p.maxX + 1f, p.maxY + 1f)
        if (fill < 0.6f || long && (if (quad.squarish) fill < 0.7f else p.area < box.w * box.h * 0.6f)) return null
        return if (fill > 1.25f || !quad.squarish) Quad.of(box) else quad
    }

    /** Whether the paper goes on from a pixel coloured [from] to the one at [j], which then counts as seen. */
    private fun joins(j: Int, from: Int, px: IntArray, paper: Int, tol: Int, seen: BooleanArray): Boolean {
        if (seen[j]) return false
        val c = px[j]
        if (cheb(c, paper) > tol * 3 / 2 || cheb(c, from) > tol) return false
        seen[j] = true
        return true
    }

    private val STRICT = floatArrayOf(1f, 0.6f, 0.38f)

    private fun clampX(v: Float, w: Int) = v.toInt().coerceIn(0, w - 1)
    private fun clampY(v: Float, h: Int) = v.toInt().coerceIn(0, h - 1)

    /** The biggest difference in any one of red, green and blue. */
    fun cheb(a: Int, b: Int): Int = maxOf(
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)),
        abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)),
        abs((a and 0xFF) - (b and 0xFF)),
    )
}
