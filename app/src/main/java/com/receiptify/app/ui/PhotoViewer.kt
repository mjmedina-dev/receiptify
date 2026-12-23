package com.receiptify.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.receiptify.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** The photo as it was saved; its thumbnail until that has loaded. */
@Composable
fun rememberFullPhoto(name: String): ImageBitmap? {
    val context = LocalContext.current
    val small = rememberPhoto(name)
    val full by key(name) { produceState<ImageBitmap?>(null, name) {
        val file = File(File(context.filesDir, "photos"), name)
        // One just taken may still be on its way to the disk.
        repeat(6) {
            value = withContext(Dispatchers.IO) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, o)
                var sample = 1
                while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1600) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }
            if (value != null) return@produceState
            delay(250)
        }
    } }
    return full ?: small
}

/** A photo filling the screen: pinch or double tap to look closer. */
@Composable
fun PhotoViewer(name: String, title: String, onDismiss: () -> Unit) = Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun move(to: Offset): Offset {
        val x = size.width * (scale - 1) / 2; val y = size.height * (scale - 1) / 2
        return Offset(to.x.coerceIn(-x, x), to.y.coerceIn(-y, y))
    }
    val pinch = rememberTransformableState { zoom, pan, _ -> scale = (scale * zoom).coerceIn(1f, 6f); shift = move(shift + pan) }
    Box(
        Modifier.fillMaxSize().background(Color.Black).onSizeChanged { size = it }.transformable(pinch)
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; shift = Offset.Zero }) },
    ) {
        rememberFullPhoto(name)?.let {
            Image(it, title.ifBlank { "Product photo" }, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = shift.x; translationY = shift.y })
        }
        GlassIconButton(R.drawable.ic_sf_xmark, "Close", onDismiss, Modifier.statusBarsPadding().padding(16.dp), foreground = Color.White, tint = Color.White.copy(alpha = 0.2f))
    }
}
