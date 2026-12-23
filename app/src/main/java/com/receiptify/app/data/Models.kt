package com.receiptify.app.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** A shelf promo. Amounts are in centavos. */
sealed interface Promo {
    data object None : Promo
    /** "25% OFF" */
    data class PercentOff(val percent: Int) : Promo
    /** "BUY 1 TAKE 1": every [buy] + [take] pieces, [take] are free. */
    data class BuyTake(val buy: Int, val take: Int) : Promo
    /** "3 FOR ₱99": every [count] pieces cost [priceCents] together. */
    data class Bundle(val count: Int, val priceCents: Long) : Promo
    /** "₱10 OFF" each piece. */
    data class AmountOff(val cents: Long) : Promo
    /** "A PARTIR DE 6 UN. R$ 26,49": from [min] pieces, each costs [eachCents]. */
    data class Wholesale(val min: Int, val eachCents: Long) : Promo
}

fun Promo.label(): String = when (this) {
    Promo.None -> ""
    is Promo.PercentOff -> "LESS $percent%"
    is Promo.BuyTake -> "BUY $buy TAKE $take"
    is Promo.Bundle -> "$count FOR ${pesos(priceCents)}"
    is Promo.AmountOff -> "LESS ${pesos(cents)} EA"
    is Promo.Wholesale -> "$min+ PCS ${pesos(eachCents)} EA"
}

/** How much a promo takes off [qty] pieces at [unitCents] each. Never more than the line costs. */
fun promoDiscount(unitCents: Long, qty: Int, promo: Promo): Long {
    val gross = unitCents * qty
    val off = when (promo) {
        Promo.None -> 0L
        is Promo.PercentOff -> (gross * promo.percent / 100.0).roundToLong()
        is Promo.BuyTake -> {
            val group = promo.buy + promo.take
            if (group <= 0) 0L else (qty / group).toLong() * promo.take * unitCents
        }
        is Promo.Bundle -> {
            if (promo.count <= 0) 0L
            else max(0L, (qty / promo.count).toLong() * (promo.count * unitCents - promo.priceCents))
        }
        is Promo.AmountOff -> min(promo.cents, unitCents) * qty
        is Promo.Wholesale -> if (qty >= promo.min) max(0L, unitCents - promo.eachCents) * qty else 0L
    }
    return off.coerceIn(0L, max(0L, gross))
}

/** How many more pieces to grab before a quantity promo kicks in, or 0. */
fun piecesToUnlock(qty: Int, promo: Promo): Int = when (promo) {
    is Promo.BuyTake -> { val g = promo.buy + promo.take; if (g <= 0 || qty % g == 0) 0 else g - qty % g }
    is Promo.Bundle -> if (promo.count <= 0 || qty % promo.count == 0) 0 else promo.count - qty % promo.count
    is Promo.Wholesale -> max(0, promo.min - qty)
    else -> 0
}

data class CartItem(
    val id: Long,
    val barcode: String?,
    val format: String?,
    val name: String,
    val unitCents: Long,
    val qty: Int,
    val promo: Promo,
    val photo: String?,
    /** For goods sold by the kilo: the weight of one piece in grams, with [unitCents] the price per kilo. */
    val grams: Int? = null,
    /** Bottle deposit on each piece, paid on top. */
    val depositCents: Long = 0,
) {
    /** One piece: its price, or for goods by the kilo, the price for its weight. */
    val pieceCents: Long get() = grams?.let { (unitCents * it / 1000.0).roundToLong() } ?: unitCents
    val grossCents: Long get() = pieceCents * qty
    val discountCents: Long get() = promoDiscount(pieceCents, qty, promo)
    val netCents: Long get() = grossCents - discountCents + depositCents * qty

    /** The same product at the same price (and weight): a new scan of it adds to this line. */
    fun sameAs(o: CartItem): Boolean = barcode != null && barcode == o.barcode && unitCents == o.unitCents && grams == o.grams
}

/** What the app remembers about a barcode, so the next scan fills itself in. */
data class Product(
    val barcode: String,
    val format: String?,
    val name: String,
    val unitCents: Long,
    val photo: String?,
    val updatedAt: Long,
    /** Where that price was: it says nothing about prices in another currency. */
    val country: String = "PH",
)

data class Trip(
    val id: Long = System.currentTimeMillis(),
    val storeName: String = "MY GROCERY",
    val budgetCents: Long = 0,
    val startedAt: Long = System.currentTimeMillis(),
    val items: List<CartItem> = emptyList(),
    /** The country's code, which decides the money it's in. */
    val country: String = "PH",
    /** Sales tax added at the counter, in hundredths of a percent: 825 is 8.25%. */
    val taxBp: Int = 0,
    /** One of the two examples a new user finds: never counted in what was spent. */
    val sample: Boolean = false,
) {
    val pieces: Int get() = items.sumOf { it.qty }
    val subtotalCents: Long get() = items.sumOf { it.grossCents }
    val savedCents: Long get() = items.sumOf { it.discountCents }
    val depositCents: Long get() = items.sumOf { it.depositCents * it.qty }
    val taxCents: Long get() = ((subtotalCents - savedCents) * taxBp / 10_000.0).roundToLong()
    val totalCents: Long get() = subtotalCents - savedCents + depositCents + taxCents
    val leftCents: Long get() = budgetCents - totalCents

    /**
     * The trip with [item] added, and the id of its line. A product already on the receipt at the same price gets
     * its pieces added to that line, so Buy 1 Take 1 and "3 FOR" promos count across separate scans. [newPhoto]: the
     * item's photo was just taken and beats the line's.
     */
    fun adding(item: CartItem, newPhoto: Boolean = false): Pair<Trip, Long> {
        val same = items.firstOrNull { it.sameAs(item) } ?: return copy(items = items + item) to item.id
        val merged = same.copy(
            qty = same.qty + item.qty,
            promo = if (same.promo == Promo.None) item.promo else same.promo,
            photo = if (newPhoto) item.photo ?: same.photo else same.photo ?: item.photo,
        )
        return copy(items = items.map { if (it.id == same.id) merged else it }) to same.id
    }
}

/** 1500 → "1.5", 250 → "0.25", 1000 → "1": kilos for a weight in grams. */
fun kilos(grams: Int): String = java.math.BigDecimal(grams).movePointLeft(3).stripTrailingZeros().toPlainString()

/** "1.5" → 1500 grams. Blank or nonsense → null. */
fun parseGrams(kilosText: String): Int? =
    kilosText.replace(",", ".").trim().toBigDecimalOrNull()?.movePointRight(3)?.takeIf { it < java.math.BigDecimal(1_000_001) }?.toInt()?.takeIf { it > 0 }
