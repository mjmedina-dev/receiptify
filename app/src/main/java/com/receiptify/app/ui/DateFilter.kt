// Adapted from Barya, itself adapted from the Android port of Dime (rafsoh/dimeApp). GPL-3.0.
package com.receiptify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.receiptify.app.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which receipts the list shows, by date. */
data class DateFilter(val period: Period = Period.ALL, val start: LocalDate = LocalDate.now(), val end: LocalDate = start) {
    enum class Period(val label: String) { ALL("All Time"), DAY("Today"), WEEK("This Week"), MONTH("This Month"), YEAR("This Year"), CUSTOM("Custom Range") }

    fun days(first: DayOfWeek): ClosedRange<LocalDate>? {
        val today = LocalDate.now()
        val (a, b) = when (period) {
            Period.ALL -> return null
            Period.DAY -> today to today
            Period.WEEK -> range(Frame.WEEK, today, first, 0)
            Period.MONTH -> range(Frame.MONTH, today, first, 0)
            Period.YEAR -> range(Frame.YEAR, today, first, 0)
            Period.CUSTOM -> start to end
        }
        return a..b
    }

    val label: String get() {
        if (period != Period.CUSTOM) return period.label
        val f = DateTimeFormatter.ofPattern(if (start.year == end.year && end.year == LocalDate.now().year) "MMM d" else "MMM d, yyyy", Locale.US)
        return if (start == end) start.format(f) else "${start.format(f)} – ${end.format(f)}"
    }
}

/** Barya's round filter button and its popover. */
@Composable
fun FilterButton(filter: DateFilter, onFilter: (DateFilter) -> Unit, onCustom: () -> Unit) {
    val c = Receiptify.colors
    var open by remember { mutableStateOf(false) }
    Box {
        GlassIconButton(R.drawable.ic_filter, "Filter by date", { open = true }, tint = if (filter.period != DateFilter.Period.ALL) c.text.copy(alpha = 0.25f) else c.glass)
        if (open) GlassPopoverMenu(onDismiss = { open = false }, alignment = Alignment.End) {
            DateFilter.Period.entries.forEach { p ->
                GlassPopoverRow(p.label, selected = p == filter.period, onClick = { open = false; if (p == DateFilter.Period.CUSTOM) onCustom() else onFilter(DateFilter(p)) })
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = Receiptify.colors
    val focus = LocalFocusManager.current
    Row(modifier.fillMaxWidth().height(44.dp).glass(CircleShape, c.glass, c.text.copy(alpha = 0.18f)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_search), null, tint = c.text, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(start = 12.dp)) {
            if (value.isEmpty()) Text(placeholder, style = font(17), color = c.subtitle, maxLines = 1)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(), textStyle = font(17).copy(color = c.text), cursorBrush = SolidColor(c.text), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
        }
        if (value.isNotEmpty()) Box(Modifier.size(40.dp, 44.dp).clip(CircleShape).clickable(role = Role.Button) { onChange("") }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_sf_xmark_circle_fill), "Clear search", tint = c.subtitle, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
fun DateRangeSheet(filter: DateFilter, mondayFirst: Boolean, onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = Receiptify.colors
    val today = remember { LocalDate.now() }
    val had = filter.period == DateFilter.Period.CUSTOM
    var single by remember { mutableStateOf(had && filter.start == filter.end) }
    var start by remember { mutableStateOf(if (had) filter.start else today) }
    // Null while a range waits for its second day.
    var end by remember { mutableStateOf<LocalDate?>(if (had) filter.end else today) }
    ReceiptifySheet(onDismiss) { dismiss ->
        SheetHeader("Choose Dates", dismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Single Day", single, { single = true; end = start })
                Pill("Date Range", !single, { single = false })
            }
            RangeCalendar(start, end, maxDate = today, startWeekOnMonday = mondayFirst, onPick = { day ->
                if (single) { start = day; end = day }
                // The first tap starts a new range; the second, on a later day, ends it.
                else if (end != null || day < start) { start = day; end = null } else end = day
            })
        }
        CapsuleButton("Apply", { onPick(start, end ?: start); dismiss() }, Modifier.fillMaxWidth().padding(16.dp))
    }
}

/** One day, for a receipt's date. A tap picks it. */
@Composable
fun DaySheet(day: LocalDate, mondayFirst: Boolean, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) = ReceiptifySheet(onDismiss) { dismiss ->
    SheetHeader("Receipt Date", dismiss)
    RangeCalendar(day, day, { onPick(it); dismiss() }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), maxDate = LocalDate.now(), startWeekOnMonday = mondayFirst)
}
