package com.receiptify.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.receiptify.app.R
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Country
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Trip
import com.receiptify.app.data.amount
import com.receiptify.app.data.pesos

/**
 * The two receipts a new user finds, so the first page shows what the app does. They're in the money of the person's
 * country, their products are made up (no real brand), and they are never counted in Spending.
 */
object Samples {
    private enum class Pack { SACK, CARTON, EGGS, POUCH, DETERGENT, SQUEEZE, PUMP, ROLLS }

    /** [size]: what the pack holds and in what unit it's compared; [sizeUs] the same where goods are sold by the pound. */
    private class Good(
        val name: String, val kind: String, val aisle: String, val size: Size, val sizeUs: Size, val part: Double, val qty: Int, val off: Int,
        val code: String, val pack: Pack, val main: Int, val deep: Int, val wall: Int, val strip: Int,
    )
    private class Size(val text: String, val units: Double, val unit: String)

    private val Grocery = listOf(
        Good("Jasmine Rice", "Premium long grain", "RICE & GRAINS", Size("5 kg", 5.0, "kg"), Size("10 lb", 10.0, "lb"), 0.28, 1, 0, "200104500127", Pack.SACK, 0xFFF4EBD8.toInt(), 0xFF2F7D4F.toInt(), 0xFFE3EFE4.toInt(), 0xFF1F6B42.toInt()),
        Good("Fresh Milk", "Full cream, pasteurized", "DAIRY & CHILLED", Size("1 L", 1.0, "L"), Size("1 qt", 1.0, "qt"), 0.10, 2, 0, "200207100014", Pack.CARTON, 0xFFFFFFFF.toInt(), 0xFF2E6FD0.toInt(), 0xFFDDEAFB.toInt(), 0xFF1F57AE.toInt()),
        Good("Farm Eggs", "Large, cage-free", "FRESH EGGS", Size("12 pcs", 12.0, "pc"), Size("12 ct", 12.0, "ct"), 0.12, 1, 0, "200311200128", Pack.EGGS, 0xFFC9B79C.toInt(), 0xFF8D7655.toInt(), 0xFFFBEFD9.toInt(), 0xFFA8641B.toInt()),
        Good("Ground Coffee", "Medium roast, 100% arabica", "COFFEE & TEA", Size("200 g", 2.0, "100 g"), Size("7 oz", 7.0, "oz"), 0.20, 1, 20, "200408200206", Pack.POUCH, 0xFF5A3A28.toInt(), 0xFFD9A25F.toInt(), 0xFFF1E3D6.toInt(), 0xFF5A3420.toInt()),
    )
    private val Shopping = listOf(
        Good("Laundry Detergent", "Powder, spring fresh", "LAUNDRY CARE", Size("1 kg", 1.0, "kg"), Size("2 lb", 2.0, "lb"), 0.16, 1, 0, "200512100018", Pack.DETERGENT, 0xFF2C7BE5.toInt(), 0xFFFFC93C.toInt(), 0xFFDCEBFF.toInt(), 0xFF1D5FB8.toInt()),
        Good("Dishwashing Liquid", "Lemon, cuts grease", "KITCHEN CARE", Size("500 mL", 5.0, "100 mL"), Size("17 fl oz", 17.0, "fl oz"), 0.09, 1, 0, "200615500050", Pack.SQUEEZE, 0xFFF6CF3A.toInt(), 0xFF3C9A4E.toInt(), 0xFFFFF6D2.toInt(), 0xFF2F7E3E.toInt()),
        Good("Daily Shampoo", "Aloe vera, all hair types", "HAIR CARE", Size("350 mL", 3.5, "100 mL"), Size("12 fl oz", 12.0, "fl oz"), 0.22, 1, 10, "200718350012", Pack.PUMP, 0xFF7FC8B2.toInt(), 0xFF2A6F62.toInt(), 0xFFE2F4EF.toInt(), 0xFF1F6A5C.toInt()),
        Good("Bathroom Tissue", "Soft 3-ply", "PAPER GOODS", Size("12 rolls", 12.0, "roll"), Size("12 rolls", 12.0, "roll"), 0.18, 1, 0, "200819120037", Pack.ROLLS, 0xFFFDFDFE.toInt(), 0xFFC76B98.toInt(), 0xFFFBE6EF.toInt(), 0xFFA84478.toInt()),
    )

    /** Draws the pictures, at [scale] of their full size, and hands each to [savePhoto], which returns its name. Slow: off the main thread. */
    fun make(context: Context, at: Country, now: Long, scale: Float = 1f, savePhoto: (Bitmap) -> String): List<Trip> {
        val art = Art(context, at, scale)
        fun trip(id: Long, name: String, goods: List<Good>, budget: Double, ago: Long) = Trip(
            id = id, storeName = name, budgetCents = share(at, budget), startedAt = now - ago, country = at.code, sample = true,
            items = goods.mapIndexed { i, g ->
                val size = if (at.pounds) g.sizeUs else g.size
                CartItem(id * 10 + i, null, null, "${g.name} ${size.text}".uppercase(), share(at, g.part), g.qty, if (g.off > 0) Promo.PercentOff(g.off) else Promo.None, savePhoto(art.shelf(g)))
            },
        )
        return listOf(trip(101, "Sample Grocery", Grocery, 1.0, 26 * 3_600_000L), trip(102, "Sample Shopping", Shopping, 0.0, 98 * 3_600_000L))
    }

    /** A product on its shelf with the price tag under it. */
    private class Art(context: Context, val at: Country, val scale: Float) {
        private val medium = ResourcesCompat.getFont(context, R.font.allo_medium) ?: Typeface.DEFAULT
        private val bold = ResourcesCompat.getFont(context, R.font.allo_bold) ?: Typeface.DEFAULT_BOLD
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private lateinit var c: Canvas

        private fun fill(color: Int) = p.apply { reset(); isAntiAlias = true; this.color = color }
        private fun fade(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int) = fill(Color.BLACK).apply { shader = LinearGradient(x0, y0, x1, y1, a, b, Shader.TileMode.CLAMP) }
        private fun mix(a: Int, b: Int, t: Float) = androidx.core.graphics.ColorUtils.blendARGB(a, b, t)
        private fun round(l: Float, t: Float, r: Float, b: Float, k: Float, paint: Paint) = c.drawRoundRect(RectF(l, t, r, b), k, k, paint)
        /** A pack's rounded body, lit from the left. */
        private fun body(l: Float, t: Float, r: Float, b: Float, k: Float, color: Int) {
            val paint = fill(Color.BLACK)
            paint.shader = LinearGradient(l, 0f, r, 0f, intArrayOf(mix(color, Color.BLACK, 0.10f), mix(color, Color.WHITE, 0.22f), color, mix(color, Color.BLACK, 0.20f)), floatArrayOf(0f, 0.22f, 0.6f, 1f), Shader.TileMode.CLAMP)
            round(l, t, r, b, k, paint)
        }
        /** [text] at [x], its baseline at [y], made smaller until it fits [room]. Returns its width. */
        private fun write(text: String, x: Float, y: Float, size: Float, face: Typeface, color: Int, room: Float = 9999f, align: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f): Float {
            val paint = fill(color).apply { typeface = face; textSize = size; textAlign = align; letterSpacing = spacing }
            val w = paint.measureText(text)
            if (w > room) paint.textSize = size * room / w
            c.drawText(text, x, y, paint)
            return minOf(w, room)
        }

        fun shelf(g: Good): Bitmap {
            val out = Bitmap.createBitmap((1200 * scale).toInt(), (900 * scale).toInt(), Bitmap.Config.ARGB_8888)
            c = Canvas(out)
            c.scale(scale, scale)
            c.drawRect(0f, 0f, 1200f, 440f, fade(0f, 0f, 0f, 440f, mix(g.wall, Color.WHITE, 0.45f), mix(g.wall, Color.BLACK, 0.05f)))
            // The board the products stand on, then the rail that holds the tag.
            c.drawRect(0f, 398f, 1200f, 446f, fade(0f, 398f, 0f, 446f, 0xFFF3F4F6.toInt(), 0xFFDADDE2.toInt()))
            for (i in listOf(-1, 1, 0)) { c.save(); c.translate(600f + i * spread(g.pack), 0f); pack(g); c.restore() }
            c.drawRect(0f, 446f, 1200f, 900f, fade(0f, 446f, 0f, 900f, 0xFFC9CDD4.toInt(), 0xFFAEB3BC.toInt()))
            c.drawRect(0f, 446f, 1200f, 452f, fill(0xFFF9FAFB.toInt()))
            tag(g)
            return out
        }

        private fun tag(g: Good) {
            val l = 150f; val t = 484f; val r = 1050f; val b = 872f
            val shadow = fill(0xFFFFFFFF.toInt()).apply { setShadowLayer(18f, 0f, 8f, 0x55000000) }
            round(l, t, r, b, 14f, shadow)
            val size = if (at.pounds) g.sizeUs else g.size
            val full = share(at, g.part); val pay = full - Math.round(full * g.off / 100.0)
            c.save(); c.clipPath(Path().apply { addRoundRect(RectF(l, t, r, b), 14f, 14f, Path.Direction.CW) })
            c.drawRect(l, t, r, t + 58f, fill(g.strip))
            val right = l + 470f
            if (g.off > 0) c.drawRect(right, t + 58f, r, b, fill(0xFFFFD93B.toInt()))
            c.restore()
            write(g.aisle, l + 28f, t + 40f, 27f, bold, Color.WHITE, spacing = 0.06f)
            if (g.off > 0) write("${g.off}% OFF", r - 28f, t + 41f, 31f, bold, 0xFFFFD93B.toInt(), align = Paint.Align.RIGHT)
            val ink = 0xFF16181D.toInt(); val soft = 0xFF565C66.toInt()
            write(g.name, l + 28f, t + 118f, 50f, bold, ink, room = 424f)
            write(g.kind, l + 28f, t + 158f, 28f, medium, soft, room = 424f)
            write(size.text, l + 28f, t + 206f, 36f, bold, ink)
            barcode(g.code, l + 28f, t + 232f, 330f, 92f, ink)
            // The price: the whole part large, the cents raised.
            val dark = if (g.off > 0) 0xFFB3140F.toInt() else ink
            val mid = (right + r) / 2f; val room = r - right - 64f
            val text = amount(pay, at)
            val cut = if (at.decimals == 0) text.length else text.length - 3
            val whole = text.take(cut); val cents = text.drop(cut).drop(1)
            val sign = at.sign
            var big = 150f
            fun wide(s: String, f: Typeface, z: Float) = fill(0).apply { typeface = f; textSize = z }.measureText(s)
            fun total(z: Float) = wide(sign, bold, z * 0.42f) + wide(whole, bold, z) + (if (cents.isEmpty()) 0f else wide(cents, bold, z * 0.42f)) + z * 0.12f
            if (total(big) > room) big *= room / total(big)
            val base = t + 212f
            val top = base - big * 0.71f + big * 0.42f * 0.71f
            var x = mid - total(big) / 2f
            if (!at.after) { x += write(sign, x, top, big * 0.42f, bold, dark) + big * 0.05f }
            x += write(whole, x, base, big, bold, dark) + big * 0.05f
            if (cents.isNotEmpty()) { val w = write(cents, x, top, big * 0.42f, bold, dark); if (!at.after) x += w }
            if (at.after) write(sign, x, base, big * 0.42f, bold, dark)
            val each = pesos(Math.round(pay / size.units).coerceAtLeast(1), at) + " per " + size.unit
            if (g.off > 0) {
                val was = "Regular " + pesos(full, at)
                val w = write(was, mid, t + 270f, 32f, medium, ink, room = room, align = Paint.Align.CENTER)
                val price = fill(0).apply { typeface = medium; textSize = 32f }.measureText(pesos(full, at)).coerceAtMost(w)
                c.drawRect(mid + w / 2 - price - 3f, t + 257f, mid + w / 2 + 3f, t + 260f, fill(ink))
            }
            write(each, mid, t + if (g.off > 0) 318f else 290f, 30f, medium, if (g.off > 0) ink else soft, room = room, align = Paint.Align.CENTER)
        }

        /** A real EAN-13, from the numbers stores keep for themselves (20…), so it is nobody's product. */
        private fun barcode(twelve: String, x: Float, y: Float, w: Float, h: Float, ink: Int) {
            val code = twelve + (10 - twelve.mapIndexed { i, d -> (d - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10) % 10
            val odd = listOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
            val sets = listOf("OOOOOO", "OOEOEE", "OOEEOE", "OOEEEO", "OEOOEE", "OEEOOE", "OEEEOO", "OEOEOE", "OEOEEO", "OEEOEO")[code[0] - '0']
            fun flip(s: String) = s.map { if (it == '0') '1' else '0' }.joinToString("")
            val bits = buildString {
                append("101")
                for (i in 1..6) { val o = odd[code[i] - '0']; append(if (sets[i - 1] == 'O') o else flip(o).reversed()) }
                append("01010")
                for (i in 7..12) append(flip(odd[code[i] - '0']))
                append("101")
            }
            val m = w / bits.length; val paint = fill(ink)
            bits.forEachIndexed { i, bit -> if (bit == '1') c.drawRect(x + i * m, y, x + (i + 1) * m + 0.2f, y + h, paint) }
            write("${code[0]}  ${code.substring(1, 7)}  ${code.substring(7)}", x + w / 2, y + h + 27f, 25f, medium, ink, align = Paint.Align.CENTER, spacing = 0.08f)
        }

        private fun spread(k: Pack) = when (k) { Pack.SACK -> 330f; Pack.CARTON -> 250f; Pack.EGGS -> 470f; Pack.POUCH -> 285f; Pack.DETERGENT -> 320f; Pack.SQUEEZE -> 225f; Pack.PUMP -> 235f; Pack.ROLLS -> 440f }

        /** The product's label: its name over what it is. */
        private fun label(top: String, under: String, y: Float, room: Float, ink: Int, size: Float = 40f) {
            write(top, 0f, y, size, bold, ink, room, Paint.Align.CENTER, 0.03f)
            write(under, 0f, y + size * 0.72f, size * 0.52f, medium, ink, room, Paint.Align.CENTER, 0.04f)
        }

        /** One pack, centred on x = 0 and standing on y = 420. */
        private fun pack(g: Good) {
            val a = g.main; val d = g.deep; val white = Color.WHITE
            fun shadow(half: Float) = c.drawOval(RectF(-half, 408f, half, 432f), fill(0x33000000).apply { maskFilter = android.graphics.BlurMaskFilter(9f, android.graphics.BlurMaskFilter.Blur.NORMAL) })
            when (g.pack) {
                Pack.SACK -> {
                    shadow(150f)
                    body(-140f, 62f, 140f, 420f, 34f, a)
                    round(-128f, 46f, 128f, 84f, 10f, fill(mix(a, Color.BLACK, 0.08f)))
                    for (i in -11..11) c.drawRect(i * 11f - 2.5f, 63f, i * 11f + 2.5f, 67f, fill(d))
                    round(-140f, 150f, 140f, 318f, 0f, fill(d))
                    label("JASMINE", "PREMIUM RICE", 228f, 240f, white, 54f)
                    // Three grains.
                    for (i in -1..1) { c.save(); c.translate(i * 34f, 358f); c.rotate(i * 24f); c.drawOval(RectF(-8f, -21f, 8f, 21f), fill(mix(d, white, 0.25f))); c.restore() }
                    write("LONG GRAIN", 0f, 122f, 22f, bold, d, 200f, Paint.Align.CENTER, 0.12f)
                }
                Pack.CARTON -> {
                    shadow(108f)
                    val roof = Path().apply { moveTo(-100f, 128f); lineTo(-72f, 62f); lineTo(72f, 62f); lineTo(100f, 128f); close() }
                    c.drawPath(roof, fade(-100f, 0f, 100f, 0f, mix(d, white, 0.25f), mix(d, Color.BLACK, 0.15f)))
                    round(-72f, 32f, 72f, 66f, 5f, fill(mix(d, Color.BLACK, 0.12f)))
                    body(-100f, 126f, 100f, 420f, 4f, 0xFFF4F7FB.toInt())
                    val wave = Path().apply { moveTo(-100f, 320f); cubicTo(-40f, 270f, 30f, 370f, 100f, 300f); lineTo(100f, 420f); lineTo(-100f, 420f); close() }
                    c.drawPath(wave, fade(-100f, 0f, 100f, 0f, mix(d, white, 0.18f), d))
                    label("FRESH", "WHOLE MILK", 206f, 170f, d, 50f)
                }
                Pack.EGGS -> {
                    shadow(218f)
                    for (i in 0..5) { val x = -175f + i * 70f; c.drawOval(RectF(x - 31f, 214f, x + 31f, 306f), fade(x - 31f, 0f, x + 31f, 0f, 0xFFF7DEC2.toInt(), 0xFFDDB18A.toInt())) }
                    val tray = Path().apply {
                        moveTo(-218f, 272f)
                        for (i in 0..5) { val x = -210f + i * 70f; quadTo(x + 35f, 316f, x + 70f, 272f) }
                        lineTo(218f, 272f); lineTo(200f, 420f); lineTo(-200f, 420f); close()
                    }
                    c.drawPath(tray, fade(0f, 272f, 0f, 420f, mix(a, white, 0.12f), mix(a, Color.BLACK, 0.14f)))
                    round(-128f, 318f, 128f, 402f, 10f, fill(0xFFFFFBF2.toInt()))
                    label("FARM EGGS", "ONE DOZEN · LARGE", 358f, 230f, d, 38f)
                }
                Pack.POUCH -> {
                    shadow(122f)
                    body(-118f, 60f, 118f, 420f, 16f, a)
                    c.drawRect(-118f, 84f, 118f, 90f, fill(mix(a, white, 0.25f)))
                    c.drawCircle(0f, 128f, 13f, fill(mix(a, Color.BLACK, 0.35f)))
                    round(-90f, 172f, 90f, 362f, 12f, fill(d))
                    label("ARABICA", "GROUND COFFEE", 232f, 156f, a, 40f)
                    // A bean.
                    c.save(); c.translate(0f, 314f); c.rotate(28f); c.drawOval(RectF(-20f, -29f, 20f, 29f), fill(a))
                    c.drawPath(Path().apply { moveTo(0f, -27f); cubicTo(13f, -8f, -13f, 8f, 0f, 27f) }, fill(d).apply { style = Paint.Style.STROKE; strokeWidth = 4f }); c.restore()
                }
                Pack.DETERGENT -> {
                    shadow(138f)
                    body(-134f, 66f, 134f, 420f, 10f, a)
                    c.save(); c.clipRect(-134f, 66f, 134f, 420f)
                    c.drawCircle(0f, 410f, 128f, fill(d)); c.drawCircle(0f, 410f, 92f, fill(mix(d, white, 0.45f))); c.restore()
                    label("BRIGHT", "LAUNDRY POWDER", 168f, 226f, white, 60f)
                    for ((x, y, r) in listOf(Triple(-86f, 258f, 14f), Triple(88f, 246f, 18f), Triple(56f, 276f, 8f), Triple(-52f, 240f, 8f))) c.drawCircle(x, y, r, fill(0x66FFFFFF))
                    write("SPRING FRESH", 0f, 388f, 22f, bold, mix(a, Color.BLACK, 0.35f), 170f, Paint.Align.CENTER, 0.06f)
                }
                Pack.SQUEEZE -> {
                    shadow(90f)
                    round(-20f, 40f, 20f, 84f, 8f, fill(mix(d, Color.BLACK, 0.12f))); round(-38f, 76f, 38f, 112f, 8f, fill(d))
                    val bottle = Path().apply { moveTo(-40f, 110f); cubicTo(-100f, 150f, -88f, 220f, -78f, 262f); cubicTo(-72f, 300f, -92f, 350f, -84f, 420f); lineTo(84f, 420f); cubicTo(92f, 350f, 72f, 300f, 78f, 262f); cubicTo(88f, 220f, 100f, 150f, 40f, 110f); close() }
                    c.drawPath(bottle, fade(-92f, 0f, 92f, 0f, mix(a, white, 0.35f), mix(a, Color.BLACK, 0.12f)))
                    round(-66f, 196f, 66f, 372f, 14f, fill(white))
                    label("LEMON", "DISH LIQUID", 246f, 116f, d, 36f)
                    c.drawCircle(0f, 322f, 32f, fill(a)); c.drawCircle(0f, 322f, 25f, fill(0xFFFFF4B8.toInt()))
                    for (i in 0..5) { c.save(); c.rotate(i * 60f, 0f, 322f); c.drawRect(-1.8f, 298f, 1.8f, 322f, fill(a)); c.restore() }
                }
                Pack.PUMP -> {
                    shadow(94f)
                    round(-9f, 58f, 9f, 104f, 3f, fill(mix(d, white, 0.35f))); round(-58f, 40f, 26f, 64f, 10f, fill(d)); round(-34f, 98f, 34f, 134f, 7f, fill(d))
                    body(-88f, 130f, 88f, 420f, 30f, a)
                    round(-70f, 196f, 70f, 376f, 10f, fill(0xFFF8FFFC.toInt()))
                    label("ALOE", "DAILY SHAMPOO", 250f, 122f, d, 42f)
                    for (i in -1..1) { c.save(); c.translate(0f, 362f); c.rotate(i * 34f); c.drawPath(Path().apply { moveTo(0f, 0f); quadTo(-15f, -32f, 0f, -66f); quadTo(15f, -32f, 0f, 0f) }, fill(mix(a, d, 0.25f + 0.2f * kotlin.math.abs(i)))); c.restore() }
                }
                Pack.ROLLS -> {
                    shadow(200f)
                    for (row in 0..1) for (i in 0..3) {
                        val x = -150f + i * 100f; val y = 118f + row * 152f
                        body(x - 48f, y, x + 48f, y + 146f, 14f, 0xFFF3F3F6.toInt())
                        c.drawOval(RectF(x - 47f, y - 12f, x + 47f, y + 26f), fill(0xFFFFFFFF.toInt())); c.drawOval(RectF(x - 17f, y, x + 17f, y + 14f), fill(0xFFCDBBA8.toInt()))
                    }
                    round(-206f, 98f, 206f, 420f, 20f, fill(0x1FC76B98))
                    round(-206f, 210f, 206f, 344f, 0f, fill(d))
                    label("COTTON SOFT", "BATHROOM TISSUE · 3-PLY", 278f, 370f, white, 54f)
                }
            }
        }
    }
}
