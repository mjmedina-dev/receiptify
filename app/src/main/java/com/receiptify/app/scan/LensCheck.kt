package com.receiptify.app.scan

import java.nio.Buffer
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Notices a smudged lens. A smudge spreads light over the whole picture: nothing in it is sharp and nothing in it is
 * black, wherever the phone points. One hazy picture means little, so it takes several seconds of them, in good light,
 * in focus, held still, and over a few different views. Anything sharp, or a tag read well, starts the count over.
 *
 * It looks a few times a second at some rows of the picture's brightness, and allocates nothing while doing so.
 */
class LensCheck(private val quiet: Quiet = Quiet.app) {
    /** Until when nothing is said again. Shared, so closing and opening the scanner doesn't bring the note back. */
    class Quiet {
        @Volatile var until = 0L
        companion object { val app = Quiet() }
    }

    private val _smudged = MutableStateFlow(false)
    /** The lens looks smudged: time to suggest wiping it. */
    val smudged: StateFlow<Boolean> = _smudged

    private var row = ByteArray(0)
    private val shades = IntArray(256)
    private val edge = IntArray(TILES)
    private val low = IntArray(TILES)
    private val high = IntArray(TILES)
    private val sum = IntArray(TILES)
    private val count = IntArray(TILES)
    /** The brightness of each part of the picture: now, at the last look, and in the last view that counted. */
    private var now = IntArray(TILES)
    private var before = IntArray(TILES)
    private val view = IntArray(TILES)

    private var lookedAt = 0L
    private var shownAt = 0L
    private var hasBefore = false
    private var hazy = 0
    private var hazyFrom = 0L
    private var views = 0
    private var sharp = 0

    /** Whether it's time for another look, so a frame needn't be opened for nothing. */
    @Synchronized
    fun due(at: Long): Boolean = lookedAt == 0L || at - lookedAt >= EVERY_MS

    /**
     * Looks at one picture: the [w]×[h] part of [luma] from [left], [top], its rows [stride] bytes apart. [focused] says
     * the camera has found its focus, [dark] that the low light note has the floor.
     */
    @Synchronized
    fun look(luma: ByteBuffer, stride: Int, left: Int, top: Int, w: Int, h: Int, at: Long, focused: Boolean, dark: Boolean) {
        if (!due(at)) return
        // Long since the last look (a capture, a sheet): what was seen before no longer counts.
        if (at - lookedAt > LAPSE_MS) startOver()
        lookedAt = at
        if (_smudged.value) { if (dark || at - shownAt > SHOWN_MS) hide(at) }
        else if (at < quiet.until) return
        if (dark) { startOver(); return }
        if (w < 64 || h < 64 || (top + h - 1).toLong() * stride + left + w > luma.limit()) return

        val look = measure(luma, stride, left, top, w, h)
        val still = hasBefore && apart(now, before) <= STILL
        // A picture out of focus, or the first one after it, says nothing about the next.
        val swap = before; before = now; now = swap
        hasBefore = focused
        when (look) {
            Look.SHARP -> {
                hazy = 0; views = 0
                if (_smudged.value && ++sharp >= SHARP_LOOKS) hide(at)
            }
            Look.HAZY -> {
                sharp = 0
                if (!_smudged.value && focused && still) countHazy(at)
            }
            Look.SOFT -> { sharp = 0; hazy = maxOf(0, hazy - 2) }
            Look.NOTHING -> Unit
        }
    }

    /** A tag was read well: the lens is clean enough. */
    @Synchronized
    fun readWell(at: Long) { hazy = 0; views = 0; if (_smudged.value) hide(at) }

    /** The person has seen the note. */
    @Synchronized
    fun dismiss(at: Long) { if (_smudged.value) hide(at) }

    private fun countHazy(at: Long) {
        // [before] is this picture by now.
        if (hazy == 0) { views = 0; hazyFrom = at }
        if (views == 0 || apart(before, view) >= NEW_VIEW) { before.copyInto(view); views++ }
        hazy++
        if (hazy < HAZY_LOOKS || views < VIEWS || at - hazyFrom < HAZY_MS) return
        startOver()
        sharp = 0
        shownAt = at
        quiet.until = at + QUIET_MS
        _smudged.value = true
    }

    private fun hide(at: Long) { startOver(); sharp = 0; quiet.until = at + QUIET_MS; _smudged.value = false }

    private fun startOver() { hazy = 0; views = 0; hasBefore = false }

    private enum class Look { SHARP, HAZY, SOFT, NOTHING }

    private fun measure(luma: ByteBuffer, stride: Int, left: Int, top: Int, w: Int, h: Int): Look {
        if (row.size < w) row = ByteArray(w)
        shades.fill(0); edge.fill(0); low.fill(255); high.fill(0); sum.fill(0); count.fill(0)
        // Edges are measured over the same share of the picture at any size.
        val gap = maxOf(1, maxOf(w, h) / 640)
        val rows = DOWN * ROWS
        // As a Buffer: on older phones ByteBuffer has no position() of its own. Put back after, as others read it too.
        val cursor: Buffer = luma
        val start = cursor.position()
        for (r in 0 until rows) {
            cursor.position((top + (r * 2 + 1) * h / (rows * 2)) * stride + left)
            luma.get(row, 0, w)
            val line = r / ROWS * ACROSS
            var x = 0
            while (x < w - gap - 2) {
                // Two dots together, which halves the camera's grain.
                val a = (row[x].toInt() and 255) + (row[x + 1].toInt() and 255)
                val b = (row[x + gap + 1].toInt() and 255) + (row[x + gap + 2].toInt() and 255)
                val t = line + x * ACROSS / w
                val shade = a shr 1; val step = abs(a - b) shr 1
                shades[shade]++; sum[t] += shade; count[t]++
                if (step > edge[t]) edge[t] = step
                if (shade < low[t]) low[t] = shade
                if (shade > high[t]) high[t] = shade
                x += 2
            }
        }
        cursor.position(start)

        var n = 0
        for (t in 0 until TILES) { now[t] = sum[t] / maxOf(1, count[t]); n += count[t] }
        val black = shadeAt(n / 50); val white = shadeAt(n - n / 20)
        // A few parts may hold a glint or a speck: the next sharpest one speaks for the picture.
        edge.sort()
        val steep = edge[TILES - 4].toFloat()
        if (white >= DIM && steep >= SHARP * white) return Look.SHARP
        if (white < BRIGHT) return Look.NOTHING
        // A bare wall or an empty tag looks just as smooth through a clean lens.
        var detailed = 0
        for (t in 0 until TILES) if (high[t] - low[t] >= DETAIL * white) detailed++
        if (detailed < DETAILED) return Look.NOTHING
        // Pale things are pale through a clean lens too, but their edges are still steep.
        val haze = black >= LIFTED * white && steep <= WEAK * white && steep <= SMOOTH * (white - black)
        return if (haze) Look.HAZY else Look.SOFT
    }

    /** The shade that [n] of the dots are at or under. */
    private fun shadeAt(n: Int): Int {
        var seen = 0
        for (i in 0..255) { seen += shades[i]; if (seen >= n) return i }
        return 255
    }

    /** How far apart two pictures are, part by part. */
    private fun apart(a: IntArray, b: IntArray): Int {
        var d = 0
        for (i in 0 until TILES) d += abs(a[i] - b[i])
        return d / TILES
    }

    companion object {
        private const val ACROSS = 8
        private const val DOWN = 6
        private const val TILES = ACROSS * DOWN
        /** Rows looked at in each part. */
        private const val ROWS = 6

        private const val EVERY_MS = 400L
        private const val LAPSE_MS = 3000L
        /** This many hazy looks, over this long and this many views, before anything is said. */
        private const val HAZY_LOOKS = 10
        private const val HAZY_MS = 4000L
        private const val VIEWS = 3
        /** This many sharp looks running, and the lens has been wiped. */
        private const val SHARP_LOOKS = 3
        /** The note goes away by itself after this, and stays away for [QUIET_MS]. */
        private const val SHOWN_MS = 20_000L
        const val QUIET_MS = 10 * 60_000L

        // The rest are shades (0–255), or shares of the picture's white. On the tag pictures the steepest edges are over
        // 0.8 of the white when clean and about 0.2 through a haze; the blacks mostly under 0.2, and about 0.4.
        private const val SHARP = 0.45f
        private const val WEAK = 0.30f
        private const val LIFTED = 0.33f
        /** Edges against the picture's own contrast: over this they're steep, only pale. */
        private const val SMOOTH = 0.6f
        private const val DETAIL = 0.12f
        private const val DETAILED = 10
        /** White darker than this is not good light; under [DIM] even edges are only grain. */
        private const val BRIGHT = 110
        private const val DIM = 60
        /** Pictures this alike: the phone is held still. This different: it's pointing at something else. */
        private const val STILL = 5
        private const val NEW_VIEW = 10
    }
}
