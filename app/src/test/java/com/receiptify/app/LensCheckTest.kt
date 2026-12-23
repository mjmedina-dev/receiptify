package com.receiptify.app

import android.app.Application
import android.graphics.BitmapFactory
import com.receiptify.app.scan.LensCheck
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer

/** A picture's brightness, [w] dots to a row. */
private class Luma(val w: Int, val h: Int, val dots: IntArray) {
    /** Out of focus, or behind grease: averaged over the dots around, twice, each way. */
    fun blurred(reach: Int = 3): Luma {
        var from = dots
        repeat(2) { from = pass(pass(from, 1, reach), w, reach) }
        return Luma(w, h, from)
    }

    private fun pass(from: IntArray, step: Int, reach: Int) = IntArray(from.size) { i ->
        val x = i % w; val y = i / w
        var sum = 0; var n = 0
        for (d in -reach..reach) {
            val inside = if (step == 1) x + d in 0 until w else y + d in 0 until h
            if (inside) { sum += from[i + d * step]; n++ }
        }
        sum / n
    }

    fun shaded(gain: Float, lift: Int = 0) = Luma(w, h, IntArray(dots.size) { (dots[it] * gain + lift).toInt().coerceIn(0, 255) })

    /** Through a smudged lens: soft, and with light spread over the blacks. */
    fun smudged() = blurred().shaded(0.6f, 75)

    /** As the camera gives it: rows a little longer than the picture. */
    fun buffer(stride: Int): ByteBuffer {
        val out = ByteBuffer.allocateDirect(stride * h)
        for (y in 0 until h) for (x in 0 until w) out.put(y * stride + x, dots[y * w + x].toByte())
        return out
    }
}

/** Rows of black print on panels of different paper: [n] says which shelf it is. */
private fun shelf(n: Int): Luma {
    val w = 640; val h = 480
    val paper = intArrayOf(240, 150, 220, 130)
    val dice = java.util.Random(n.toLong())
    val dots = IntArray(w * h) { paper[(it % w / 160 + n) % 4] }
    for (top in 6 until h - 24 step 36) {
        var x = 4
        while (x < w - 16) {
            val bar = 4 + dice.nextInt(9)
            for (y in top until top + 24) for (i in x until x + bar) dots[y * w + i] = 20
            x += bar + 4 + dice.nextInt(9)
        }
    }
    return Luma(w, h, dots)
}

/** Points a [LensCheck] at pictures, one every 400 ms. */
private class Pointed(quiet: LensCheck.Quiet = LensCheck.Quiet(), var at: Long = 100_000L) {
    val lens = LensCheck(quiet)
    val shown get() = lens.smudged.value

    /** Looks at [picture] [times] times; whether the note was up at any moment. */
    fun look(picture: Luma, times: Int = 1, focused: Boolean = true, dark: Boolean = false): Boolean {
        val stride = picture.w + 32
        val luma = picture.buffer(stride)
        var any = false
        repeat(times) {
            at += 400
            lens.look(luma, stride, 0, 0, picture.w, picture.h, at, focused, dark)
            assertEquals("The buffer is left as it was", 0, luma.position())
            any = any || shown
        }
        return any
    }

    /** Points at one picture after another, for two seconds each. */
    fun over(pictures: List<Luma>, focused: Boolean = true, dark: Boolean = false): Boolean =
        pictures.map { look(it, 5, focused, dark) }.any { it }
}

/** When the scanner says the lens is smudged: only when it surely is, and not over and over. */
class LensCheckTest {
    private val clean = (0 until 6).map(::shelf)
    private val smudged = clean.map { it.smudged() }

    @Test fun aSmudgedLensIsNoticedAfterAFewSeconds() {
        val p = Pointed()
        assertFalse("Not from one or two views", p.over(smudged.take(2)))
        assertTrue(p.over(smudged.drop(2)))
    }

    @Test fun aCleanLensNeverIs() { assertFalse(Pointed().over(clean + clean)) }

    @Test fun oneHazyViewIsNotEnough() { assertFalse(Pointed().look(smudged[0], 60)) }

    @Test fun outOfFocusIsNotASmudge() {
        assertFalse("The camera says so itself", Pointed().over(smudged + smudged, focused = false))
        assertFalse("Soft, but the blacks are black", Pointed().over(clean.map { it.blurred() }))
        // Focus coming and going: only pictures after one in focus count.
        val p = Pointed()
        repeat(40) { assertFalse(p.look(smudged[it / 5 % 6], focused = it % 2 == 0)) }
    }

    @Test fun inTheDarkNothingIsSaid() {
        assertFalse(Pointed().over(smudged.map { it.shaded(0.3f) }))
        assertFalse("Low light goes first", Pointed().over(smudged + smudged, dark = true))
        val p = Pointed(); p.over(smudged)
        assertTrue(p.shown)
        p.look(smudged[0], dark = true)
        assertFalse(p.shown)
    }

    @Test fun aBareWallIsNotASmudge() {
        val walls = listOf(200, 150, 225, 170).map { Luma(640, 480, IntArray(640 * 480) { i -> it + i % 640 / 40 }) }
        assertFalse(Pointed().over(walls + walls))
        assertFalse(Pointed().over((walls + walls).map { it.smudged() }))
    }

    @Test fun palePrintIsNotASmudge() { assertFalse(Pointed().over(clean.map { it.shaded(0.2f, 170) })) }

    @Test fun aMovingPhoneIsNotASmudge() {
        val p = Pointed()
        repeat(60) { assertFalse(p.look(smudged[it % 6])) }
    }

    @Test fun oneSharpPictureStartsTheCountOver() {
        val p = Pointed()
        repeat(10) { i -> assertFalse(p.look(smudged[i % 6], 5)); assertFalse(p.look(clean[i % 6])) }
        // Nor do single soft pictures among sharp ones add up.
        val q = Pointed()
        repeat(60) { assertFalse(q.look((if (it % 4 == 0) smudged else clean)[it / 8 % 6])) }
    }

    @Test fun aGoodReadStartsTheCountOver() {
        val p = Pointed()
        repeat(12) { assertFalse(p.look(smudged[it % 6], 5)); p.lens.readWell(p.at) }
        val q = Pointed(); q.over(smudged)
        assertTrue(q.shown)
        q.lens.readWell(q.at)
        assertFalse(q.shown)
    }

    @Test fun wipedItGoesAway() {
        val p = Pointed(); p.over(smudged)
        assertTrue(p.shown)
        p.look(clean[0], 2); assertTrue("Not from a glimpse", p.shown)
        p.look(clean[0], 1); assertFalse(p.shown)
    }

    @Test fun ignoredItGoesAwayByItself() {
        val p = Pointed(); p.over(smudged)
        assertTrue(p.shown)
        p.look(smudged[0], 60)
        assertFalse(p.shown)
    }

    @Test fun dismissedItStaysAwayForAWhile() {
        val quiet = LensCheck.Quiet()
        val p = Pointed(quiet); p.over(smudged)
        assertTrue(p.shown)
        p.lens.dismiss(p.at)
        assertFalse(p.shown)
        assertFalse(p.over(smudged + smudged))
        // Nor when the scanner is closed and opened again.
        assertFalse(Pointed(quiet, p.at).over(smudged + smudged))
        assertTrue("Much later, still smudged", Pointed(quiet, p.at + LensCheck.QUIET_MS).over(smudged))
    }

    @Test fun aLongBreakStartsTheCountOver() {
        val p = Pointed()
        repeat(8) { assertFalse(p.over(smudged.drop(it % 2 * 2).take(2))); p.at += 10_000 }
    }
}

/** The same on pictures of real kinds of tags. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LensCheckTagsTest {
    private fun tag(path: String): Luma {
        val b = BitmapFactory.decodeFile(File("../world-tags/$path.png").path)
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return Luma(b.width, b.height, IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 })
    }

    @Test fun cleanTagsAreFineAndSmudgedOnesAreNoticed() {
        val tags = listOf("Philippines/ph-sm", "Italy/it-esselunga", "Australia/au-coles-esl", "United States/us-target", "Taiwan/tw-esl", "Indonesia/flicker").map(::tag)
        assertFalse(Pointed().over(tags + tags))
        assertFalse("Only out of focus", Pointed().over(tags.map { it.blurred() }))
        assertTrue(Pointed().over(tags.map { it.smudged() }))
    }
}
