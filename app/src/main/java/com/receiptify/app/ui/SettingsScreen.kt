// Adapted from Barya, itself adapted from the Android port of Dime (rafsoh/dimeApp). GPL-3.0.
package com.receiptify.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.receiptify.app.R
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Region
import com.receiptify.app.data.pesos
import com.receiptify.app.AppViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val c = Receiptify.colors
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<String?>(null) }
    val at = Countries.of(vm.country)
    val today = remember { java.time.LocalDate.now().toString() }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::backUp) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::restore) }
    val saveSheet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportSpreadsheet) }
    val used by produceState("", vm.trips, vm.book, vm.working) { value = withContext(Dispatchers.IO) { android.text.format.Formatter.formatShortFileSize(context, vm.storageUsed()) } }
    val receipts = "${vm.trips.size} ${if (vm.trips.size == 1) "receipt" else "receipts"}"

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = tabBarClearance()),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        PageTitle("Settings")
        SettingsSection("General") {
            LinkRow(R.drawable.ic_globe, Blue, "Country", "${at.name} (${at.sign})") { sheet = "country" }
            Hairline()
            LinkRow(R.drawable.ic_sf_chart_bar, Green, "Default Budget", if (vm.defaultBudget > 0) pesos(vm.defaultBudget, at) else "None") { sheet = "budget" }
            Hairline()
            LinkRow(R.drawable.ic_sf_theme, Indigo, "Theme", (Looks.firstOrNull { it.first == vm.theme } ?: Looks.first()).second) { sheet = "theme" }
            Hairline()
            LinkRow(R.drawable.tab_log, Orange, "Receipt Design", receiptStyle(vm.design).name) { sheet = "design" }
            Hairline()
            SwitchRow(R.drawable.ic_sf_haptics, Coral, "Haptic Feedback", vm.haptics, vm::chooseHaptics)
        }
        SettingsSection("Scanning", "Automatic Add puts a clearly read item on your receipt after a short countdown, so you don't have to tap Add. Loyalty Card Pricing uses the member price when a tag shows two prices.") {
            SwitchRow(R.drawable.ic_bolt, Orange, "Automatic Add", vm.quickAdd, vm::chooseQuickAdd)
            Hairline()
            SwitchRow(R.drawable.ic_barcode, Coral, "Loyalty Card Pricing", Region.memberPrice, vm::chooseMember)
            Hairline()
            SwitchRow(R.drawable.ic_sf_sun, Green, "Keep Screen On", vm.keepAwake, vm::chooseKeepAwake)
            Hairline()
            LinkRow(R.drawable.ic_book, Gray, "How These Work", "") { sheet = "scanning" }
        }
        SettingsSection("Data", "A backup is one file with your receipts, saved products and photos. Restoring adds to what's on this phone and removes nothing.") {
            LinkRow(R.drawable.ic_sf_tray, Blue, "Back Up", if (vm.working) "Working…" else since(vm.backedUpAt)) { if (!vm.working) saveBackup.launch("Receiptify Backup $today.zip") }
            Hairline()
            LinkRow(R.drawable.ic_sf_arrow_up, Indigo, "Restore from Backup", "") { if (!vm.working) openBackup.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
            Hairline()
            LinkRow(R.drawable.ic_sf_export, Green, "Export Spreadsheet", "") { if (!vm.working) saveSheet.launch("Receiptify $today.csv") }
            Hairline()
            LinkRow(R.drawable.ic_book, Orange, "Saved Products", "${vm.book.size}") { sheet = "book" }
            Hairline()
            InfoRow(R.drawable.ic_sf_chart_bar, Gray, "Storage Used", used)
        }
        SettingsSection("Delete") {
            ActionRow("Clear Saved Products", enabled = vm.book.isNotEmpty()) { sheet = "erase-book" }
            Hairline(16)
            ActionRow("Delete All Receipts", enabled = vm.trips.isNotEmpty()) { sheet = "erase-trips" }
            Hairline(16)
            ActionRow("Erase All Data") { sheet = "erase-all" }
        }
        SettingsSection("Support") {
            LinkRow(R.drawable.ic_coffee, Coral, "Buy Me a Coffee", "") { sheet = "coffee" }
        }
        SettingsSection("About") {
            LinkRow(R.drawable.ic_sf_sparkles, Indigo, "Show Introduction", "", onClick = vm::welcomeAgain)
            Hairline()
            LinkRow(R.drawable.ic_sf_lock, Blue, "Privacy", "") { sheet = "privacy" }
            Hairline()
            LinkRow(R.drawable.ic_book, Gray, "Licenses", "") { sheet = "licenses" }
            Hairline()
            InfoRow(R.drawable.ic_barcode, Gray, "Version", remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() })
        }
    }
    val close = { sheet = null }
    when (sheet) {
        "country" -> CountrySheet(vm.country, vm::chooseCountry, close)
        "budget" -> BudgetSheet(vm.defaultBudget, 0, usualSpend(vm.trips, at), at, vm::chooseDefaultBudget, "Default Budget", close)
        "theme" -> ThemeSheet(vm.theme, vm::chooseTheme, close)
        "design" -> DesignSheet(vm.design, vm.country, vm::chooseDesign, close)
        "book" -> PriceBookSheet(vm.book, vm::forget, close)
        "erase-book" -> ConfirmSheet("Clear saved products?", "Receiptify will forget the names and prices of ${vm.book.size} products. Your receipts stay as they are.", "Clear Saved Products", vm::eraseProducts, close)
        "erase-trips" -> ConfirmSheet("Delete $receipts?", "This can't be undone. Back up first if you may need them again.", "Delete All Receipts", vm::eraseReceipts, close)
        "erase-all" -> ConfirmSheet("Erase all data?", "Your $receipts, saved products, photos and settings will be permanently deleted from this phone. This can't be undone. Backup files you saved elsewhere are kept.", "Erase All Data", vm::eraseAll, close)
        "scanning" -> TextSheet("How These Work", listOf(
            "Automatic Add" to "When it's on, a tag that was read clearly goes onto your receipt by itself after a short countdown. Touch the card to stop the countdown and decide yourself.\n\nIt always waits for you when something needs checking, such as a missing name, an unclear price, or an item sold by weight.\n\nWhen it's off, nothing is added until you tap Add to Cart.",
            "Loyalty Card Pricing" to "Some tags show two prices: a regular price, and a lower one for people with the store's loyalty card.\n\nFor example, a tag says ${pesos(12000, at)} regular and ${pesos(9900, at)} with a card. When this is on, Receiptify uses ${pesos(9900, at)}. When it's off, it uses ${pesos(12000, at)}.\n\nTurn it on only if you have the store's card, or your total will be lower than what you pay. You can switch between the two prices after each scan.",
            "Keep Screen On" to "Stops your screen from turning off while a receipt is open. It uses more battery.",
        ), close)
        "coffee" -> CoffeeSheet(ask = false, close)
        "privacy" -> PrivacySheet(close)
        "licenses" -> LicensesSheet(close)
    }
}

private val Blue = Color(0xFF3478F6)
private val Green = Color(0xFF35B99A)
private val Indigo = Color(0xFF5E5CE6)
private val Coral = Color(0xFFE8786B)
private val Orange = Color(0xFFF2A33A)
private val Gray = Color(0xFF8E8E93)
private fun since(at: Long): String {
    if (at <= 0) return "Never"
    val day = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    return when (val days = java.time.temporal.ChronoUnit.DAYS.between(day, java.time.LocalDate.now())) {
        in Long.MIN_VALUE..0L -> "Today"
        1L -> "Yesterday"
        else -> "$days days ago"
    }
}

/** Every theme, each shown in its own colours. It changes behind the sheet as soon as it's tapped. */
@Composable
private fun ThemeSheet(chosen: String, onChoose: (String) -> Unit, onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    val c = Receiptify.colors
    val night = androidx.compose.foundation.isSystemInDarkTheme()
    SheetHeader("Theme", dismiss)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Looks.forEach { (id, name) ->
            val look = palette(id, night)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(if (id == chosen) c.glass else Color.Transparent)
                    .selectable(id == chosen, role = Role.RadioButton) { onChoose(id) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // The page, a receipt on it, and the button colour.
                Row(
                    Modifier.size(76.dp, 48.dp).clip(RoundedCornerShape(12.dp)).background(look.page).border(1.dp, c.text.copy(alpha = 0.16f), RoundedCornerShape(12.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.size(26.dp, 32.dp).clip(RoundedCornerShape(5.dp)).background(look.paper).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(16, 11, 14).forEach { w -> Box(Modifier.size(w.dp, 2.5.dp).background(look.ink, CircleShape)) }
                    }
                    Box(Modifier.size(22.dp).background(look.button, CircleShape))
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = font(17, if (id == chosen) FontWeight.SemiBold else FontWeight.Medium), color = c.text)
                    if (id == "system") Text("Follows your phone's light or dark mode", style = font(13), color = c.subtitle)
                }
                if (id == chosen) Icon(painterResource(R.drawable.ic_sf_checkmark), null, tint = c.text, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Every receipt design, as it looks with the current theme. */
@Composable
private fun DesignSheet(chosen: String, country: String, onChoose: (String) -> Unit, onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    SheetHeader("Receipt Design", dismiss)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) { DesignGrid(chosen, country, 2, onChoose = onChoose) }
}

/** Says exactly what will be lost, with the safe way out always there. */
@Composable
private fun ConfirmSheet(title: String, message: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    val c = Receiptify.colors
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 28.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = font(22, FontWeight.Bold), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(message, style = font(16).copy(lineHeight = 22.sp), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        CapsuleButton(action, { onConfirm(); dismiss() }, Modifier.fillMaxWidth(), background = if (c.isDark) Color(0xFFD8484A) else c.red, foreground = Color.White)
        CapsuleButton("Cancel", dismiss, Modifier.padding(top = 10.dp).fillMaxWidth(), background = c.glass, foreground = c.text)
    }
}

@Composable
private fun TextSheet(title: String, parts: List<Pair<String, String>>, onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    val c = Receiptify.colors
    SheetHeader(title, dismiss)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        parts.forEach { (head, body) ->
            Column {
                Text(head, style = font(17, FontWeight.SemiBold), color = c.text)
                Text(body, style = font(15).copy(lineHeight = 21.sp), color = c.subtitle, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(icon: Int, color: Color, title: String, value: String) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Badge(icon, color)
    Text(title, style = font(17), color = Receiptify.colors.text, modifier = Modifier.weight(1f))
    Text(value, style = font(17), color = Receiptify.colors.subtitle, maxLines = 1)
}

@Composable
private fun ActionRow(title: String, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart,
) { Text(title, style = font(17), color = if (enabled) Receiptify.colors.red else Receiptify.colors.faint.copy(alpha = 0.6f)) }

@Composable
internal fun SettingsSection(title: String, footer: String? = null, content: @Composable ColumnScope.() -> Unit) = Column {
    val c = Receiptify.colors
    Text(title, style = font(15, FontWeight.SemiBold), color = c.subtitle, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card).padding(vertical = 2.dp), content = content)
    if (footer != null) Text(footer, style = font(13).copy(lineHeight = 18.sp), color = c.subtitle, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
}

@Composable
internal fun Hairline(start: Int = 58) = HorizontalDivider(Modifier.padding(start = start.dp, end = 16.dp), 0.5.dp, if (Receiptify.colors.isDark) Color(0x99545458) else Color(0x4A3C3C43))

@Composable
private fun Badge(icon: Int, color: Color) = Box(Modifier.size(30.dp).background(color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
    Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(18.dp))
}

@Composable
internal fun LinkRow(icon: Int, color: Color, title: String, value: String, onClick: () -> Unit) {
    val c = Receiptify.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(icon, color)
        Text(title, style = font(17), color = c.text, maxLines = 1)
        Text(value, style = font(17), color = c.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_sf_chevron_right), null, tint = c.faint, modifier = Modifier.size(8.dp, 14.dp))
    }
}

@Composable
private fun SwitchRow(icon: Int, color: Color, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(icon, color)
        Text(title, style = font(17), color = Receiptify.colors.text, modifier = Modifier.weight(1f))
        Toggle(checked)
    }
}

@Composable
internal fun Toggle(checked: Boolean) {
    val dark = Receiptify.colors.isDark
    val track by animateColorAsState(if (checked) Receiptify.colors.switchOn else if (dark) Color(0xFF5A5A5E) else Color(0xFFC2C2C4), label = "track")
    val thumb by animateDpAsState(if (checked) 23.dp else 2.dp, label = "thumb")
    Box(Modifier.size(63.dp, 28.dp).background(track, CircleShape), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(thumb.roundToPx(), 0) }.size(38.dp, 24.dp).background(Color.White, CircleShape))
    }
}

/** The one size every page's title has. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) = Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
    Text(text, style = font(32, FontWeight.Bold), color = Receiptify.colors.text, maxLines = 1, modifier = Modifier.semantics { heading() })
}
