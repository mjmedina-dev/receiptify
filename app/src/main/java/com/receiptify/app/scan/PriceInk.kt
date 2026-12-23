package com.receiptify.app.scan

/**
 * Looks at the ink of a printed price to find where the print gets smaller: the centavos ("55⁰⁰", "48.₅₀"), raised or
 * on the baseline. The text recogniser gives every character of a line the same height, so only the ink can tell.
 */
object PriceInk {
    /** What the ink shows: full-size print from [from], up to [bigEnd]; then small print until [smallEnd], if there is any. */
    data class Split(val from: Int, val bigEnd: Int, val smallStart: Int, val smallEnd: Int) {
        val hasSmall: Boolean get() = smallEnd > smallStart
    }

    /**
     * [px] is an upright picture ([w]×[h], ARGB) of a price, with a little room to its right, where [textEnd] is where
     * the recognised text ended. Null when the ink can't be told from the paper.
     *
     * It works on the height of the ink in a narrow window sliding along the price, not on separate marks, so digits
     * that touch each other (or the peso sign) make no difference.
     */
    fun split(px: IntArray, w: Int, h: Int, textEnd: Int): Split? {
        if (w < 16 || h < 12) return null
        val lum = IntArray(w * h) { i ->
            val c = px[i]
            ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
        }
        val threshold = otsu(lum)
        // The ink is whichever is scarcer: dark print on a light tag, or light print on a dark one.
        val inkIsDark = lum.count { it < threshold } * 2 < lum.size
        fun ink(i: Int) = if (inkIsDark) lum[i] < threshold else lum[i] >= threshold
        var inkSum = 0L; var inkN = 0; var paperSum = 0L; var paperN = 0
        for (i in lum.indices) if (ink(i)) { inkSum += lum[i]; inkN++ } else { paperSum += lum[i]; paperN++ }
        if (inkN == 0 || paperN == 0 || kotlin.math.abs(inkSum / inkN - paperSum / paperN) < 36) return null

        // The top and bottom of the ink in every column; specks don't count.
        val speck = maxOf(2, h / 24)
        val top = IntArray(w) { h }; val bottom = IntArray(w) { -1 }
        for (x in 0 until w) {
            var y = 0
            while (y < h) {
                if (!ink(y * w + x)) { y++; continue }
                val y0 = y
                while (y < h && ink(y * w + x)) y++
                // Thin rows at the very edge belong to the line above or below, not to the price.
                val stray = (y0 == 0 || y == h) && y - y0 < h * 0.12f
                if (y - y0 >= speck && !stray) { top[x] = minOf(top[x], y0); bottom[x] = maxOf(bottom[x], y - 1) }
            }
        }
        val from = (0 until w).firstOrNull { bottom[it] >= 0 } ?: return null
        val win = maxOf(3, (h * 0.22f).toInt())
        /** How tall the ink is in the window starting at [x]. */
        fun tall(x: Int): Int {
            var t = h; var b = -1
            for (i in x until minOf(w, x + win)) { t = minOf(t, top[i]); b = maxOf(b, bottom[i]) }
            return if (b < 0) 0 else b - t + 1
        }
        val last = minOf(textEnd, w) - 1
        val heights = (from..maxOf(from, last)).map(::tall).filter { it > 0 }.sorted()
        if (heights.isEmpty()) return null
        val full = heights[(heights.size - 1) * 9 / 10]
        if (full < h * 0.35f) return null

        // The full-size print ends at the last column whose own surroundings are full size.
        var bigEnd = -1
        for (x in from..last) if (tall(x) >= full * 0.86f) bigEnd = maxOf(bigEnd, lastInk(x, win, w, top, bottom, full))
        if (bigEnd < 0) return null
        bigEnd = markEnd(bigEnd, w, h, (full * 0.45f).toInt(), ::ink)
        // Then the small print: close by, and ending at the first wide gap.
        var x = bigEnd + 1
        while (x < w && bottom[x] < 0) x++
        val none = Split(from, bigEnd + 1, bigEnd + 1, bigEnd + 1)
        if (x >= w || x - bigEnd > full * 0.7f) return none
        val start = x; var end = x; var gap = 0
        while (x < w && gap <= full * 0.35f) { if (bottom[x] >= 0) { end = x + 1; gap = 0 } else gap++; x++ }
        // Too little to be two digits: a point, a speck, the edge of something else.
        if (end - start < full * 0.3f) return none
        return Split(from, bigEnd + 1, start, end)
    }

    /** The rows ([top] until [bottom]) with ink between columns [x0] and [x1]; null when there's none. */
    fun rows(px: IntArray, w: Int, h: Int, x0: Int, x1: Int): Pair<Int, Int>? {
        val paper = paper(px)
        fun inky(y: Int) = (x0 until minOf(x1, w)).count { TagShape.cheb(px[y * w + it], paper) > 70 } >= 2
        val top = (0 until h).firstOrNull(::inky) ?: return null
        val bottom = (h - 1 downTo 0).first(::inky)
        return top to bottom + 1
    }

    /** The paper's colour: the middle of the commoner half of the greys. */
    fun paper(px: IntArray): Int {
        fun grey(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
        val lum = IntArray(px.size) { grey(px[it]) }
        val t = otsu(lum)
        val light = lum.count { it >= t } * 2 >= lum.size
        // The middle one by grey, counted rather than sorted: this runs for every line of every frame.
        val hist = IntArray(256); var n = 0
        for (l in lum) if ((l >= t) == light) { hist[l]++; n++ }
        if (n == 0) return -1
        var left = n / 2; var g = 0
        while (left >= hist[g]) left -= hist[g++]
        for (i in lum.indices) if (lum[i] == g && left-- == 0) return px[i] or (0xFF shl 24)
        return -1
    }

    /** The last column in the window at [x] that a full-size mark reaches: where its ink still adds to the full height. */
    private fun lastInk(x: Int, win: Int, w: Int, top: IntArray, bottom: IntArray, full: Int): Int {
        var end = minOf(w, x + win) - 1
        // Drop columns from the right while what's left is still full size.
        while (end > x) {
            var t = Int.MAX_VALUE; var b = -1
            for (i in x until end) { t = minOf(t, top[i]); b = maxOf(b, bottom[i]) }
            if (b < 0 || b - t + 1 < full * 0.86f) break
            end--
        }
        return end
    }

    /**
     * Where the mark with ink at column [x] ends on its right, following its connected ink (the arm of a "7" reaches
     * past its leg). A mark running on further than [limit] is touching the next one, and is cut at [x].
     */
    private fun markEnd(x: Int, w: Int, h: Int, limit: Int, ink: (Int) -> Boolean): Int {
        val seen = BooleanArray(w * h)
        val stack = ArrayDeque<Int>()
        for (y in 0 until h) if (ink(y * w + x)) { seen[y * w + x] = true; stack.addLast(y * w + x) }
        var end = x
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            val cx = i % w; val cy = i / w
            if (cx > end) end = cx
            if (end - x > limit) return x
            for (dx in -1..1) for (dy in -1..1) {
                val nx = cx + dx; val ny = cy + dy
                if (nx < x || nx >= w || ny < 0 || ny >= h) continue
                val j = ny * w + nx
                if (!seen[j] && ink(j)) { seen[j] = true; stack.addLast(j) }
            }
        }
        return end
    }

    /** The grey level that best splits [lum] in two. */
    private fun otsu(lum: IntArray): Int {
        val hist = IntArray(256)
        lum.forEach { hist[it.coerceIn(0, 255)]++ }
        val total = lum.size.toDouble()
        val sumAll = (0..255).sumOf { it.toDouble() * hist[it] }
        var sumB = 0.0; var wB = 0.0; var best = 0.0; var at = 128
        for (i in 0..255) {
            wB += hist[i]
            if (wB == 0.0) continue
            val wF = total - wB
            if (wF == 0.0) break
            sumB += i.toDouble() * hist[i]
            val mB = sumB / wB; val mF = (sumAll - sumB) / wF
            val between = wB * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; at = i + 1 }
        }
        return at
    }
}
