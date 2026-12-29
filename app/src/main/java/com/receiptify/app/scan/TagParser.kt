package com.receiptify.app.scan

import com.receiptify.app.data.Promo
import com.receiptify.app.data.Region
import com.receiptify.app.data.Script
import com.receiptify.app.data.parseCents

/** One line of text read off the camera frame, with its box in the frame's pixels. */
data class OcrLine(
    val text: String,
    val height: Int,
    val top: Int,
    val left: Int,
    val block: Int = 0,
    val right: Int = left + text.length * height / 2,
    /** The line's own four corners when it's tilted: x and y, clockwise from its top left. */
    val corners: List<Float>? = null,
) {
    /** How tall the print is: along the line's own side, so a tilt doesn't make it look taller. */
    val size: Float get() = corners?.let { kotlin.math.hypot(it[6] - it[0], it[7] - it[1]) } ?: height.toFloat()
    /** How far the line leans, in degrees clockwise (-180..180): 90 reads downward. */
    val angle: Float get() = corners?.let { Math.toDegrees(kotlin.math.atan2((it[3] - it[1]).toDouble(), (it[2] - it[0]).toDouble())).toFloat() } ?: 0f
    /** The quarter turns, clockwise, it's nearest to: 0 upright, 1 reading downward, 2 upside down, 3 reading upward. */
    val quarter: Int get() = Math.floorMod(Math.round(angle / 90f), 4)
    /** Read as if the picture were the other way up. */
    val upsideDown: Boolean get() = quarter == 2
}

/** A box in pixels (or in fractions of the frame, once normalised). */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w: Float get() = r - l
    val h: Float get() = b - t
    val cx: Float get() = (l + r) / 2
    val cy: Float get() = (t + b) / 2
    fun union(o: Box) = Box(minOf(l, o.l), minOf(t, o.t), maxOf(r, o.r), maxOf(b, o.b))
    fun norm(width: Int, height: Int) = Box(l / width, t / height, r / width, b / height)
    fun pad(by: Float) = Box(l - by, t - by, r + by, b + by)
}

val OcrLine.box: Box get() = Box(left.toFloat(), top.toFloat(), right.toFloat(), (top + height).toFloat())

/** What a number on a tag is. Only [MAIN] can be the item's price. */
enum class PriceKind { MAIN, UNIT, SAVINGS, OLD, PROMO }

/** [sure]: the pesos and centavos were read apart (a point between them, or two sizes), so there's nothing to doubt. */
data class PriceHit(val cents: Long, val box: Box, val score: Float, val kind: PriceKind, val line: OcrLine, val sure: Boolean = false)

/** The rules for reading shelf tags, Philippine ones first, and the ways other countries print them: prices, names and promos. */
object TagText {
    // 45.75 · 1,299.00 · 45,75 — not part of a longer number or a date such as 12.25.2026.
    private val withCents = Regex("""(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d{1,5})[.,](\d{2})(?![\d]|[.,]\d)""")
    // Currency marks, in front of the number or after it.
    private const val SIGN = """₱|PHP|\bP|[A-Z]{0,3}\$|€|£|¥|₹|₩|฿|₺|₫|₽|\bRP\.?|\bRM|\bCHF|\bAED|\bSAR|₦|₪|\bS/|\bKSH|\bEGP|^R"""
    private const val SIGN_AFTER = """€|KR\b|ZŁ|ZL\b|KČ|FT\b|TL\b|₫|Đ|₽|₺|円|元|원|AED\b|CHF\b|РУБ|ЛВ|บาท|ريال|درهم|جنيه|ج\.م"""
    // "1.25L", "0,75 l", "2.25KG": the size of the pack, not money.
    private const val SIZED = """(?:\d{1,3}[.,]\d{2}(?:\s?(?:ML|CL|LTR|L|OZ)|G)|\d[.,]\d{2}KG)\b"""
    private val sized = Regex(SIZED, RegexOption.IGNORE_CASE)
    private val signBefore = Regex("""(?:$SIGN)\s?$""", RegexOption.IGNORE_CASE)
    // ₱45 · P 45 · $11 · R17 · 45 kr — whole amounts with a currency mark.
    private val wholeWithSign = Regex("""(?:$SIGN)\s?(\d{1,6})(?![\d.,%])|(?<![\d.,])(\d{1,6})\s?(?:$SIGN_AFTER)""", RegexOption.IGNORE_CASE)
    // "89p": pence alone.
    private val pence = Regex("""^(\d{1,2})\s?[pP]$""")
    private val grouped = Regex("""\d,\d{3}\.\d{2}(?!\d)""")
    // "45 75" alone on a line: pesos and centavos printed apart.
    private val spaced = Regex("""^(?:₱|P|PHP)?\s?(\d{1,4})\s(\d{2})$""", RegexOption.IGNORE_CASE)
    // "₱112.0" or "112.0" alone on its line.
    private val oneZero = Regex("""(?:(?:₱|PHP|\bP)\s?|^)(\d{1,3}(?:,\d{3})+|\d{1,5})[.,]0$""", RegexOption.IGNORE_CASE)
    private val currencyMark = Regex("""(?:$SIGN)\s?\d|\d\s?(?:$SIGN_AFTER)""", RegexOption.IGNORE_CASE)
    private val bigNumber = Regex("""^(?:$SIGN)?\s?\d{1,4}(?:[.,]\W?)?$""", RegexOption.IGNORE_CASE)
    private val bigThousands = Regex("""^(?:$SIGN)?\s?\d{1,3}(?:[.,]\d{3})+$""", RegexOption.IGNORE_CASE)
    private val smallCents = Regex("""^[.,]?\d{2}$""")

    private val unitPriceWords = Regex("""/\s?(KG|G|GRAM|100G|ML|L|LTR)\b|\bPER\s?(KG|KILO|G|GRAM|100G|ML)\b|UNIT PRICE|/\s?KILO""" +
        // Elsewhere: per ounce or pound, "1 kg = 3,58 €", "Prix au kg", "x KG", "al kg", "kr/lit", "27.7¢".
        """|/\s?\d*\s?(FL\s?)?(OZ|LB|CT|EA|CL|LIT(RE|ER)?|KG|G|ML|L)\b|\bPER\s?\d*\s?(FL\s?)?(OZ|OUNCE|LB|POUND|CT|EA|EACH|CL|LIT(RE|ER)|G|KG|ML)\b""" +
        """|\b(AU|AL|EL|PRO|JE|X)(\s?(KG|KILO|LITRE|LITRO|LITER)|\sL)\b|\d\s?(KG|G|L|ML|1)?\s?[|]?\s?=\s?[€£$]?\s?\d|¢|GRUNDPREIS|JMF|BIRIM""", RegexOption.IGNORE_CASE)
    private val savingsWords = Regex("""\bSAVE\b|\bYOU SAVE\b|\bLESS\b|\bDISC|\bAHORR|\bRISPARMI|\bECONOMI[EZ]|\bSPAREN\b|\bPFAND\b|\bDEPOSIT|\bSTATIEGELD|\bCONSIGNE\b|\bPANT\b""", RegexOption.IGNORE_CASE)
    // "₱50 OFF" on a line of its own.
    private val amountOff = Regex("""^\W*(?:GET\s|EXTRA\s)?(?:$SIGN)\s?\d[\d.,]*\s?OFF\W*$""", RegexOption.IGNORE_CASE)
    private val oldPriceWords = Regex("""\bWAS\b|\bREG\b|\bREGULAR\b|\bOLD\b|\bFROM\b|\bORIG(?!INAL)|\bMRP\b|\bM\.R\.P|\bRRP\b|\bUVP\b|\bSTATT\b|\bANTES\b|\bAVANT\b|\bPRIMA\b|\bVORHER\b""", RegexOption.IGNORE_CASE)
    // "REG ₱319.00", crossed out, comes back as "AEGP319.00".
    private val gluedReg = Regex("""^\W*(?!NOW|SRP|PHP)[A-Z]{3}\s?(₱|P)\s?\d""", RegexOption.IGNORE_CASE)
    private val nowWord = Regex("""\bNOW\b""", RegexOption.IGNORE_CASE)
    private val bundleWords = Regex("""\b\d{1,2}\s*(?:PCS?\s*)?(?:FOR|/)\s*(?:₱|PHP|P|[$€£])?\s*\d""", RegexOption.IGNORE_CASE)

    private val buyTake = Regex("""BUY\s*(\d)\s*(?:TAKE|GET)\s*(\d)""")
    private val bNtN = Regex("""\bB\s?(\d)\s?T\s?(\d)\b""")
    private val percentOff = Regex("""(\d{1,2})\s*%\s*(?:OFF|DISC)|(?:LESS|SAVE|DISCOUNT|SCONTO|RABATT|DESCUENTO|REMISE|KORTING|DISKON)\s*(\d{1,2})\s*%|(?<![\d.])-\s?(\d{1,2})\s*%""")
    // "3 FOR ₱99", and "2/₱100" (the peso sign tells it from a date).
    private val bundle = Regex("""\b(\d{1,2})\s*(?:PCS?\s*)?(?:FOR\s*(?:₱|PHP|P|[$€£])?|/\s*(?:₱|PHP|P|[$€£]))\s*(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?|\d{1,4}(?:[.,]\d{2})?(?![.,]\d{3}))\b""")
    // "1+1", "2+1": buy one, get one free.
    private val plus = Regex("""(?<![\d.])([1-5])\s?\+\s?([1-5])(?![\d.])""")

    private val codeOrDate = Regex("""\b(SKU|ITEM\s?(NO|CODE)?|PLU|ART|UPC|BARCODE)\b|\d{1,2}[/.-]\d{1,2}[/.-]\d{2,4}|\d{6,}""", RegexOption.IGNORE_CASE)
    private val sizeWord = Regex("""^\d+(\.\d+)?(G|KG|KL|ML|L|LTR|PCS?|S|X\d*|OZ|CM)?$""")

    private val stopWords = setOf(
        "PRICE", "SRP", "PHP", "PESO", "PESOS", "VAT", "INCL", "INCLUSIVE", "SAVE", "PROMO", "UNTIL", "VALID",
        "ITEM", "CODE", "SKU", "DATE", "BUY", "TAKE", "GET", "OFF", "FOR", "EACH", "PER", "REG", "WAS", "NOW",
        "ONLY", "LESS", "SALE", "NEW", "SPECIAL", "DEAL", "PCS", "PC", "KG", "ML", "G", "L", "UNIT", "EXP",
        "SULIT", "PRESYO", "HALAGA", "TIPID", "LOW", "ALWAYS", "EVERYDAY", "MEMBER", "CARD", "POINTS", "NET", "WT",
        "KILO", "PIECE", "PIECES", "IMPORTED", "LOCAL", "PACK", "OFFER", "HOT", "BEST", "BUYS", "YOU", "WITH",
        "PACKED", "USE", "BY", "BEFORE", "TOTAL", "PRICED", "AT", "THE", "DISCOUNT", "LIMITED", "STOCKS", "LAST",
        "DELI", "PRICES", "DROPPED", "ENDS", "MUST", "SINGLE", "DEPOSIT", "CLUBCARD", "PRECIO", "ESPECIAL", "OFERTA", "ANTES", "HARGA", "HEMAT",
        "PROMOSI", "ANGEBOT", "AKTION", "PFAND", "ZZGL", "PACKUNG", "SCONTO", "OFFERTA", "GRATIS", "PRIX", "PROMOTION", "VAREJO", "ATACADO",
        "AED", "CHF", "SAR", "QAR", "USD", "EUR", "RM", "TL",
        "UN", "PARTIR", "DE", "A", "KDV", "DAHIL", "PROMOCJA", "MRP", "UVP", "RRP",
    )

    /** Every money amount in view, with what kind of amount it is. */
    fun priceHits(lines: List<OcrLine>): List<PriceHit> {
        val hits = mutableListOf<PriceHit>()
        val separated = HashSet<OcrLine>()
        for (line in lines) {
            val text = world(thousands(fixOcrDigits(line.text)))
            if (grouped.containsMatchIn(text)) separated += line
            val kind = kindOf(text)
            val base = line.height.toFloat().coerceAtLeast(1f) * (if (currencyMark.containsMatchIn(text)) 1.25f else 1f)
            val found = mutableListOf<Long>()
            withCents.findAll(text).filterNot { isPackSize(text, it.range.first) }.forEach { m -> parseCents(m.groupValues[1].replace(",", "") + "." + m.groupValues[2])?.let(found::add) }
            // "₱112.0": the second of two small zeros was missed. Centavos are always two digits.
            if (found.isEmpty()) oneZero.find(text)?.let { m -> parseCents(m.groupValues[1].replace(",", "") + ".00")?.let(found::add) }
            // "₱12 50": pesos and centavos with a gap, before "₱12" is taken alone.
            if (found.isEmpty()) spaced.find(text.trim())?.let { m -> parseCents("${m.groupValues[1]}.${m.groupValues[2]}")?.let(found::add) }
            if (found.isEmpty()) pence.find(text.trim())?.let { found += it.groupValues[1].toLong() }
            val apart = found.isNotEmpty()
            if (found.isEmpty()) wholeWithSign.findAll(text).filterNot(::isFeet).forEach { m -> m.groupValues[1].ifEmpty { m.groupValues[2] }.toLongOrNull()?.let { found += it * 100 } }
            found.forEachIndexed { i, cents ->
                // "WAS 110.00 NOW 98.00" read as one line: the last amount is the price.
                val k = if (kind == PriceKind.OLD && found.size > 1 && i == found.lastIndex && nowWord.containsMatchIn(text)) PriceKind.MAIN else kind
                hits += PriceHit(cents, line.box, base, k, line, sure = apart)
            }
        }
        // Big pesos with small raised centavos ("45" then "75" up and to its right).
        val withThousands = Region.country.decimals > 0 && !Region.country.small
        val bigs = lines.filter { l -> l.text.trim().let { bigNumber.matches(it) || withThousands && bigThousands.matches(it) } }
        val smalls = lines.filter { smallCents.matches(it.text.trim()) }
        for (big in bigs) {
            // After "1," the cents can sit half over the comma.
            val small = smalls.firstOrNull { s ->
                s.height < big.height * 0.8 &&
                    s.left >= big.right - big.height / (if (big.text.trim().last() in ".,") 2 else 3) && s.left - big.right < big.height &&
                    s.top >= big.top - big.height / 3 && s.top < big.top + big.height / 2
            } ?: continue
            val cents = parseCents(big.text.filter(Char::isDigit) + "." + small.text.filter(Char::isDigit)) ?: continue
            hits.removeAll { it.line === big || it.line === small }
            hits += PriceHit(cents, big.box.union(small.box), big.height * 1.3f, PriceKind.MAIN, big, sure = true)
        }
        // Unit prices can be tiny ("₱0.27/G") and still check the price; anything else under 50 centavos is noise.
        // Amounts in the hundred thousands are real where money is counted that way, and are printed with separators.
        return hits.filter { it.cents in 50..5_000_000 || it.sure && it.cents in 10..49 && pence.matches(it.line.text.trim()) ||
            it.sure && it.cents in 5_000_000..1_000_000_000 && it.line in separated || (it.kind == PriceKind.UNIT && it.cents in 1..49) }
    }

    /** Whether the number at [at] is a pack's size. With a currency mark in front it's money: "₱0.28 ML". */
    private fun isPackSize(text: String, at: Int): Boolean {
        val m = sized.matchAt(text, at) ?: return false
        // Where groceries are cheap, "3,99KG" is likelier a price per kilo with its slash lost.
        if (Region.country.small && m.value.endsWith("KG", ignoreCase = true)) return false
        return !signBefore.containsMatchIn(text.substring(0, at))
    }

    /** "6FT" is forints only in Hungary; anywhere else it's a length. */
    private fun isFeet(m: MatchResult) = m.groupValues[2].isNotEmpty() && Region.country.code != "HU" && m.value.endsWith("FT", ignoreCase = true)

    // A mark after the number may be a speck, but "500G" is a size.
    private val bare = Regex("""^\D{0,2}\s?(\d{2,5})(?:\s?[^\d%GgL])?$""")

    /**
     * No money read at all, but one number printed far bigger than everything else ("95" on a fruit card, or "₱140"
     * with the sign misread as "F140"): that's the price, in whole pesos.
     */
    fun bareNumber(lines: List<OcrLine>): List<PriceHit> {
        val candidates = lines.filter { bare.matches(it.text.trim()) }
        val big = candidates.maxByOrNull { it.height } ?: return emptyList()
        // A sign on its own, taller than the number: what's between them is hidden by glare or a hand, so this isn't it.
        if (lines.any { loneSign.matches(it.text.trim()) && it.height > big.height * 1.3f && it.right < big.left && big.top < it.top + it.height && it.top < big.top + big.height }) return emptyList()
        val rest = lines.filter { it !== big }.map { it.height }.sorted()
        val usual = if (rest.isEmpty()) 0 else rest[rest.size / 2]
        if (rest.isNotEmpty() && big.height < usual * 1.6f) return emptyList()
        val pesos = bare.find(big.text.trim())!!.groupValues[1].toLong()
        return listOf(PriceHit(pesos * 100, big.box, big.height.toFloat(), PriceKind.MAIN, big))
    }

    private val pointThousands = Regex("""(?<![\d.,])(\d{1,3})\.(\d{3})([.,]\d{2})(?!\d)""")
    private val spaceThousands = Regex("""(₱|PHP|\bP)\s?(\d{1,3}) (\d{3}[.,]\d{2})(?!\d)""", RegexOption.IGNORE_CASE)

    /**
     * Thousands written the other ways: "1.299.00" (a point for the comma) and "₱1 299.00" (a space) are both
     * ₱1,299.00, not ₱299.00 or ₱1.
     */
    fun thousands(text: String): String =
        text.replace(pointThousands, "$1,$2$3").replace(spaceThousands, "$1$2,$3")

    private val thirdAfterComma = Regex("""(?<![\d.,])(\d{1,2}),(\d{2})\d(?![\d.,])""")
    private val thirdAfterPoint = Regex("""(?<![\d.,])(\d{1,2})\.(\d{2})\d(?![\d.,])""")
    private val signBetween = Regex("""(?<!\d)(\d{1,4})\s?([€£])\s?(\d{2})(?![\d.,])""")
    private val signTight = Regex("""(?<!\d)(\d{1,4})([€£])\s?(\d{2})(?![\d.,])""")
    private val commaCents = Regex("""(?<![\d.,])(\d{1,3}(?:\.\d{3})+),(\d{2})(?!\d)""")
    private val thousandsDash = Regex("""(?<![\d.,])(\d{1,3}(?:[.,]\d{3})+)[.,]\s?[-–—]+(?!\s?\d)""")
    private val dash = Regex("""(?<![\d.,])(\d{1,5})[.,]\s?[-–—]+(?!\s?\d)""")
    private val onlyThousands = Regex("""(?<![\d.,])([1-9]\d{0,2}(?:\.\d{3})+|[1-9]\d{0,2}(?:,\d{3})+)(?![\d.,]|\s?(?:KG|G|MG|MCG|IU|L|ML|CL|LTR|OZ|SHEETS?|PULLS)\b)""", RegexOption.IGNORE_CASE)

    /**
     * Prices as other countries print them, turned into the one form read here: "2€45" and "1.299,00" to a point before
     * the cents, "2.–" to 2.00, and "$1.290", "Rp 3.100", "¥1,280" (separators only between thousands) to whole amounts.
     */
    fun world(text: String): String = native(text)
        // "1.290" where a carton of milk costs 1.29: a third decimal, not a thousand.
        .let { t -> if (!Region.country.small) t else t.replace(if (Region.country.comma) thirdAfterComma else thirdAfterPoint, "$1.$2") }
        // Where the sign goes in front, "SIZE 4 £12" is £12, not 4.12.
        .replace(if (Region.country.after) signBetween else signTight, "$1.$3 $2")
        .replace(commaCents) { it.groupValues[1].replace('.', ',') + "." + it.groupValues[2] }
        .replace(thousandsDash) { it.groupValues[1].replace('.', ',') + ".00" }
        .replace(dash, "$1.00")
        .replace(onlyThousands) { it.value.replace('.', ',') + ".00" }

    private val strayQuote = Regex("""^(\D{0,3}\d{1,4}[.,])\s*["'“”´`*]+$""")
    private val thaiB = Regex("""^\s*B\s?(?=\d)""")

    /** Arabic and Thai digits as 0-9, without the unseen marks for the direction of writing; and a Thai tag's ฿ back from the B or 8 it's read as. */
    fun native(text: String): String {
        var t = if (text.all { it.code < 0x80 }) text else text.filterNot { it in "\u200E\u200F\u061C" || it in '\u202A'..'\u202E' }.map { c ->
            when {
                c in '٠'..'٩' -> '0' + (c - '٠'); c in '۰'..'۹' -> '0' + (c - '۰'); c in '๐'..'๙' -> '0' + (c - '๐')
                c in '０'..'９' -> '0' + (c - '０'); c == '٫' -> '.'; c == '٬' || c == '，' -> ','; c == '￥' -> '¥'; else -> c
            }
        }.joinToString("")
        // A big "1," before raised cents, with specks read as quotes: 1,"
        t = strayQuote.replace(t, "$1")
        if (Region.country.code == "TH") t = t.replace(thaiB, "฿")
        return t
    }

    private val memberWords = Regex("""CLUBCARD|\bNECTAR\b|\bMEMBERS?\b(?!\W?S?\s*VALUE)|WITH\s+(YOUR\s+)?CARD|CARD\s+PRICE|LOYALTY|LIDL PLUS|\bCLUB\s+PRICE|PRIX\s+CARTE|AVEC\s+(LA\s+)?CARTE|\bSOCIOS?\b|\bCLIENTE|FIDATY|BONUSKORT|MEDLEM|KARTĄ|ПО КАРТЕ|С КАРТОЙ|会员|會員|会員|회원|สมาชิก|الأعضاء""", RegexOption.IGNORE_CASE)
    /** "Clubcard Price", "SALE with Card", "会员价": the price beside it needs the store's card. */
    fun isMember(text: String): Boolean = memberWords.containsMatchIn(text)

    private val taxed = Regex("""税込|稅込|TAX\s?IN""", RegexOption.IGNORE_CASE)
    private val untaxed = Regex("""税抜|税別|本体|TAX\s?EX""", RegexOption.IGNORE_CASE)
    fun isTaxed(text: String): Boolean = taxed.containsMatchIn(text)
    fun isUntaxed(text: String): Boolean = untaxed.containsMatchIn(text)

    private val fromPieces = Regex("""(?:PARTIR DE|DESDE|\bFROM|\bMIN\.?|\bAB|\bDÈS|\bLEVE|\bBUY)\s*(\d{1,3})\s*(?:UN|UDS?|PCS?|PIECES|PIEZAS|ST|STK|STÜCK|OR MORE|\+)|(\d{1,3})\s*(?:OR MORE|& UP|AND UP)|(\d{1,3})\s*\+\s*(?:PCS?|PIECES|UN)|^\W*(\d{1,3})\s*\+(?!\s*[A-Z])|(\d{1,3})\s*(?:PCS?|PIECES)\s*(?:\+|OR MORE|& UP|UP\b)""", RegexOption.IGNORE_CASE)
    /** "A PARTIR DE 6 UN.", "6 PCS & UP": how many pieces the wholesale price starts from. Not "SPF 50+" or "3+ YEARS". */
    fun wholesaleFrom(text: String): Int? = fromPieces.find(text)?.takeIf { plus.find(text) == null }?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it in 2..200 }

    private val deposit = Regex("""(?:PFAND|DEPOSIT|\bCRV\b|STATIEGELD|CONSIGNE|\bPANT\b|KAUCJA)\D{0,12}(\d{1,2}[.,]\d{2})(?!\d)""", RegexOption.IGNORE_CASE)
    /** "zzgl. Pfand 0,25": the bottle deposit paid on top. */
    fun depositIn(text: String): Long = deposit.find(text)?.let { parseCents(it.groupValues[1]) }?.takeIf { it in 1..2000 } ?: 0

    private val hundredGrams = Regex("""100\s?G""", RegexOption.IGNORE_CASE)
    private val perHundred = Regex("""(?:/|PER)\s?100\s?G\b|100\s?G당""", RegexOption.IGNORE_CASE)
    private val perPound = Regex("""(?:/|PER)\s?(?:LB|POUND)""", RegexOption.IGNORE_CASE)

    /** Whether the line has a number besides the "100 G" it's per: "₱12.5/100G" is a unit price, "PER 100 G" isn't. */
    fun hasAmount(text: String): Boolean = text.replace(hundredGrams, "").any(Char::isDigit)

    /** Grams a loose price is for when that isn't a kilo: "per 100 g", "/lb". */
    fun looseGrams(text: String): Double? = when {
        hasAmount(text) && unitPriceWords.containsMatchIn(text) && !currencyMark.containsMatchIn(text) -> null
        perHundred.containsMatchIn(text) -> 100.0
        perPound.containsMatchIn(text) -> 453.592
        else -> null
    }

    private val endWords = Regex("""\b(?:ENDS?|UNTIL|VALID|THRU|TILL|BIS|HASTA|JUSQU|FINO AL)\b|ATÉ""", RegexOption.IGNORE_CASE)
    private const val MONTHS = "JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC"
    // Not an amount: "₱5.10/100G" isn't the 10th of May.
    private val dates = Regex("""(?<![\d₱$€£¥P])(?<![₱$€£¥]\s)(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{4}|\d{2}))?(?!\d|\s?[₱$€£¥])|(\d{1,2})\s?($MONTHS)|($MONTHS)[A-Z]*\.?\s?(\d{1,2})(?!\d)""", RegexOption.IGNORE_CASE)
    /** Whether the offer's printed last day ("ENDS 13/01", "VALID DEC 1 - DEC 20") is before [today]. Without a year, the nearest such day counts. */
    fun offerOver(text: String, today: java.time.LocalDate = java.time.LocalDate.now()): Boolean {
        val from = endWords.find(text)?.range?.last ?: return false
        val g = dates.findAll(text.substring(from).take(48)).lastOrNull()?.groupValues ?: return false
        val names = MONTHS.split("|")
        var day: Int; var month: Int
        if (g[1].isNotEmpty()) {
            day = g[1].toInt(); month = g[2].toInt()
            if (Region.country.monthFirst && day <= 12 || month > 12) { val x = day; day = month; month = x }
        } else if (g[4].isNotEmpty()) { day = g[4].toInt(); month = names.indexOf(g[5].uppercase()) + 1 } else { day = g[7].toInt(); month = names.indexOf(g[6].uppercase()) + 1 }
        val year = g[3].toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        val date = runCatching { java.time.LocalDate.of(year ?: today.year, month, day) }.getOrNull() ?: return false
        val near = if (year != null) date else listOf(date.minusYears(1), date, date.plusYears(1)).minBy { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(today, it)) }
        return near.isBefore(today)
    }

    private val signs = Regex("""[€£¥₹฿₺₽₱₩₫$]|лв|ЛВ""")
    /** Whether the line is priced in the country's own money (true), another's (false), or doesn't say (null). */
    fun ownMoney(text: String): Boolean? = signs.findAll(text).map { it.value }.toList().let { found ->
        if (found.isEmpty()) null else found.any { it in Region.country.sign }
    }

    /** The sign shows but not all of the number next to it: glare or a hand is over the price. */
    fun hiddenPrice(lines: List<OcrLine>): Boolean = lines.any { s ->
        loneSign.matches(s.text.trim()) && s.height > 0 && lines.none { it !== s && it.text.any(Char::isDigit) && it.height > s.height * 0.75f && it.top < s.top + s.height && s.top < it.top + it.height }
    }
    private val loneSign = Regex("""^[₱$€£¥₹฿₺]$""")

    private fun digitsOf(s: String) = s.map {
        when (it) { 'O', 'o', 'D', 'Q', 'U' -> '0'; 'S', 's' -> '5'; 'I', 'l', '|' -> '1'; 'B' -> '8'; 'Z' -> '2'; else -> it }
    }.filter(Char::isDigit).joinToString("")

    private val number = Regex("""\d[\d.,]*""")

    /** The number on a price's line, exactly as read: "P9500" is 9500, "₱ 240" is 240. */
    fun numberIn(text: String): String = number.findAll(fixOcrDigits(text)).map { m -> m.value.filter(Char::isDigit) }
        .maxByOrNull { it.length } ?: ""

    /** A word that can't be mistaken for a number, printed beside digits so they're read the right way up. */
    const val UPRIGHT = "NAME"
    private val upright = Regex("""^.*?(?:NAME|AME|NAM|NAN[IE])\W*""", RegexOption.IGNORE_CASE)
    fun afterUpright(text: String): String = upright.replaceFirst(text, "").let { if (it.none(Char::isDigit) && it.count(Char::isLetter) > 2) "" else it }

    private val signThenNumber = Regex("""(?:$SIGN)\s?\d""", RegexOption.IGNORE_CASE)
    fun signed(text: String): Boolean = signThenNumber.containsMatchIn(text.trim())

    private val signedStart = Regex("""^((?:$SIGN)\s?)\d{1,4}$""", RegexOption.IGNORE_CASE)
    private val onlyDigits = Regex("""^\d{3,7}$""")

    /** A price read twice over, once cut short and once with its sign as a digit ("$1" and "51195" for $11⁹⁵), made one line. */
    fun oneSign(lines: List<OcrLine>): List<OcrLine> {
        for (a in lines) {
            val sign = signedStart.find(a.text.trim())?.groupValues?.get(1) ?: continue
            val b = lines.firstOrNull { b ->
                b !== a && onlyDigits.matches(b.text.trim()) && kotlin.math.abs(b.left - a.left) < a.height * 0.4f && b.right > a.right && b.top < a.top + a.height / 2 && a.top < b.top + b.height / 2 &&
                    b.text.trim().drop(1).startsWith(a.text.trim().drop(sign.length).trim())
            } ?: continue
            return lines.filter { it !== a }.map { if (it === b) b.copy(text = sign + b.text.trim().drop(1)) else it }
        }
        return lines
    }

    /**
     * The price from its big and small print read apart: [big] and [small] as the camera read each, [read] the number
     * as first read off the whole line, [wide] whether the small print has room for two digits. Null when they don't
     * add up, so a doubtful frame never becomes a price. [signed]: the whole line shows a currency sign right before the
     * number, so one digit more in front of the big print is that sign misread ("R17" as "117").
     */
    fun compose(read: String, big: String, small: String, wide: Boolean, signed: Boolean = false): Long? {
        val s = digitsOf(small.filter { !it.isWhitespace() }.let { if (it.any(Char::isDigit) || it.all { c -> c in "OoDQU." }) it else "" })
        // Take the sign off before letters that look like digits are turned into them.
        val b = digitsOf(big.uppercase().removePrefix("PHP").trimStart { !it.isDigit() && it !in "OSIZB" }).let { d ->
            if (signed && d.length >= 2 && !read.startsWith(d) && read.startsWith(d.drop(1)) && (read.length == d.length - 1 || read.length == d.length + 1)) d.drop(1) else d
        }
        fun price(pesos: String, cents: String) = pesos.toLongOrNull()?.let { it * 100 + cents.toLong() }?.takeIf { it in 50..5_000_000 }
        val rest = if (b.isNotEmpty() && read.startsWith(b)) read.removePrefix(b) else null
        return when {
            s.length == 2 && rest != null && (rest.length <= 2) && (rest.isEmpty() || s.startsWith(rest) || rest.length == 1 && s.endsWith(rest) || rest.all { it == '0' } && s == "00") -> price(b, s)
            // The big print wasn't read alike, but the whole line ends in just these centavos.
            s.length == 2 && read.length >= 3 && read.endsWith(s) && (b.isEmpty() || b.length == read.length - 2) -> price(read.dropLast(2), s)
            // One of two small zeros missed.
            s.length <= 1 && wide && rest != null && rest.isNotEmpty() && (rest + s).all { it == '0' } && rest.length <= 2 -> price(b, "00")
            // The first centavo digit went with the big ones.
            s.length == 1 && !wide && read.length >= 4 && read == b + s -> price(read.dropLast(2), read.takeLast(2))
            // Small print that isn't a number ("/KG"): whole pesos.
            small.any(Char::isLetter) && s.isEmpty() && read == b -> price(b, "00")
            else -> null
        }
    }

    /**
     * The ink shows small print after the big, but it couldn't be read apart ("$3⁴²"): the last two digits are cents, if
     * they can't be a pair of zeros with one missed.
     */
    fun smallAtEnd(read: String): Long? =
        if (read.length in 3..6 && !read.endsWith("0")) read.toLong().takeIf { it in 50..5_000_000 } else null

    /**
     * "₱5500" when the print couldn't be told apart: the likelier reading, and the other to offer. From ₱1,000 with no
     * comma it's likelier centavos run together.
     */
    fun unsure(cents: Long): Pair<Long, Long?> {
        if (Region.country.decimals == 0) return cents to null
        val other = when {
            cents % 100 != 0L || cents < 10_000 -> null
            // Where nothing in the shop costs a hundred, "342" is 3.42.
            Region.country.small -> return cents / 100 to cents
            // "950": ₱95.0⁰ with a zero missed is likelier than ₱9.50.
            cents < 100_000 && cents % 1000 == 0L && cents % 10_000 != 0L -> cents / 10
            else -> cents / 100
        }
        return if (other != null && cents >= 100_000) other to cents else cents to other
    }

    private val longCode = Regex("""\d{20,22}""")

    /**
     * The price a shelf tag's long barcode number carries ([BarcodeKinds.shelf]), when it's the same price as [cents]
     * give or take where the point goes or centavos that weren't read. Null when the tag has no such number.
     */
    fun byShelfCode(cents: Long, texts: List<String>): Long? = texts.firstNotNullOfOrNull { t ->
        val code = longCode.find(t.replace(" ", "").replace('O', '0'))?.value ?: return@firstNotNullOfOrNull null
        code.takeLast(8).toLong().takeIf { it in 50..5_000_000 && (it == cents || it * 100 == cents || it * 10 == cents || it == cents * 100 || it / 100 == cents / 100) }
    }

    /** Of [cents] and [alt], the one near what this item cost last time; null when neither or both are. */
    fun byLastTime(cents: Long, alt: Long, last: Long): Long? {
        fun near(c: Long) = kotlin.math.abs(c - last) <= last * 0.35
        return when { near(cents) && !near(alt) -> cents; near(alt) && !near(cents) -> alt; else -> null }
    }

    /** Whether the tag's own unit price agrees with [cents]: then the price is surely right. */
    fun unitAgrees(cents: Long, unitCents: Long, unitText: String, sizeText: String): Boolean {
        val size = sizeOf(sizeText) ?: return false
        val per = perUnitOf(unitText) ?: return false
        return unitCents > 0 && kotlin.math.abs(cents / size * per - unitCents) <= maxOf(1.0, unitCents * 0.06)
    }

    private val sizeIn = Regex("""(?:(\d{1,2})\s?[X×]\s?)?(\d+(?:[.,]\d+)?)\s?(KG|G|ML|LTR|L)\b""")
    private val perUnit = Regex("""/\s?(100\s?G|KG|G|ML|LTR|L|KILO)\b|PER\s?(100\s?G|KG|KILO|G|ML|LTR|L)\b""")
    private val withPoint = Regex("""\d[.,]\d{2}(?!\d)""")

    /** Grams or millilitres in a size like "100G", "1KG", "3X135G" or "1.5L". */
    fun sizeOf(text: String): Double? {
        val m = sizeIn.find(text.uppercase()) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: 1
        val small = m.groupValues[3] == "G" || m.groupValues[3] == "ML"
        // "1,000ML" is a thousand; "1,5L" is one and a half.
        val q = m.groupValues[2].let { if (small && it.substringAfter(',', "").length == 3) it.replace(",", "") else it.replace(',', '.') }.toDoubleOrNull() ?: return null
        val unit = if (small) 1.0 else 1000.0
        return (n * q * unit).takeIf { it > 0 }
    }

    /** Grams or millilitres that a unit price is for: "/G" 1, "/100G" 100, "/KG" 1000. */
    fun perUnitOf(text: String): Double? {
        val m = perUnit.find(text.uppercase()) ?: return null
        val u = (m.groupValues[1].ifEmpty { m.groupValues[2] }).replace(" ", "")
        return when (u) { "G", "ML" -> 1.0; "100G" -> 100.0; "KG", "KILO", "L", "LTR" -> 1000.0; else -> null }
    }

    /**
     * A second check on "₱5500" for "₱55⁰⁰": when the tag's own unit price ("₱0.55/G" for 100G) says the amount
     * read is a hundred times too big, the last two digits were centavos. A price printed with a point is trusted.
     */
    fun checkedByUnitPrice(cents: Long, priceText: String, unitCents: Long, unitText: String, sizeText: String): Long {
        if (withPoint.containsMatchIn(fixOcrDigits(priceText))) return cents
        val size = sizeOf(sizeText) ?: return cents
        val per = perUnitOf(unitText) ?: return cents
        fun fits(c: Long) = unitCents > 0 && kotlin.math.abs(c / size * per - unitCents) <= maxOf(1.0, unitCents * 0.06)
        val smaller = cents / 100
        return if (!fits(cents) && smaller >= 50 && fits(smaller)) smaller else cents
    }

    private val perKiloWords = Regex("""/\s?(KG|KILO)\b|\bPER\s?(KG|KILO)\b|\bKADA\s?KILO\b""", RegexOption.IGNORE_CASE)

    /** "PER KILO", "/KG": the price is for a kilo. */
    fun perKilo(text: String): Boolean = perKiloWords.containsMatchIn(text)

    /**
     * Whether a percent promo is already in the price shown: the price is the old price with the percent off. Only
     * when an old price is printed can this be told.
     */
    fun alreadyOff(promo: Promo.PercentOff, cents: Long, oldCents: List<Long>): Boolean = oldCents.any { old ->
        old > cents && kotlin.math.abs(old * (100 - promo.percent) / 100.0 - cents) <= maxOf(100.0, old * 0.01)
    }

    fun kindOf(text: String): PriceKind = when {
        unitPriceWords.containsMatchIn(text) -> PriceKind.UNIT
        savingsWords.containsMatchIn(text) || amountOff.containsMatchIn(text) -> PriceKind.SAVINGS
        oldPriceWords.containsMatchIn(text) || gluedReg.containsMatchIn(text) -> PriceKind.OLD
        bundleWords.containsMatchIn(text) || buyTake.containsMatchIn(text.uppercase()) -> PriceKind.PROMO
        else -> PriceKind.MAIN
    }

    private val digitRun = Regex("""[\dOoSsIlB][\dOoSsIlB.,]*[\dOoSsIlB]""")
    private val litres = Regex("""\d{1,2}[.,]\d{1,2}l""")

    /** Price digits misread as letters, only inside number-looking runs: "4S.7O" → "45.70". The l of "1.25l" is litres. */
    fun fixOcrDigits(text: String): String =
        digitRun.replace(text) { m ->
            val run = m.value
            val digits = run.count { it.isDigit() }
            if (digits * 2 < run.count { it.isLetterOrDigit() }) run
            else if (litres.matches(run) && !signBefore.containsMatchIn(text.substring(0, m.range.first))) run
            else run.map {
                when (it) { 'O', 'o' -> '0'; 'S', 's' -> '5'; 'I', 'l' -> '1'; 'B' -> '8'; else -> it }
            }.joinToString("")
        }

    private const val AMOUNT = """(?:\d{1,3}(?:[.,]\d{3})+|\d{1,6})[.,]\d{2}(?!\d)"""
    private val money = Regex("""(?:(?:$SIGN)\s?|(?!$SIZED))$AMOUNT(?:\s?(?:$SIGN_AFTER))?|(?:$SIGN)\s?\d{1,5}\b""", RegexOption.IGNORE_CASE)
    private val origin = Regex("""^\W*(PRODUCT|PRODUCE|MADE|GROWN|IMPORTED|PACKED|DISTRIBUTED|MFD)\b.*\b(OF|IN|FROM|BY)\b|^\W*LOCAL(\W|DAVAO|$)""", RegexOption.IGNORE_CASE)

    private val slashUnit = Regex("""\s/\s?\w+""")
    private val gaps = Regex("""\s+""")

    /** The line with its money amounts (and "/KG"-style units right after them) taken out. */
    fun withoutMoney(text: String): String =
        money.replace(text, " ").replace(slashUnit, " ").replace(gaps, " ").trim()

    private val packSize = Regex("""^\d{1,2}X\d+(\.\d+)?(G|KG|ML|L|LTR)$|^X\d{1,2}$|^\d{1,2}X$""")

    /** A line that is only a pack size: "100G", "3X135G", "12ML X6". */
    fun isSize(text: String): Boolean {
        val words = text.uppercase().split(gaps).filter { it.isNotBlank() }
        return words.isNotEmpty() && words.any { w -> w.any(Char::isLetter) } &&
            words.all { sizeWord.matches(it) || packSize.matches(it) }
    }

    private fun isWide(c: Char) = c in '\u3040'..'\u30FF' || c in '\u4E00'..'\u9FFF' || c in '\uAC00'..'\uD7AF'
    private val nativeLabel = Regex("""^(促銷|促销|特價|特价|售價|零售价|价格|仅|特売|広告の品|お買得|価格|할인|특가|판매가|가격|ราคา|ลดราคา|พิเศษ|บาท|السعر|عرض|جنيه|ريال|درهم|ЦЕНА|СКИДКА|АКЦИЯ|РУБ|ЛВ)""", RegexOption.IGNORE_CASE)
    private val nativeUnit = Regex("""^[\d.,*xX×%/a-zA-Z]*(円|元|원|당|盒|入|袋|瓶|個|本|枚|입|개|บาท)?[\d.,]*(円|元|원)?$""")

    // What clothes and shoes tags print besides the name. Whole lines only: "100% COTTON TOWEL" and "HIP FLASK 200ML" are names.
    private const val FIBRE = """(?:COTTON|POLYESTER|NYLON|POLYAMIDE|ELASTANE|SPANDEX|LYOCELL|TENCEL|MODAL|RAYON|VISCOSE|ACRYLIC|LINEN|RAMIE|WOOL|CASHMERE|SILK|CUPRO|LEATHER|POLYURETHANE|DOWN|FEATHERS?)"""
    private val fabric = Regex("""^\W*(?:\d{1,3}\s?%\s*(?:RECYCLED\s+|ORGANIC\s+)?$FIBRE\W*)+$""", RegexOption.IGNORE_CASE)
    private val garmentPart = Regex("""^\W*(?:BODY|SHELL|LINING|POCKET(?: LINING)?|RIB|SLEEVES?|TRIM|FILLING|PADDING|OUTER|INNER|COLLAR|CUFFS?|HOOD|UPPER|SOLE|INSOLE|OUTSOLE|FABRIC)(?:\s(?:PART|FABRIC|LINING))?\s*[/:]\W*$""", RegexOption.IGNORE_CASE)
    private const val LETTER_SIZE = """(?:X{0,3}[SML]|[2-6]XL)"""
    private val measure = Regex("""^\W*(?:$LETTER_SIZE\s+)?(?:BUST|CHEST|WAIST|HIPS?|INSEAM|HEIGHT|LENGTH|NECK|FOOT LENGTH)\W*\d{2,3}(?:\s?(?:CM|IN))?(?:\W{1,3}\d{2,3})?\s?(?:CM|IN)?\W*$""", RegexOption.IGNORE_CASE)
    private val garmentSize = Regex("""^\W*SIZE\W*(?:$LETTER_SIZE|\d{1,3}(?:[.,]5)?|FREE|ONE)?\W*$""", RegexOption.IGNORE_CASE)

    /** "65% POLYESTER", "BODY/", "Bust 77-83cm", "SIZE M": about the garment, never its name. */
    fun isGarmentNote(text: String): Boolean = fabric.matches(text) || garmentPart.matches(text) || measure.matches(text) || garmentSize.matches(text)

    private val notWord = Regex("""[^A-Z0-9%.]+""")
    private val notLetters = Regex("[^A-Z]+")

    /** Could this line be (part of) a product name? */
    fun isNameLike(text: String): Boolean {
        if (origin.containsMatchIn(text) || isMember(text) || isTaxed(text) || isUntaxed(text) || nativeLabel.containsMatchIn(text.replace(" ", ""))) return false
        // Chinese, Japanese and Korean names can be two characters.
        if (text.count(::isWide) >= 2 && !nativeUnit.matches(text.replace(" ", ""))) return true
        if (codeOrDate.containsMatchIn(text) && text.count { it.isLetter() } < 8) return false
        val chars = text.filter { !it.isWhitespace() }
        if (chars.length < 3) return false
        val letters = chars.count { it.isLetter() || it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK }
        if (letters < 3 || letters < chars.length * 0.5) return false
        if (isLabel(text) || isGarmentNote(text)) return false
        // Letters the word lists below know nothing about.
        if (text.count { it.isLetter() && it.code > 0x24F } >= 3) return true
        val upper = text.uppercase()
        val words = upper.split(notWord).map { it.trim('.') }.filter { it.isNotBlank() }
        // "AEGPL0900": a crossed-out price, not a word.
        if (words.size == 1 && words[0].count(Char::isDigit) >= 3) return false
        if (words.isNotEmpty() && words.all { it in stopWords || sizeWord.matches(it) || it.all(Char::isDigit) }) return false
        if (buyTake.containsMatchIn(upper) || bNtN.containsMatchIn(upper) || percentOff.containsMatchIn(upper)) return false
        return true
    }

    // What tags print around the product: headings, field names, the store itself. Never the product's name.
    private val labels = listOf(
        "UNITPRICE", "TOTALPRICE", "PRICE", "TOTAL", "NETWT", "NETWTKG", "NETWEIGHT", "USEBY", "PRICEKG", "PRICEPERKG", "MEATDEPT",
        "PACKEDON", "BESTBEFORE", "FRESHPRODUCE", "SEAFOOD", "PROMOPRICE", "MEMBERPRICE", "REGULARPRICE", "REGULAR", "VATINCL",
        "VATINCLUSIVE", "SUPERMARKET", "HYPERMARKET", "MEGAMALL", "SAVEMORE", "SMSUPERMARKET", "SMMAKATI", "PERPIECE", "PERKILO",
        "QUALITYPRODUCTS",
    )

    // "/PC" under the centavos, its slash read as a letter.
    private val pieces = Regex("""^[I1l|/J]?\s?PCS?$""", RegexOption.IGNORE_CASE)

    /** A field name or heading ("UNIT PRICE", "MEGAMALL"), even with a letter or two misread ("UNTT PRICE", "USE EY"). */
    fun isLabel(text: String): Boolean {
        val key = latin(text).uppercase().filter(Char::isLetter)
        if (key.startsWith("VAT") || pieces.matches(text.trim())) return true
        // Any word like PRICE ("TOTAL PRICE" read as "5T88 TOTR PRIE") makes it a field; RICE is food, PRIDE a soap.
        if (text.uppercase().split(notLetters).any { it.length in 4..5 && it != "RICE" && it != "PRIDE" && distance(it, "PRICE") <= 1 }) return true
        if (key.length < 5) return false
        return labels.any { l -> kotlin.math.abs(l.length - key.length) <= 2 && distance(key, l) <= (if (l.length <= 6) 1 else l.length / 4) }
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1); next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + (if (a[i - 1] == b[j - 1]) 0 else 1))
            row = next
        }
        return row[b.length]
    }

    private val zeroInWord = Regex("""(?<=[A-Z]{2})0(?=[A-Z]|\b)""")
    fun clean(text: String): String = latin(text).replace(gaps, " ").trim().trim('|', '-', '•', '·', ':').trim().uppercase()
        .replace(zeroInWord, "O")

    // Greek and Cyrillic letters the camera sometimes returns for Latin ones that look the same ("ΒANANA").
    private val lookAlikes = mapOf(
        'Α' to 'A', 'Β' to 'B', 'Ε' to 'E', 'Ζ' to 'Z', 'Η' to 'H', 'Ι' to 'I', 'Κ' to 'K', 'Μ' to 'M', 'Ν' to 'N',
        'Ο' to 'O', 'Ρ' to 'P', 'Τ' to 'T', 'Υ' to 'Y', 'Χ' to 'X', 'ο' to 'o', 'ν' to 'v', 'α' to 'a', 'ι' to 'i',
        'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H', 'О' to 'O', 'Р' to 'P', 'С' to 'C',
        'Т' to 'T', 'У' to 'Y', 'Х' to 'X', 'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x',
        'у' to 'y', 'і' to 'i', 'ʙ' to 'B', 'ʜ' to 'H', 'ɪ' to 'I', 'ʟ' to 'L', 'ɴ' to 'N', 'ʀ' to 'R', 'ß' to 'B',
    )

    /** Look-alike letters from other alphabets turned into the Latin ones on the tag. */
    fun latin(text: String): String = if (Region.country.script == Script.CYRILLIC || text.all { it.code < 0x80 }) text else text.map { lookAlikes[it] ?: it }.joinToString("")

    /** One key for a name however the camera read it this time: spacing and look-alike letters don't matter. */
    fun nameKey(name: String): String = name.uppercase().filter { it.isLetterOrDigit() }.replace('0', 'O').replace('1', 'I').replace('5', 'S')

    fun promo(text: String): Promo? {
        val t = text.uppercase().replace(gaps, " ")
        (buyTake.find(t) ?: bNtN.find(t))?.let { m ->
            val buy = m.groupValues[1].toInt(); val take = m.groupValues[2].toInt()
            if (buy in 1..9 && take in 1..9) return Promo.BuyTake(buy, take)
        }
        plus.find(t)?.let { m -> return Promo.BuyTake(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
        percentOff.find(t)?.let { m ->
            val p = (m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] }).toIntOrNull()
            if (p != null && p in 1..90) return Promo.PercentOff(p)
        }
        bundle.find(t)?.let { m ->
            val count = m.groupValues[1].toInt()
            val price = parseCents(m.groupValues[2].replace(',', '.'))
            if (count in 2..20 && price != null && price > 0) return Promo.Bundle(count, price)
        }
        return null
    }
}

/** Friendly names for the barcode kinds the scanner reads. */
object BarcodeKinds {
    const val EAN_13 = "EAN-13"
    const val UPC_A = "UPC-A"

    /**
     * One key per product, however it was printed: a 12-digit UPC-A is the same product as its 13-digit EAN form
     * with a leading zero. [weighed] is what the code says as a weighed-goods sticker, when it is one.
     */
    fun key(value: String, format: String?, weighed: Weighed? = null): String {
        val v = value.trim()
        weighed?.let { return it.itemKey }
        shelf(v)?.let { return it.itemKey }
        return if (format == UPC_A && v.length == 12 && v.all(Char::isDigit)) "0$v" else v
    }

    /**
     * A store's own sticker for weighed meat, fish and produce: an EAN-13 starting with 2, usually laid out as
     * 2 + item code + the price in centavos (5 digits) + check digit. Layouts differ by scale.
     */
    data class Weighed(val itemKey: String, val priceCents: Long)

    /**
     * A shelf tag's own long barcode (SM's): the product's 13-digit code with a zero in front, then its price in
     * centavos over 8 digits, as in 0 4802222040736 00007350 for ₱73.50.
     */
    fun shelf(value: String): Weighed? {
        val v = value.filter(Char::isDigit)
        if (v.length != 22 || value.any(Char::isLetter)) return null
        val price = v.takeLast(8).toLong()
        return if (price in 50..5_000_000) Weighed(itemKey = v.substring(1, 14), priceCents = price) else null
    }

    fun weighed(value: String): Weighed? {
        val v = value.trim()
        if (v.length != 13 || v[0] != '2' || !v.all(Char::isDigit)) return null
        return Weighed(itemKey = "W" + v.substring(0, 7), priceCents = v.substring(7, 12).toLong())
    }

    /**
     * [weighed], if the tag it's on is one: priced by weight, or for one of [prices] give or take a misread digit or its
     * centavos. Clothes shops number their own goods from 2 as well, and there it's only a number.
     */
    fun weighedFor(value: String, prices: List<Long>, byWeight: Boolean): Weighed? = weighed(value)?.takeIf { w ->
        fun close(p: Long): Boolean {
            val a = p.toString(); val b = w.priceCents.toString()
            return p == w.priceCents * 100 || w.priceCents == p * 100 || a.length == b.length && a.indices.count { a[it] != b[it] } <= 1
        }
        byWeight || prices.any(::close)
    }
}
