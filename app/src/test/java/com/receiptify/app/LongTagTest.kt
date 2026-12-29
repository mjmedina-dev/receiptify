package com.receiptify.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Region
import com.receiptify.app.scan.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A clothes tag: tall and narrow, its small price at the bottom and its name at the top. Laid out as a real one. */
private object Garment {
    const val W = 828; const val H = 703
    val tag = Box(316f, 166f, 470f, 554f)
    private fun l(t: String, x0: Int, y0: Int, x1: Int, y1: Int) = OcrLine(t, y1 - y0, y0, x0, 0, x1, listOf(x0, y0, x1, y0, x1, y1, x0, y1).map(Int::toFloat))
    val name = listOf(l("WOMEN", 330, 211, 358, 221), l("ZIP UP", 330, 221, 354, 231), l("SHORT JACKET", 330, 232, 385, 242), l("DENIM", 330, 242, 352, 252), l("69 Navy", 329, 272, 363, 284))
    val notes = listOf(
        l("BODY/", 329, 290, 349, 299), l("100% COTTON", 329, 299, 373, 309), l("POCKET LINING/", 329, 309, 382, 319), l("65% POLYESTER", 333, 319, 384, 328), l("35% COTTON", 333, 328, 372, 337),
        l("MADE IN CHINA", 407, 401, 450, 409), l("211-488787", 328, 409, 366, 418), l("6F059A", 425, 421, 450, 430), l("Bust 77-83cm", 387, 446, 434, 456), l("2000219651282", 342, 501, 432, 513),
    )
    val price = l("PHP2,490", 350, 525, 423, 543)
    val lines = name + notes + price
    const val NAME = "WOMEN ZIP UP SHORT JACKET DENIM 69 NAVY"

    fun photo(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.drawColor(Color.rgb(70, 90, 130))
        val p = Paint(); p.color = Color.rgb(238, 238, 236); c.drawRect(tag.l, tag.t, tag.r, tag.b, p)
        p.color = Color.rgb(30, 30, 30)
        // Ink like print: strokes with paper between them.
        for (l in lines) { var x = l.box.l; while (x < l.box.r) { c.drawRect(x, l.box.t + 1, x + 2, l.box.b - 1, p); x += 5 } }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LongTagTest {
    @After fun back() { Region.country = Countries.home }
    private val all = Box(0f, 0f, Garment.W.toFloat(), Garment.H.toFloat())

    /** [lines] of a [w]×[h] picture as they'd be read once it's turned [q] quarters clockwise. */
    private fun turned(lines: List<OcrLine>, w: Int, h: Int, q: Int) = lines.map { l ->
        fun at(x: Float, y: Float) = when (q) { 1 -> h - y to x; 2 -> w - x to h - y; 3 -> y to w - x; else -> x to y }
        val c = l.corners!!.chunked(2).flatMap { (x, y) -> at(x, y).toList() }
        val xs = c.filterIndexed { i, _ -> i % 2 == 0 }; val ys = c.filterIndexed { i, _ -> i % 2 == 1 }
        OcrLine(l.text, (ys.max() - ys.min()).toInt(), ys.min().toInt(), xs.min().toInt(), 0, xs.max().toInt(), c)
    }
    private fun Bitmap.turned(q: Int) = Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(90f * q) }, false)

    @Test fun aLongTagIsReadWhole() {
        val r = FrameReader({ Garment.lines }).read(Garment.photo(), all, null)
        assertEquals(249000L, r.reading.price?.cents); assertEquals(Garment.NAME, r.reading.name)
        val b = r.reading.shape!!.bounds
        listOf(b.l to Garment.tag.l, b.t to Garment.tag.t, b.r to Garment.tag.r, b.b to Garment.tag.b).forEach { (a, e) -> assertEquals(b.toString(), e, a, 8f) }
        assertNull(r.hint)
    }

    @Test fun aLongTagOnClothOfItsOwnColour() {
        // No edges to find: the print itself leads from the price to the name.
        val r = TagReader.read(Garment.lines, Garment.W, Garment.H, paperOf = { Color.WHITE })
        assertEquals(Garment.NAME, r.name); assertTrue(TagReader.inMiddle(r, Garment.W, Garment.H))
    }

    @Test fun aPackageAboveAShelfTagIsNotItsName() {
        fun l(t: String, x0: Int, y0: Int, x1: Int, y1: Int) = OcrLine(t, y1 - y0, y0, x0, 0, x1)
        val shelf = listOf(l("CHOCO CRUNCH", 250, 60, 560, 130), l("NET WT 330G", 330, 200, 460, 222), l("₱45.75", 360, 300, 450, 330), l("CORN SNACK 60G", 340, 270, 470, 288))
        assertEquals("CORN SNACK 60G", TagReader.read(shelf, 800, 400, paperOf = { Color.WHITE }).name)
    }

    @Test fun aWallOfTheTagsColourIsNoTag() {
        val w = 320; val h = 270; val px = IntArray(w * h) { Color.rgb(240, 240, 240) }
        for (y in 0 until h) for (x in 0 until 30) px[y * w + x] = Color.rgb(40, 40, 40)
        assertNull(TagShape.find(px, w, h, Box(150f, 200f, 180f, 207f)))
    }

    @Test fun tagsOnTheirSideOrUpsideDown() {
        for (q in 1..3) {
            val photo = Garment.photo().turned(q); val lines = turned(Garment.lines, Garment.W, Garment.H, q)
            val box = Box(0f, 0f, photo.width.toFloat(), photo.height.toFloat())
            val reader = FrameReader({ b -> if (b === photo) lines else Garment.lines })
            assertNull("$q", reader.read(photo, box, null).reading.price)
            val r = reader.read(photo, box, null)
            assertEquals(q, r.quarters); assertEquals("$q", 249000L, r.reading.price?.cents); assertEquals(Garment.NAME, r.reading.name)
            // The picture was turned the right way: the tag's paper is where its print is.
            val b = r.reading.shape!!.bounds
            assertEquals("$q $b", Garment.tag.t, b.t, 8f); assertEquals("$q $b", Garment.tag.b, b.b, 8f); assertEquals(Garment.W, r.upright.width)
            // And the box is drawn back over the tag as it is on screen.
            val f = onScreen(b.norm(r.upright.width, r.upright.height), r.turned, r.quarters, photo.width / 2f, photo.height / 2f, photo.width.toFloat(), photo.height.toFloat())
            val real = turned(listOf(OcrLine("", 388, 166, 316, 0, 470, listOf(316f, 166f, 470f, 166f, 470f, 554f, 316f, 554f))), Garment.W, Garment.H, q).single().box
            assertEquals("$q", real.cx, f.cx, 10f); assertEquals("$q", real.cy, f.cy, 10f); assertTrue("$q", (f.w > f.h) == (real.w > real.h))
        }
    }

    @Test fun anUpsideDownTagBesideItChangesNothing() {
        // The care label above, upside down, with more on it than the tag aimed at.
        val label = (0 until 6).map { i -> val y = 10f + i * 14; OcrLine("MACHINE WASH COLD", 10, y.toInt(), 600, 0, 780, listOf(780f, y + 10, 600f, y + 10, 600f, y, 780f, y)) }
        val reader = FrameReader({ Garment.name + Garment.price + label })
        repeat(3) { val r = reader.read(Garment.photo(), all, null); assertEquals(0, r.quarters); assertEquals(249000L, r.reading.price?.cents) }
    }

    @Test fun printUpTheSideIsNoPartOfTheTag() {
        val side = OcrLine("₱9,999", 200, 200, 460, 0, 470, listOf(460f, 400f, 460f, 200f, 470f, 200f, 470f, 400f))
        assertEquals(249000L, FrameReader({ Garment.lines + side }).read(Garment.photo(), all, null).reading.price?.cents)
    }

    @Test fun smallPrintIsReadAgainEnlarged() {
        val photo = Garment.photo(); var looks = 0
        val reader = FrameReader({ b ->
            if (b.width == Garment.W && b.height == Garment.H) listOf(Garment.price) else {
                looks++
                // The tag alone, enlarged: where its lines are is known from its size.
                val k = b.height / Garment.tag.h; fun s(v: Float, o: Float) = ((v - o) * k)
                Garment.lines.map { l -> val x = l.box; OcrLine(l.text, (x.h * k).toInt(), s(x.t, Garment.tag.t).toInt(), s(x.l, Garment.tag.l).toInt(), 0, s(x.r, Garment.tag.l).toInt()) }
            }
        })
        repeat(4) {
            val r = reader.read(photo, all, null).reading
            assertEquals(Garment.NAME, r.name); assertEquals(249000L, r.price?.cents)
            assertEquals(215f, r.nameBox!!.t, 12f); assertEquals(330f, r.nameBox!!.l, 12f)
        }
        assertEquals("looked once, then remembered", 1, looks)
        reader.forget(); reader.read(photo, all, null); assertEquals(2, looks)
    }

    @Test fun aNameThatCantBeReadIsNotTriedForever() {
        var looks = 0
        val reader = FrameReader({ b -> if (b.width == Garment.W) listOf(Garment.price) else emptyList<OcrLine>().also { looks++ } })
        repeat(6) { assertEquals(249000L, reader.read(Garment.photo(), all, null).reading.price?.cents) }
        assertEquals(2, looks)
    }

    @Test fun whatClothesTagsPrintBesidesTheName() {
        listOf("BODY/", "100% COTTON", "POCKET LINING/", "65% POLYESTER", "35% COTTON", "Bust 77-83cm", "WAIST 73-76CM", "SIZE M", "Size: 38", "98% COTTON 2% ELASTANE", "SHELL: ").forEach { assertTrue(it, TagText.isGarmentNote(it)); assertFalse(it, TagText.isNameLike(it)) }
        listOf("100% COTTON TOWEL", "HIP FLASK 200ML", "SHORT JACKET", "COTTON BUDS 200S", "SILK SHAMPOO", "SIZE 4 DIAPERS", "BODY LOTION", "WAIST BAG", "LEATHER POLISH", "SOLE FILLET").forEach { assertFalse(it, TagText.isGarmentNote(it)) }
    }

    @Test fun theBarcodeOfALongTagIsOnIt() {
        val t = Tracked(priceBox = Box(0.42f, 0.75f, 0.51f, 0.77f), shape = Quad.of(Box(0.38f, 0.24f, 0.57f, 0.79f)))
        assertTrue(t.reach!!.let { 0.47f in it.l..it.r && 0.68f in it.t..it.b && 0.3f in it.t..it.b })
        assertFalse(0.8f in t.reach!!.l..t.reach!!.r); assertNull(Tracked().reach)
    }

    @Test fun aShopsOwnNumberIsNotAWeighedSticker() {
        fun scan(cents: Long, code: String, alt: Long? = null, perKilo: Boolean = false) = Scan("SHORT JACKET", cents, null, FoundBarcode(code, BarcodeKinds.EAN_13), null, perKilo = perKilo, alt = alt)
        // Clothes numbered from 2: the whole number is the product, and there's no price in it.
        assertNull(scan(249000, "2000219651282").weighed); assertEquals("2000219651282", scan(249000, "2000219651282").key)
        assertNotEquals(scan(249000, "2000219651282").key, scan(149000, "2000219333331").key)
        // Meat for ₱194.56, read right, with one digit wrong, without its point, or by the kilo.
        assertEquals("W2001234", scan(19456, "2001234194563").key); assertEquals(19456L, scan(19466, "2001234194563").weighed!!.priceCents)
        assertEquals("W2001234", scan(1945600, "2001234194563").key); assertEquals("W2001234", scan(999, "2001234194563", alt = 19456).key)
        assertEquals("W2001234", scan(38000, "2001234194563", perKilo = true).key)
    }
}
