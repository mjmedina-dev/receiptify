package com.receiptify.app

import com.receiptify.app.data.*
import com.receiptify.app.scan.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CountryTest {
    @After fun back() { Region.country = Countries.home; Region.memberPrice = false }
    private fun at(code: String) { Region.country = Countries.of(code) }
    private fun line(t: String, l: Int, top: Int, h: Int, r: Int) = OcrLine(t, h, top, l, 0, r)

    @Test fun moneyIsWrittenAsTheCountryDoes() {
        assertEquals("₱1,234.50", pesos(123450))
        assertEquals("1.234,50 €", pesos(123450, Countries.of("DE")))
        assertEquals("¥1,280", pesos(128000, Countries.of("JP")))
        assertEquals("CHF 3.20", pesos(320, Countries.of("CH")))
    }
    @Test fun typedPrices() {
        assertEquals(895L, parseCents("8,95")); assertEquals(123450L, parseCents("1.234,50")); assertEquals(129900L, parseCents("1,299"))
        assertEquals(129900L, parseCents("¥1,299")); assertEquals(123450L, parseCents("₱1,234.50")); assertNull(parseCents(""))
    }
    @Test fun missingPointIsCentsWhereGroceriesAreCheap() { at("US"); assertEquals(342L, TagText.unsure(34200).first) }
    @Test fun thaiSign() { at("TH"); assertEquals(6500L, TagText.priceHits(listOf(line(TagText.native("B65.00"), 0, 0, 90, 300))).single().cents) }
    @Test fun otherDigits() { assertEquals("12.50", TagText.native("١٢٫٥٠")); assertEquals("65", TagText.native("๖๕")) }
    @Test fun thirdDecimal() {
        at("US"); assertEquals("$1.29", TagText.world("$1.290"))
        at("ID"); assertEquals("Rp 1,290.00", TagText.world("Rp 1.290"))
    }
    private val tesco = listOf(line("Heinz Tomato Ketchup 700G", 86, 132, 28, 474), line("£3.90", 88, 200, 71, 327), line("Clubcard Price", 525, 131, 23, 745), line("£3.50", 528, 200, 86, 808))
    @Test fun cardPrice() {
        at("GB")
        TagReader.read(tesco, 900, 560).let { assertEquals(390L, it.price!!.cents); assertEquals(350L, it.choice!!.cents); assertTrue(it.name!!.contains("KETCHUP")); assertTrue(TagReader.inMiddle(it, 900, 560)) }
        Region.memberPrice = true
        TagReader.read(tesco, 900, 560).let { assertEquals(350L, it.price!!.cents); assertEquals(390L, it.choice!!.cents) }
    }
    @Test fun brandsAreNotCardPrices() { assertFalse(TagText.isMember("MEMBER'S VALUE")); assertFalse(TagText.isMember("CARTE D'OR")); assertTrue(TagText.isMember("Member Price")) }
    @Test fun wholesale() {
        at("BR")
        val r = TagReader.read(listOf(line("ARROZ BRANCO 5KG", 84, 165, 20, 446), line("R$ 29,90 R$ 26,49", 91, 271, 93, 824), line("A PARTIR DE 6 UN.", 560, 231, 17, 764)), 900, 560)
        assertEquals(2990L, r.price!!.cents); assertEquals(Promo.Wholesale(6, 2649), r.promo)
        val i = CartItem(1, null, null, "RICE", 2990, 5, Promo.Wholesale(6, 2649), null)
        assertEquals(2990L * 5, i.netCents); assertEquals(2649L * 6, i.copy(qty = 6).netCents)
        assertNull(TagText.wholesaleFrom("BUY 1 TAKE 1")); assertNull(TagText.wholesaleFrom("3+1 PCS"))
    }
    @Test fun japanTax() {
        at("JP")
        val r = TagReader.read(listOf(line("298円", 95, 271, 97, 350), line("(税込 321.84円)", 472, 332, 44, 700)), 900, 560)
        assertEquals(32100L, r.price!!.cents); assertEquals(29800L, r.choice!!.cents)
    }
    @Test fun depositsAndTaxAreAdded() {
        assertEquals(25L, TagText.depositIn("ZZGL. PFAND 0,25 €"))
        val t = Trip(items = listOf(CartItem(1, null, null, "COLA", 1000, 2, Promo.None, null, depositCents = 25)), taxBp = 825)
        assertEquals(2000L + 50 + 165, t.totalCents)
    }
    @Test fun endedOffers() {
        val today = LocalDate.of(2026, 12, 23)
        assertTrue(TagText.offerOver("VALID UNTIL DEC 20", today)); assertFalse(TagText.offerOver("VALID DEC 1 - DEC 31", today))
        assertFalse(TagText.offerOver("ENDS 01/13", today)); assertFalse(TagText.offerOver("EXP 12/01/2026", today))
        at("GB"); assertFalse(TagText.offerOver("OFFER ENDS 13/01", today))
    }
    @Test fun ownCurrencyWins() { at("BG"); assertEquals(true, TagText.ownMoney("1,99 €")); assertEquals(false, TagText.ownMoney("3,89 $")) }
    @Test fun perPound() {
        at("US")
        val r = TagReader.read(listOf(line("BANANAS", 80, 100, 40, 400), line("$0.59/LB", 80, 200, 90, 500)), 900, 560)
        assertTrue(r.perKilo); assertEquals(59L, Weight.price(r.price!!.cents)); assertEquals("1 lb", Weight.label(454))
    }
    @Test fun shortWords() { assertEquals("PUREFOODS LUNCHEON MEAT 340G", Names.full("PUREFOODS LNCHN MT 340G")); assertEquals("555 SARDINES", Names.full("555 SARDINES")) }
}
