package com.receiptify.app.scan

import com.receiptify.app.data.Promo

/**
 * A tag with two prices, and only the shopper knows which one they'll pay: with the store's card or without, before tax
 * or after. [now] says what the price shown is, [label] and [cents] what the other one is.
 */
data class Choice(val label: String, val cents: Long, val now: String)

/** What one camera frame says about the tag being aimed at. Boxes are in the frame's pixels. */
data class FrameReading(
    val price: PriceHit? = null,
    val name: String? = null,
    val nameBox: Box? = null,
    val promo: Promo? = null,
    /** The tag's own edges, found by its colour; null when they couldn't be told apart. */
    val shape: Quad? = null,
    /** The price is per kilo ("PER KILO", "₱95.00/KG"), so what's paid depends on the weight. */
    val perKilo: Boolean = false,
    /** The other way to read the price, when the print couldn't settle it ("₱55.00" or "₱5,500.00"). */
    val alt: Long? = null,
    /** Another tag's price is in view too, so only the one under the middle of the box counts. */
    val crowded: Boolean = false,
    /** Everything printed on the tag, together: where the tag is when its edges can't be told. */
    val tag: Box? = null,
    /** The tag's unit price agrees with the price: no doubt about centavos. */
    val priceSure: Boolean = false,
    val choice: Choice? = null,
    /** Bottle deposit, paid on top. */
    val deposit: Long = 0,
    /** The tag is in parts with room between them (two panels, or a long one with its edges unseen): [tag] is where it is. */
    val panels: Boolean = false,
    /** The same digits are printed elsewhere on the tag with a point before the last two. */
    val echoed: Boolean = false,
)

/** The text wholly inside the box, and whether some was cut off by its edge (the tag doesn't fit). */
data class Inside(val lines: List<OcrLine>, val cut: Boolean)

/**
 * Reads the one tag being aimed at, name and price first:
 *
 * 1. The price is the money amount nearest the aim point, bigger ones winning ties, and the one read a moment ago
 *    winning over a new one. Unit prices ("P0.28/G"), savings ("SAVE 10.00") and old prices ("REG P110.00") are
 *    never the price.
 * 2. The tag's edges are found by the colour of the paper around that price ([shapeOf]). Only text inside them can
 *    be the name, so a heading or the next label never is.
 * 3. Without clear edges, every price in view competes for the text around it, so a neighbouring label's name goes
 *    to its own price. On a label the name sits above the price (often starting far to its left) or below it.
 *    A long, narrow tag (clothes) whose edges can't be told is followed up line by line instead ([column]).
 * 4. Of the text that belongs to the price, the name is the biggest wordy lines, read top to bottom: the small
 *    print (origin, dates, codes, "PER KILO", fabric, measurements) is left out.
 */
object TagReader {
    fun read(
        lines: List<OcrLine>,
        width: Int,
        height: Int,
        aimX: Float = width / 2f,
        aimY: Float = height / 2f,
        prefer: Box? = null,
        shapeOf: ((price: Box, others: List<Box>) -> Quad?)? = null,
        paperOf: ((Box) -> Int)? = null,
    ): FrameReading {
        if (lines.isEmpty()) return FrameReading()
        val read = TagText.priceHits(lines)
        // A number without any mark, but far bigger than every price that has one, is the price ("16⁹⁰" over "16,90 kr/lit").
        val tallest = read.filter { it.kind == PriceKind.MAIN }.maxOfOrNull { it.line.size } ?: 0f
        val bare = TagText.bareNumber(lines).filter { b -> b.line.size > tallest * 1.8f && read.none { it.line === b.line } }
        val hits = if (bare.isEmpty()) read else read.map { if (it.kind == PriceKind.MAIN) it.copy(kind = PriceKind.OLD) else it } + bare
        // The item's own price; failing that (a fruit sign showing only "₱89.75 /KG"), whatever amount there is.
        val card = cardPrices(hits, lines)
        // The name is looked for around the bigger of the two.
        val big = card?.let { (c, n) -> if (n.line.size < c.line.size * 0.7f) c else n }
        val little = card?.let { (c, n) -> if (big === c) n else c }
        val mains = (if (card != null) listOf(big!!) + hits.filter { it.kind == PriceKind.MAIN && it.line !== card.first.line && it.line !== card.second.line }
            else hits.filter { it.kind == PriceKind.MAIN })
            // "€1.99 / 15.00 kn": the one in the country's own money.
            .let { m -> if (m.any { TagText.ownMoney(it.line.text) == true }) m.filter { TagText.ownMoney(it.line.text) != false } else m }
            .ifEmpty { hits.filter { it.kind == PriceKind.OLD || it.kind == PriceKind.PROMO } }
            .ifEmpty { hits.filter { it.kind == PriceKind.UNIT && it.cents >= 50 } }
        if (mains.isEmpty()) return FrameReading()

        val reach = 0.25f * minOf(width, height)
        val target = mains.maxBy { p ->
            val d = kotlin.math.hypot(p.box.cx - aimX, p.box.cy - aimY) / reach
            // Stay on the price already being read, so the reading doesn't flick between two tags.
            val stay = if (prefer != null && p.box.cx in prefer.l - prefer.h..prefer.r + prefer.h && p.box.cy in prefer.t - prefer.h..prefer.b + prefer.h) 2.5f else 1f
            stay * p.score / (1 + d * d)
        }

        val found = shapeOf?.invoke(target.box, mains.filter { it !== target }.map { it.box })
        // The edges must hold the whole price, or they're not this tag's.
        val shape = found?.takeIf { q -> q.bounds.pad(target.box.h * 0.15f).let { it.holds(target.box.l, target.box.t) && it.holds(target.box.r, target.box.b) } }
            ?.let { q -> withBand(q, lines) }
        // A long tag whose edges can't be told, with its price at one end: the print that runs on to its other end.
        val column = if (shape != null || paperOf == null || mains.size > 1) null else column(target, lines, paperOf)
        val region = shape?.bounds?.pad(maxOf(2f, target.box.h * 0.1f)) ?: column
        val others = mains.filter { it !== target && (region == null || region.holds(it.box.cx, it.box.cy)) }
            // Much smaller and right by it: this tag's own second price (struck out, per piece), with no name of its own.
            .filter { it.line.size > target.line.size * 0.45f || cost(it.box, target.box) == Float.MAX_VALUE }
        // "2/$5" printed far bigger than "SINGLE PRICE $3.49": the text around the offer belongs to the price too.
        val offer = hits.filter { it.kind == PriceKind.PROMO && it.line.size > target.line.size * 1.5f && cost(target.box, it.box) != Float.MAX_VALUE }
        val around = offer.fold(target.box) { b, o -> b.union(o.box) }
        // Which lines belong to this price: inside the tag's edges when they were found, else nearest it.
        val owned = lines.filter { line ->
            if (line === target.line) return@filter false
            if (region != null && !region.holds(line.box.cx, line.box.cy)) return@filter false
            val mine = cost(line.box, around, bounded = region == null)
            if (mine == Float.MAX_VALUE) return@filter false
            others.none { other -> other.line !== line && cost(line.box, other.box, bounded = region == null) < mine }
        }

        // A line with an amount on it may still hold the name ("CRN CHPS BBQ 100G   55.00" on a strip label): keep
        // what's left once the amounts are taken out.
        val priceLines = hits.map { it.line }.toSet()
        // "WAS $6.00", "SAVE 10.00", "₱0.28/G": nothing in them is the name.
        val notes = hits.filter { (it.kind != PriceKind.MAIN || it.line === little?.line) && it.line !== target.line }.map { it.line }.toSet()
        val nameLines = (owned + target.line).mapNotNull { line ->
            if (line in notes) return@mapNotNull null
            // What's left of a price line is a name only if it's words, not a misread "REG".
            val text = if (line in priceLines) TagText.withoutMoney(line.text).takeIf { it.count(Char::isLetter) >= 5 } ?: "" else line.text
            if (TagText.isNameLike(text)) line.copy(text = text) else null
        }
        // On a shelf strip printed with its own words ("quality products"), the name is on the same paper as the price.
        val samePaper = if (paperOf == null) nameLines else paperOf(target.box).let { mine -> nameLines.filter { TagShape.cheb(paperOf(it.box), mine) < 70 } }
        val name = pickName(samePaper.ifEmpty { nameLines }, target.box, region)?.let { (text, box) ->
            // The pack size printed on its own line right under the name ("CRN CHPS BBQ" / "100G") belongs to it.
            val size = owned.firstOrNull { l ->
                TagText.isSize(l.text) && l.box.t >= box.b - 0.3f * l.height && l.box.t - box.b < 2.2f * l.height &&
                    l.box.l < box.r && l.box.r > box.l
            }
            if (size == null || text.contains(size.text.trim(), ignoreCase = true)) text to box
            else "$text ${TagText.clean(size.text)}" to box.union(size.box)
        }
        // The price has a panel of its own colour (white on red), so the edges found are the panel's: with no other tag in
        // view, the name is looked for all around it.
        if (name == null && shape != null && mains.none { it !== target && !region!!.holds(it.box.cx, it.box.cy) }) {
            val wide = read(lines, width, height, aimX, aimY, prefer, null, null)
            // Only right beside the panel, level with it: above or below it is the next tag.
            val panel = shape.bounds
            val beside = wide.nameBox?.let { n -> n.cy >= panel.t - panel.h * 0.6f && n.cy <= panel.b + panel.h * 0.1f && maxOf(n.l - panel.r, panel.l - n.r) < panel.w * 2.5f }
            if (beside == true) return wide
        }
        // Promo banners can sit outside the tag's own colour (a blue "LESS 20%" strip over a yellow label): any
        // line close to this price and nearer it than to any other counts for the promo.
        val rivals = mains.filter { it !== target }
        val banners = lines.filter { line ->
            if (line === target.line || line in owned) return@filter false
            val mine = cost(line.box, target.box)
            mine != Float.MAX_VALUE && rivals.none { cost(line.box, it.box) < mine }
        }
        val promoText = (owned + banners + target.line).joinToString(" ") { it.text }
        // The tag's unit price as a check on the amount: "₱5500" with "₱0.55/G" on a 100G pack is ₱55.00.
        val unit = hits.firstOrNull { it.kind == PriceKind.UNIT && it.line in owned }
        val cents = if (unit == null) target.cents
            else TagText.checkedByUnitPrice(target.cents, target.line.text, unit.cents, unit.line.text, promoText)
        // Some tags carry the price in the number under the barcode: the last word on where the centavos are.
        val coded = TagText.byShelfCode(cents, lines.filter { region == null || region.holds(it.box.cx, it.box.cy) }.map { it.text })
        // "LESS 20%" with "REG ₱206.25" and ₱165.00: the 20% is already in the price, so it isn't taken off again.
        val olds = hits.filter { it.kind == PriceKind.OLD && it.line in owned }.map { it.cents }
        val promo = TagText.promo(promoText).let { p -> if (p is Promo.PercentOff && TagText.alreadyOff(p, cents, olds)) null else p }
        val offerText = (owned + banners).joinToString(" ") { it.text }
        // From so many pieces, a lower price each: the lower of the two amounts on the tag.
        val bulk = (owned + banners + target.line).firstNotNullOfOrNull { TagText.wholesaleFrom(it.text) }?.let { n ->
            val amounts = hits.filter { it.kind != PriceKind.UNIT && it.kind != PriceKind.SAVINGS && (it.line === target.line || it.line in owned || it.line in banners) }.map { it.cents }.distinct()
            val lo = amounts.minOrNull(); val hi = amounts.maxOrNull()
            if (amounts.size == 2 && lo!! >= hi!! / 2) Promo.Wholesale(n, lo) to hi else null
        }
        // Japan prints the price before tax biggest: what's paid is the one marked 税込.
        val withTax = if (card != null) null else lines.filter { TagText.isTaxed(it.text) }.firstNotNullOfOrNull { mark ->
            hits.filter { it.line !== target.line && it.cents in cents + 1..cents * 5 / 4 }.minByOrNull { h -> if (h.line === mark) 0f else kotlin.math.hypot(h.box.cx - mark.box.cx, h.box.cy - mark.box.cy) }
        }
        val taxed = withTax?.let { if (com.receiptify.app.data.Region.country.decimals == 0) it.cents / 100 * 100 else it.cents }
        val over = (promo != null || olds.isNotEmpty()) && TagText.offerOver(offerText)
        val old = olds.filter { it > cents }.minOrNull()
        val withCard = com.receiptify.app.data.Region.memberPrice
        val regular = card?.second?.cents ?: coded ?: cents
        // "PER 100 G", "/LB": kept per kilo, like all loose goods.
        val loose = (listOf(target.line) + owned.filter { it !in priceLines && !TagText.hasAmount(it.text) }).firstNotNullOfOrNull { TagText.looseGrams(it.text) }
        val paid = when {
            card != null && withCard -> card.first.cents
            bulk != null -> bulk.second
            taxed != null -> taxed
            over && old != null -> old
            loose != null -> Math.round(regular * 1000 / loose)
            else -> regular
        }
        val choice = when {
            card != null -> if (withCard) Choice("Without card", regular, "With store card") else Choice("With card", card.first.cents, "Without store card")
            taxed != null -> Choice("Before tax", regular, "Tax included")
            over && old != null -> Choice("Offer price", regular, "Offer date has passed")
            else -> null
        }
        // Per kilo: said on the price's own line ("P140 / KG"), or on a line with no number on it ("PER KILO"); a
        // line with another amount on it ("₱51.96/KG") is only a unit price.
        val perKilo = TagText.perKilo(target.line.text) ||
            owned.any { line -> line.text.none(Char::isDigit) && TagText.perKilo(line.text) }
        return FrameReading(
            price = target.copy(cents = paid),
            name = name?.first,
            nameBox = name?.second,
            promo = bulk?.first ?: promo?.takeIf { !over },
            shape = if (card != null) null else shape,
            perKilo = perKilo || loose != null,
            choice = choice,
            // Never across to the price's own line: "zzgl. Pfand" above "1,19 €" isn't a deposit of 1,19.
            deposit = TagText.depositIn(offerText).takeIf { it > 0 } ?: TagText.depositIn(target.line.text),
            panels = card != null || taxed != null || column != null,
            echoed = cents >= 10_000 && !target.sure && hits.any { it.line in owned && it.sure && it.cents * 100 == cents },
            priceSure = choice != null || bulk != null || loose != null || target.sure || coded != null || unit != null && TagText.unitAgrees(cents, unit.cents, unit.line.text, promoText),
            tag = owned.map { it.box }.plus(target.box).plus(listOfNotNull(card?.first?.box, card?.second?.box, withTax?.box)).reduce(Box::union),
            crowded = rivals.any { other -> !(region ?: target.box.pad(target.box.h * 3)).holds(other.box.cx, other.box.cy) },
        )
    }

    /**
     * "£3.90" with "Clubcard Price £3.50" beside it: the card's price and the normal one. The card's is the one nearest
     * the words; the normal one is higher, on the same tag, and may be small and marked "REG".
     */
    private fun cardPrices(hits: List<PriceHit>, lines: List<OcrLine>): Pair<PriceHit, PriceHit>? {
        val marks = lines.filter { TagText.isMember(it.text) }
        if (marks.isEmpty()) return null
        val mains = hits.filter { it.kind == PriceKind.MAIN }
        fun far(a: Box, b: Box) = maxOf(0f, maxOf(a.l - b.r, b.l - a.r)) + maxOf(0f, maxOf(a.t - b.b, b.t - a.b))
        val card = mains.minByOrNull { h -> marks.minOf { far(it.box, h.box) } } ?: return null
        val near = card.box.h * 3.5f
        if (marks.minOf { far(it.box, card.box) } > near) return null
        val normal = hits.filter { (it.kind == PriceKind.MAIN || it.kind == PriceKind.OLD) && it.cents > card.cents && it.cents < card.cents * 4 && far(it.box, card.box) < near }
            .maxByOrNull { it.line.size } ?: return null
        return card to normal.copy(kind = PriceKind.MAIN)
    }

    /**
     * Only what's inside the box is read: text running over its edge ([inner], in the frame's pixels) belongs to
     * something partly outside it, so it's left out, and the person is told to fit the whole tag in.
     */
    fun inside(lines: List<OcrLine>, inner: Box): Inside {
        val tol = 1f
        val (kept, out) = lines.partition { l ->
            l.box.l >= inner.l - tol && l.box.t >= inner.t - tol && l.box.r <= inner.r + tol && l.box.b <= inner.b + tol
        }
        // Cut: text that crosses the edge, not text wholly outside the box.
        val cut = out.any { l ->
            l.box.r > inner.l && l.box.l < inner.r && l.box.b > inner.t && l.box.t < inner.b && l.text.count(Char::isLetterOrDigit) >= 2
        }
        return Inside(kept, cut)
    }

    /**
     * Whether the tag read covers the middle of the frame, where the box sits. The box never moves, so a tag off to
     * one side isn't the one being pointed at, even when its price is the nearest one.
     */
    fun inMiddle(r: FrameReading, width: Int, height: Int): Boolean {
        val price = r.price ?: return false
        val tag = (if (r.panels) r.tag else r.shape?.bounds)
            ?: listOfNotNull(price.box, r.nameBox).reduce(Box::union).pad(price.box.h * 0.6f)
        val slack = minOf(width, height) * 0.05f
        return tag.pad(slack).holds(width / 2f, height / 2f)
    }

    /**
     * The coloured band along a tag's top ("LESS 20%", "FRESH PRODUCE") is another colour than its paper, but it's the
     * tag too: the edges are moved up to take it in.
     */
    private fun withBand(q: Quad, lines: List<OcrLine>): Quad {
        val b = q.bounds
        val band = lines.filter { l ->
            l.box.cy < b.t + l.size * 0.3f && b.t - l.box.b < l.size * 1.2f && l.box.cx in b.l..b.r && l.box.l > b.l - l.size && l.box.r < b.r + l.size &&
                (TagText.isLabel(l.text) || TagText.promo(l.text) != null || TagText.kindOf(l.text) == PriceKind.SAVINGS)
        }.minByOrNull { it.box.t } ?: return q
        val up = (b.t - (band.box.t - band.size * 0.45f)).coerceAtLeast(0f)
        return q.copy(tly = maxOf(0f, q.tly - up), try_ = maxOf(0f, q.try_ - up))
    }

    /**
     * Where a long tag is, from its print alone: lines one above the other from [price] up, each close to the last, on
     * the same paper and none much bigger than the price, so a package over a shelf tag isn't taken for one. Null when
     * they stay within reach of the price, as on any shelf tag.
     */
    private fun column(price: PriceHit, lines: List<OcrLine>, paperOf: (Box) -> Int): Box? {
        val ph = maxOf(price.box.h, 8f)
        val mine = paperOf(price.box)
        var tag = price.box
        for (l in lines.filter { it !== price.line && it.box.b <= price.box.t + 0.3f * ph }.sortedByDescending { it.box.b }) {
            val b = l.box
            if (tag.t - b.b > 5 * ph) break
            if (b.r < tag.l - 2 * ph || b.l > tag.r + 2 * ph) continue
            if (l.size > price.line.size * 2.2f || TagShape.cheb(paperOf(b), mine) > 40) break
            tag = tag.union(b)
        }
        return if (price.box.t - tag.t > REACH * ph && tag.h > tag.w * 1.2f) tag.pad(0.6f * ph) else null
    }

    private fun Box.holds(x: Float, y: Float) = x in l..r && y in t..b

    /** How far above its price a shelf tag's own print goes, in heights of the price. */
    private const val REACH = 4.5f

    /**
     * How well a line fits as part of the label whose price is at [p]; [Float.MAX_VALUE] when it can't be. Lower is
     * closer.
     */
    internal fun cost(line: Box, p: Box, bounded: Boolean = true): Float {
        val ph = maxOf(p.h, 8f)
        // The label runs mostly to the left of its price, and only a little to its right.
        if (bounded && (line.r < p.l - 12 * ph || line.l > p.r + 3 * ph)) return Float.MAX_VALUE
        val above = line.b <= p.t + 0.3f * ph
        val below = line.t >= p.b - 0.3f * ph
        val dy = when {
            above -> maxOf(0f, p.t - line.b)
            below -> maxOf(0f, line.t - p.b) * 1.5f + 0.5f * ph
            else -> {
                // Beside the price on the same row. To its left: a wide strip label. To its right: only right next
                // to it (some labels print the price first); further off is likelier the next label.
                if (line.l > p.r) {
                    val gap = line.l - p.r
                    if (bounded && gap > 1.2f * ph) return Float.MAX_VALUE
                    return gap * 1.5f
                }
                0f
            }
        }
        if (bounded && dy > REACH * ph) return Float.MAX_VALUE
        val dx = maxOf(0f, p.l - line.r) + maxOf(0f, line.l - p.r)
        return dy + dx * 0.5f
    }

    /**
     * The name: brand and product together. Starts from the biggest wordy line near the price, then takes in the lines
     * of its column above and below, however the tag spaces them: many print a big brand, a gap, then the product in
     * smaller type ("SM BONUS" / "WASHED SUGAR"). Small print is left out by its size, up to four lines are kept, five
     * on a tall, narrow tag. [tag] is where the tag is, when that's known.
     */
    private fun pickName(lines: List<OcrLine>, price: Box, tag: Box? = null): Pair<String, Box>? {
        if (lines.isEmpty()) return null
        val bounded = tag != null
        val ph = maxOf(price.h, 8f)
        fun away(b: Box) = maxOf(0f, price.t - b.b, b.t - price.b)
        // On a long tag the name can be at the far end from the price, so far off is measured by the tag.
        val far = maxOf(4 * ph, (tag?.h ?: 0f) * 0.5f)
        val anchor = lines.maxBy { it.size / (1 + away(it.box) / far) }
        val most = if (tag != null && tag.h > tag.w * 1.3f) 5 else 4
        val tallest = anchor.size
        val rowH = maxOf(1f, tallest * 0.6f)
        // Rows top to bottom, left to right within a row.
        val ordered = lines.filter { it.size in tallest * 0.4f..tallest * 1.5f }.sortedWith(compareBy({ (it.top / rowH).toInt() }, { it.left }))
        val at = ordered.indexOfFirst { it === anchor }
        // Where the tag's edges are known, all in its column is the tag's own, so wider gaps are fine.
        val reach = if (bounded) 2.6f else 1.7f
        fun joined(a: OcrLine, b: OcrLine): Boolean {
            val gap = b.top - (a.top + a.height)
            if (a.box.b <= price.t && b.box.t >= price.b) return false
            // Alike in size and close: one name over two lines, wherever each starts.
            if (gap < tallest * 1.2f && minOf(a.size, b.size) >= tallest * 0.64f) return true
            // Smaller, or further off: only in the same column, lined up at the left or in the middle.
            val column = kotlin.math.abs(a.left - b.left) < tallest * 0.9f || kotlin.math.abs(a.box.cx - b.box.cx) < tallest * 0.9f
            return column && gap < tallest * reach
        }
        var from = at; var to = at
        while (from > 0 && joined(ordered[from - 1], ordered[from])) from--
        while (to < ordered.lastIndex && joined(ordered[to], ordered[to + 1])) to++
        // The anchor always stays, with the lines right after it before those above.
        val first = maxOf(from, minOf(at, to - most + 1))
        val run = ordered.subList(first, minOf(to + 1, first + most))
        val text = run.joinToString(" ") { TagText.clean(it.text) }.take(80).trim()
        if (text.length < 3) return null
        return text to run.map { it.box }.reduce(Box::union)
    }
}
