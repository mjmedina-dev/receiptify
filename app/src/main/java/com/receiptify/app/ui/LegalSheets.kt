package com.receiptify.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receiptify.app.R

private val PrivacyParts = listOf(
    "Overview" to "Receiptify is designed to work without an account. Your receipts, photos and saved products are stored in the app on this device. They are not sent to the developer, and the app contains no advertising.",
    "Camera and Price Tags" to "The camera is used only while the scanner is open. Price tags and barcodes are recognized on this device, and camera images are not uploaded. A picture of a scanned tag is kept with your receipt, together with any product photo you choose to add.",
    "Information Stored on This Device" to "Receiptify stores the receipts, items, prices, budgets, photos and settings you create. This information is used only to provide the app's features.",
    "Google ML Kit" to "Text and barcode recognition is provided by Google ML Kit. Recognition takes place on this device, and the images and results are not sent to Google. ML Kit may send Google technical information, such as device model, app version, an installation identifier, performance measurements and error codes, to maintain and improve the service. Google handles this information under its own Privacy Policy.",
    "Backups and Exports" to "Backup files and spreadsheets are saved only to the location you select. If Android backup is turned on, your device may include app data in the backup linked to your Google Account. You can manage this in your device settings.",
    "Permissions" to "Camera: to scan price tags and take product photos. You can enter items manually without it.\n\nNetwork access: used by Google ML Kit for the technical information described above.",
    "Your Choices" to "You can delete individual items and receipts, clear saved products, or erase all data at any time in Settings. Uninstalling Receiptify removes the data stored in the app. Backup files saved elsewhere are not affected.",
)

/** Section after section of text on cards, under a sheet's header. */
@Composable
internal fun PrivacySheet(onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    val c = Receiptify.colors
    SheetHeader("Privacy", dismiss)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        PrivacyParts.forEach { (head, body) ->
            Column {
                Text(head, style = font(17, FontWeight.SemiBold), color = c.text, modifier = Modifier.semantics { heading() })
                Text(body, style = font(15).copy(lineHeight = 22.sp), color = c.subtitle, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Text("Last updated December 23, 2026", style = font(13), color = c.faint)
    }
}

private enum class License(val title: String, val file: String?) {
    GPL("GNU General Public License v3.0", "gpl-3.0"), APACHE("Apache License 2.0", "apache-2.0"), OFL("SIL Open Font License 1.1", "ofl-1.1"),
    BSD("BSD 2-Clause License", "leptonica-bsd"), GOOGLE("ML Kit Terms of Service", null)
}

private class Component(val name: String, val by: String, val license: License)

private val Components = listOf(
    "Application" to listOf(Component("Receiptify", "Includes modified open-source interface components", License.GPL)),
    "Libraries" to listOf(
        Component("AndroidX and Jetpack Compose", "The Android Open Source Project", License.APACHE),
        Component("CameraX", "The Android Open Source Project", License.APACHE),
        Component("Kotlin and Kotlin Coroutines", "JetBrains s.r.o. and contributors", License.APACHE),
        Component("Tesseract4Android", "Adaptech s.r.o. and contributors", License.APACHE),
        Component("Tesseract OCR and language data", "Google Inc. and contributors", License.APACHE),
        Component("Leptonica", "Leptonica", License.BSD),
        Component("Google ML Kit", "Google LLC", License.GOOGLE),
    ),
    "Fonts" to listOf(Component("Allo", "Josh Puckett and The Inter Project Authors", License.OFL), Component("Noto Sans Mono", "The Noto Project Authors", License.APACHE)),
)

/** What the app is built with. Each opens its license in full. */
@Composable
internal fun LicensesSheet(onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    val c = Receiptify.colors
    val context = LocalContext.current
    var reading by remember { mutableStateOf<License?>(null) }
    val scroll = rememberScrollState()
    val open = reading
    if (open != null) {
        BackHandler { reading = null }
        val paragraphs = remember(open) { runCatching { paragraphs(context.assets.open("licenses/${open.file}.txt").bufferedReader().readText()) }.getOrDefault(emptyList()) }
        SheetHeader(open.title.removePrefix("GNU ").replace("General Public License", "GPL"), { reading = null })
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(paragraphs) { Text(it, style = font(13).copy(lineHeight = 19.sp), color = c.subtitle) }
        }
        return@ReceiptifySheet
    }
    SheetHeader("Licenses", dismiss)
    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Text("Receiptify is built with open-source software. We thank the developers who make it available.", style = font(15).copy(lineHeight = 22.sp), color = c.subtitle, modifier = Modifier.padding(horizontal = 4.dp))
        Components.forEach { (section, list) ->
            Column {
                Text(section, style = font(15, FontWeight.SemiBold), color = c.subtitle, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() })
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.text.copy(alpha = 0.05f))) {
                    list.forEachIndexed { i, part ->
                        if (i > 0) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(c.text.copy(alpha = 0.12f)))
                        Row(
                            Modifier.fillMaxWidth().then(if (part.license.file != null) Modifier.clickable(role = Role.Button, onClickLabel = "Read the license") { reading = part.license } else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(part.name, style = font(16, FontWeight.SemiBold), color = c.text)
                                Text(part.by, style = font(14), color = c.subtitle, modifier = Modifier.padding(top = 2.dp))
                                Text(part.license.title, style = font(14), color = c.subtitle, modifier = Modifier.padding(top = 1.dp))
                            }
                            if (part.license.file != null) Icon(painterResource(R.drawable.ic_sf_chevron_right), null, tint = c.faint, modifier = Modifier.padding(start = 12.dp).size(8.dp, 14.dp))
                        }
                    }
                }
            }
        }
        Text("All product names and trademarks belong to their respective owners.", style = font(13), color = c.faint, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** The file's hard line breaks joined up, so its paragraphs wrap to the screen. */
private fun paragraphs(text: String): List<String> = text.replace("\r", "").split(Regex("\n[ \t]*\n")).map { p -> p.lines().joinToString(" ") { it.trim() }.trim() }.filter { it.isNotEmpty() }
