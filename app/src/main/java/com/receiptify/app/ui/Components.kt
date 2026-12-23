package com.receiptify.app.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Barya's glass: a faint tint with a hairline edge. */
fun Modifier.glass(shape: Shape, tint: Color, edge: Color): Modifier =
    clip(shape).background(tint).border(0.5.dp, edge, shape)

/** Barya's 44 dp round button. */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    foreground: Color = Receiptify.colors.text,
    tint: Color = Receiptify.colors.glass,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .bouncy(0.9f)
            .size(44.dp)
            .glass(CircleShape, tint, foreground.copy(alpha = 0.18f))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(painterResource(icon), contentDescription, tint = foreground)
    }
}

/** Barya's 50 dp capsule button. */
@Composable
fun CapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = Receiptify.colors.button,
    foreground: Color = Receiptify.colors.onButton,
    @DrawableRes icon: Int? = null,
) {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .bouncy(0.96f)
            .height(50.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, tint = foreground, modifier = Modifier.padding(end = 8.dp))
        }
        Text(text, style = font(17, FontWeight.SemiBold), color = foreground.copy(alpha = if (enabled) 1f else 0.4f), maxLines = 1)
    }
}

/** A choice pill: dark when picked, glass when not. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Receiptify.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .bouncy()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(if (selected) c.button else c.glass)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, style = font(14, FontWeight.SemiBold), color = if (selected) c.onButton else c.text, maxLines = 1)
    }
}

/** A rounded glass text field in Barya's style. */
@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    style: TextStyle = font(17),
    keyboardType: KeyboardType = KeyboardType.Text,
    prefix: String? = null,
    focus: androidx.compose.ui.focus.FocusRequester? = null,
    onDone: (() -> Unit)? = null,
) {
    val c = Receiptify.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.glass)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (prefix != null) Text(prefix, style = style, color = c.subtitle, modifier = Modifier.padding(end = 4.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = c.faint)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = style.copy(color = c.text),
                cursorBrush = SolidColor(c.text),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = if (onDone != null) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Default, capitalization = if (onDone != null) androidx.compose.ui.text.input.KeyboardCapitalization.Words else androidx.compose.ui.text.input.KeyboardCapitalization.None),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
                modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
            )
        }
    }
}

/** Paper with torn, zigzag top and bottom edges. */
class ReceiptShape(private val tooth: Dp = 7.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val h = with(density) { tooth.toPx() }
        val count = (size.width / (h * 2)).toInt().coerceAtLeast(1)
        val w = size.width / count
        val path = Path().apply {
            moveTo(0f, h)
            for (i in 0 until count) {
                lineTo(i * w + w / 2, 0f)
                lineTo((i + 1) * w, h)
            }
            lineTo(size.width, size.height - h)
            for (i in count downTo 1) {
                lineTo(i * w - w / 2, size.height)
                lineTo((i - 1) * w, size.height - h)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

/** What divides the parts of a receipt, in the chosen design. [double] is the heavier one, around the total. */
@Composable
fun DashedRule(modifier: Modifier = Modifier, color: Color = Receiptify.colors.inkFaded, double: Boolean = false) {
    val kind = LocalReceiptStyle.current.divider
    Spacer(modifier.fillMaxWidth().height(if (double || kind == Divider.ORNAMENT) 7.dp else if (kind == Divider.DOT || kind == Divider.THICK) 2.dp else 1.dp).drawWithCache {
        val unit = 1.dp.toPx()
        val middle = size.height / 2
        val effect = when (kind) {
            Divider.DASH -> PathEffect.dashPathEffect(floatArrayOf(6 * unit, 4 * unit))
            Divider.DOT -> PathEffect.dashPathEffect(floatArrayOf(0.01f, 5 * unit))
            else -> null
        }
        val cap = if (kind == Divider.DOT) androidx.compose.ui.graphics.StrokeCap.Round else androidx.compose.ui.graphics.StrokeCap.Butt
        val diamond = if (kind != Divider.ORNAMENT) null else Path().apply { val r = 3.4f * unit; moveTo(size.width / 2, middle - r); lineTo(size.width / 2 + r, middle); lineTo(size.width / 2, middle + r); lineTo(size.width / 2 - r, middle); close() }
        onDrawBehind {
            fun line(y: Float, width: Float, from: Float = 0f, to: Float = size.width) =
                drawLine(color, Offset(from, y), Offset(to, y), width, cap = cap, pathEffect = effect)
            when (kind) {
                Divider.DASH -> { line(unit / 2, unit); if (double) line(size.height - unit / 2, unit) }
                Divider.LINE -> line(middle, if (double) 1.5f * unit else unit * 0.75f)
                Divider.ORNAMENT -> { line(middle, unit * 0.75f, to = size.width / 2 - 8 * unit); line(middle, unit * 0.75f, from = size.width / 2 + 8 * unit); diamond?.let { drawPath(it, color) } }
                Divider.DOT -> line(middle, if (double) 2.6f * unit else 1.8f * unit, from = unit, to = size.width - unit)
                Divider.THICK -> { line(if (double) unit else middle, 2 * unit); if (double) line(size.height - unit / 2, unit) }
            }
        }
    })
}

/** Decorative barcode drawn from [seed], for the foot of the receipt. */
@Composable
fun FakeBarcode(seed: Long, modifier: Modifier = Modifier, color: Color = Receiptify.colors.ink) {
    Spacer(modifier.drawWithCache {
        val random = java.util.Random(seed)
        val unit = 1.6.dp.toPx()
        // One shape for all the bars, made once.
        val bars = Path()
        var x = 0f
        var bar = true
        while (x < size.width) {
            val w = unit * (1 + random.nextInt(3))
            if (bar) bars.addRect(androidx.compose.ui.geometry.Rect(x, 0f, x + w, size.height))
            x += w
            bar = !bar
        }
        onDrawBehind { drawPath(bars, color) }
    })
}

/** Up to 32 MB of thumbnails, counted in kilobytes. */
private object PhotoCache : LruCache<String, ImageBitmap>(32 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height / 256).coerceAtLeast(1)
}

/** Shows a photo straight away while its file is still being written. */
fun cachePhoto(name: String, bitmap: android.graphics.Bitmap) {
    // Small enough for any thumbnail, so a few dozen fit in memory.
    val longest = maxOf(bitmap.width, bitmap.height)
    val small = if (longest > 480) {
        val s = 480f / longest
        android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * s).toInt().coerceAtLeast(1), (bitmap.height * s).toInt().coerceAtLeast(1), true)
    } else bitmap
    PhotoCache.put(name, small.asImageBitmap())
}

/** Half size when it's still sharp enough for a thumbnail: a quarter of the memory, and quicker to draw. */
private fun decodeSmall(path: String): android.graphics.Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 320) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** A saved item photo, loaded off the main thread. */
@Composable
fun rememberPhoto(name: String?): ImageBitmap? {
    val context = LocalContext.current
    // A new name starts over, so the picture before it never shows under it.
    val photo by key(name) { produceState(name?.let { PhotoCache.get(it) }, name) {
        if (name == null) { value = null; return@produceState }
        PhotoCache.get(name)?.let { value = it; return@produceState }
        value = withContext(Dispatchers.IO) {
            val f = File(File(context.filesDir, "photos"), name)
            if (!f.exists()) null else decodeSmall(f.path)?.asImageBitmap()?.also { it.prepareToDraw() }?.also { PhotoCache.put(name, it) }
        }
    } }
    return photo
}

@Composable
fun Thumb(name: String?, size: Dp, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val c = Receiptify.colors
    val bitmap = rememberPhoto(name)
    Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(c.glass), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, null, contentScale = ContentScale.Crop, alignment = Alignment.CenterStart, modifier = Modifier.size(size))
        } else {
            Icon(painterResource(com.receiptify.app.R.drawable.ic_barcode), null, tint = c.faint, modifier = Modifier.size(size * 0.45f))
        }
    }
}

/** Barya's sheet header: close button, centred title, optional trailing button. */
@Composable
fun SheetHeader(title: String, onClose: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(com.receiptify.app.R.drawable.ic_sf_xmark, "Close", onClose)
            Box(Modifier.weight(1f))
            trailing()
        }
        Text(title, style = font(20, FontWeight.SemiBold), color = Receiptify.colors.text)
    }
}
