// The theme page is adapted from Barya (ui/screens/ThemePage.kt). GPL-3.0.
package com.receiptify.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.receiptify.app.R
import com.receiptify.app.data.CartItem
import com.receiptify.app.data.Country
import com.receiptify.app.data.Promo
import com.receiptify.app.data.Trip
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The themes to choose from, by id. */
internal val Looks = listOf("light" to "Light", "dark" to "Dark", "pink" to "Pink", "coastal" to "Coastal", "system" to "System")

private val Goods = listOf("RICE 5KG" to 0.28, "FRESH MILK 1L" to 0.10, "EGGS 12S" to 0.12, "COFFEE 200G" to 0.21, "BREAD" to 0.06, "COOKING OIL 1L" to 0.17)

private fun sample(id: Long, name: String, country: String, from: Int, count: Int, daysAgo: Int) = Trip(
    id = id, storeName = name, country = country, startedAt = System.currentTimeMillis() - daysAgo * 86_400_000L,
    items = Goods.drop(from).take(count).mapIndexed { i, (n, part) -> CartItem(id * 10 + i, null, null, n, share(com.receiptify.app.data.Countries.of(country), part), 1, Promo.None, null) },
)

/** The sample receipts and their pictures, kept in memory only: they're saved once the introduction is done. */
@Composable
internal fun rememberSamples(at: Country): List<Trip> {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val made by produceState(emptyList<Trip>(), at.code) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            var n = 0
            runCatching { Samples.make(context, at, System.currentTimeMillis(), 0.3f) { b -> "preview-${at.code}-${n++}".also { b.prepareToDraw(); cachePhoto(it, b) } } }.getOrDefault(emptyList())
        }
    }
    return made
}

@Composable
private fun PageTitle(title: String) {
    val c = Receiptify.colors
    Text(title, style = font(28, FontWeight.SemiBold), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
    Text("You can change this in Settings anytime.", style = font(17), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
}

/** Barya's "Choose your look": a menu of themes, and the real first page on a small phone showing the one picked. */
@Composable
internal fun ThemeChoice(theme: String, at: Country, samples: List<Trip>, onTheme: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
    val c = Receiptify.colors
    val scrolls = maxHeight < 460.dp
    val name = (Looks.firstOrNull { it.first == theme } ?: Looks.first()).second
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
        PageTitle("Choose Your Look")
        Box(Modifier.widthIn(max = 520.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.text.copy(alpha = 0.06f)).clickable(role = Role.DropdownList) { open = !open }.padding(horizontal = 16.dp).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Theme", style = font(17, FontWeight.Medium), color = c.subtitle, maxLines = 1)
                Text(name, style = font(17, FontWeight.SemiBold).copy(textAlign = TextAlign.End), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                Icon(painterResource(R.drawable.ic_sf_chevron_up_chevron_down), null, tint = c.subtitle, modifier = Modifier.padding(start = 6.dp).size(13.dp))
            }
            if (open) GlassPopoverMenu(onDismiss = { open = false }, alignment = Alignment.End) {
                Looks.forEach { (id, label) -> GlassPopoverRow(label, selected = id == theme, onClick = { open = false; onTheme(id) }) }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().then(if (scrolls) Modifier.height(480.dp) else Modifier.weight(1f)).padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
            // A phone's 19.5:9, a little short of the room there is.
            val height = minOf(maxHeight * 0.96f, maxWidth * 1.7f)
            PhonePreview(name, at, samples, height * 9f / 19.5f, height)
        }
    }
}

/** How wide the phone in the preview thinks it is. */
private val PreviewWidth = 411.dp

/** The real first page with the two sample receipts, as it will look after the introduction, drawn small in the colours around it. Nothing in it can be tapped or is saved. */
@Composable
private fun PhonePreview(name: String, at: Country, trips: List<Trip>, width: Dp, height: Dp) {
    val c = Receiptify.colors
    val scale = width / PreviewWidth
    val radius = width * 0.16f
    val frame = RoundedCornerShape(radius)
    Box(Modifier.clearAndSetSemantics { contentDescription = "Preview of the $name theme" }) {
        // The volume and power buttons, just past the frame's edges.
        @Composable
        fun SideButton(side: Alignment, top: Float, length: Float) = Box(
            Modifier.align(side).offset(x = if (side == Alignment.TopStart) (-2).dp else 2.dp, y = height * top).size(4.dp, height * length).background(Color(0xFF55575E), RoundedCornerShape(2.dp))
        )
        SideButton(Alignment.TopStart, 0.19f, 0.07f)
        SideButton(Alignment.TopStart, 0.275f, 0.07f)
        SideButton(Alignment.TopEnd, 0.23f, 0.11f)
        Box(
            Modifier.shadow(20.dp, frame).background(Color(0xFF17181B), frame).border(1.dp, Color(0x738C8C96), frame).size(width, height).padding(5.dp)
                .clip(RoundedCornerShape(radius - 5.dp)).background(c.page),
        ) {
            // A smaller density shrinks everything alike, and stays sharp.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * scale, fontScale = 1f)) {
                Column(Modifier.fillMaxSize().paperTable()) {
                    Row(Modifier.fillMaxWidth().height(46.dp).padding(start = 30.dp, end = 30.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("9:41", style = font(17, FontWeight.SemiBold), color = c.text)
                        Box(Modifier.size(26.dp, 13.dp).background(c.text, RoundedCornerShape(4.dp)))
                    }
                    Box(Modifier.weight(1f)) {
                        HomeScreen(
                            trips = trips, country = at.code, budget = 0, onOpen = {}, onStart = { _, _, _, _ -> }, onRename = { _, _ -> }, onDelete = {},
                            onCountry = {}, deleted = false, onUndoDelete = {}, onDeleteDone = {},
                        )
                    }
                }
                TabBar(Tab.RECEIPTS, {}, Modifier.align(Alignment.BottomCenter))
            }
            // On top of it all, so touches stop here; dragging still turns the page.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        }
    }
}

/** The receipt designs, large, one beside the other: swiped through or picked by name. The one in the middle is chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesignChoice(design: String, at: Country, here: Boolean, onDesign: (String) -> Unit) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    val c = Receiptify.colors
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val trip = remember(at.code) { sample(1, "MY GROCERIES", at.code, 0, 6, 0) }
    val pager = rememberPagerState(ReceiptStyles.indexOfFirst { it.id == design }.coerceAtLeast(0)) { ReceiptStyles.size }
    val choose by rememberUpdatedState(onDesign)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { choose(ReceiptStyles[it].id) } }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) } }
    fun go(i: Int) { choose(ReceiptStyles[i].id); scope.launch { pager.animateScrollToPage(i, animationSpec = spring(0.95f, 700f)) } }
    // The rest are made one by one while nothing moves, so swiping never has to wait for one.
    var ahead by remember { mutableIntStateOf(1) }
    LaunchedEffect(here) {
        if (here) while (ahead < ReceiptStyles.lastIndex) { delay(90); snapshotFlow { pager.isScrollInProgress }.first { !it }; ahead++ }
    }
    PageTitle("Choose Your Receipt")
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        // As large as fits, with the ones beside it peeking in.
        val width = minOf(maxWidth * 0.68f, (maxHeight - 28.dp) * PAGE, 340.dp).coerceAtLeast(80.dp)
        HorizontalPager(pager, Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2), pageSpacing = 22.dp, beyondViewportPageCount = ahead) { i ->
            val style = ReceiptStyles[i]
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.width(width).graphicsLayer {
                        val away = kotlin.math.abs((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        scaleX = 1f - 0.1f * away; scaleY = scaleX; alpha = 1f - 0.4f * away
                    }.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { go(i) }.clearAndSetSemantics { contentDescription = "Preview of the ${style.name} receipt" },
                ) {
                    // Drawn as on the first page, then enlarged.
                    CompositionLocalProvider(LocalReceiptStyle provides style, LocalDensity provides Density(LocalDensity.current.density * (width / 150.dp), fontScale = 1f)) { Page { Preview(trip) } }
                }
            }
        }
    }
    FlowRow(
        Modifier.widthIn(max = 420.dp).padding(horizontal = 20.dp).padding(top = 12.dp), maxItemsInEachRow = 3,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReceiptStyles.forEachIndexed { i, style ->
            val on = i == pager.targetPage
            val fill by animateColorAsState(if (on) c.button else c.text.copy(alpha = 0.07f), label = "chip")
            Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).background(fill).selectable(on, role = Role.RadioButton) { go(i) }, contentAlignment = Alignment.Center) {
                Text(style.name, style = font(16, FontWeight.SemiBold), color = if (on) c.onButton else c.text, maxLines = 1)
            }
        }
    }
}

/** The designs, [across] in a row, each drawn as it looks with the current theme. */
@Composable
internal fun DesignGrid(chosen: String, country: String, across: Int, modifier: Modifier = Modifier, onChoose: (String) -> Unit) {
    val c = Receiptify.colors
    val trip = remember(country) { sample(1, "MY GROCERIES", country, 0, 4, 0) }
    val gap = 12.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        ReceiptStyles.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { style ->
                    val on = style.id == chosen
                    val shape = RoundedCornerShape(22.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(c.page).border(if (on) 2.5.dp else 1.dp, if (on) c.button else c.text.copy(alpha = 0.1f), shape)
                            .selectable(on, role = Role.RadioButton) { onChoose(style.id) }.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BoxWithConstraints {
                            // Drawn as wide as on the first page, then shrunk to fit.
                            val scale = (maxWidth / 150.dp).coerceAtMost(1f)
                            CompositionLocalProvider(LocalReceiptStyle provides style, LocalDensity provides Density(LocalDensity.current.density * scale, fontScale = 1f)) { Page { Preview(trip) } }
                        }
                        Row(Modifier.padding(top = 10.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(style.name, style = font(16, FontWeight.SemiBold), color = c.text, maxLines = 1)
                            if (on) Icon(painterResource(R.drawable.ic_sf_checkmark), null, tint = c.text, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
}
