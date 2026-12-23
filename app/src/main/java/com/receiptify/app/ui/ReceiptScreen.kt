package com.receiptify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.receiptify.app.R
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Product
import com.receiptify.app.data.Trip
import com.receiptify.app.data.amount
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Region
import com.receiptify.app.data.Weight
import com.receiptify.app.data.label
import com.receiptify.app.data.parseCents
import com.receiptify.app.data.pesos
import com.receiptify.app.data.plainAmount
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReceiptScreen(
    trip: Trip,
    usual: Long,
    onScan: () -> Unit,
    onType: () -> Unit,
    onEdit: (CartItem) -> Unit,
    onRemove: (Long) -> Unit,
    removed: com.receiptify.app.AppViewModel.TakenOff?,
    onPutBack: () -> Unit,
    onRemoveDone: () -> Unit,
    onBudget: (Long) -> Unit,
    onStoreName: (String) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onTax: (Int) -> Unit,
    onCountry: (String) -> Unit,
) {
    val c = Receiptify.colors
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }

    var dock by remember { mutableStateOf(0) }
    Box(
        Modifier.fillMaxSize().paperTable(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = with(LocalDensity.current) { dock.toDp() } + 24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Row(Modifier.statusBarsPadding().padding(top = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(R.drawable.ic_sf_chevron_left, "All receipts", onBack)
                    Text(
                        "Cart", style = font(20, FontWeight.SemiBold), color = c.text, textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Box {
                        GlassIconButton(R.drawable.ic_sf_ellipsis, "More", { menu = true })
                        if (menu) GlassPopoverMenu(onDismiss = { menu = false }, alignment = Alignment.End) {
                            GlassPopoverRow("Rename Receipt", { menu = false; sheet = "store" }, icon = { PopoverIcon(R.drawable.ic_sf_pencil) })
                            GlassPopoverRow("Country", { menu = false; sheet = "country" }, detail = Region.country.code, icon = { PopoverIcon(R.drawable.ic_globe) })
                            if (Region.country.taxOnTop) GlassPopoverRow("Sales Tax", { menu = false; sheet = "tax" }, detail = "${taxText(trip.taxBp)}%", icon = { PopoverIcon(R.drawable.ic_percent) })
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(0.5.dp).background(c.text.copy(alpha = 0.18f)))
                            GlassPopoverRow("Delete Receipt", { menu = false; onDelete() }, color = c.red, icon = { PopoverIcon(R.drawable.ic_sf_trash, c.red) })
                        }
                    }
                }
            }
            item { ReceiptTop(trip) { sheet = "store" } }
            if (trip.items.isEmpty()) {
                item { EmptyReceipt() }
            } else {
                items(trip.items, key = { it.id }, contentType = { "item" }) { Box(Modifier.animateItem()) { ReceiptItem(it, { onRemove(it.id) }) { onEdit(it) } } }
            }
            item { ReceiptFoot(trip) }
        }

        BottomBar(trip, onScan, onType, { sheet = "budget" }, Modifier.align(Alignment.BottomCenter).onSizeChanged { dock = it.height })
        RemovedNotice(removed?.takeIf { it.trip == trip.id }, onPutBack, onRemoveDone, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { dock.toDp() } + 10.dp))
    }

    when (sheet) {
        "budget" -> BudgetSheet(trip.budgetCents, trip.totalCents, usual, Region.country, onBudget) { sheet = null }
        "store" -> PromptSheet("Rename Receipt", trip.storeName, "Receipt name", KeyboardType.Text, null,
            onSave = onStoreName, onDismiss = { sheet = null })
        "tax" -> PromptSheet("Sales Tax", if (trip.taxBp > 0) taxText(trip.taxBp) else "", "8.25", KeyboardType.Decimal, "%",
            onSave = { onTax(taxFrom(it)) }, onDismiss = { sheet = null })
        "country" -> CountrySheet(trip.country, onCountry, onDismiss = { sheet = null })
    }
}

// The receipt is drawn in three parts (top, items, foot) so the list stays lazy; the paper's torn edges are on the
// top and foot.

private val paperPadding = Modifier.padding(horizontal = 20.dp)

@Composable
private fun Paper(edge: PaperEdge, content: @Composable () -> Unit) {
    val end = LocalReceiptStyle.current.end
    val shape = remember(edge, end) { if (edge == PaperEdge.NONE) androidx.compose.ui.graphics.RectangleShape else PaperShape(end, top = edge == PaperEdge.TOP, bottom = edge == PaperEdge.BOTTOM) }
    Box(Modifier.fillMaxWidth().clip(shape).paper(row = edge == PaperEdge.NONE)) { content() }
}

private enum class PaperEdge { TOP, BOTTOM, NONE }

@Composable
private fun ReceiptTop(trip: Trip, onRename: () -> Unit) {
    val c = Receiptify.colors
    val style = LocalReceiptStyle.current
    val date = remember(trip.startedAt) { SimpleDateFormat("MMM dd, yyyy   h:mm a", Locale.US).format(Date(trip.startedAt)).uppercase() }
    Paper(PaperEdge.TOP) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().then(if (style.band) Modifier.background(c.button) else Modifier).then(paperPadding).padding(top = if (style.end == PaperEnd.PUNCHED) 28.dp else 18.dp, bottom = 10.dp),
                horizontalAlignment = if (style.left) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                Text(
                    trip.storeName, style = slip(if (style.left) 22 else 18, FontWeight.Bold).copy(lineHeight = 27.sp), color = if (style.band) c.onButton else c.ink,
                    textAlign = if (style.left) TextAlign.Start else TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Rename", onClick = onRename).padding(horizontal = if (style.left) 0.dp else 8.dp),
                )
                Text(date, style = slip(12), color = if (style.band) c.onButton.copy(alpha = 0.85f) else c.inkFaded)
            }
            if (style.band) Spacer(Modifier.height(6.dp)) else DashedRule(paperPadding.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun EmptyReceipt() {
    val c = Receiptify.colors
    Paper(PaperEdge.NONE) {
        Column(paperPadding.padding(vertical = 40.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NO ITEMS ADDED", style = slip(15, FontWeight.Bold), color = c.ink)
            Spacer(Modifier.height(6.dp))
            Text("Scan a shelf price tag\nto add your first item.", style = slip(13), color = c.inkFaded, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Barya's swipe to delete (ui/dime/TransactionRow.kt, GPL-3.0): the line slides over the paper and a round button grows
 * in behind it, turning red once letting go deletes. Let go any sooner and the line slides back.
 */
@Composable
private fun SwipeAway(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val screenWidth = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toFloat().coerceAtLeast(1f)
    // Read while drawing, never while composing, so a swipe only moves the line.
    var offset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val swiped by remember { derivedStateOf { offset != 0f } }
    val remove by rememberUpdatedState(onRemove)
    Box(
        Modifier.fillMaxWidth().semantics { customActions = listOf(CustomAccessibilityAction("Delete") { remove(); true }) }
            .draggable(
                rememberDraggableState { offset = minOf(0f, offset + it) }, Orientation.Horizontal,
                onDragStopped = {
                    if (-offset > screenWidth * SWIPE_DELETES) {
                        androidx.compose.animation.core.animate(offset, -screenWidth, animationSpec = tween(300)) { v, _ -> offset = v }
                        remove()
                    } else androidx.compose.animation.core.animate(offset, 0f, animationSpec = tween(300)) { v, _ -> offset = v }
                },
            ),
    ) {
        if (swiped) SwipeDeleteButton({ offset }, screenWidth, Modifier.align(Alignment.CenterEnd))
        Box(Modifier.graphicsLayer { translationX = offset }) { content() }
    }
}

/** How far across the screen a line is pulled before letting go deletes it. */
private const val SWIPE_DELETES = 0.42f

@Composable
private fun SwipeDeleteButton(offset: () -> Float, screenWidth: Float, modifier: Modifier) {
    val c = Receiptify.colors
    val haptics = LocalHapticFeedback.current
    val deletes by remember(screenWidth) { derivedStateOf { -offset() > screenWidth * SWIPE_DELETES } }
    LaunchedEffect(deletes) { if (deletes) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    // The bounce as it crosses the line where letting go deletes.
    val armed by androidx.compose.animation.core.animateFloatAsState(if (deletes) 1.08f else 1f, spring(0.55f, 440f), label = "armed")
    Box(
        modifier.padding(end = 10.dp).graphicsLayer {
            val reveal = minOf(1f, -offset() / (screenWidth * 0.2f))
            translationX = maxOf(0f, 56.dp.toPx() + offset())
            val size = (0.6f + 0.4f * reveal) * armed
            scaleX = size; scaleY = size
            alpha = reveal
        }.size(34.dp).background(if (deletes) c.red.copy(alpha = 0.35f) else c.glass, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(if (deletes) R.drawable.ic_sf_trash_fill else R.drawable.ic_sf_trash), null, tint = if (deletes) c.red else c.ink, modifier = Modifier.size(17.dp))
    }
}

/** The item just deleted, with a few seconds to bring it back. */
@Composable
private fun RemovedNotice(removed: com.receiptify.app.AppViewModel.TakenOff?, onPutBack: () -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val c = Receiptify.colors
    LaunchedEffect(removed) { if (removed != null) { delay(5000); onDone() } }
    var last by remember { mutableStateOf("") }
    if (removed != null) last = removed.item.name
    AnimatedVisibility(removed != null, modifier.padding(horizontal = 24.dp), enter = fadeIn() + scaleIn(spring(0.8f, 500f), initialScale = 0.9f), exit = fadeOut(tween(160))) {
        Row(
            Modifier.clip(CircleShape).background(c.button).padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$last deleted", style = font(15), color = c.onButton, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(14.dp))
            Box(Modifier.height(44.dp).clip(CircleShape).background(c.onButton.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = onPutBack).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text("Undo", style = font(15, FontWeight.Bold), color = c.onButton)
            }
        }
    }
}

@Composable
private fun ReceiptItem(item: CartItem, onRemove: () -> Unit, onClick: () -> Unit) {
    val c = Receiptify.colors
    Paper(PaperEdge.NONE) { SwipeAway(onRemove) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Edit", onClick = onClick).then(paperPadding).heightIn(min = 36.dp).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.photo != null) {
                Thumb(item.photo, 30.dp, corner = 7.dp)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row {
                    Text(item.name, style = slip(13, FontWeight.Bold), color = c.ink, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(amount(item.grossCents), style = slip(13, FontWeight.Bold), color = c.ink, modifier = Modifier.padding(start = 12.dp))
                }
                val each = item.grams?.let { "${Weight.text(it)} ${Weight.unit.uppercase()} @ ${amount(Weight.price(item.unitCents))}/${Weight.unit.uppercase()}" } ?: "@ ${amount(item.unitCents)}"
                val count = when { item.grams == null -> "${item.qty} "; item.qty > 1 -> "${item.qty} × "; else -> "" }
                // One piece at its full price needs no second line.
                if (item.qty > 1 || item.grams != null) Text("$count$each", style = slip(12), color = c.inkFaded)
                if (item.discountCents > 0) ReceiptLine(item.promo.label(), "-${amount(item.discountCents)}", c.green)
                if (item.depositCents > 0) ReceiptLine("DEPOSIT", amount(item.depositCents * item.qty), c.inkFaded)
            }
        }
    } }
}

@Composable
private fun ReceiptFoot(trip: Trip) {
    val c = Receiptify.colors
    // Nothing to add up yet: just the end of the paper, not a list of zeros.
    if (trip.items.isEmpty()) { Paper(PaperEdge.BOTTOM) { Spacer(Modifier.fillMaxWidth().height(28.dp)) }; return }
    Paper(PaperEdge.BOTTOM) {
        Column(paperPadding.padding(top = 4.dp, bottom = 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            DashedRule(Modifier.padding(bottom = 5.dp))
            ReceiptLine("ITEMS", "${trip.pieces}", c.ink)
            ReceiptLine("SUBTOTAL", amount(trip.subtotalCents), c.ink)
            if (trip.savedCents > 0) ReceiptLine("TOTAL SAVINGS", "-${amount(trip.savedCents)}", c.green)
            if (trip.depositCents > 0) ReceiptLine("DEPOSITS", amount(trip.depositCents), c.ink)
            if (trip.taxBp > 0) ReceiptLine("TAX ${taxText(trip.taxBp)}%", amount(trip.taxCents), c.ink)
            DashedRule(Modifier.padding(vertical = 5.dp), color = c.ink, double = true)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TOTAL", style = slip(16, FontWeight.Bold), color = c.ink, modifier = Modifier.weight(1f))
                Text(pesos(trip.totalCents), style = slip(18, FontWeight.Bold), color = c.ink)
            }
            DashedRule(Modifier.padding(vertical = 5.dp), color = c.ink, double = true)
            Spacer(Modifier.height(8.dp))
            if (LocalReceiptStyle.current.barcode) { FakeBarcode(trip.startedAt, Modifier.width(150.dp).height(28.dp)); Spacer(Modifier.height(6.dp)) }
            Text(if (trip.sample) "SAMPLE · NOT COUNTED IN SPENDING" else "NOT VALID AS AN OFFICIAL RECEIPT", style = slip(10), color = c.inkFaded)
            Text("THANK YOU", style = slip(12, FontWeight.Bold), color = c.ink)
        }
    }
}

/** A receipt row: label on the left, amount on the right. */
@Composable
fun ReceiptLine(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = slip(12, if (bold) FontWeight.Bold else FontWeight.Medium), color = color, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = slip(12, if (bold) FontWeight.Bold else FontWeight.Medium), color = color)
    }
}

/** Everything that's done to a receipt, in reach of a thumb: its total against the budget, then the camera. */
@Composable
private fun BottomBar(
    trip: Trip, onScan: () -> Unit, onType: () -> Unit, onBudget: () -> Unit, modifier: Modifier,
) {
    val c = Receiptify.colors
    val shape = RoundedCornerShape(34.dp)
    val over = trip.budgetCents > 0 && trip.leftCents < 0
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
            // The shadow already clips to its shape.
            .background(c.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = "Set budget", onClick = onBudget).padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Total", style = font(14), color = c.subtitle)
                    RollingText(pesos(trip.totalCents), font(34, FontWeight.Bold), c.text)
                }
                // The same place and shape with a budget or without one.
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (trip.budgetCents <= 0) "Budget" else if (over) "Over budget" else "Remaining", style = font(14), color = c.subtitle)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(42.dp)) {
                        if (trip.budgetCents <= 0) Text("Not set", style = font(20, FontWeight.SemiBold), color = c.text)
                        else RollingText(pesos(kotlin.math.abs(trip.leftCents)), font(20, FontWeight.SemiBold), if (over) c.red else c.green)
                        Icon(painterResource(R.drawable.ic_sf_chevron_right), null, tint = c.faint, modifier = Modifier.padding(start = 8.dp).size(7.dp, 13.dp))
                    }
                }
            }
            if (trip.budgetCents > 0) {
                val share = (trip.totalCents.toFloat() / trip.budgetCents).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { share }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = when { over -> c.red; share >= 0.8f -> c.yellow; else -> c.green }, trackColor = c.glass,
                    strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
                )
            }
        }
        // One bar for both ways to add an item: the camera, and typing it in.
        Row(
            Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(22.dp)).background(if (c.isDark) Color(0xFF3A3A3C) else c.button),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { onScan() }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_barcode), null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Text("Scan Price Tag", style = font(17, FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 14.dp))
            }
            Box(Modifier.width(1.dp).height(36.dp).background(Color.White.copy(alpha = 0.22f)))
            Column(
                Modifier.width(76.dp).fillMaxHeight().clickable(role = Role.Button, onClickLabel = "Enter item manually", onClick = onType),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Icon(painterResource(R.drawable.ic_keyboard), null, tint = Color.White, modifier = Modifier.size(22.dp))
                Text("Type", style = font(13, FontWeight.SemiBold), color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

/** 825 → "8.25". */
internal fun taxText(bp: Int) = java.math.BigDecimal(bp).movePointLeft(2).stripTrailingZeros().toPlainString()

/** "8.25" or "8,25" → 825. Three decimals are rounded: "8.875" is 888, never 8,875 percent. */
internal fun taxFrom(text: String): Int = if ('-' in text) 0 else text.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').toBigDecimalOrNull()
    ?.movePointRight(2)?.setScale(0, java.math.RoundingMode.HALF_UP)?.min(java.math.BigDecimal(5000))?.toInt() ?: 0

/** One value to type in, such as the budget. */
@Composable
internal fun PromptSheet(
    title: String, initial: String, placeholder: String, keyboardType: KeyboardType, prefix: String?,
    onSave: (String) -> Unit, onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    ReceiptifySheet(onDismiss) { dismiss ->
        SheetHeader(title, dismiss)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GlassField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = placeholder, style = font(22, FontWeight.SemiBold), keyboardType = keyboardType, prefix = prefix, focus = rememberOpenKeyboard(), onDone = { onSave(text); dismiss() })
            CapsuleButton("Save", { onSave(text); dismiss() }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun PriceBookSheet(book: Map<String, Product>, onForget: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Receiptify.colors
    val products = remember(book) { book.values.sortedBy { it.name } }
    ReceiptifySheet(onDismiss) { dismiss ->
        SheetHeader("Saved Products", dismiss)
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (products.isEmpty()) item {
                Text("Scanned products are stored here with their latest price for faster, more accurate recognition.", style = font(16), color = c.subtitle)
            }
            items(products, key = { it.barcode }) { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Thumb(p.photo, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = font(16, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (com.receiptify.app.scan.Scan.isTagKey(p.barcode)) "Shelf tag" else "${p.format ?: ""} ${p.barcode}".trim(), style = slip(12), color = c.faint, maxLines = 1)
                    }
                    Text(pesos(p.unitCents, Countries.of(p.country)), style = font(16, FontWeight.SemiBold), color = c.text)
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(R.drawable.ic_sf_trash, "Remove ${p.name}", { onForget(p.barcode) }, modifier = Modifier.size(36.dp), foreground = c.red)
                }
            }
        }
    }
}
