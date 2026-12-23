package com.receiptify.app.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How the paper ends at the top and bottom. */
enum class PaperEnd { TORN, ROUND, SCALLOP, PUNCHED, STAMP, STRAIGHT }

/** What divides the parts of a receipt. */
enum class Divider { DASH, LINE, ORNAMENT, DOT, THICK }

/**
 * A receipt design. It decides the lettering, the paper's shape and what divides it; the colours stay the theme's, so
 * every design goes with every theme.
 */
class ReceiptStyle(
    val id: String, val name: String, val family: FontFamily, val end: PaperEnd, val divider: Divider,
    /** The store's name on the left rather than in the middle. */
    val left: Boolean = false,
    /** The store's name on a band in the theme's strongest colour. */
    val band: Boolean = false,
    /** Ruled like a notebook. */
    val ruled: Boolean = false,
    /** Brown wrapping paper. */
    val kraft: Boolean = false,
    val barcode: Boolean = true,
) {
    /** A small receipt's outline, one for all the pages on the table. */
    internal val page = PaperShape(end, scale = 0.57f)
    private val styles = java.util.concurrent.ConcurrentHashMap<Int, TextStyle>()

    /** Its lettering, each size made once. */
    internal fun lettering(size: Int, weight: FontWeight, line: Int = size + 5): TextStyle = styles.getOrPut((size * 100 + line) * 1000 + weight.weight) {
        TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, fontFeatureSettings = "tnum")
    }
}

val ReceiptStyles = listOf(
    ReceiptStyle("classic", "Classic", Mono, PaperEnd.TORN, Divider.DASH),
    ReceiptStyle("modern", "Modern", Allo, PaperEnd.ROUND, Divider.LINE, left = true, barcode = false),
    ReceiptStyle("boutique", "Boutique", FontFamily.Serif, PaperEnd.SCALLOP, Divider.ORNAMENT, barcode = false),
    ReceiptStyle("ticket", "Ticket", Allo, PaperEnd.STAMP, Divider.DOT, band = true),
    ReceiptStyle("notebook", "Notebook", Allo, PaperEnd.PUNCHED, Divider.LINE, left = true, ruled = true, barcode = false),
    ReceiptStyle("kraft", "Kraft", Mono, PaperEnd.STRAIGHT, Divider.THICK, kraft = true),
)

fun receiptStyle(id: String): ReceiptStyle = ReceiptStyles.firstOrNull { it.id == id } ?: ReceiptStyles.first()

val LocalReceiptStyle = androidx.compose.runtime.compositionLocalOf { ReceiptStyles.first() }

/** Lettering for a receipt, in the chosen design. */
@Composable
fun slip(size: Int, weight: FontWeight = FontWeight.Medium): TextStyle =
    LocalReceiptStyle.current.lettering(size, weight)

@Composable
fun paperColor(): Color {
    val c = Receiptify.colors
    return if (LocalReceiptStyle.current.kraft) lerp(c.paper, if (c.isDark) Color(0xFF7A5A34) else Color(0xFFDDB680), 0.42f) else c.paper
}

/** The paper, with whatever is printed on it before anything is bought. [row]: a line of a ruled page. */
@Composable
fun Modifier.paper(row: Boolean = false): Modifier {
    val style = LocalReceiptStyle.current
    val base = background(paperColor())
    if (!style.ruled) return base
    val c = Receiptify.colors
    return base.drawWithCache {
        val line = 1.dp.toPx()
        onDrawBehind {
            drawLine(c.red.copy(alpha = 0.45f), Offset(12.dp.toPx(), 0f), Offset(12.dp.toPx(), size.height), line)
            if (row) drawLine(Color(0xFF4A90D9).copy(alpha = 0.35f), Offset(0f, size.height - line / 2), Offset(size.width, size.height - line / 2), line)
        }
    }
}

/** The outline of a receipt, or of just its [top] or [bottom] part. [scale] makes the details smaller for a small one. */
class PaperShape(private val end: PaperEnd, private val top: Boolean = true, private val bottom: Boolean = true, private val scale: Float = 1f) : Shape {
    private class Cut(val size: Size, val density: Float, val outline: Outline)
    /** The last one cut: pages are mostly the same size. */
    @Volatile private var last: Cut? = null

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        last?.let { if (it.size == size && it.density == density.density) return it.outline }
        return cut(size, density).also { last = Cut(size, density.density, it) }
    }

    private fun cut(size: Size, density: Density): Outline {
        val dp = density.density * scale
        val w = size.width; val h = size.height
        val path = Path()
        if (end == PaperEnd.ROUND || end == PaperEnd.STRAIGHT || end == PaperEnd.PUNCHED) {
            val r = when (end) { PaperEnd.ROUND -> 20 * dp; PaperEnd.PUNCHED -> 8 * dp; else -> 2 * dp }
            val t = androidx.compose.ui.geometry.CornerRadius(if (top) r else 0f); val b = androidx.compose.ui.geometry.CornerRadius(if (bottom) r else 0f)
            path.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, t, t, b, b))
            if (end == PaperEnd.PUNCHED && top) {
                path.fillType = PathFillType.EvenOdd
                val n = (w / (22 * dp)).toInt().coerceAtLeast(2); val step = w / n; val hole = 3.6f * dp
                for (i in 0 until n) path.addOval(Rect(Offset(step * (i + 0.5f), 10 * dp), hole))
            }
            return Outline.Generic(path)
        }
        val d = when (end) { PaperEnd.TORN -> 7f; PaperEnd.SCALLOP -> 6f; else -> 5f } * dp
        val n = (w / (d * if (end == PaperEnd.TORN) 2f else 2.6f)).toInt().coerceAtLeast(1); val step = w / n
        // Where a tooth starts, and where its middle reaches: out for torn and scalloped, in for a stamp.
        val from = if (end == PaperEnd.STAMP) 0f else d
        val mid = when (end) { PaperEnd.TORN -> 0f; PaperEnd.SCALLOP -> -d; else -> d * 2 }
        path.moveTo(0f, if (top) from else 0f)
        if (top) for (i in 0 until n) {
            if (end == PaperEnd.TORN) { path.lineTo((i + 0.5f) * step, mid); path.lineTo((i + 1) * step, from) }
            else if (end == PaperEnd.STAMP) { path.lineTo((i + 0.2f) * step, 0f); path.quadraticTo((i + 0.5f) * step, mid, (i + 0.8f) * step, 0f); path.lineTo((i + 1) * step, 0f) }
            else path.quadraticTo((i + 0.5f) * step, mid, (i + 1) * step, from)
        } else path.lineTo(w, 0f)
        path.lineTo(w, if (bottom) h - from else h)
        if (bottom) for (i in n downTo 1) {
            if (end == PaperEnd.TORN) { path.lineTo((i - 0.5f) * step, h - mid); path.lineTo((i - 1) * step, h - from) }
            else if (end == PaperEnd.STAMP) { path.lineTo((i - 0.2f) * step, h); path.quadraticTo((i - 0.5f) * step, h - mid, (i - 0.8f) * step, h); path.lineTo((i - 1) * step, h) }
            else path.quadraticTo((i - 0.5f) * step, h - mid, (i - 1) * step, h - from)
        } else path.lineTo(0f, h)
        path.close()
        return Outline.Generic(path)
    }
}
