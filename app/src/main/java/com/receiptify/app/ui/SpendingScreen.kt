// Adapted from Barya, itself adapted from the Android port of Dime (rafsoh/dimeApp). GPL-3.0.
package com.receiptify.app.ui

import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receiptify.app.R
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Country
import com.receiptify.app.data.Trip
import com.receiptify.app.data.pesos
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class Frame(val label: String) { WEEK("Week"), MONTH("Month"), YEAR("Year") }
private class Bar(val start: LocalDate, val end: LocalDate, val label: String, val value: Long, val now: Boolean, val future: Boolean)
private class Share(val name: String, val cents: Long, val count: Int, val photo: String? = null)
private sealed interface Open {
    data object Stores : Open
    data class Store(val name: String) : Open
    data object Products : Open
    data class Days(val start: LocalDate, val end: LocalDate) : Open
}

private val patterns = java.util.concurrent.ConcurrentHashMap<String, DateTimeFormatter>()
private fun f(pattern: String): DateTimeFormatter = patterns.getOrPut(pattern) { DateTimeFormatter.ofPattern(pattern, Locale.US) }
private val DAY = f("d MMM")
private val StoreColors = listOf(0xFF35B99A, 0xFF5E5CE6, 0xFFF2A33A, 0xFFE8786B, 0xFF3478F6, 0xFFB565D9, 0xFF8A8A93).map(::Color)
internal val Trip.day: LocalDate get() = Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).toLocalDate()

/** Amounts in these can be added up. A dollar sign is many different dollars; only the euro is shared. */
internal fun sameMoney(a: Country, b: Country) = a.code == b.code || a.sign == "€" && b.sign == "€"

internal fun range(frame: Frame, today: LocalDate, first: DayOfWeek, offset: Int): Pair<LocalDate, LocalDate> = when (frame) {
    Frame.WEEK -> today.with(TemporalAdjusters.previousOrSame(first)).plusWeeks(offset.toLong()).let { it to it.plusDays(6) }
    Frame.MONTH -> YearMonth.from(today).plusMonths(offset.toLong()).let { it.atDay(1) to it.atEndOfMonth() }
    Frame.YEAR -> (today.year + offset).let { LocalDate.of(it, 1, 1) to LocalDate.of(it, 12, 31) }
}

/** What all the receipts add up to, laid out as Barya's Insights: the period's total and chart, then where it went. */
@Composable
fun SpendingScreen(trips: List<Trip>, homeCountry: String, onOpen: (Long) -> Unit) {
    val c = Receiptify.colors
    val today = LocalDate.now()
    var frame by rememberSaveable { mutableStateOf(Frame.MONTH) }
    var offset by rememberSaveable(frame) { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Open?>(null) }
    // Different money can't be added up: only receipts in one currency count.
    val bought = remember(trips) { trips.filter { it.totalCents > 0 && !it.sample } }
    val sign = (Countries.of(homeCountry).takeIf { h -> bought.any { sameMoney(Countries.of(it.country), h) } } ?: bought.firstOrNull()?.let { Countries.of(it.country) } ?: Countries.of(homeCountry))
    val all = remember(bought, sign) { bought.filter { sameMoney(Countries.of(it.country), sign) } }

    val first = if (sign.monthFirst) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val (start, end) = range(frame, today, first, offset)
    val (prevStart, prevEnd) = range(frame, today, first, offset - 1)
    val current = offset == 0
    val here = remember(all, start, end) { all.filter { it.day in start..end } }
    val spent = remember(here) { here.sumOf { it.totalCents } }
    // A period that isn't over is compared with the same stretch of the one before.
    val until = if (current) minOf(prevEnd, prevStart.plusDays(ChronoUnit.DAYS.between(start, today))) else prevEnd
    val before = remember(all, prevStart, until) { all.filter { it.day in prevStart..until }.sumOf { it.totalCents } }
    val change = if (before > 0 && spent > 0) ((spent - before) * 100.0 / before).roundToInt().takeIf { it != 0 } else null
    val bars = remember(here, frame, start, today) {
        val byDay = here.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.totalCents } }
        if (frame == Frame.YEAR) (1..12).map { m ->
            val ym = YearMonth.of(start.year, m)
            Bar(ym.atDay(1), ym.atEndOfMonth(), ym.atDay(1).format(f("MMMMM")), byDay.filterKeys { YearMonth.from(it) == ym }.values.sum(), YearMonth.from(today) == ym, ym.atDay(1).isAfter(today))
        } else (0..ChronoUnit.DAYS.between(start, end)).map { i ->
            val d = start.plusDays(i)
            Bar(d, d, if (frame == Frame.WEEK) d.format(f("EEEEE")) else if (i % 7 == 0L) "${d.dayOfMonth}" else "", byDay[d] ?: 0, d == today, d.isAfter(today))
        }
    }
    val stores = remember(here) { here.groupBy { it.storeName }.map { (n, l) -> Share(n, l.sumOf { it.totalCents }, l.size) }.sortedByDescending { it.cents } }
    val products = remember(here) {
        here.flatMap { it.items }.groupBy { it.name }.map { (n, l) -> Share(n, l.sumOf { it.netCents }, l.sumOf { it.qty }, l.firstNotNullOfOrNull { it.photo }) }.sortedByDescending { it.cents }
    }
    val title = when (frame) {
        Frame.WEEK -> if (current) "This week" else if (offset == -1) "Last week" else "${start.format(DAY)} – ${end.format(DAY)}"
        Frame.MONTH -> if (current) "This month" else start.format(f(if (start.year == today.year) "MMMM" else "MMMM yyyy"))
        Frame.YEAR -> if (current) "This year" else "${start.year}"
    }

    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp)) {
            PageTitle("Spending", Modifier.semantics { heading() })
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_sf_chart_bar), null, tint = c.subtitle, modifier = Modifier.size(46.dp))
                Text("No spending data available", style = font(20), color = c.subtitle)
            }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = tabBarClearance()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        var menu by remember { mutableStateOf(false) }
        Box(Modifier.padding(top = 12.dp)) {
            Row(
                Modifier.heightIn(min = 44.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "Switch") { menu = true }
                    .semantics(mergeDescendants = true) { heading(); contentDescription = "Spending, ${frame.label}" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(frame.label, style = font(28, FontWeight.SemiBold), color = c.text)
                Icon(painterResource(R.drawable.ic_sf_chevron_down), null, tint = c.text, modifier = Modifier.size(16.dp))
            }
            if (menu) GlassPopoverMenu(onDismiss = { menu = false }, alignment = Alignment.Start) {
                Frame.entries.forEach { o -> GlassPopoverRow(o.label, selected = o == frame, onClick = { menu = false; frame = o }) }
            }
        }
        // Each choice of week, month or year has its own offset to move.
        Card(Modifier.pointerInput(frame) {
            var moved = 0f
            detectHorizontalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved > 60.dp.toPx()) offset-- else if (moved < -60.dp.toPx() && offset < 0) offset++ }) { _, by -> moved += by }
        }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = font(17, FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Chevron(R.drawable.ic_sf_chevron_left, "Previous", true) { offset-- }
                Chevron(R.drawable.ic_sf_chevron_right, "Next", offset < 0) { offset++ }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.animation.AnimatedContent(spent, Modifier.weight(1f, fill = false), label = "spent", transitionSpec = {
                    (slideInVertically(spring(0.8f, 500f)) { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(160)) { -it / 3 } + fadeOut(tween(120))) using SizeTransform(clip = false)
                }) { Amount(it, sign, 44) }
                Text("spent", style = font(17), color = c.subtitle, modifier = Modifier.padding(bottom = 7.dp))
            }
            if (change != null) {
                val tint = if (change > 0) c.red else c.green
                val than = frame.label.lowercase().let { if (current) "this point last $it" else "the $it before" }
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_sf_arrow_up), null, tint = tint, modifier = Modifier.size(11.dp, 13.dp).rotate(if (change > 0) 0f else 180f))
                    Text(" ${abs(change)}% ${if (change > 0) "more" else "less"} than $than", style = font(15), color = tint, maxLines = 1)
                }
            }
            Box(Modifier.padding(top = 16.dp)) { Chart(bars, sign, if (current) "No spending recorded" else "No spending recorded") { open = Open.Days(it.start, it.end) } }
        }
        if (here.isNotEmpty()) {
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Fact("Total Savings", pesos(here.sumOf { it.savedCents }, sign), Modifier.weight(1f), c.green)
                    Fact("Average Receipt", pesos(spent / here.size, sign), Modifier.weight(1f))
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Fact("Receipts", "${here.size}", Modifier.weight(1f))
                    Fact("Items Purchased", "${here.sumOf { it.pieces }}", Modifier.weight(1f))
                }
            }
            Card(onClick = { open = Open.Stores }, inset = false) {
                Column(Modifier.padding(16.dp, 16.dp, 16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle("Highest Spending")
                    ShareBar(stores.mapIndexed { i, s -> s.cents.toFloat() / spent to StoreColors[min(i, StoreColors.lastIndex)] })
                }
                stores.take(3).forEachIndexed { i, s -> StoreRow(s, i, spent, sign) { open = Open.Store(s.name) } }
            }
            Card(onClick = { open = Open.Products }, inset = false) {
                CardTitle("Top Products", Modifier.padding(16.dp, 16.dp, 16.dp, 12.dp))
                products.take(3).forEach { ProductRow(it, sign) }
            }
        }
        if (all.size < bought.size) Text("Totals include receipts in ${sign.sign} only.", style = font(13), color = c.subtitle, modifier = Modifier.padding(horizontal = 16.dp))
    }

    open?.let { o ->
        ReceiptifySheet({ open = null }) { dismiss ->
            SheetHeader(
                when (o) {
                    Open.Stores -> "Highest Spending"; is Open.Store -> o.name; Open.Products -> "Top Products"
                    is Open.Days -> if (o.start == o.end) o.start.format(f("EEE, d MMM")) else o.start.format(f("MMMM yyyy"))
                }, dismiss,
            )
            val list: List<Trip> = when (o) { is Open.Store -> here.filter { it.storeName == o.name }; is Open.Days -> here.filter { it.day in o.start..o.end }; else -> emptyList() }
            LazyColumn(Modifier.heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                when (o) {
                    Open.Stores -> itemsIndexed(stores, key = { _, s -> s.name }) { i, s -> StoreRow(s, i, spent, sign) { open = Open.Store(s.name) } }
                    Open.Products -> items(products, key = { it.name }) { ProductRow(it, sign) }
                    else -> {
                        item { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Amount(list.sumOf { it.totalCents }, sign, 34) } }
                        items(list, key = { it.id }) { t ->
                            Line(t.storeName, "${t.day.format(DAY)} · ${t.pieces} ${if (t.pieces == 1) "item" else "items"}", pesos(t.totalCents, sign), { open = null; onOpen(t.id) }) {
                                Tile(StoreColors[min(max(0, stores.indexOfFirst { it.name == t.storeName }), StoreColors.lastIndex)])
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, inset: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Column(
    (if (onClick != null) modifier.bouncy(0.98f) else modifier).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Receiptify.colors.card)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .padding(if (inset) PaddingValues(16.dp) else PaddingValues(bottom = 12.dp)),
    content = content,
)

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) = Text(text, style = font(15, FontWeight.SemiBold), color = Receiptify.colors.subtitle, maxLines = 1, modifier = modifier.semantics { heading() })

@Composable
private fun Fact(title: String, value: String, modifier: Modifier, color: Color = Receiptify.colors.text) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    CardTitle(title)
    Text(value, style = font(20, FontWeight.SemiBold), color = color, maxLines = 1)
}

/** The amount with its sign in grey, shrinking until all of it fits. */
@Composable
private fun Amount(cents: Long, country: Country, size: Int, modifier: Modifier = Modifier) {
    val c = Receiptify.colors
    val text = pesos(cents, country)
    Text(
        buildAnnotatedString {
            val at = text.indexOf(country.sign)
            append(text)
            if (at >= 0) addStyle(SpanStyle(color = c.subtitle), at, at + country.sign.length)
        },
        style = font(size, FontWeight.SemiBold), color = c.text, maxLines = 1, softWrap = false, modifier = modifier,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size.sp, stepSize = 0.5.sp),
    )
}

@Composable
private fun Chevron(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Receiptify.colors
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(c.text.copy(alpha = 0.1f)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, tint = c.text.copy(alpha = if (enabled) 1f else 0.3f), modifier = Modifier.size(8.dp, 14.dp)) }
}

@Composable
private fun ShareBar(parts: List<Pair<Float, Color>>) {
    val shown = parts.filter { it.first >= 0.01f }
    Canvas(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
        val gap = 2.dp.toPx(); val room = size.width - gap * (shown.size - 1).coerceAtLeast(0); val total = shown.sumOf { it.first.toDouble() }.toFloat()
        var x = 0f
        shown.forEach { (s, color) -> val w = max(6.dp.toPx(), room * s / total); drawRect(color, Offset(x, 0f), Size(w, size.height)); x += w + gap }
    }
}

@Composable
private fun Tile(color: Color) = Box(Modifier.size(40.dp).background(color, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
    Icon(painterResource(R.drawable.tab_log), null, tint = Color.White, modifier = Modifier.size(20.dp))
}

@Composable
private fun StoreRow(s: Share, i: Int, spent: Long, country: Country, onClick: () -> Unit) =
    Line(s.name, "${(s.cents * 100.0 / spent).roundToInt()}% of spending · ${s.count} ${if (s.count == 1) "receipt" else "receipts"}", pesos(s.cents, country), onClick) { Tile(StoreColors[min(i, StoreColors.lastIndex)]) }

@Composable
private fun ProductRow(s: Share, country: Country) = Line(s.name, "Quantity: ${s.count}", pesos(s.cents, country), null) { Thumb(s.photo, 40.dp, corner = 12.dp) }

@Composable
private fun Line(title: String, under: String, value: String, onClick: (() -> Unit)?, icon: @Composable () -> Unit) {
    val c = Receiptify.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = font(17), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(under, style = font(15, FontWeight.Normal), color = c.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(value, style = font(17, FontWeight.SemiBold), color = c.text, maxLines = 1)
    }
}

/** Tracks with bars that spring up, a dashed average line over the bars with spending, and labels below. */
@Composable
private fun Chart(bars: List<Bar>, country: Country, empty: String, onSelect: (Bar) -> Unit) {
    val c = Receiptify.colors
    val n = bars.size
    val gap = if (n > 20) 3.dp else if (n > 8) 5.dp else 8.dp
    val radius = if (n > 20) 3.dp else if (n > 8) 7.dp else 12.dp
    val filled = bars.filter { it.value > 0 }
    // Groceries aren't bought every day, so the average is of the days (or months) with a trip.
    val average = if (filled.isEmpty()) 0L else filled.sumOf { it.value } / filled.size
    val top = max(1.0, (bars.maxOfOrNull { it.value } ?: 0L) * 1.12)
    val height = 150f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(height.dp)) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                val lit = bars.any { it.now && it.value > 0 }
                bars.forEachIndexed { i, b ->
                    val target = if (b.value > 0) max(8f, height * (b.value / top).toFloat()) else 0f
                    val grow = remember(i) { Animatable(0f) }
                    LaunchedEffect(target) { delay(i * 18L); grow.animateTo(target, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)) }
                    val track = c.text.copy(alpha = (if (n > 20) 0.055f else 0.07f) / if (b.future) 2 else 1)
                    val fill = c.text.copy(alpha = if (lit && !b.now) 0.55f else 1f)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(radius)).clickable(enabled = b.value > 0, role = Role.Button) { onSelect(b) }
                            .semantics { contentDescription = "${b.start.format(if (b.start == b.end) DAY else f("MMMM yyyy"))}, ${pesos(b.value, country)}" }
                            .drawBehind {
                                drawRect(track)
                                val h = min(grow.value.dp.toPx(), size.height)
                                if (h > 0.5f) drawRoundRect(fill, Offset(0f, size.height - h), Size(size.width, h), CornerRadius(min(radius.toPx(), h / 2)))
                            },
                    )
                }
            }
            if (filled.size > 1) {
                val y = height - height * (average / top).toFloat()
                Spacer(Modifier.matchParentSize().drawWithCache {
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                    onDrawBehind { drawLine(c.subtitle, Offset(0f, y.dp.toPx()), Offset(size.width, y.dp.toPx()), 1.dp.toPx(), StrokeCap.Round, dashes) }
                })
                Text(
                    "avg ${pesos(average, country)}", style = font(13), color = c.subtitle, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = (if (y >= 25f) y - 25f else y + 3f).dp).background(c.card.copy(alpha = 0.9f), CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (filled.isEmpty()) Text(empty, style = font(15), color = c.subtitle, modifier = Modifier.align(Alignment.Center))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            bars.forEach { b ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(b.label, style = font(13, if (b.now) FontWeight.SemiBold else FontWeight.Medium), color = if (b.now) c.text else c.subtitle, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                }
            }
        }
    }
}
