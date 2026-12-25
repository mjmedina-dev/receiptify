package com.receiptify.app.ui

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receiptify.app.R
import com.receiptify.app.data.CoffeeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Buy Me a Coffee". With [ask] it's the occasional pop-up, which leads to the QR code; without, the QR code straight away. When to ask is up to CoffeeReminder. */
@Composable
fun CoffeeSheet(ask: Boolean, onDismiss: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(ask) }
    ReceiptifySheet(onDismiss) { dismiss -> if (asking) Asking({ asking = false }, dismiss) else QrCode(dismiss) }
}

@Composable
private fun ColumnScope.Asking(onBuy: () -> Unit, dismiss: () -> Unit) {
    val c = Receiptify.colors
    val context = LocalContext.current
    SheetHeader("Enjoying Receiptify?", dismiss)
    Words {
        Text("☕", style = font(52))
        Text(
            "Receiptify is free, with no ads or subscriptions. If it helps you, you can buy me a coffee. It supports me and helps me continue this project.",
            style = font(17).copy(lineHeight = 23.sp), color = c.text, textAlign = TextAlign.Center,
        )
        Text("Tips are optional. Every feature stays free.", style = font(15), color = c.subtitle, textAlign = TextAlign.Center)
    }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CapsuleButton("Buy a Coffee", onBuy, Modifier.fillMaxWidth())
        CapsuleButton("Not Now", dismiss, Modifier.padding(top = 10.dp).fillMaxWidth(), background = c.glass, foreground = c.text)
        Box(
            Modifier.padding(top = 4.dp).clip(CircleShape).clickable(role = Role.Button) { CoffeeStore.turnOff(context); dismiss() }.heightIn(min = 48.dp).widthIn(min = 160.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Don't Ask Again", style = font(15, FontWeight.Medium), color = c.subtitle) }
    }
}

/** The GCash QR code. It can be saved, as a phone can't scan its own screen. */
@Composable
private fun ColumnScope.QrCode(dismiss: () -> Unit) {
    val c = Receiptify.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canSave = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { CoffeeStore.saveQrOpened(context, java.time.LocalDate.now().toEpochDay()) }
    SheetHeader("Buy Me a Coffee", dismiss)
    Words {
        Text("Thank you! Your tip supports me and helps me continue this project.", style = font(17).copy(lineHeight = 23.sp), color = c.text, textAlign = TextAlign.Center)
        // On white in every theme, or scanners can't read it.
        Image(
            painterResource(R.drawable.coffee_qr), "GCash QR code",
            Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.White),
        )
        Text("GCash · MA*K JU****E M.", style = font(17, FontWeight.SemiBold), color = c.text, textAlign = TextAlign.Center)
        Text(
            (if (canSave) "On this phone? Save the QR code, " else "On this phone? Take a screenshot, ") +
                "then upload it in GCash or another Philippine app that accepts InstaPay QR codes. Transfer fees may apply.",
            style = font(15).copy(lineHeight = 21.sp), color = c.subtitle, textAlign = TextAlign.Center,
        )
    }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) CapsuleButton("Save QR Code", {
            saving = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) { saveQr(context.applicationContext) }
                Toast.makeText(context, if (saved) "QR code saved to your photos" else "Couldn't save the QR code", Toast.LENGTH_SHORT).show()
                saving = false
            }
        }, Modifier.fillMaxWidth(), enabled = !saving)
        else CapsuleButton("Done", dismiss, Modifier.fillMaxWidth())
    }
}

/** The part that scrolls when a small screen or large text needs it. */
@Composable
private fun ColumnScope.Words(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

/** Puts the QR code in Pictures/Receiptify. From Android 10 this needs no permission. */
@RequiresApi(Build.VERSION_CODES.Q)
private fun saveQr(context: Context): Boolean {
    val resolver = context.contentResolver
    val uri = runCatching {
        resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "receiptify-gcash-qr.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Receiptify")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        })
    }.getOrNull() ?: return false
    return runCatching {
        context.resources.openRawResource(R.drawable.coffee_qr).use { from -> resolver.openOutputStream(uri)!!.use { from.copyTo(it) } }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }.onFailure { runCatching { resolver.delete(uri, null, null) } }.isSuccess
}
