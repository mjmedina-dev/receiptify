package com.receiptify.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receiptify.app.R
import com.receiptify.app.data.Countries
import com.receiptify.app.data.Country
import com.receiptify.app.data.amount
import com.receiptify.app.data.pesos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private class Step(val title: String, val body: String)

/** The theme and the receipt design have pages of their own. */
private const val THEME = 3
private const val DESIGN = 4
private const val SETUP = 5

private val Steps = listOf(
    Step("No More Surprises\nat the Counter", "You pick up a few things, and the total is far more than you expected. Receiptify shows it before you reach the cashier."),
    Step("Scan as You Shop", "Point your camera at a shelf price tag. The name and price go straight onto your receipt."),
    Step("Stay Within Budget", "Set a limit and see what's left after every item, while you can still put something back."),
    Step("", ""), Step("", ""),
    Step("Make It Yours", "Choose where you shop, and a budget to start with. You can change both at any time."),
)

/** What the app is for, in three pictures, then the look and the two things worth setting before the first shop. */
@Composable
fun WelcomeScreen(
    country: String, onCountry: (String) -> Unit, budget: Long, onBudget: (Long) -> Unit,
    theme: String, onTheme: (String) -> Unit, design: String, onDesign: (String) -> Unit, onDone: () -> Unit, canLeave: Boolean = false,
) {
    val c = Receiptify.colors
    val at = Countries.of(country)
    val pager = rememberPagerState { Steps.size }
    // Drawn while the first pages are read, so the theme page has them ready.
    val samples = rememberSamples(at)
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<String?>(null) }
    // Pages are made ahead, one at a time and only while nothing moves, then kept. Turning to one never waits for it.
    var made by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        while (made < Steps.lastIndex) {
            // The big ones wait until the first picture has played.
            delay(if (made + 1 == THEME) 900 else 120)
            snapshotFlow { pager.isScrollInProgress }.first { !it }
            made++
        }
    }
    // The theme page's small phone takes up a new receipt design only when it's looked at.
    val style = LocalReceiptStyle.current
    var phoneStyle by remember { mutableStateOf(style) }
    if (pager.currentPage <= THEME && phoneStyle != style) phoneStyle = style
    val last = pager.currentPage == Steps.lastIndex
    fun go(page: Int) { scope.launch { pager.animateScrollToPage(page, animationSpec = spring(0.95f, 800f)) } }
    BackHandler(enabled = canLeave && pager.currentPage == 0 && sheet == null) { onDone() }
    BackHandler(enabled = pager.currentPage > 0 && sheet == null) { go(pager.currentPage - 1) }

    Column(
        Modifier.fillMaxSize().paperTable().pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
            androidx.compose.animation.AnimatedVisibility(pager.currentPage < THEME, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.height(44.dp).clip(CircleShape).clickable(role = Role.Button) { go(THEME) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text("Skip", style = font(17, FontWeight.SemiBold), color = c.subtitle)
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = Steps.lastIndex) { page ->
            if (page > maxOf(made, pager.currentPage, pager.targetPage)) return@HorizontalPager
            // Each picture starts as its page comes in, not once it has stopped.
            val here = pager.currentPage == page
            // A layer each, so turning moves the finished page instead of drawing it again.
            Box(Modifier.fillMaxSize().graphicsLayer {}) {
            if (page == THEME) CompositionLocalProvider(LocalReceiptStyle provides phoneStyle) { ThemeChoice(theme, at, samples, onTheme) }
            else if (page == DESIGN) DesignChoice(design, at, here, onDesign)
            else if (page == SETUP) Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                // The words and the choices together, in the middle of the screen.
                Text(Steps[page].title, style = font(32, FontWeight.Bold).copy(lineHeight = 38.sp), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Text(Steps[page].body, style = font(17).copy(lineHeight = 24.sp), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp).padding(top = 12.dp, bottom = 32.dp))
                Box(Modifier.weight(1f, fill = false)) { Setup(at, budget, { sheet = "country" }, { sheet = "budget" }) }
                // Balances the empty top bar, so the middle is the screen's own.
                Spacer(Modifier.height(24.dp))
            }
            else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp)
                        // The picture trails the words a little as the page turns.
                        .graphicsLayer { translationX = ((page - pager.currentPage) - pager.currentPageOffsetFraction) * size.width * 0.25f },
                    contentAlignment = Alignment.Center,
                ) {
                    when (page) {
                        0 -> Printing(here, at)
                        1 -> Scanning(here, at)
                        else -> Budgeting(here, at)
                    }
                }
                Column(Modifier.fillMaxWidth().widthIn(max = 520.dp).heightIn(min = 190.dp).padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Steps[page].title, style = font(32, FontWeight.Bold).copy(lineHeight = 38.sp), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                    Text(Steps[page].body, style = font(17).copy(lineHeight = 24.sp), color = c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                }
            }
            }
        }
        Row(Modifier.padding(vertical = 20.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Steps.indices.forEach { i ->
                val w by animateDpAsState(if (i == pager.currentPage) 22.dp else 8.dp, spring(0.8f, 500f), label = "dot")
                Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (i == pager.currentPage) c.text else c.text.copy(alpha = 0.2f)))
            }
        }
        CapsuleButton(if (last) "Get Started" else "Continue", { if (last) onDone() else go(pager.currentPage + 1) }, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 24.dp))
        Spacer(Modifier.height(16.dp))
    }
    when (sheet) {
        "country" -> CountrySheet(country, onCountry) { sheet = null }
        "budget" -> BudgetSheet(budget, 0, 0, at, onBudget, "Default Budget") { sheet = null }
    }
}

/** A shop's amounts in the money of [at], around what people there spend: ₱1,000, €50, ¥3,000. */
internal fun share(at: Country, part: Double): Long {
    val whole = presets(at)[1] * 100.0 * part
    return if (at.decimals == 0) Math.round(whole / 1000) * 1000 else Math.round(whole / 25) * 25
}

private val Goods = listOf("RICE 5KG" to 0.28, "FRESH MILK 1L" to 0.10, "EGGS 12S" to 0.12, "COFFEE 200G" to 0.21)

@Composable
private fun Raised(modifier: Modifier = Modifier, corner: Int = 24, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(corner.dp)
    Box(modifier.shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f)).clip(shape).background(Receiptify.colors.card), content = content)
}

/** A receipt that prints itself line by line, its total known at every step. */
@Composable
private fun Printing(here: Boolean, at: Country) {
    val c = Receiptify.colors
    // Plays once, in under half a second; coming back finds it finished.
    val printed = remember { Animatable(0f) }
    LaunchedEffect(here) { if (here) printed.animateTo(Goods.size.toFloat(), tween(((Goods.size - printed.value) * 100).toInt(), easing = LinearEasing)) }
    val lines by remember { derivedStateOf { if (printed.value > 0f) kotlin.math.ceil(printed.value).toInt() else 0 } }
    val done by remember { derivedStateOf { printed.value >= Goods.size } }
    val total = Goods.take(lines).sumOf { share(at, it.second) }
    Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.clearAndSetSemantics {}) {
        val shape = remember { ReceiptShape(6.dp) }
        Column(
            Modifier.padding(bottom = 26.dp).width(250.dp).graphicsLayer { rotationZ = -3f }
                .shadow(20.dp, shape, ambientColor = Color(0x66503C1E), spotColor = Color(0x66503C1E)).clip(shape).background(c.paper).padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("MY GROCERIES", style = mono(17, FontWeight.Bold), color = c.ink)
            DashedRule(Modifier.padding(vertical = 10.dp))
            Column(Modifier.heightIn(min = 104.dp)) {
                Goods.forEachIndexed { i, (name, part) ->
                    // Its place is kept: only drawn in, nothing is laid out again.
                    Row(Modifier.fillMaxWidth().graphicsLayer { val on = (printed.value - i).coerceIn(0f, 1f); alpha = on; translationY = (on - 1f) * 8.dp.toPx() }.padding(vertical = 3.dp)) {
                        Text(name, style = mono(13), color = c.ink, modifier = Modifier.weight(1f))
                        Text(amount(share(at, part), at), style = mono(13), color = c.ink)
                    }
                }
            }
            DashedRule(Modifier.padding(vertical = 10.dp), color = c.ink, double = true)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TOTAL", style = mono(15, FontWeight.Bold), color = c.ink, modifier = Modifier.weight(1f))
                Text(pesos(total, at), style = mono(19, FontWeight.Bold), color = c.ink, maxLines = 1)
            }
        }
        androidx.compose.animation.AnimatedVisibility(done, enter = scaleIn(spring(0.65f, 900f), initialScale = 0.7f) + fadeIn(tween(90)), exit = fadeOut(snap())) {
            Raised(corner = 26) {
                Row(Modifier.padding(start = 10.dp, end = 18.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tick(30)
                    Text("Just as you expected", style = font(16, FontWeight.SemiBold), color = c.text)
                }
            }
        }
    }
}

@Composable
private fun Tick(size: Int) = Box(Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF1F8A50)), contentAlignment = Alignment.Center) {
    Icon(painterResource(R.drawable.ic_sf_checkmark), null, tint = Color.White, modifier = Modifier.size((size * 0.46f).dp))
}

/** A price tag in the viewfinder: the laser passes, the box closes in and turns green, and the item is added. */
@Composable
private fun Scanning(here: Boolean, at: Country) {
    val c = Receiptify.colors
    val laser = remember { Animatable(0f) }
    var caught by remember { mutableStateOf(false) }
    LaunchedEffect(here) {
        if (!here) return@LaunchedEffect
        if (!caught) laser.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        caught = true
    }
    val close by animateFloatAsState(if (caught) 1f else 0f, spring(0.7f, 900f), label = "close")
    val edge by androidx.compose.animation.animateColorAsState(if (caught) Color(0xFF35C46F) else Color.White, tween(120), label = "edge")
    val price = share(at, 0.10)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics {}) {
        Box(Modifier.size(300.dp, 236.dp).shadow(20.dp, RoundedCornerShape(36.dp)).clip(RoundedCornerShape(36.dp)).background(Color(0xFF17171A)), contentAlignment = Alignment.Center) {
            Column(Modifier.size(212.dp, 124.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(14.dp)) {
                Text("FRESH MILK", style = font(17, FontWeight.Bold), color = Color(0xFF17171A))
                Text("1 Liter", style = font(13), color = Color(0xFF606068))
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom) {
                    FakeBarcode(7, Modifier.size(62.dp, 28.dp), Color(0xFF17171A))
                    Text(pesos(price, at), style = font(27, FontWeight.Bold), color = Color(0xFF17171A), textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                val gap = 26.dp.toPx() * (1f - close) + 7.dp.toPx()
                val w = 212.dp.toPx() + gap * 1.4f; val h = 124.dp.toPx() + gap * 1.4f
                val l = (size.width - w) / 2; val t = (size.height - h) / 2; val r = l + w; val b = t + h
                val len = 26.dp.toPx(); val k = 14.dp.toPx()
                fun corner(x: Float, y: Float, dx: Float, dy: Float) = drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(x, y + dy * len); lineTo(x, y + dy * k); quadraticTo(x, y, x + dx * k, y); lineTo(x + dx * len, y)
                }, edge, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                corner(l, t, 1f, 1f); corner(r, t, -1f, 1f); corner(r, b, -1f, -1f); corner(l, b, 1f, -1f)
                if (!caught) {
                    val y = t + h * (0.08f + laser.value * 0.84f)
                    drawLine(Color(0xFF35C46F).copy(alpha = 0.25f), Offset(l + 12.dp.toPx(), y), Offset(r - 12.dp.toPx(), y), 14.dp.toPx(), StrokeCap.Round)
                    drawLine(Color(0xFF35C46F), Offset(l + 12.dp.toPx(), y), Offset(r - 12.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        // Its place is kept, so nothing jumps when it arrives.
        Box(Modifier.padding(top = 18.dp).height(62.dp), contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(caught, enter = slideInVertically(spring(0.75f, 900f)) { -it / 2 } + fadeIn(tween(100)), exit = fadeOut(snap())) {
                Raised(Modifier.width(280.dp), 20) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Tick(28)
                        Text("Fresh Milk", style = font(16, FontWeight.SemiBold), color = c.text, modifier = Modifier.weight(1f))
                        Text(pesos(price, at), style = font(16, FontWeight.SemiBold), color = c.text)
                    }
                }
            }
        }
    }
}

/** The budget as a ring that fills while what's left counts down. */
@Composable
private fun Budgeting(here: Boolean, at: Country) {
    val c = Receiptify.colors
    val used = remember { Animatable(0f) }
    LaunchedEffect(here) {
        if (!here) return@LaunchedEffect
        used.animateTo(0.72f, tween(480, easing = FastOutSlowInEasing))
    }
    val whole = presets(at)[1] * 100
    Box(Modifier.size(270.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(14.dp)) {
            val stroke = 26.dp.toPx()
            val box = Size(size.width - stroke, size.height - stroke)
            drawArc(c.text.copy(alpha = 0.09f), 0f, 360f, false, Offset(stroke / 2, stroke / 2), box, style = Stroke(stroke))
            drawArc(if (c.isDark) Color(0xFF30D158) else Color(0xFF1F9D5C), -90f, 360f * used.value, false, Offset(stroke / 2, stroke / 2), box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Remaining", style = font(16), color = c.subtitle)
            // Counts down in steps the eye can follow, not on every frame.
            val step by remember { derivedStateOf { Math.round(used.value * 25) } }
            val left = whole * (1.0 - step / 25.0)
            Text(pesos(if (at.decimals == 0) Math.round(left / 1000) * 1000 else Math.round(left / 100) * 100, at), style = font(34, FontWeight.Bold), color = c.text, maxLines = 1)
            Text("of ${pesos(whole, at)}", style = font(15), color = c.subtitle)
        }
    }
}

@Composable
private fun Setup(at: Country, budget: Long, onCountry: () -> Unit, onBudget: () -> Unit) = Column(
    Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val c = Receiptify.colors
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp)) {
            LinkRow(R.drawable.ic_globe, Color(0xFF3478F6), "Country", "${at.name} (${at.sign})", onClick = onCountry)
            Hairline()
            LinkRow(R.drawable.ic_sf_chart_bar, Color(0xFF35B99A), "Budget", if (budget > 0) pesos(budget, at) else "Optional", onClick = onBudget)
        }
    }
    Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_sf_lock), null, tint = c.subtitle, modifier = Modifier.size(16.dp))
        Text("Price tags are read on your phone", style = font(15), color = c.subtitle)
    }
}
