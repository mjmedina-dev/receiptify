package com.receiptify.app

import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Trip
import com.receiptify.app.data.kilos
import com.receiptify.app.data.parseGrams
import com.receiptify.app.data.parseCents
import com.receiptify.app.data.promoDiscount
import com.receiptify.app.scan.Box
import com.receiptify.app.scan.FrameReading
import com.receiptify.app.scan.OcrLine
import com.receiptify.app.scan.PriceHit
import com.receiptify.app.scan.PriceInk
import com.receiptify.app.scan.PriceKind
import com.receiptify.app.scan.ReadingTracker
import com.receiptify.app.scan.Scan
import com.receiptify.app.scan.TagReader
import com.receiptify.app.scan.TagShape
import com.receiptify.app.scan.TagText
import com.receiptify.app.scan.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads [lines] as one 700×400 camera frame, aimed at its middle unless told otherwise. */
private fun read(vararg lines: OcrLine, aimX: Float = 350f, aimY: Float = 200f) = TagReader.read(lines.toList(), 700, 400, aimX, aimY)

class PromoTest {
    @Test fun buyOneTakeOne() {
        assertEquals(0L, promoDiscount(1650, 1, Promo.BuyTake(1, 1)))
        assertEquals(1650L, promoDiscount(1650, 2, Promo.BuyTake(1, 1)))
        assertEquals(1650L, promoDiscount(1650, 3, Promo.BuyTake(1, 1)))
        assertEquals(1000L, promoDiscount(1000, 3, Promo.BuyTake(2, 1)))
    }

    @Test fun percentBundleAndAmount() {
        assertEquals(2500L, promoDiscount(10000, 1, Promo.PercentOff(25)))
        // 3 for ₱99 at ₱35 each: 4 pieces = one set (99) + one at 35
        assertEquals(600L, promoDiscount(3500, 4, Promo.Bundle(3, 9900)))
        assertEquals(2000L, promoDiscount(5000, 2, Promo.AmountOff(1000)))
    }

    @Test fun cents() {
        assertEquals(4575L, parseCents("45.75"))
        assertEquals(129900L, parseCents("1,299"))
        assertEquals(null, parseCents("abc"))
    }

    @Test fun promoForms() {
        val price = OcrLine("P50.00", 60, 120, 300)
        assertEquals(Promo.PercentOff(25), read(OcrLine("25% OFF", 30, 60, 300), price).promo)
        assertEquals(Promo.BuyTake(1, 1), read(OcrLine("B1T1", 30, 60, 300), price).promo)
        assertEquals(Promo.Bundle(3, 9900), read(OcrLine("3 FOR ₱99", 30, 60, 300), price).promo)
    }
}

class TagReaderTest {
    @Test fun typicalShelfTag() {
        val r = read(
            OcrLine("LUCKY ME PANCIT CANTON", 30, 10, 10),
            OcrLine("CHILIMANSI 60G", 26, 45, 10),
            OcrLine("₱16.50", 90, 90, 10),
            OcrLine("BUY 1 TAKE 1", 28, 200, 10),
            OcrLine("4800016644290", 18, 240, 10),
            OcrLine("12.25.2026", 14, 260, 10),
        )
        assertEquals(1650L, r.price!!.cents)
        assertEquals("LUCKY ME PANCIT CANTON CHILIMANSI 60G", r.name)
        assertEquals(Promo.BuyTake(1, 1), r.promo)
    }

    @Test fun raisedCentavos() {
        val r = read(
            OcrLine("LM PCNTN CHLMNSI 60G", 24, 10, 10, right = 300),
            OcrLine("45", 120, 60, 40, right = 140),
            OcrLine("75", 50, 62, 145, right = 190),
        )
        assertEquals(4575L, r.price!!.cents)
        assertEquals("LM PCNTN CHLMNSI 60G", r.name)
    }

    @Test fun pesoSignForms() {
        assertEquals(18900L, read(OcrLine("P189.00", 80, 160, 250)).price!!.cents)
        assertEquals(4575L, read(OcrLine("Php 45.75", 80, 160, 250)).price!!.cents)
        assertEquals(4500L, read(OcrLine("₱45", 80, 160, 250)).price!!.cents)
    }

    @Test fun skipsSkuAndDateLines() {
        val r = read(
            OcrLine("SKU 10023456", 30, 0, 0),
            OcrLine("12/20/26", 30, 40, 0),
            OcrLine("DM FRESH MILK 1L", 30, 80, 0),
            OcrLine("P 125.00", 60, 120, 0),
        )
        assertEquals(12500L, r.price!!.cents)
        assertEquals("DM FRESH MILK 1L", r.name)
    }

    @Test fun leavesOutOriginLines() {
        val r = read(
            OcrLine("SWT MANGO RIPE", 30, 10, 40),
            OcrLine("PRODUCT OF PHILIPPINES", 28, 45, 40),
            OcrLine("P120.00", 60, 85, 40),
        )
        assertEquals("SWT MANGO RIPE", r.name)
    }

    @Test fun nameOnTheSameLineAsThePrice() {
        val r = read(OcrLine("CRN CHPS BBQ 100G   55.00", 30, 180, 50))
        assertEquals(5500L, r.price!!.cents)
        assertEquals("CRN CHPS BBQ 100G", r.name)
    }

    @Test fun unitPriceIsNotThePrice() {
        val r = read(
            OcrLine("CRN CHPS BBQ 100G", 14, 100, 100, right = 260),
            OcrLine("55.00", 40, 120, 300, right = 400),
            OcrLine("P0.55/G", 10, 165, 100, right = 150),
        )
        assertEquals(5500L, r.price!!.cents)
    }

    @Test fun nowPriceBeatsRegularPrice() {
        val r = read(
            OcrLine("PORK LUNCHN MEAT 340G", 16, 95, 50),
            OcrLine("REG P110.00", 20, 120, 50),
            OcrLine("NOW P98.00", 44, 145, 50),
        )
        assertEquals(9800L, r.price!!.cents)
        assertEquals("PORK LUNCHN MEAT 340G", r.name)
    }

    @Test fun savingsIsNotThePrice() {
        val r = read(
            OcrLine("DRIED MNGO 100G", 16, 100, 100),
            OcrLine("89.00", 40, 125, 300),
            OcrLine("SAVE 10.00", 24, 175, 300),
        )
        assertEquals(8900L, r.price!!.cents)
        assertEquals("DRIED MNGO 100G", r.name)
    }

    @Test fun fruitSignWithOnlyAPerKiloPrice() {
        val r = read(
            OcrLine("BANANA LAKATAN", 36, 60, 40),
            OcrLine("P89.75/KG", 60, 110, 40),
        )
        assertEquals(8975L, r.price!!.cents)
        assertEquals("BANANA LAKATAN", r.name)
    }

    @Test fun perPiecePriceWins() {
        val r = read(
            OcrLine("Itlog (Large)", 24, 0, 0),
            OcrLine("P9.50 / pc", 48, 30, 0),
            OcrLine("P270 isang tray", 24, 90, 0),
        )
        assertEquals(950L, r.price!!.cents)
        assertEquals("ITLOG (LARGE)", r.name)
    }

    @Test fun twoLabelsSideBySideEachKeepTheirName() {
        // Small name on top, big price bottom-right; the next label starts 120px to the right.
        val lines = arrayOf(
            OcrLine("CRN CHPS BBQ 100G", 14, 100, 100, right = 260),
            OcrLine("55.00", 40, 135, 300, right = 400),
            OcrLine("4800194100133", 8, 178, 100, right = 180),
            OcrLine("PRWN CRKR SPCY 90G", 14, 100, 520, right = 690),
            OcrLine("35.75", 40, 135, 720, right = 820),
        )
        val left = read(*lines, aimX = 340f, aimY = 150f)
        assertEquals(5500L, left.price!!.cents)
        assertEquals("CRN CHPS BBQ 100G", left.name)
        val right = read(*lines, aimX = 700f, aimY = 150f)
        assertEquals(3575L, right.price!!.cents)
        assertEquals("PRWN CRKR SPCY 90G", right.name)
    }

    @Test fun twoShelfRowsDontShareNames() {
        val r = read(
            OcrLine("UPPER ROW ITEM", 14, 0, 100, right = 260),
            OcrLine("12.00", 40, 30, 300, right = 400),
            OcrLine("LOWER ROW ITEM", 14, 110, 100, right = 260),
            OcrLine("24.00", 40, 140, 300, right = 400),
            aimX = 350f, aimY = 170f,
        )
        assertEquals(2400L, r.price!!.cents)
        assertEquals("LOWER ROW ITEM", r.name)
    }

    @Test fun nameToTheRightOfABigPrice() {
        val r = read(
            OcrLine("₱27.50", 70, 160, 60, right = 260),
            OcrLine("TISSUE 2PLY", 24, 165, 290, right = 450),
            OcrLine("4 ROLLS", 18, 195, 290, right = 400),
        )
        assertEquals(2750L, r.price!!.cents)
        assertEquals("TISSUE 2PLY 4 ROLLS", r.name)
    }

    @Test fun nothingWithoutAPrice() {
        assertEquals(null, read(OcrLine("JUST SOME WORDS", 30, 100, 100)).price)
    }
}

class TrackerTest {
    private fun frame(cents: Long, name: String?) = FrameReading(
        price = PriceHit(cents, Box(300f, 135f, 400f, 175f), 40f, PriceKind.MAIN, OcrLine("x", 40, 135, 300)),
        name = name, nameBox = Box(100f, 100f, 260f, 114f),
    )

    @Test fun locksOnceFramesAgreeAndIgnoresAStrayFrame() {
        val t = ReadingTracker(windowMs = 1400, needed = 3)
        assertFalse(t.update(frame(5500, "CRN CHPS BBQ"), 700, 400, 0).locked)
        assertFalse(t.update(frame(5500, "CRN CHP5 BBQ"), 700, 400, 150).locked)
        assertTrue(t.update(frame(5500, "CRN CHPS BBQ"), 700, 400, 300).locked)
        val after = t.update(frame(3575, "PRWN CRKR"), 700, 400, 450)
        assertEquals(5500L, after.cents)
        assertEquals("CRN CHPS BBQ", after.name)
    }

    @Test fun movesOnToTheNextTag() {
        val t = ReadingTracker(windowMs = 1400, needed = 3)
        listOf(0L, 150, 300).forEach { t.update(frame(5500, "A TAG"), 700, 400, it) }
        val next = listOf(1500L, 1650, 1800).map { t.update(frame(3575, "B TAG"), 700, 400, it) }.last()
        assertEquals(3575L, next.cents)
        assertTrue(next.locked)
    }

    @Test fun sameTagGivesSameKeyDespiteMisreads() {
        assertEquals(Scan("CRN CHPS BBQ 100G", 5500, null, null, null).tagKey, Scan("CRN CHP5 BBQ 1OOG", 5500, null, null, null).tagKey)
    }

    @Test fun weighedSticker() {
        val w = com.receiptify.app.scan.BarcodeKinds.weighed("2001234194563")!!
        assertEquals(19456L, w.priceCents)
        assertEquals("W2001234", w.itemKey)
        assertEquals(null, com.receiptify.app.scan.BarcodeKinds.weighed("4801234567897"))
    }
}

class TagShapeTest {
    private val w = 560; private val h = 220
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun image(bg: Int) = IntArray(w * h) { bg }
    private fun IntArray.rect(l: Int, t: Int, r: Int, b: Int, c: Int) { for (y in t until b) for (x in l until r) this[y * w + x] = c }
    /** Text-like ink: dark stripes on the paper. */
    private fun IntArray.text(l: Int, t: Int, r: Int, b: Int) { for (y in t until b) for (x in l until r) if ((x / 3) % 2 == 0) this[y * w + x] = rgb(25, 25, 25) }
    private fun near(a: Float, b: Int) = kotlin.math.abs(a - b) <= 3

    @Test fun whiteLabelOnGrey() {
        val px = image(rgb(200, 200, 205))
        px.rect(40, 30, 260, 130, rgb(250, 250, 250))
        px.text(60, 40, 200, 52)
        px.text(170, 80, 250, 120)
        val q = TagShape.find(px, w, h, Box(170f, 80f, 250f, 120f))!!
        assertTrue(q.toString(), near(q.tlx, 40) && near(q.tly, 30) && near(q.brx, 260) && near(q.bry, 130))
    }

    @Test fun stopsAtTheGapToTheNextLabel() {
        val px = image(rgb(60, 62, 66))
        px.rect(40, 30, 260, 130, rgb(250, 250, 250))
        px.rect(275, 30, 495, 130, rgb(250, 250, 250))
        px.text(170, 80, 250, 120)
        val q = TagShape.find(px, w, h, Box(170f, 80f, 250f, 120f))!!
        assertTrue(q.toString(), near(q.trx, 260) && near(q.brx, 260))
    }

    @Test fun yellowTagOnADarkShelf() {
        val px = image(rgb(58, 61, 66))
        px.rect(60, 40, 300, 160, rgb(255, 225, 0))
        px.text(80, 110, 280, 150)
        val q = TagShape.find(px, w, h, Box(80f, 110f, 280f, 150f))!!
        assertTrue(q.toString(), near(q.tlx, 60) && near(q.tly, 40) && near(q.brx, 300) && near(q.bry, 160))
    }

    @Test fun noEdgeMeansNoShape() {
        val px = image(rgb(250, 250, 250))
        px.text(170, 80, 250, 120)
        assertEquals(null, TagShape.find(px, w, h, Box(170f, 80f, 250f, 120f)))
    }

    @Test fun tiltedTagGetsTiltedCorners() {
        val px = image(rgb(200, 160, 110))
        // A 220×100 label turned 7°, around (200, 110).
        val a = Math.toRadians(7.0); val c = kotlin.math.cos(a); val s = kotlin.math.sin(a)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - 200.0; val dy = y - 110.0
            val u = dx * c + dy * s; val v = -dx * s + dy * c
            if (kotlin.math.abs(u) <= 110 && kotlin.math.abs(v) <= 50) px[y * w + x] = rgb(250, 250, 250)
        }
        px.text(190, 100, 260, 130)
        val q = TagShape.find(px, w, h, Box(190f, 100f, 260f, 130f))!!
        // Turned clockwise: the top-right corner sits lower than the top-left one.
        assertTrue(q.toString(), q.try_ - q.tly > 15)
    }

    @Test fun headingAboveTheTagIsNotItsName() {
        val lines = listOf(
            OcrLine("STRIP C YELLOW PROMO LABELS", 30, 0, 20, right = 420),
            OcrLine("LNCHN MEAT 340G", 16, 60, 40, right = 260),
            OcrLine("REG P189.00", 14, 85, 40, right = 160),
            OcrLine("NOW ₱159.00", 44, 105, 40, right = 400),
        )
        val r = TagReader.read(lines, 700, 400, aimX = 220f, aimY = 130f, shapeOf = { _, _ -> Quad.of(Box(25f, 50f, 460f, 170f)) })
        assertEquals(15900L, r.price!!.cents)
        assertEquals("LNCHN MEAT 340G", r.name)
    }
}

class MiddleTest {
    private val lines = listOf(
        OcrLine("CRN CHPS BBQ 100G", 26, 140, 230, right = 470),
        OcrLine("₱55.00", 60, 175, 300, right = 460),
    )

    @Test fun tagUnderTheBoxCounts() {
        val r = TagReader.read(lines, 700, 400)
        assertTrue(TagReader.inMiddle(r, 700, 400))
    }

    @Test fun tagOffToTheSideDoesNot() {
        // The same tag far to the right: the box in the middle isn't on it.
        val moved = lines.map { it.copy(left = it.left + 330, right = it.right + 330) }
        val r = TagReader.read(moved, 700, 400)
        assertEquals(5500L, r.price!!.cents)
        assertFalse(TagReader.inMiddle(r, 700, 400))
    }

    @Test fun edgesFoundDecideIt() {
        val r = TagReader.read(lines, 700, 400, shapeOf = { _, _ -> Quad.of(Box(200f, 120f, 500f, 260f)) })
        assertTrue(TagReader.inMiddle(r, 700, 400))
        assertFalse(TagReader.inMiddle(FrameReading(), 700, 400))
    }
}

class RaisedCentsTest {
    @Test fun unitPriceCatchesCentavosRunTogether() {
        val r = TagReader.read(
            listOf(
                OcrLine("CRN CHPS BBQ", 26, 20, 20, right = 260),
                OcrLine("100G", 26, 50, 20, right = 90),
                OcrLine("₱5500", 70, 85, 300, right = 470),
                OcrLine("SKU 10045821 ₱0.55/G 12/20/26", 12, 190, 20, right = 470),
            ), 700, 400,
        )
        assertEquals(5500L, r.price!!.cents)
        assertEquals("CRN CHPS BBQ 100G", r.name)
    }

    @Test fun pricePrintedWithAPointIsTrusted() {
        assertEquals(5500L, TagText.checkedByUnitPrice(5500, "₱55.00", 30, "₱0.30/G", "CRN CHPS 100G"))
        assertEquals(4475L, TagText.checkedByUnitPrice(447500, "₱4475", 30, "₱0.30/G", "CRND BF 150G"))
        assertEquals(14000L, TagText.checkedByUnitPrice(14000, "P140", 14000, "PER KILO", "SIBUYAS 1KG"))
    }

    @Test fun packSizes() {
        assertEquals(405.0, TagText.sizeOf("BATH SOAP 3X135G")!!, 0.01)
        assertEquals(1000.0, TagText.sizeOf("LNDRY PWDR 1KG")!!, 0.01)
        assertTrue(TagText.isSize("100G"))
        assertTrue(TagText.isSize("12ML X6"))
        assertFalse(TagText.isSize("1299"))
    }
}

class TotalsTest {
    private fun item(id: Long, barcode: String?, unit: Long, promo: Promo = Promo.None, grams: Int? = null) =
        CartItem(id, barcode, "TAG", "DSHWSHNG LQD LMN", unit, 1, promo, null, grams)

    @Test fun repeatScansShareALineSoBuyOneTakeOneCounts() {
        val b1t1 = Promo.BuyTake(1, 1)
        val (once, first) = Trip().adding(item(1, "TAG:DSHWSHNGLQDLMN", 4500, b1t1))
        val (twice, second) = once.adding(item(2, "TAG:DSHWSHNGLQDLMN", 4500, b1t1))
        assertEquals(first, second)
        assertEquals(1, twice.items.size)
        assertEquals(2, twice.items[0].qty)
        assertEquals(4500L, twice.totalCents)
    }

    @Test fun aDifferentPriceOrWeightIsItsOwnLine() {
        val (a, _) = Trip().adding(item(1, "TAG:X", 4500))
        val (b, _) = a.adding(item(2, "TAG:X", 4750))
        assertEquals(2, b.items.size)
        val (c, _) = b.adding(item(3, "TAG:B", 9500, grams = 500))
        val (d, _) = c.adding(item(4, "TAG:B", 9500, grams = 1000))
        assertEquals(4, d.items.size)
        val (e, _) = Trip().adding(item(5, null, 4500)).first.adding(item(6, null, 4500))
        assertEquals(2, e.items.size)
    }

    @Test fun pricedByTheKilo() {
        val banana = item(1, "TAG:BANANA", 9500, grams = 1500)
        assertEquals(14250L, banana.netCents)
        assertEquals(28500L, banana.copy(qty = 2).netCents)
        assertEquals("1.5", kilos(1500))
        assertEquals("0.25", kilos(250))
        assertEquals("1", kilos(1000))
        assertEquals(750, parseGrams("0.75"))
        assertEquals(1250, parseGrams("1,25"))
    }

    @Test fun percentAlreadyInThePriceIsNotTakenOffAgain() {
        val tag = listOf(
            OcrLine("LESS 20%", 16, 40, 200, right = 400),
            OcrLine("LNDRY PWDR FLRL", 24, 70, 200, right = 420),
            OcrLine("1KG", 24, 98, 200, right = 250),
            OcrLine("₱165.00", 60, 170, 300, right = 480),
        )
        // No old price: it can't be told, so the promo stays (the snapshot asks).
        assertEquals(Promo.PercentOff(20), TagReader.read(tag, 700, 400).promo)
        // "REG ₱206.25" less 20% is ₱165.00: already in the price.
        val withReg = tag + OcrLine("REG ₱206.25", 14, 150, 380, right = 470)
        val r = TagReader.read(withReg, 700, 400)
        assertEquals(16500L, r.price!!.cents)
        assertEquals(null, r.promo)
        assertEquals("LNDRY PWDR FLRL 1KG", r.name)
    }

    @Test fun perKiloTags() {
        val banana = TagReader.read(listOf(
            OcrLine("BANANA LAKATAN", 30, 40, 230, right = 470),
            OcrLine("PER KILO", 14, 90, 300, right = 400),
            OcrLine("₱95.00", 70, 110, 260, right = 440),
        ), 700, 400)
        assertEquals(9500L, banana.price!!.cents)
        assertTrue(banana.perKilo)

        val onion = TagReader.read(listOf(OcrLine("SIBUYAS PULA", 40, 60, 200, right = 500), OcrLine("P140 / KG", 60, 130, 200, right = 500)), 700, 400)
        assertEquals(14000L, onion.price!!.cents)
        assertTrue(onion.perKilo)

        // A sack of rice with a unit price per kilo is still bought by the piece.
        val rice = TagReader.read(listOf(
            OcrLine("RICE PRMIUM DNRDO", 16, 60, 200, right = 420),
            OcrLine("25KG", 16, 80, 200, right = 240),
            OcrLine("₱1,299.00", 50, 120, 330, right = 520),
            OcrLine("₱51.96/KG", 12, 190, 200, right = 300),
        ), 700, 400)
        assertEquals(129900L, rice.price!!.cents)
        assertFalse(rice.perKilo)
    }
}


/** Small centavos told apart by the ink alone, whatever the text recogniser made of it. */
class PriceInkTest {
    private val W = 220
    private val H = 80
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    /** A white image with black blocks, standing in for printed digits: (left, top, right, bottom). */
    private fun ink(vararg marks: IntArray): IntArray {
        val px = IntArray(W * H) { white }
        for ((l, t, r, b) in marks.map { it.toList() }) for (y in t until b) for (x in l until r) px[y * W + x] = black
        return px
    }
    private fun m(l: Int, t: Int, r: Int, b: Int) = intArrayOf(l, t, r, b)
    private fun split(px: IntArray, end: Int = W) = PriceInk.split(px, W, H, end)
    private val big = arrayOf(m(10, 10, 42, 70), m(48, 10, 80, 70))

    @Test fun smallHighZerosAreCentavos() {
        val s = split(ink(*big, m(86, 10, 102, 40), m(106, 10, 122, 40)))!!
        assertTrue(s.hasSmall)
        assertEquals(80, s.bigEnd)
        assertEquals(86 to 122, s.smallStart to s.smallEnd)
    }

    /** "₱48.₅₀": this is what read ₱48.50 as ₱4,850. */
    @Test fun smallDigitsOnTheBaselineAreCentavosToo() {
        val s = split(ink(*big, m(86, 40, 102, 70), m(106, 40, 122, 70)))!!
        assertTrue(s.hasSmall)
        assertEquals(80, s.bigEnd)
    }

    /** The peso sign running into the first digit: this is what read ₱95.00 as ₱9.50. */
    @Test fun touchingBigDigitsMakeNoDifference() {
        val s = split(ink(m(10, 10, 80, 70), m(86, 10, 102, 40), m(106, 10, 122, 40)))!!
        assertTrue(s.hasSmall)
        assertEquals(80, s.bigEnd)
    }

    @Test fun centavosThatWereNotReadAreStillSeen() {
        assertTrue(split(ink(*big, m(96, 10, 112, 40), m(116, 10, 132, 40)), end = 82)!!.hasSmall)
    }

    @Test fun fullSizeDigitsAreNot() {
        assertFalse(split(ink(*big, m(86, 10, 118, 70), m(124, 10, 156, 70)))!!.hasSmall)
    }

    @Test fun lightPrintOnADarkTagToo() {
        val px = ink(*big, m(86, 10, 102, 40), m(106, 10, 122, 40)).map { if (it == white) 0xFF202020.toInt() else white }.toIntArray()
        assertTrue(split(px)!!.hasSmall)
    }

    @Test fun blankIsUnsure() { assertEquals(null, split(IntArray(W * H) { white })) }
}

class InsideTheBoxTest {
    private val box = Box(40f, 40f, 960f, 660f)

    @Test fun textOverTheEdgeIsLeftOutAndSaysSo() {
        val lines = listOf(
            OcrLine("CRN CHPS BBQ 100G", 30, 100, 200, right = 600),
            OcrLine("₱55.00", 80, 200, 300, right = 600),
            OcrLine("NEXT TAG NAME", 30, 100, 900, right = 1100),
        )
        val r = TagReader.inside(lines, box)
        assertEquals(2, r.lines.size)
        assertTrue(r.cut)
    }

    @Test fun textWhollyOutsideIsNotACut() {
        val r = TagReader.inside(listOf(OcrLine("₱55.00", 80, 200, 300, right = 600), OcrLine("FAR AWAY", 20, 5, 0, right = 30)), box)
        assertEquals(1, r.lines.size)
        assertFalse(r.cut)
    }

    @Test fun bannerOutsideTheLabelColourStillGivesThePromo() {
        // The blue "LESS 20%" strip sits above the yellow body the colour edges found.
        val lines = listOf(
            OcrLine("LESS 20%", 24, 50, 300, right = 460),
            OcrLine("LNDRY PWDR FLRL", 30, 100, 100, right = 500),
            OcrLine("1KG", 26, 135, 100, right = 160),
            OcrLine("₱165.00", 80, 180, 420, right = 700),
        )
        val body = Quad(90f, 90f, 720f, 90f, 720f, 300f, 90f, 300f)
        val r = TagReader.read(lines, 800, 400, shapeOf = { _, _ -> body })
        assertEquals(16500L, r.price!!.cents)
        assertEquals(Promo.PercentOff(20), r.promo)
        assertEquals("LNDRY PWDR FLRL 1KG", r.name)
    }

    @Test fun morePromoForms() {
        assertEquals(Promo.Bundle(2, 10000), TagText.promo("2/₱100"))
        assertEquals(null, TagText.promo("BEST BEFORE 12/31/26"))
        assertEquals(Promo.BuyTake(1, 1), TagText.promo("1+1 PROMO"))
        assertEquals(Promo.PercentOff(20), TagText.promo("-20%"))
        assertEquals(Promo.PercentOff(15), TagText.promo("DISCOUNT 15%"))
    }

    @Test fun aBigBareNumberIsThePrice() {
        val r = TagReader.read(listOf(OcrLine("BANANA LAKATAN", 30, 40, 100, right = 500), OcrLine("95", 120, 100, 150, right = 300)), 800, 400)
        assertEquals(9500L, r.price!!.cents)
        assertEquals("BANANA LAKATAN", r.name)
        // A misread peso sign: "F140".
        assertEquals(14000L, TagReader.read(listOf(OcrLine("SIBUYAS PULA", 30, 40, 100, right = 500), OcrLine("F140", 110, 100, 150, right = 400)), 800, 400).price!!.cents)
    }

    @Test fun twoTagsInTheBoxIsCrowded() {
        val r = TagReader.read(listOf(
            OcrLine("SOAP BAR", 30, 100, 50, right = 250), OcrLine("₱45.00", 70, 150, 50, right = 250),
            OcrLine("SHAMPOO", 30, 100, 550, right = 750), OcrLine("₱89.00", 70, 150, 550, right = 750),
        ), 800, 400)
        assertTrue(r.crowded)
        assertFalse(TagReader.read(listOf(OcrLine("SOAP BAR", 30, 100, 50, right = 250), OcrLine("₱45.00", 70, 150, 50, right = 250)), 800, 400).crowded)
    }
}

class MergedCentavosTest {
    private fun hit(text: String, cents: Long) = PriceHit(cents, Box(0f, 0f, 100f, 40f), 1f, PriceKind.MAIN, OcrLine(text, 40, 0, 0, 0, 100))

    @Test fun lookAlikeLettersBecomeLatin() {
        assertEquals("BANANA LAKATAN", TagText.clean("ΒANANA LAKATAN"))
        assertEquals("BANANA", TagText.clean("Вanana"))
    }
}

/** Centavos or thousands: every clue weighed, the doubtful kept as a choice. */
class PriceDecisionTest {
    private fun lines(vararg l: OcrLine) = TagText.priceHits(l.toList())

    /** Everything the camera really returned for the tags that went wrong. */
    @Test fun bigAndSmallPrintReadApart() {
        assertEquals(9500L, TagText.compose("9500", "₱95", "00", true))
        assertEquals(9500L, TagText.compose("950", "P95", "00", true))
        assertEquals(22000L, TagText.compose("2200", "P220", ".00", true))
        assertEquals(17500L, TagText.compose("1750", "₱175", "OO", true))
        assertEquals(4850L, TagText.compose("4850", "P48", ".50", true))
        assertEquals(3575L, TagText.compose("35", "₱35", "75", true))
        assertEquals(129900L, TagText.compose("129900", "₱1,299", "00", true))
        // One small zero missed, but there's room for two.
        assertEquals(18900L, TagText.compose("1890", "P189", "0", true))
    }

    @Test fun whatDoesNotAddUpIsNoPrice() {
        assertEquals(null, TagText.compose("9500", "P38", "", true))
        assertEquals(null, TagText.compose("4850", "P7", "12", true))
    }

    @Test fun unsureKeepsAChoice() {
        assertEquals(5500L to 550_000L, TagText.unsure(550_000))
        assertEquals(95_000L to 9500L, TagText.unsure(95_000))
        assertEquals(4500L to null, TagText.unsure(4500))
    }

    @Test fun aMissedSecondZero() {
        assertEquals(11200L, lines(OcrLine("P112.0", 60, 0, 0)).single().cents)
        assertEquals(1250L, lines(OcrLine("P12 50", 60, 0, 0)).single().cents)
    }

    /** SM's shelf barcode: product code, then the price in centavos. */
    @Test fun shelfBarcodeCarriesThePrice() {
        val w = com.receiptify.app.scan.BarcodeKinds.shelf("0480222204073600007350")!!
        assertEquals(7350L, w.priceCents)
        assertEquals("4802222040736", com.receiptify.app.scan.BarcodeKinds.key("0480222204073600007350", null))
        assertEquals(7350L, TagText.byShelfCode(7300, listOf("0480222204073600007350")))
        assertEquals(7350L, TagText.byShelfCode(735_000, listOf("0480222204073600007350")))
        assertEquals(null, TagText.byShelfCode(12_000, listOf("0480222204073600007350")))
    }

    @Test fun fieldNamesAreNotTheProduct() {
        listOf("UNTT PRICE", "USE EY", "TOTAL PRCE", "MEGAMALL", "VAT INCL.", "IPC", "FRESH PRODUCE", "PRIE").forEach { assertTrue(it, TagText.isLabel(it)) }
        listOf("RICE PRMIUM", "SPRITE", "SM BONUS", "HAM SLCD SWT", "TUNA FLKS").forEach { assertFalse(it, TagText.isLabel(it)) }
    }

    @Test fun lastTimeSettlesIt() {
        assertEquals(9500L, TagText.byLastTime(95_000, 9500, 9800))
        assertEquals(null, TagText.byLastTime(95_000, 9500, 40_000))
    }

    @Test fun thousandsWrittenOtherWays() {
        assertEquals(129_900L, lines(OcrLine("₱1.299.00", 60, 0, 0)).single().cents)
        assertEquals(129_900L, lines(OcrLine("₱1 299.00", 60, 0, 0)).single().cents)
        assertEquals(129_900L, lines(OcrLine("₱1,299.00", 60, 0, 0)).single().cents)
    }
}

/** The ways tags around the world print a price, as the camera returned them. */
class WorldTagTest {
    private fun hits(vararg t: String) = TagText.priceHits(t.mapIndexed { i, x -> OcrLine(x, 60, i * 100, 0) })
    private fun cents(t: String) = hits(t).single { it.kind == PriceKind.MAIN }.cents

    @Test fun pricesAsPrintedElsewhere() {
        mapOf(
            "8,95 €" to 895L, "2€45" to 245L, "2.–" to 200L, "2.-" to 200L, "1.299,00 €" to 129900L, "£3.90" to 390L, "89p" to 89L, "\$11" to 1100L,
            "R$ 29,90" to 2990L, "R17.99" to 1799L, "RM 5.60" to 560L, "¥1,280" to 128000L, "\$1.290" to 129000L, "Rp 3.100" to 310000L, "36.500đ" to 3650000L,
        ).forEach { (text, want) -> assertEquals(text, want, cents(text)) }
    }

    @Test fun philippinePricesAreUnchanged() {
        mapOf("₱45.75" to 4575L, "P1,299.00" to 129900L, "₱45" to 4500L, "₱1,299" to 129900L).forEach { (text, want) -> assertEquals(text, want, cents(text)) }
    }

    @Test fun notThePrice() {
        listOf("1 kg = 3,58 €", "Prix au kg : 6,62 €", "\$42.93 x KG", "€ 1,99 al kg", "3,99 zł/l", "\$1.50 per 100g").forEach { assertEquals(it, PriceKind.UNIT, TagText.kindOf(it)) }
        listOf("Antes \$32.50", "MRP ₹30.00", "UVP 1.19", "WAS \$6.00").forEach { assertEquals(it, PriceKind.OLD, TagText.kindOf(it)) }
        assertEquals(PriceKind.SAVINGS, TagText.kindOf("zzgl. Pfand 0.15"))
        assertEquals(PriceKind.MAIN, TagText.kindOf("TIM TAM ORIGINAL"))
    }

    @Test fun eurosAndCentsReadAsTwoLines() {
        val h = TagText.priceHits(listOf(OcrLine("1,", 147, 196, 629, right = 715), OcrLine("79", 62, 202, 710, right = 799)))
        assertEquals(179L, h.single().cents)
    }

    @Test fun glareOverThePriceIsNoPrice() {
        val h = TagText.bareNumber(listOf(OcrLine("MILO", 26, 138, 96), OcrLine("\$", 115, 244, 489, right = 573), OcrLine("95", 49, 246, 726, right = 796)))
        assertTrue(h.isEmpty())
    }

    /** The user's sugar: a brand, a gap, then the product in smaller print. */
    @Test fun brandAndProductTogether() {
        val lines = listOf(
            OcrLine("SM BONUS", 55, 78, 103, right = 369), OcrLine("WASHED", 49, 194, 100, right = 261), OcrLine("SUGAR", 45, 238, 100, right = 230),
            OcrLine("1KL", 30, 339, 103, right = 164), OcrLine("70", 176, 92, 473, right = 678), OcrLine("00", 54, 95, 727, right = 789),
        )
        val r = TagReader.read(lines, 910, 481)
        assertEquals(7000L, r.price?.cents)
        assertEquals("SM BONUS WASHED SUGAR 1KL", r.name)
    }
}
