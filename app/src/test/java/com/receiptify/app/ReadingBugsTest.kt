package com.receiptify.app

import com.receiptify.app.data.*
import com.receiptify.app.scan.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** One test for each way a tag was once read wrong. */
class ReadingBugsTest {
    @After fun back() { Region.country = Countries.home; Region.memberPrice = false }
    private fun at(code: String) { Region.country = Countries.of(code) }
    private fun hits(vararg t: String) = TagText.priceHits(t.mapIndexed { i, x -> OcrLine(x, 60, i * 100, 0) })
    private fun cents(t: String) = hits(t).map { it.cents }
    private fun read(vararg l: OcrLine) = TagReader.read(l.toList(), 700, 400)

    @Test fun aPackSizeIsNotAPrice() {
        listOf("COCA COLA 1.25L", "Coke 1.25l", "Cola 1.5l", "WATER 1.75 L", "TIDE 2.25KG", "ASCORBIC ACID 1,000MG", "ALUM FOIL 25FT").forEach { assertEquals(it, emptyList<Long>(), cents(it)) }
        assertEquals(listOf(7500L), cents("COCA COLA 1.25L 75.00"))
        assertEquals(listOf(8975L), cents("89.75KG")); assertEquals(listOf(299L), cents("$2.99 L")); assertEquals(listOf(4571L), cents("₱45.7l"))
        // Aimed right at the name, the price is still the price.
        val r = read(OcrLine("COCA COLA 1.25L", 40, 180, 200, right = 500), OcrLine("₱75.00", 60, 250, 300, right = 460))
        assertEquals(7500L, r.price!!.cents); assertEquals("COCA COLA 1.25L", r.name)
        assertEquals(29900L, read(OcrLine("EXTENSION CORD 6FT", 40, 180, 200, right = 500), OcrLine("₱299.00", 60, 250, 300, right = 460)).price!!.cents)
        assertTrue(TagText.bareNumber(listOf(OcrLine("NESCAFE", 20, 0, 0), OcrLine("500G", 60, 40, 0))).isEmpty())
        at("HU"); assertEquals(listOf(89900L), cents("899 Ft"))
    }

    @Test fun raisedCentavosAfterThousands() {
        assertEquals(listOf(129950L), TagText.priceHits(listOf(OcrLine("₱1,299", 100, 100, 100, right = 400), OcrLine("50", 45, 100, 405, right = 450))).map { it.cents })
    }

    @Test fun wholeThousandsWithADash() { at("DE"); assertEquals(listOf(129900L), cents("1.299,- €")); assertEquals(listOf(200L), cents("2,- €")) }

    @Test fun aSizeBeforeAPoundSign() { at("GB"); assertEquals(listOf(1200L), cents("SIZE 4 £12")); at("FR"); assertEquals(listOf(245L), cents("2 €45")) }

    @Test fun bigAmountsWithAMisreadZero() { at("VN"); assertEquals(listOf(12_500_000L), cents("125.0OO đ")) }

    @Test fun ordinaryWordsAreNotUnitPrices() {
        listOf("ALL PURPOSE FLOUR 65.00", "PAMPERS XL 499.00").forEach { assertEquals(it, PriceKind.MAIN, TagText.kindOf(it)) }
        listOf("$25 x L", "€ 1,99 al kg").forEach { assertEquals(it, PriceKind.UNIT, TagText.kindOf(it)) }
        assertEquals(PriceKind.SAVINGS, TagText.kindOf("₱50 OFF"))
    }

    @Test fun bundlesOverAThousand() {
        assertEquals(Promo.Bundle(3, 129900), TagText.promo("3 FOR ₱1,299.00")); assertEquals(Promo.Bundle(2, 100000), TagText.promo("2 FOR 1,000"))
        assertEquals(Promo.Bundle(3, 9950), TagText.promo("3 FOR 99.50"))
    }

    @Test fun agesAndSunscreenAreNotWholesale() {
        assertNull(TagText.wholesaleFrom("SPF 50+")); assertNull(TagText.wholesaleFrom("3+ YEARS"))
        assertEquals(6, TagText.wholesaleFrom("6+ PCS")); assertEquals(6, TagText.wholesaleFrom("6+")); assertEquals(6, TagText.wholesaleFrom("6 PCS & UP")); assertEquals(3, TagText.wholesaleFrom("3 OR MORE"))
    }

    @Test fun aUnitPriceDoesNotMakeItLoose() {
        val r = read(OcrLine("NESCAFE CLASSIC 200G", 26, 100, 200, right = 460), OcrLine("₱250.00", 60, 170, 260, right = 440), OcrLine("₱12.5/100G", 14, 240, 260, right = 360))
        assertEquals(25000L, r.price!!.cents); assertFalse(r.perKilo)
    }

    @Test fun thePriceIsNotTheDeposit() {
        at("DE")
        val cola = OcrLine("COLA ZERO", 26, 100, 200, right = 460); val price = OcrLine("1,19 €", 60, 170, 260, right = 440)
        assertEquals(0L, read(cola, OcrLine("zzgl. Pfand", 14, 135, 260, right = 360), price).deposit)
        assertEquals(25L, read(cola, OcrLine("zzgl. Pfand 0,25", 14, 135, 260, right = 360), price).deposit)
    }

    @Test fun anAmountIsNotAnEndDate() {
        val today = LocalDate.of(2026, 12, 23)
        assertFalse(TagText.offerOver("VALID UNTIL DEC 31 ₱5.10/100G", today)); assertTrue(TagText.offerOver("VALID UNTIL 12/20", today))
    }

    @Test fun amountsAreTakenOutOfNamesWhole() {
        assertEquals("RICE PREMIUM", TagText.withoutMoney("RICE PREMIUM ₱1299.00")); assertEquals("RICE PREMIUM", TagText.withoutMoney("RICE PREMIUM 1299.00"))
        assertEquals("COCA COLA 1.25L", TagText.withoutMoney("COCA COLA 1.25L 75.00"))
    }

    @Test fun sizesWithADecimalComma() { assertEquals(1500.0, TagText.sizeOf("COLA 1,5L")!!, 0.01); assertEquals(1000.0, TagText.sizeOf("SHAMPOO 1,000ML")!!, 0.01); assertEquals(1500.0, TagText.sizeOf("RICE 1.5KG")!!, 0.01) }

    @Test fun realWordsStay() {
        assertEquals("TOM YUM NOODLES", Names.full("TOM YUM NDLS")); assertEquals("TOMATO SAUCE", Names.full("TOM SCE"))
        assertFalse(TagText.isLabel("PRIDE POWDER")); assertTrue(TagText.isLabel("PRIE"))
    }

    @Test fun pricesTypedInOtherDigits() { assertEquals(1250L, parseCents("١٢٫٥٠")); assertEquals(6500L, parseCents("๖๕")) }

    @Test fun theNextTagAtTheSamePriceKeepsItsOwnName() {
        val t = ReadingTracker()
        fun frame(name: String, x: Float) = FrameReading(price = PriceHit(5500, Box(x, 135f, x + 100, 175f), 40f, PriceKind.MAIN, OcrLine("x", 40, 135, 300)), name = name)
        (0..3).forEach { t.update(frame("CORN CHIPS", 100f), 700, 400, it * 120L) }
        t.update(frame("PRAWN CRACKERS", 400f), 700, 400, 480)
        assertEquals("PRAWN CRACKERS", t.update(frame("PRAWN CRACKERS", 400f), 700, 400, 600).name)
    }

    @Test fun thePaperIsTheMiddleGrey() {
        val px = IntArray(100) { i -> val v = if (i < 20) 10 else 200 + i % 5; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        assertEquals(0xFFCACACA.toInt(), PriceInk.paper(px))
    }

    /** How the raised cents of real tags came back from the reader. */
    @Test fun raisedCentsAreSettled() {
        assertEquals(8999L, com.receiptify.app.scan.TagText.compose("89", com.receiptify.app.scan.TagText.afterUpright("NAME B9"), com.receiptify.app.scan.TagText.afterUpright("NAME 99"), true))
        assertEquals("", com.receiptify.app.scan.TagText.afterUpright("NAME")); assertEquals("99", com.receiptify.app.scan.TagText.afterUpright("99"))
        // The R of R17 as a 1, but only where the line shows a sign.
        assertEquals(1799L, com.receiptify.app.scan.TagText.compose("17", "117", "99", true, signed = true))
        assertEquals(null, com.receiptify.app.scan.TagText.compose("17", "117", "99", true))
        // A number that isn't the one read never becomes the price.
        assertEquals(null, com.receiptify.app.scan.TagText.compose("89", "68", "99", true, signed = true))
    }

    @Test fun aPriceReadTwiceIsOneLine() {
        fun l(t: String, left: Int, right: Int, top: Int, h: Int) = com.receiptify.app.scan.OcrLine(t, h, top, left, 0, right)
        assertEquals(listOf("\$1195"), com.receiptify.app.scan.TagText.oneSign(listOf(l("\$1", 548, 617, 243, 124), l("51195", 561, 804, 228, 131))).map { it.text })
        // A barcode's number elsewhere, or another price, stays as it is.
        val apart = listOf(l("\$1", 548, 617, 243, 124), l("51195", 100, 300, 400, 20)); assertEquals(apart, com.receiptify.app.scan.TagText.oneSign(apart))
    }

    @Test fun theSameDigitsWithAPointSettleThePrice() {
        val was = com.receiptify.app.data.Region.country
        try {
            fun l(t: String, left: Int, top: Int, right: Int, h: Int) = com.receiptify.app.scan.OcrLine(t, h, top, left, 0, right)
            com.receiptify.app.data.Region.country = com.receiptify.app.data.Countries.of("PL")
            fun read(unit: String) = com.receiptify.app.scan.TagReader.read(listOf(l("Mleko świeże 3,2%", 97, 175, 373, 28), l(unit, 95, 297, 170, 21), l("399", 564, 184, 775, 152)), 900, 560)
            assertTrue(read("3,99 zł/|").echoed); assertFalse(read("7,98 zł/l").echoed)
            // Japan: a speck by the number, and the price with tax off to the right.
            com.receiptify.app.data.Region.country = com.receiptify.app.data.Countries.of("JP")
            val jp = com.receiptify.app.scan.TagReader.read(listOf(l("キッコーマン", 97, 131, 260, 25), l("しょうゆ1L.", 101, 167, 246, 25), l("本体価格", 95, 232, 188, 24), l("|298円", 97, 275, 350, 93), l("税込", 471, 303, 516, 22), l("321.84P円", 472, 332, 672, 44)), 900, 560)
            assertEquals(32100L, jp.price!!.cents); assertTrue(com.receiptify.app.scan.TagReader.inMiddle(jp, 900, 560))
        } finally { com.receiptify.app.data.Region.country = was }
    }

    @Test fun arabicNamesHaveNoUnseenMarks() = assertEquals("الدسم 1 لتر", com.receiptify.app.scan.TagText.native("الدسم \u200E١\u200F لتر"))
}
