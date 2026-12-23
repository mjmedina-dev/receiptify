package com.receiptify.app.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.DayOfWeek
import java.time.LocalDate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.receiptify.app.R
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Country
import com.receiptify.app.data.Trip
import com.receiptify.app.data.amount
import com.receiptify.app.data.pesos
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The page everything lies on: Barya's page colour, with faint paper fibres and grain when light. */
@Composable
fun Modifier.paperTable(): Modifier {
    val c = Receiptify.colors
    if (c.isDark) return background(c.page)
    val brush = remember(c.page) { paperBrush(c.page) }
    return drawBehind { drawRect(brush) }
}

private val papers = java.util.concurrent.ConcurrentHashMap<Color, ShaderBrush>()

/** Drawn once for each page colour; [warmPaper] makes it ahead of time, off the main thread. */
private fun paperBrush(page: Color): ShaderBrush = papers.getOrPut(page) {
    val base = page.toArgb()
    val red = base shr 16 and 255; val green = base shr 8 and 255; val blue = base and 255
    val n = 320
    val r = java.util.Random(7)
    val px = IntArray(n * n) {
        val g = (r.nextGaussian() * 1.4).toInt()
        (0xFF shl 24) or ((red + g).coerceIn(0, 255) shl 16) or ((green + g).coerceIn(0, 255) shl 8) or (blue + g).coerceIn(0, 255)
    }
    val tile = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    tile.setPixels(px, 0, n, 0, 0, n, n)
    val canvas = android.graphics.Canvas(tile)
    val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 1f }
    repeat(70) {
        val x = r.nextFloat() * n; val y = r.nextFloat() * n; val a = r.nextFloat() * 6.28f; val len = 8 + r.nextFloat() * 22
        val dx = kotlin.math.cos(a) * len; val dy = kotlin.math.sin(a) * len
        pen.color = if (it % 3 == 0) android.graphics.Color.argb(80, 255, 255, 255) else android.graphics.Color.argb(14, 60, 62, 75)
        val path = android.graphics.Path().apply { moveTo(x, y); quadTo(x + dx / 2 + r.nextFloat() * 8 - 4, y + dy / 2 + r.nextFloat() * 8 - 4, x + dx, y + dy) }
        // Drawn over the edges too, so the tile repeats without a seam.
        for (ox in listOf(-n, 0, n)) for (oy in listOf(-n, 0, n)) { canvas.save(); canvas.translate(ox.toFloat(), oy.toFloat()); canvas.drawPath(path, pen); canvas.restore() }
    }
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** [page]'s first, then the other light themes', so trying one on never waits for its paper. */
fun warmPaper(page: Color) {
    paperBrush(page)
    Looks.forEach { (id, _) -> palette(id, false).let { if (!it.isDark) paperBrush(it.page) } }
}

/** Every receipt, laid out on paper like pages on a table. The first is blank, with a +, to start the next one. */
@Composable
fun HomeScreen(
    trips: List<Trip>,
    country: String,
    budget: Long,
    onOpen: (Long) -> Unit,
    onStart: (String, Long, LocalDate, Int) -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onCountry: (String) -> Unit,
    deleted: Boolean,
    onUndoDelete: () -> Unit,
    onDeleteDone: () -> Unit,
) {
    val c = Receiptify.colors
    var starting by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Trip?>(null) }
    var ranging by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(stateSaver = listSaver<DateFilter, Any>(
        { listOf(it.period.name, it.start.toEpochDay(), it.end.toEpochDay()) },
        { DateFilter(DateFilter.Period.valueOf(it[0] as String), LocalDate.ofEpochDay(it[1] as Long), LocalDate.ofEpochDay(it[2] as Long)) },
    )) { mutableStateOf(DateFilter()) }
    val mondayFirst = !Countries.of(country).monthFirst
    val shown = remember(trips, query, filter, mondayFirst) {
        val days = filter.days(if (mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY)
        val q = query.trim()
        trips.filter { t -> (days == null || t.day in days) && (q.isEmpty() || t.storeName.contains(q, true) || t.items.any { it.name.contains(q, true) }) }
    }
    Box(Modifier.fillMaxSize()) {
        // Only the receipts scroll; the title and search stay put.
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PageTitle("Receiptify")
                        Text(
                            "BETA", style = font(11, FontWeight.Bold), color = c.onButton,
                            modifier = Modifier.padding(start = 10.dp).clip(CircleShape).background(c.button).padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.weight(1f))
                    FilterButton(filter, { filter = it }, { ranging = true })
                }
                Text("What's in your cart today?", style = font(15), color = c.subtitle, modifier = Modifier.padding(top = 2.dp))
                SearchField(query, { query = it }, "Search receipts and items", Modifier.padding(top = 20.dp))
                AnimatedVisibility(filter.period != DateFilter.Period.ALL, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Row(
                        Modifier.padding(top = 12.dp).bouncy().height(40.dp).glass(CircleShape, c.glass, c.text.copy(alpha = 0.18f))
                            .clickable(role = Role.Button, onClickLabel = "Remove filter") { filter = DateFilter() }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("${filter.label} · ${shown.size}", style = font(15), color = c.text)
                        Icon(painterResource(R.drawable.ic_sf_xmark), "Remove filter", tint = c.subtitle, modifier = Modifier.size(12.dp))
                    }
                }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = tabBarClearance()),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
            if (query.isBlank()) item(key = "new", contentType = "new") { NewReceipt(Modifier.animateItem()) { starting = true } }
            items(shown, key = { it.id }, contentType = { "receipt" }) { t ->
                TripCell(t, Modifier.animateItem(), onOpen = { onOpen(t.id) }, onRename = { renaming = t }, onDelete = { onDelete(t.id) })
            }
            if (shown.isEmpty() && (query.isNotBlank() || filter.period != DateFilter.Period.ALL)) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                Text("No matching receipts", style = font(17), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.animateItem().fillMaxWidth().padding(vertical = 40.dp))
            }
        }
        }
        // Deleting another one starts the wait over, or it would have only what's left of the first one's.
        LaunchedEffect(deleted, trips.size) { if (deleted) { kotlinx.coroutines.delay(6000); onDeleteDone() } }
        AnimatedVisibility(deleted, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 84.dp), enter = fadeIn() + slideInVertically(spring(0.75f, 420f)) { it }, exit = fadeOut() + slideOutVertically { it }) {
            Row(
                Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(26.dp)).background(c.button).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Receipt deleted", style = font(15, FontWeight.SemiBold), color = c.onButton, modifier = Modifier.weight(1f))
                Box(
                    Modifier.height(44.dp).clip(CircleShape).background(c.onButton.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = onUndoDelete).padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Undo", style = font(15, FontWeight.Bold), color = c.onButton) }
            }
        }
    }
    if (starting) StartSheet(remember(trips) { trips.filterNot { it.sample } }, country, budget, onCountry = { choosing = true }, onStart = onStart, onDismiss = { starting = false })
    if (choosing) CountrySheet(country, onCountry) { choosing = false }
    renaming?.let { t -> PromptSheet("Rename Receipt", t.storeName, "Receipt name", KeyboardType.Text, null, onSave = { onRename(t.id, it) }, onDismiss = { renaming = null }) }
    if (ranging) DateRangeSheet(filter, mondayFirst, onPick = { a, b -> filter = DateFilter(DateFilter.Period.CUSTOM, a, b) }) { ranging = false }
}

internal const val PAGE = 0.74f

/** A receipt's paper, lying on the table. */
@Composable
internal fun Page(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // One shape for them all. The shadow already clips to it.
    val shape = LocalReceiptStyle.current.page
    Box(
        modifier.fillMaxWidth().aspectRatio(PAGE).shadow(7.dp, shape, ambientColor = Color(0x66503C1E), spotColor = Color(0x66503C1E)).paper(),
        content = content,
    )
}

@Composable
private fun NewReceipt(modifier: Modifier, onClick: () -> Unit) {
    val c = Receiptify.colors
    Column(modifier.bouncy().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Create a receipt", onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Page {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                DashedRule()
                DashedRule()
            }
            Box(Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(c.button), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_sf_plus), null, tint = c.onButton, modifier = Modifier.size(24.dp))
            }
        }
        Caption("New Receipt", "Track a new purchase")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TripCell(t: Trip, modifier: Modifier, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val c = Receiptify.colors
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier.bouncy().clip(RoundedCornerShape(10.dp)).combinedClickable(
                role = Role.Button, onClickLabel = "Open", onLongClickLabel = "Rename or delete",
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }, onClick = onOpen,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Page { Preview(t) }
            Caption(t.storeName, dayOf(t.day) + " · " + pesos(t.totalCents, Countries.of(t.country)))
        }
        if (menu) GlassPopoverMenu(onDismiss = { menu = false }) {
            GlassPopoverRow("Rename", onClick = { menu = false; onRename() }, icon = { PopoverIcon(R.drawable.ic_sf_pencil) })
            GlassPopoverRow("Delete", onClick = { menu = false; onDelete() }, color = c.red, icon = { PopoverIcon(R.drawable.ic_sf_trash) })
        }
    }
}

@Composable
private fun Caption(title: String, under: String) {
    val c = Receiptify.colors
    Spacer(Modifier.height(14.dp))
    Text(title, style = font(16, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    Text(under, style = font(14), color = c.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    Spacer(Modifier.height(4.dp))
}

/** The receipt itself, small: its store, the products' photos, its first lines and its total. */
@Composable
internal fun BoxScope.Preview(t: Trip) {
    val c = Receiptify.colors
    val country = Countries.of(t.country)
    val photos = remember(t.items) { t.items.mapNotNull { it.photo }.distinct() }
    val style = LocalReceiptStyle.current
    val writer = rememberTextMeasurer(cacheSize = 0)
    // The caption says it all to a screen reader.
    Column(Modifier.fillMaxSize().padding(bottom = 14.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().then(if (style.band) Modifier.background(c.button) else Modifier).padding(horizontal = 13.dp).padding(top = if (style.end == PaperEnd.PUNCHED) 18.dp else 15.dp, bottom = if (style.band) 5.dp else 0.dp),
            horizontalAlignment = if (style.left) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Text(t.storeName, style = slip(if (style.left) 13 else 11, FontWeight.Bold), color = if (style.band) c.onButton else c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(remember(t.startedAt) { t.day.format(PRINTED).uppercase() }, style = tiny(), color = if (style.band) c.onButton.copy(alpha = 0.85f) else c.inkFaded)
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (photos.isNotEmpty()) Collage(photos, Modifier.padding(top = 7.dp).fillMaxWidth().height(74.dp))
        DashedRule(Modifier.padding(top = 7.dp, bottom = 5.dp))
        val lettering = tiny()
        // Drawn as one, not laid out: a page of receipts would be hundreds of texts.
        Spacer(Modifier.weight(1f).fillMaxWidth().drawWithCache { firstLines(writer, t.items, country, lettering, c.ink, c.inkFaded) })
        DashedRule(Modifier.padding(top = 4.dp, bottom = 5.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("TOTAL", style = tiny(FontWeight.Bold), color = c.ink, modifier = Modifier.weight(1f))
            Text(pesos(t.totalCents, country), style = slip(11, FontWeight.Bold), color = c.ink, maxLines = 1)
        }
        if (style.barcode) FakeBarcode(t.startedAt, Modifier.padding(top = 5.dp).fillMaxWidth(0.5f).height(9.dp))
        }
    }
}

@Composable
private fun tiny(weight: FontWeight = FontWeight.Medium) = LocalReceiptStyle.current.lettering(8, weight, line = 11)

private class Written(val text: TextLayoutResult, val at: Offset, val color: Color)

/** The first items and their prices, only whole lines, however small the page is; then how many more there are. */
private fun CacheDrawScope.firstLines(writer: TextMeasurer, items: List<CartItem>, country: Country, style: TextStyle, ink: Color, faded: Color): DrawResult {
    val width = size.width.toInt()
    val room = ((size.height.toDp() + 1.dp) / (11.sp.toDp() + 1.dp)).toInt().coerceAtLeast(1)
    val shown = if (items.size > room) room - 1 else items.size
    val rtl = layoutDirection == LayoutDirection.Rtl
    val lines = ArrayList<Written>(shown * 2 + 1)
    fun at(start: Int, wide: Int, y: Float) = Offset((if (rtl) width - start - wide else start).toFloat(), y)
    var y = 0f
    items.take(shown).forEach {
        val price = writer.measure(amount(it.grossCents, country), style, maxLines = 1, constraints = Constraints(maxWidth = width))
        val name = writer.measure(
            if (it.qty > 1) "${it.qty}×${it.name}" else it.name, style, overflow = TextOverflow.Ellipsis, maxLines = 1,
            constraints = Constraints.fixedWidth((width - price.size.width - 8.dp.roundToPx()).coerceAtLeast(0)),
        )
        lines += Written(name, at(0, name.size.width, y), ink)
        lines += Written(price, at(width - price.size.width, price.size.width, y), ink)
        y += maxOf(name.size.height, price.size.height) + 1.dp.roundToPx()
    }
    if (items.size > shown) writer.measure("+ ${items.size - shown} more", style, constraints = Constraints(maxWidth = width)).let { lines += Written(it, at(0, it.size.width, y), faded) }
    if (items.isEmpty()) writer.measure("NO ITEMS ADDED", style, constraints = Constraints(maxWidth = width)).let { lines += Written(it, at((width - it.size.width) / 2, it.size.width, 22.dp.toPx()), faded) }
    return onDrawBehind { lines.forEach { drawText(it.text, it.color, it.at) } }
}

/** Up to three photos: one fills the width, two share it, a third goes under the second. More are counted on the last. */
@Composable
private fun Collage(photos: List<String>, modifier: Modifier) {
    @Composable
    fun photo(name: String, m: Modifier, more: Int = 0) {
        val c = Receiptify.colors
        val picture = rememberPhoto(name)
        Box(m.background(c.glass), contentAlignment = Alignment.Center) {
            if (picture != null) Image(picture, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (more > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Text("+$more", style = font(12, FontWeight.Bold), color = Color.White)
            }
        }
    }
    Row(modifier.clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        photo(photos[0], Modifier.weight(if (photos.size > 2) 1.7f else 1f).fillMaxHeight())
        if (photos.size == 2) photo(photos[1], Modifier.weight(1f).fillMaxHeight())
        if (photos.size > 2) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            photo(photos[1], Modifier.weight(1f).fillMaxWidth())
            photo(photos[2], Modifier.weight(1f).fillMaxWidth(), more = photos.size - 3)
        }
    }
}

private val PRINTED = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US)
private val THIS_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val ANY_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
/** "Today", "Yesterday", "Dec 20", "Dec 20, 2025". */
private fun dayOf(day: LocalDate, now: LocalDate = LocalDate.now()): String {
    return when (day) {
        now -> "Today"
        now.minusDays(1) -> "Yesterday"
        else -> day.format(if (now.year == day.year) THIS_YEAR else ANY_YEAR)
    }
}

@Composable
private fun StartSheet(trips: List<Trip>, country: String, usual: Long, onCountry: () -> Unit, onStart: (String, Long, LocalDate, Int) -> Unit, onDismiss: () -> Unit) {
    val c = Receiptify.colors
    val at = Countries.of(country)
    val last = trips.firstOrNull { it.country == country }
    val recent = remember(trips) { trips.map { it.storeName }.distinct().take(6) }
    var name by remember { mutableStateOf("") }
    // No budget unless one was set in Settings: the last receipt's is never copied. The tax does carry on.
    var budget by remember(country) { mutableStateOf(usual) }
    var tax by remember(country) { mutableStateOf(last?.taxBp ?: 0) }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    ReceiptifySheet(onDismiss) { dismiss ->
        val field = rememberOpenKeyboard()
        val create = { if (name.isBlank()) { field.requestFocus(); Unit } else { onStart(name, budget, day, tax); dismiss() } }
        // Create is at the top, where no keyboard can ever cover it.
        SheetHeader("New Receipt", dismiss) {
            Box(
                Modifier.bouncy().height(44.dp).clip(CircleShape).background(c.button).clickable(role = Role.Button, onClick = create).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Create", style = font(16, FontWeight.SemiBold), color = c.onButton) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)) {
            GlassField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "Receipt name", style = font(22, FontWeight.SemiBold), focus = field, onDone = create)
            if (recent.isNotEmpty()) Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { s -> Pill(s, selected = s == name.trim().uppercase(), onClick = { name = s }) }
            }
            Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.text.copy(alpha = 0.05f)).padding(vertical = 6.dp)) {
                LinkRow(R.drawable.ic_sf_chart_bar, Color(0xFF35B99A), "Budget", if (budget > 0) pesos(budget, at) else "Optional") { sheet = "budget" }
                Hairline()
                LinkRow(R.drawable.ic_sf_calendar, Color(0xFFE8786B), "Date", if (day == LocalDate.now()) "Today" else day.format(ANY_YEAR)) { sheet = "date" }
                Hairline()
                LinkRow(R.drawable.ic_globe, Color(0xFF3478F6), "Country", at.name, onClick = onCountry)
                if (at.taxOnTop) {
                    Hairline()
                    LinkRow(R.drawable.ic_percent, Color(0xFF5E5CE6), "Sales Tax", if (tax > 0) "${taxText(tax)}%" else "Not set") { sheet = "tax" }
                }
            }
        }
    }
    when (sheet) {
        "budget" -> BudgetSheet(budget, 0, usualSpend(trips, at), at, { budget = it }) { sheet = null }
        "tax" -> PromptSheet("Sales Tax", if (tax > 0) taxText(tax) else "", "8.25", KeyboardType.Decimal, "%", { tax = taxFrom(it) }) { sheet = null }
        "date" -> DaySheet(day, !at.monthFirst, { day = it }) { sheet = null }
    }
}

/** Where the store is: its money, how it writes prices, and the letters on its tags. */
@Composable
fun CountrySheet(chosen: String, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Receiptify.colors
    var query by remember { mutableStateOf("") }
    val found = remember(query) { Countries.all.filter { it.name.contains(query.trim(), true) || it.code.equals(query.trim(), true) || it.sign.equals(query.trim(), true) } }
    ReceiptifySheet(onDismiss) { dismiss ->
        SheetHeader("Country", dismiss)
        SearchField(query, { query = it }, "Search countries", Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
        LazyColumn(Modifier.height(520.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            if (found.isEmpty()) item { Text("No matching countries", style = font(17), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)) }
            items(found, key = { it.code }) { k ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (k.code == chosen) c.glass else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onChoose(k.code); dismiss() }.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(k.name, style = font(17, if (k.code == chosen) FontWeight.SemiBold else FontWeight.Normal), color = c.text, modifier = Modifier.weight(1f))
                    Text(pesos(100000, k), style = mono(14), color = c.subtitle)
                }
            }
        }
    }
}
