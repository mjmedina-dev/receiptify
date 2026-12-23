package com.receiptify.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** The letters a country's tags are printed in, which decides what reads them. */
enum class Script { LATIN, CHINESE, JAPANESE, KOREAN, THAI, ARABIC, CYRILLIC }

/** How a country prints prices. Amounts are always kept in hundredths, also where there are no cents. */
data class Country(
    val code: String,
    val name: String,
    val sign: String,
    /** The sign goes after the number: "8,95 €". */
    val after: Boolean = false,
    val decimals: Int = 2,
    /** "1.299,00" rather than "1,299.00". */
    val comma: Boolean = false,
    val script: Script = Script.LATIN,
    /** Groceries rarely cost a hundred or more, so "342" with no point is 3.42. */
    val small: Boolean = false,
    /** Shelf prices leave out a sales tax that's added at the counter. */
    val taxOnTop: Boolean = false,
    /** Loose goods are sold by the pound. */
    val pounds: Boolean = false,
    /** Dates are month first. */
    val monthFirst: Boolean = false,
)

object Countries {
    val all: List<Country> = listOf(
        Country("PH", "Philippines", "₱", monthFirst = true),
        Country("AE", "United Arab Emirates", "AED"), Country("AT", "Austria", "€", true, comma = true, small = true),
        Country("AU", "Australia", "$", small = true), Country("BE", "Belgium", "€", true, comma = true, small = true),
        Country("BG", "Bulgaria", "€", true, comma = true, script = Script.CYRILLIC, small = true),
        Country("BR", "Brazil", "R$", comma = true), Country("CA", "Canada", "$", small = true, taxOnTop = true, pounds = true),
        Country("CH", "Switzerland", "CHF", small = true), Country("CL", "Chile", "$", decimals = 0, comma = true),
        Country("CN", "China", "¥", script = Script.CHINESE), Country("CO", "Colombia", "$", decimals = 0, comma = true),
        Country("CZ", "Czechia", "Kč", true, comma = true), Country("DE", "Germany", "€", true, comma = true, small = true),
        Country("DK", "Denmark", "kr", true, comma = true), Country("EG", "Egypt", "EGP", script = Script.ARABIC),
        Country("ES", "Spain", "€", true, comma = true, small = true), Country("FI", "Finland", "€", true, comma = true, small = true),
        Country("FR", "France", "€", true, comma = true, small = true), Country("GB", "United Kingdom", "£", small = true),
        Country("HK", "Hong Kong", "HK$", script = Script.CHINESE), Country("HU", "Hungary", "Ft", true, decimals = 0, comma = true),
        Country("ID", "Indonesia", "Rp", decimals = 0, comma = true), Country("IE", "Ireland", "€", small = true),
        Country("IN", "India", "₹"), Country("IT", "Italy", "€", true, comma = true, small = true),
        Country("JP", "Japan", "¥", decimals = 0, script = Script.JAPANESE), Country("KE", "Kenya", "KSh"),
        Country("KR", "South Korea", "₩", decimals = 0, script = Script.KOREAN), Country("MX", "Mexico", "$"),
        Country("MY", "Malaysia", "RM", small = true), Country("NG", "Nigeria", "₦"), Country("NL", "Netherlands", "€", comma = true, small = true),
        Country("NO", "Norway", "kr", true, comma = true), Country("NZ", "New Zealand", "$", small = true),
        Country("PE", "Peru", "S/"), Country("PL", "Poland", "zł", true, comma = true), Country("PT", "Portugal", "€", true, comma = true, small = true),
        Country("RU", "Russia", "₽", true, comma = true, script = Script.CYRILLIC), Country("SA", "Saudi Arabia", "SAR", script = Script.ARABIC),
        Country("SE", "Sweden", "kr", true, comma = true), Country("SG", "Singapore", "$", small = true),
        Country("TH", "Thailand", "฿", script = Script.THAI), Country("TR", "Türkiye", "₺", comma = true),
        Country("TW", "Taiwan", "NT$", decimals = 0, script = Script.CHINESE), Country("US", "United States", "$", small = true, taxOnTop = true, pounds = true, monthFirst = true),
        Country("VN", "Vietnam", "₫", true, decimals = 0, comma = true), Country("ZA", "South Africa", "R"),
    ).let { l -> l.take(1) + l.drop(1).sortedBy { it.name } }

    val home: Country = all.first()
    fun of(code: String?): Country = all.firstOrNull { it.code == code } ?: home
}

/** Where the open receipt was bought, and whether the shopper has the store's card. Everything read and shown follows it. */
object Region {
    var country by mutableStateOf(Countries.home)
    var memberPrice by mutableStateOf(false)
}

private val formats = java.util.concurrent.ConcurrentHashMap<String, ThreadLocal<DecimalFormat>>()

/** 123450 → "1,234.50", or "1.234,50", or "1,235" where there are no cents. */
fun amount(cents: Long, country: Country = Region.country): String = formats.getOrPut("${country.decimals}${country.comma}") {
    ThreadLocal.withInitial {
        DecimalFormat(if (country.decimals == 0) "#,##0" else "#,##0.00", DecimalFormatSymbols(if (country.comma) Locale.GERMANY else Locale.US))
    }
}.get()!!.format(cents / 100.0)

/** 123450 → "₱1,234.50" or "1.234,50 €", in the money of the open receipt or of [country]. */
fun pesos(cents: Long, country: Country = Region.country): String {
    val a = amount(kotlin.math.abs(cents), country)
    val gap = if (country.sign.length > 1 && country.sign.last().isLetter()) " " else ""
    return (if (cents < 0) "-" else "") + if (country.after) "$a ${country.sign}" else country.sign + gap + a
}

/** For a text field: 4575 → "45.75", 4500 → "45". */
fun plainAmount(cents: Long): String =
    if (cents % 100 == 0L) (cents / 100).toString() else String.format(Locale.US, "%.2f", cents / 100.0).let { if (Region.country.comma) it.replace('.', ',') else it }

// More than anyone shops for: a slip of the finger, and past what totals can hold.
private val MOST = java.math.BigDecimal(1_000_000_000_000)

/**
 * "1,234.5" → 123450, and "8,95" → 895: the last separator is the decimal one when one or two digits follow it.
 * Arabic and Thai digits count too, as their keyboards type them. Blank or nonsense → null.
 */
fun parseCents(text: String): Long? {
    val clean = buildString {
        for (c in text) when { c.isDigit() -> append(c.digitToInt()); c == '٫' -> append('.'); c == '٬' -> append(','); c == '.' || c == ',' || c == '-' -> append(c) }
    }
    if (clean.none(Char::isDigit) || '-' in clean || text.any { it.isLetter() } && text.none { it.isDigit() }) return null
    val at = clean.indexOfLast { it == '.' || it == ',' }
    val digitsAfter = clean.length - at - 1
    val value = (if (at >= 0 && digitsAfter in 1..2) clean.take(at).filter(Char::isDigit).ifEmpty { "0" } + "." + clean.drop(at + 1) else clean.filter(Char::isDigit)).toBigDecimalOrNull() ?: return null
    return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).takeIf { it <= MOST }?.toLong()
}

/** Weights as the country's scales show them. They're kept in grams, and prices per kilo. */
object Weight {
    private const val LB = 453.592
    val unit: String get() = if (Region.country.pounds) "lb" else "kg"
    val steps: List<Int> get() = (if (Region.country.pounds) listOf(0.5, 1.0, 1.5, 2.0, 3.0).map { (it * LB).toInt() + 1 } else listOf(250, 500, 1000, 1500, 2000))
    /** What one kilo or pound costs, from the price per kilo. */
    fun price(perKilo: Long): Long = if (Region.country.pounds) Math.round(perKilo * LB / 1000) else perKilo
    fun toPerKilo(price: Long): Long = if (Region.country.pounds) Math.round(price * 1000 / LB) else price
    fun text(grams: Int): String = if (Region.country.pounds) java.math.BigDecimal(grams / LB).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() else kilos(grams)
    fun parse(text: String): Int? = if (Region.country.pounds) text.replace(",", ".").trim().toDoubleOrNull()?.let { Math.round(it * LB) }?.takeIf { it in 1..1_000_000 }?.toInt() else parseGrams(text)
    fun label(grams: Int): String = (when (text(grams)) { "0.25" -> "¼"; "0.5" -> "½"; "1.5" -> "1½"; else -> text(grams) }) + " " + unit
}
