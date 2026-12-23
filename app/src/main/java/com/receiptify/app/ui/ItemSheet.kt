package com.receiptify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.receiptify.app.R
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Promo
import com.receiptify.app.data.amount
import com.receiptify.app.data.Region
import com.receiptify.app.data.Weight
import com.receiptify.app.data.label
import com.receiptify.app.data.parseCents
import com.receiptify.app.data.pesos
import com.receiptify.app.data.piecesToUnlock
import com.receiptify.app.data.plainAmount
import com.receiptify.app.data.promoDiscount

/** An item being added or changed. Kept outside the sheet so it survives a trip to the camera for a photo. */
data class Draft(
    val editingId: Long? = null,
    val barcode: String? = null,
    val format: String? = null,
    val name: String = "",
    val priceText: String = "",
    val qty: Int = 1,
    val promo: Promo = Promo.None,
    val photo: String? = null,
    val nameOptions: List<String> = emptyList(),
    val priceOptions: List<Long> = emptyList(),
    val suggestedPromo: Promo? = null,
    val savedPrice: Long? = null,
    val nameFromBook: Boolean = false,
    /** Sold by the kilo: the price is per kilo, and [weightText] (kilos) says how much. */
    val perKilo: Boolean = false,
    val weightText: String = "",
    /** Bottle deposit on each piece. */
    val depositCents: Long = 0,
) {
    val unitCents: Long? get() = parseCents(priceText)?.let { if (perKilo) Weight.toPerKilo(it) else it }
    val grams: Int? get() = if (perKilo) Weight.parse(weightText) else null

    fun toItem(): CartItem? {
        val unit = unitCents ?: return null
        if (unit <= 0) return null
        if (perKilo && grams == null) return null
        return CartItem(
            id = editingId ?: System.currentTimeMillis(),
            barcode = barcode, format = format,
            name = name.trim().uppercase().ifEmpty { "ITEM" },
            unitCents = unit, qty = qty, promo = promo, photo = photo, grams = grams, depositCents = depositCents,
        )
    }

    companion object {
        fun of(item: CartItem) = Draft(
            editingId = item.id, barcode = item.barcode, format = item.format, name = item.name,
            priceText = plainAmount(if (item.grams != null) Weight.price(item.unitCents) else item.unitCents), depositCents = item.depositCents, qty = item.qty, promo = item.promo, photo = item.photo,
            perKilo = item.grams != null, weightText = item.grams?.let(Weight::text).orEmpty(),
        )
    }
}

private enum class PromoKind(val title: String) { NONE("None"), PERCENT("% Off"), B1T1("Buy 1 Take 1"), B2T1("Buy 2 Take 1"), BUNDLE("Bundle"), AMOUNT("Amount Off"), WHOLESALE("Bulk Price") }

private fun Promo.kind(): PromoKind = when (this) {
    Promo.None -> PromoKind.NONE
    is Promo.PercentOff -> PromoKind.PERCENT
    is Promo.BuyTake -> if (buy == 1 && take == 1) PromoKind.B1T1 else PromoKind.B2T1
    is Promo.Bundle -> PromoKind.BUNDLE
    is Promo.AmountOff -> PromoKind.AMOUNT
    is Promo.Wholesale -> PromoKind.WHOLESALE
}

@Composable
fun ItemSheet(
    draft: () -> Draft?,
    onChange: (Draft) -> Unit,
    onTakePhoto: () -> Unit,
    onSave: (CartItem) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) = ReceiptifySheet(onDismiss) { dismiss ->
    val d = draft()
    if (d != null) ItemForm(d, onChange, onTakePhoto, onSave, onDelete, dismiss)
}

@Composable
private fun ColumnScope.ItemForm(draft: Draft, onChange: (Draft) -> Unit, onTakePhoto: () -> Unit, onSave: (CartItem) -> Unit, onDelete: (Long) -> Unit, dismiss: () -> Unit) {
    val c = Receiptify.colors
    val kilo = if (Region.country.pounds) "Pound" else "Kilo"
    var viewing by remember { mutableStateOf(false) }
    // A scanned tag's prices by weight are per kilo; the field takes them per pound where that's the custom.
    val byWeight = remember { draft.perKilo }
    fun shown(cents: Long) = if (byWeight) Weight.price(cents) else cents
    fun number(s: String) = s.filter { it.isDigit() || it == '.' || it == ',' }
    SheetHeader(if (draft.editingId == null) "Add Item" else "Edit Item", dismiss) {
        if (draft.editingId != null) {
            GlassIconButton(R.drawable.ic_sf_trash, "Remove from receipt", { onDelete(draft.editingId); dismiss() }, foreground = c.red)
        }
    }
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The photo there is comes first: a tap opens it whole. Taking another is its own button.
            draft.photo?.let { photo ->
                Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(22.dp)).background(c.glass).clickable(role = Role.Button, onClickLabel = "View photo") { viewing = true }) {
                    rememberFullPhoto(photo)?.let { Image(it, "Photo of ${draft.name.ifBlank { "this item" }}", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(10.dp).height(44.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f))
                            .clickable(role = Role.Button, onClick = onTakePhoto).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_camera), null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
                        Text("Add Product Photo", style = font(14, FontWeight.SemiBold), color = androidx.compose.ui.graphics.Color.White)
                    }
                }
                if (viewing) PhotoViewer(photo, draft.name) { viewing = false }
            }
            Group {
                Row(Modifier.padding(start = if (draft.photo == null) 12.dp else 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (draft.photo == null) {
                        Column(
                            Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(role = Role.Button, onClickLabel = "Add product photo", onClick = onTakePhoto),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(painterResource(R.drawable.ic_camera), "Add product photo", tint = c.text, modifier = Modifier.size(22.dp))
                            Text("Photo", style = font(12, FontWeight.SemiBold), color = c.subtitle, modifier = Modifier.padding(top = 3.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        PlainField(draft.name, { onChange(draft.copy(name = it)) }, "Item name", font(19, FontWeight.SemiBold), Modifier.fillMaxWidth())
                        draft.savedPrice?.let { Text("Last price ${pesos(shown(it))}", style = font(14), color = c.green, modifier = Modifier.padding(top = 2.dp)) }
                    }
                }
                Hairline(16)
                FormRow(if (draft.perKilo) "Price per $kilo" else "Price") {
                    PlainField(draft.priceText, { onChange(draft.copy(priceText = number(it))) }, "0.00", font(22, FontWeight.Bold), Modifier.width(190.dp), number = true, sign = Region.country.sign)
                }
                Hairline(16)
                if (draft.perKilo) FormRow("Weight") {
                    PlainField(draft.weightText, { onChange(draft.copy(weightText = number(it))) }, "0", font(20, FontWeight.SemiBold), Modifier.width(96.dp), number = true)
                    Text(Weight.unit, style = font(17), color = c.subtitle, modifier = Modifier.padding(start = 6.dp))
                } else FormRow("Quantity") { Stepper(draft.qty, { onChange(draft.copy(qty = it)) }) }
            }
            // What the tag seemed to say, right under the fields it fills.
            Suggestions(draft.nameOptions.filter { it != draft.name.trim().uppercase() }) { onChange(draft.copy(name = it)) }
            Suggestions(draft.priceOptions.map { shown(it) }.distinct().filter { it != parseCents(draft.priceText) }.map { pesos(it) }) { chosen ->
                parseCents(chosen)?.let { onChange(draft.copy(priceText = plainAmount(it))) }
            }
        }

        PromoEditor(draft, onChange)

        Section("More Options") {
            Group {
                ToggleRow("Sold by the $kilo", draft.perKilo) { onChange(draft.copy(perKilo = it, weightText = draft.weightText.ifEmpty { "1" })) }
                Hairline(16)
                ToggleRow("Bottle Deposit", draft.depositCents > 0) { onChange(draft.copy(depositCents = if (it) 25 else 0)) }
                if (draft.depositCents > 0) {
                    var text by remember { mutableStateOf(plainAmount(draft.depositCents)) }
                    Hairline(16)
                    FormRow("Deposit Each") {
                        PlainField(text, { text = number(it); parseCents(text)?.takeIf { d -> d > 0 }?.let { d -> onChange(draft.copy(depositCents = d)) } }, "0.25", font(17, FontWeight.SemiBold), Modifier.width(140.dp), number = true, sign = Region.country.sign)
                    }
                }
            }
        }

        // Only when there's something to work out: a plain item's total is on the button.
        if (draft.perKilo || draft.promo != Promo.None || draft.depositCents > 0) LinePreview(draft)
    }
    // Always in reach, above the keyboard too.
    val item = draft.toItem()
    CapsuleButton(
        text = when {
            item == null -> if (draft.perKilo && draft.unitCents != null) "Enter Weight" else "Enter Price"
            draft.editingId == null -> "Add to Cart · ${pesos(item.netCents)}"
            else -> "Save · ${pesos(item.netCents)}"
        },
        onClick = { if (item != null) { onSave(item); dismiss() } },
        enabled = item != null,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
    )
}

/** Rows that belong together, on one rounded panel. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Receiptify.colors.glass), content = content)

@Composable
private fun FormRow(title: String, value: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, style = font(17), color = Receiptify.colors.text, modifier = Modifier.weight(1f))
    value()
}

@Composable
private fun ToggleRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, style = font(17), color = Receiptify.colors.text, modifier = Modifier.weight(1f))
    Toggle(on)
}

/** A field with no box of its own, for inside a [Group]. Numbers sit against the right edge. */
@Composable
private fun PlainField(value: String, onChange: (String) -> Unit, hint: String, style: TextStyle, modifier: Modifier, number: Boolean = false, sign: String? = null) {
    val c = Receiptify.colors
    val keyboard = LocalFocusManager.current
    val aligned = if (number) style.copy(textAlign = TextAlign.End) else style
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint }, textStyle = aligned.copy(color = c.text), cursorBrush = SolidColor(c.text), singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = if (number) ImeAction.Done else ImeAction.Next,
            capitalization = if (number) KeyboardCapitalization.None else KeyboardCapitalization.Words,
        ),
        keyboardActions = KeyboardActions(onDone = { keyboard.clearFocus() }),
        visualTransformation = if (sign == null || value.isEmpty()) androidx.compose.ui.text.input.VisualTransformation.None else remember(sign, c.subtitle) { Signed(sign, c.subtitle) },
        decorationBox = { field ->
            Box(Modifier.heightIn(min = 44.dp), contentAlignment = if (number) Alignment.CenterEnd else Alignment.CenterStart) {
                if (value.isEmpty()) Text(sign.orEmpty() + hint, style = aligned, color = c.faint)
                field()
            }
        },
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = font(15, FontWeight.SemiBold), color = Receiptify.colors.subtitle, modifier = Modifier.padding(start = 16.dp))
        content()
    }
}

/** What the tag seemed to say, to tap instead of typing. */
@Composable
private fun Suggestions(options: List<String>, onPick: (String) -> Unit) {
    if (options.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Pill(it, selected = false, onClick = { onPick(it) }) }
    }
}

@Composable
private fun Stepper(value: Int, onChange: (Int) -> Unit) {
    val c = Receiptify.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(CircleShape).background(c.card).height(44.dp),
    ) {
        Box(Modifier.size(48.dp).clickable(enabled = value > 1, role = Role.Button) { onChange(value - 1) }.semantics { contentDescription = "One fewer" }, contentAlignment = Alignment.Center) {
            Text("−", style = font(24, FontWeight.SemiBold), color = if (value > 1) c.text else c.faint)
        }
        Text("$value", style = font(20, FontWeight.SemiBold), color = c.text, modifier = Modifier.widthIn(min = 30.dp), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(48.dp).clickable(role = Role.Button) { onChange(value + 1) }.semantics { contentDescription = "One more" }, contentAlignment = Alignment.Center) {
            Text("+", style = font(24, FontWeight.SemiBold), color = c.text)
        }
    }
}

@Composable
private fun PromoEditor(draft: Draft, onChange: (Draft) -> Unit) {
    val c = Receiptify.colors
    val kind = draft.promo.kind()
    Section("Promotion") {
        draft.suggestedPromo?.takeIf { it != draft.promo }?.let { suggested ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.yellow.copy(alpha = 0.28f))
                    .clickable(role = Role.Button) { onChange(draft.copy(promo = suggested, qty = maxOf(draft.qty, minQty(suggested)))) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text("Detected: ${suggested.label()}", style = font(15, FontWeight.SemiBold), color = c.text, modifier = Modifier.weight(1f))
                Text("Apply", style = font(15, FontWeight.Bold), color = c.text)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PromoKind.entries.forEach { k ->
                Pill(k.title, selected = k == kind, onClick = {
                    val promo = when (k) {
                        PromoKind.NONE -> Promo.None
                        PromoKind.PERCENT -> Promo.PercentOff(25)
                        PromoKind.B1T1 -> Promo.BuyTake(1, 1)
                        PromoKind.B2T1 -> Promo.BuyTake(2, 1)
                        PromoKind.BUNDLE -> Promo.Bundle(2, (draft.unitCents ?: 0) * 2)
                        PromoKind.AMOUNT -> Promo.AmountOff(1000)
                        PromoKind.WHOLESALE -> Promo.Wholesale(6, (draft.unitCents ?: 0) * 9 / 10)
                    }
                    // Buy 1 Take 1 with one piece in hand: the free one goes in the cart too.
                    onChange(draft.copy(promo = promo, qty = maxOf(draft.qty, minQty(promo))))
                })
            }
        }
        when (val p = draft.promo) {
            is Promo.PercentOff -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 20, 25, 30, 40, 50).forEach { pct ->
                    Pill("$pct%", selected = p.percent == pct, onClick = { onChange(draft.copy(promo = Promo.PercentOff(pct))) })
                }
            }
            is Promo.Bundle -> Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper(p.count, { onChange(draft.copy(promo = p.copy(count = it.coerceAtLeast(2)))) })
                Text("  for  ", style = font(17), color = c.subtitle)
                var text by rememberMoney(p.priceCents, blank = true)
                GlassField(text, {
                    text = it
                    onChange(draft.copy(promo = p.copy(priceCents = parseCents(it) ?: 0)))
                }, Modifier.weight(1f), placeholder = "99", keyboardType = KeyboardType.Decimal, prefix = Region.country.sign)
            }
            is Promo.AmountOff -> Row(verticalAlignment = Alignment.CenterVertically) {
                var text by rememberMoney(p.cents)
                GlassField(text, {
                    text = it
                    onChange(draft.copy(promo = Promo.AmountOff(parseCents(it) ?: 0)))
                }, Modifier.weight(1f), placeholder = "10", keyboardType = KeyboardType.Decimal, prefix = Region.country.sign)
                Text("  off each", style = font(17), color = c.subtitle)
            }
            is Promo.Wholesale -> Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper(p.min, { onChange(draft.copy(promo = p.copy(min = it.coerceAtLeast(2)))) })
                Text("  or more, each  ", style = font(15), color = c.subtitle)
                var text by rememberMoney(p.eachCents)
                GlassField(text, {
                    text = it
                    onChange(draft.copy(promo = p.copy(eachCents = parseCents(it) ?: 0)))
                }, Modifier.weight(1f), placeholder = "10", keyboardType = KeyboardType.Decimal, prefix = Region.country.sign)
            }
            else -> {}
        }
        val missing = piecesToUnlock(draft.qty, draft.promo)
        if (missing > 0) {
            Text(
                "Add $missing more to qualify. Promotional pricing applies to complete sets only.",
                style = font(14), color = c.subtitle,
            )
        }
    }
}

/** An amount as it's typed. When [cents] changes some other way, such as a detected promo being applied, it follows. */
@Composable
private fun rememberMoney(cents: Long, blank: Boolean = false): MutableState<String> {
    fun plain() = if (blank && cents <= 0) "" else plainAmount(cents)
    val text = remember { mutableStateOf(plain()) }
    if ((parseCents(text.value) ?: 0) != cents) text.value = plain()
    return text
}

private fun minQty(p: Promo): Int = when (p) {
    is Promo.BuyTake -> p.buy + p.take
    is Promo.Bundle -> p.count
    else -> 1
}

/** The item as it will print on the receipt. */
@Composable
private fun LinePreview(draft: Draft) {
    val c = Receiptify.colors
    val unit = draft.unitCents ?: return
    val grams = draft.grams
    if (draft.perKilo && grams == null) return
    val piece = grams?.let { Math.round(unit * it / 1000.0) } ?: unit
    val gross = piece * draft.qty
    val off = promoDiscount(piece, draft.qty, draft.promo)
    val end = LocalReceiptStyle.current.end
    val shape = remember(end) { PaperShape(end, scale = 0.7f) }
    Column(
        Modifier.fillMaxWidth().clip(shape).paper().padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(draft.name.trim().uppercase().ifEmpty { "ITEM" }, style = slip(13, FontWeight.Bold), color = c.ink, maxLines = 2)
        val each = if (grams != null) "${Weight.text(grams)} ${Weight.unit.uppercase()} @ ${amount(Weight.price(unit))}/${Weight.unit.uppercase()}" else "${draft.qty} @ ${amount(unit)}"
        ReceiptLine((if (grams != null && draft.qty > 1) "${draft.qty} × " else "") + each, amount(gross), c.inkFaded)
        if (off > 0) ReceiptLine("${draft.promo.label()}", "-${amount(off)}", c.green)
        if (draft.depositCents > 0) ReceiptLine("DEPOSIT", amount(draft.depositCents * draft.qty), c.inkFaded)
        DashedRule(Modifier.padding(vertical = 6.dp))
        ReceiptLine("LINE TOTAL", amount(gross - off + draft.depositCents * draft.qty), c.ink, bold = true)
    }
}

/** The money sign right in front of what's typed, without being part of it. */
private class Signed(private val sign: String, private val color: androidx.compose.ui.graphics.Color) : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString) = androidx.compose.ui.text.input.TransformedText(
        androidx.compose.ui.text.buildAnnotatedString { pushStyle(androidx.compose.ui.text.SpanStyle(color = color)); append(sign); pop(); append(text) },
        object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + sign.length
            override fun transformedToOriginal(offset: Int) = (offset - sign.length).coerceIn(0, text.length)
        },
    )
    override fun equals(other: Any?) = other is Signed && other.sign == sign && other.color == color
    override fun hashCode() = sign.hashCode()
}
