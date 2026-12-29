package com.receiptify.app.scan

import com.receiptify.app.data.Promo

/** A name and price that several frames agree on. Boxes are fractions (0..1) of the frame. */
data class Tracked(
    val cents: Long? = null,
    val name: String? = null,
    val promo: Promo? = null,
    /** 0..1: how sure the reading is; 1 once enough frames agree. */
    val confidence: Float = 0f,
    val locked: Boolean = false,
    val priceBox: Box? = null,
    val nameBox: Box? = null,
    /** The tag's own edges, when they were found. */
    val shape: Quad? = null,
    /** The price is per kilo. */
    val perKilo: Boolean = false,
    /** The other way to read the price, when the print couldn't settle it. */
    val alt: Long? = null,
    /** Everything printed on the tag. */
    val tagBox: Box? = null,
    val choice: Choice? = null,
    val deposit: Long = 0,
    /** [locked], held still, with its name read and the whole tag in view: time to capture it. */
    val ready: Boolean = false,
    /** Part of the tag seems to be outside the search area. */
    val partial: Boolean = false,
) {
    /** The same tag read again gives the same key, however the camera spelled the name this time. */
    val key: String? get() = cents?.let { "$it|" + (name?.let(TagText::nameKey) ?: "") }

    /** Everywhere the tag's barcode may be: all over the tag, and around what was read on it. */
    val reach: Box? get() = listOfNotNull(priceBox, nameBox).reduceOrNull(Box::union)?.let { b -> b.pad(maxOf(b.w, b.h) * 0.35f).union(shape?.bounds ?: tagBox ?: b) }

    /** The outline to draw: the tag's edges, or failing that everything printed on it together. */
    val outline: Quad? get() = shape ?: listOfNotNull(priceBox, nameBox, tagBox).reduceOrNull(Box::union)?.let { b ->
        val p = maxOf(0.02f, minOf(b.w, b.h) * 0.18f)
        Quad.of(b.pad(p))
    }
}

/**
 * Votes over the last moment of frames, so one blurry or glary frame can't put a wrong price or name on screen. The
 * price that most frames read wins; of the frames that read it, the name most of them read wins.
 *
 * The outline is held steady: a wobble of the hand doesn't move it, a real move glides it, and a new tag moves it
 * straight there.
 */
class ReadingTracker(private val windowMs: Long = 1400, private val needed: Int = 3) {
    private class Seen(val at: Long, val cents: Long, val name: String?, val key: String?, val promo: Promo?, val priceBox: Box, val nameBox: Box?, val shape: Quad?, val perKilo: Boolean, val alt: Long?, val tagBox: Box?, val choice: Choice?, val deposit: Long)

    private val seen = ArrayDeque<Seen>()
    private var shownFor: Long? = null
    private var shownShape: Quad? = null
    private var shapeAt = 0L
    private var shownPrice: Box? = null
    private var shownName: Box? = null
    private var shownTag: Box? = null

    // Where the price was when it last came to rest, and since when.
    private var restBox: Box? = null
    private var restAt = 0L

    /** [cut] says print ran over the edge of the search area in this frame. */
    fun update(reading: FrameReading, width: Int, height: Int, now: Long, cut: Boolean = false): Tracked {
        while (seen.isNotEmpty() && now - seen.first().at > windowMs) seen.removeFirst()
        reading.price?.let { p ->
            val next = Seen(
                now, p.cents, reading.name, reading.name?.let(TagText::nameKey), reading.promo,
                p.box.norm(width, height), reading.nameBox?.norm(width, height),
                reading.shape?.scale(1f / width, 1f / height),
                reading.perKilo,
                reading.alt,
                reading.tag?.norm(width, height),
                reading.choice, reading.deposit,
            )
            // Another tag at the very same price: the last one's name has no say in it.
            val was = seen.lastOrNull()
            if (was != null && was.cents == next.cents && was.key != null && next.key != null && was.key != next.key &&
                (kotlin.math.abs(was.priceBox.cx - next.priceBox.cx) > JUMP || kotlin.math.abs(was.priceBox.cy - next.priceBox.cy) > JUMP)) seen.clear()
            seen.addLast(next)
        }
        if (seen.isEmpty()) { forget(); return Tracked() }

        // Frames that settled the centavos outvote any that couldn't.
        val votes = seen.filter { it.alt == null }.ifEmpty { seen }
        val agree = votes.groupBy { it.cents }.values.maxWith(compareBy({ it.size }, { it.last().at }))
        val share = agree.size.toFloat() / votes.size
        // In doubt, wait a little longer for a frame that settles it.
        val enough = if (agree.last().alt == null) needed else needed + 3
        val locked = agree.size >= enough && share >= 0.6f
        val confidence = (agree.size.toFloat() / enough).coerceAtMost(1f) * share

        val named = agree.filter { it.key != null }
        val nameVote = named.groupBy { it.key }.values.maxWithOrNull(compareBy({ it.size }, { it.last().name?.length ?: 0 }))
        val promo = agree.mapNotNull { it.promo }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val last = agree.last()

        // A different price: start the outline over on it.
        if (shownFor != last.cents) { forget(); shownFor = last.cents }
        if (last.at == now) {
            last.shape?.let { shownShape = steady(shownShape, it); shapeAt = now }
            shownPrice = steady(shownPrice, last.priceBox)
            last.nameBox?.let { shownName = steady(shownName, it) }
            last.tagBox?.let { shownTag = steady(shownTag, it) }
        }
        // Edges not found this frame: keep the last ones a little while rather than flicking to the text outline.
        if (now - shapeAt > 900) shownShape = null

        // Measured from where it came to rest, so a slow drift onto the tag counts as moving too.
        val rest = restBox
        if (rest == null || kotlin.math.abs(rest.cx - last.priceBox.cx) > MOVED || kotlin.math.abs(rest.cy - last.priceBox.cy) > MOVED) { restBox = last.priceBox; restAt = last.at }
        val held = now - restAt
        // With all four edges in view, print cut off elsewhere is a neighbour's.
        val whole = (last.shape ?: shownShape)?.bounds?.let { it.l > RIM && it.t > RIM && it.r < 1 - RIM && it.b < 1 - RIM }
        val nameSure = (nameVote?.size ?: 0) >= 2
        // The whole tag in view, and two frames that read the same price and name with nothing in doubt: that's enough.
        val clear = whole == true && nameSure && agree.size >= 2 && agree.size == seen.size && last.alt == null
        // Each doubt gets a moment to clear up, never forever: some tags have no name, or don't fit.
        val ready = last.at == now && held >= 120 && (clear || locked &&
            (nameSure || held >= 1100) &&
            (whole == true || whole == null && !cut && held >= 400 || held >= 1500))

        return Tracked(
            ready = ready,
            partial = !ready && held >= 450 && (whole == false || whole == null && cut),
            cents = last.cents,
            name = nameVote?.last()?.name,
            promo = promo,
            confidence = confidence,
            locked = locked,
            priceBox = shownPrice ?: last.priceBox,
            nameBox = shownName ?: nameVote?.last()?.nameBox,
            shape = shownShape,
            perKilo = agree.count { it.perKilo } * 2 > agree.size,
            tagBox = shownTag ?: last.tagBox,
            choice = agree.mapNotNull { it.choice }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
            deposit = agree.map { it.deposit }.filter { it > 0 }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0,
            alt = agree.lastOrNull { it.alt != null }?.alt,
        )
    }

    private fun forget() { shownFor = null; shownShape = null; shownPrice = null; shownName = null; shownTag = null; restBox = null }

    fun reset() { seen.clear(); forget() }

    companion object {
        /** The price moving more than this (a share of the frame) is the camera still finding the tag. */
        private const val MOVED = 0.05f
        /** Edges this close to the frame's own are where the picture ends, not the tag. */
        private const val RIM = 0.01f
        /** Ignore moves smaller than this (a share of the frame): the hand's wobble. */
        private const val STILL = 0.012f
        /** Moves bigger than this are a new place, not a glide. */
        private const val JUMP = 0.2f

        fun steady(shown: Quad?, next: Quad): Quad {
            if (shown == null) return next
            val d = shown.distance(next)
            return when {
                d < STILL -> shown
                d > JUMP -> next
                else -> shown.lerp(next, 0.5f)
            }
        }

        fun steady(shown: Box?, next: Box): Box {
            if (shown == null) return next
            val d = maxOf(maxOf(kotlin.math.abs(shown.l - next.l), kotlin.math.abs(shown.t - next.t)), maxOf(kotlin.math.abs(shown.r - next.r), kotlin.math.abs(shown.b - next.b)))
            return when {
                d < STILL -> shown
                d > JUMP -> next
                else -> Box(shown.l + (next.l - shown.l) * 0.5f, shown.t + (next.t - shown.t) * 0.5f, shown.r + (next.r - shown.r) * 0.5f, shown.b + (next.b - shown.b) * 0.5f)
            }
        }
    }
}
