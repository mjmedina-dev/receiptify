package com.receiptify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receiptify.app.R
import com.receiptify.app.data.Country
import com.receiptify.app.data.Trip
import com.receiptify.app.data.pesos
import java.math.BigDecimal

private val NoCents = Regex("[.,]0+(?=\\D*$)")

/** Round amounts people take to the shop, in each kind of money. */
internal fun presets(country: Country): List<Long> = when (country.code) {
    "PH", "TH", "TW", "IN", "RU", "TR", "CZ", "EG" -> listOf(500, 1000, 2000, 3000, 5000)
    "JP", "HU", "KE", "NG" -> listOf(2000, 3000, 5000, 10_000, 20_000)
    "KR", "CL" -> listOf(20_000, 30_000, 50_000, 100_000, 200_000)
    "ID", "VN", "CO" -> listOf(100_000, 200_000, 300_000, 500_000, 1_000_000)
    "SE", "NO", "DK", "CN", "HK", "MX", "ZA" -> listOf(200, 300, 500, 1000, 2000)
    else -> listOf(25, 50, 100, 150, 200)
}

/** What a receipt here usually comes to, from the ones already kept in the same money. */
fun usualSpend(trips: List<Trip>, country: Country, except: Long = 0): Long =
    trips.filter { !it.sample && it.id != except && it.totalCents > 0 && sameMoney(com.receiptify.app.data.Countries.of(it.country), country) }
        .take(10).map { it.totalCents }.let { if (it.isEmpty()) 0 else it.sum() / it.size }

/** The budget: the amount large, what's already spent against it, quick amounts, and its own number pad. */
@Composable
fun BudgetSheet(budgetCents: Long, spentCents: Long, usualCents: Long, country: Country, onSave: (Long) -> Unit, title: String = "Shopping Budget", onDismiss: () -> Unit) {
    val c = Receiptify.colors
    fun plain(cents: Long) = if (cents <= 0) "" else BigDecimal(cents).movePointLeft(2).stripTrailingZeros().toPlainString()
    var text by remember { mutableStateOf(plain(budgetCents)) }
    // The first key typed replaces the amount that was there.
    var fresh by remember { mutableStateOf(true) }
    val cents = text.toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
    fun type(key: String) {
        val now = if (fresh) "" else text
        fresh = false
        text = when {
            key == "." -> if ('.' in now) now else now.ifEmpty { "0" } + "."
            now.substringAfter('.', "").length >= 2 || now.length >= 10 -> now
            now == "0" -> key
            else -> now + key
        }
    }
    ReceiptifySheet(onDismiss) { dismiss ->
        SheetHeader(title, dismiss) {
            if (budgetCents > 0) Text(
                "Remove", style = font(16, FontWeight.SemiBold), color = c.red,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { onSave(0); dismiss() }.padding(horizontal = 10.dp, vertical = 12.dp),
            )
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (text.isEmpty()) pesos(0, country) else if (text.endsWith(".") || '.' in text) country.sign + "%,d".format(java.util.Locale.US, text.substringBefore('.').toLongOrNull() ?: 0) + "." + text.substringAfter('.') else pesos(cents, country).let { p -> if (country.decimals > 0) p.replace(NoCents, "") else p },
                style = font(52, FontWeight.Bold), color = if (cents > 0) c.text else c.faint, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 52.sp, stepSize = 1.sp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            // What the amount means for this receipt, as it's typed.
            val left = cents - spentCents
            Text(
                when {
                    cents <= 0 && usualCents > 0 -> "You typically spend ${pesos(usualCents, country)} per receipt"
                    cents <= 0 -> "Set a limit and track it as you shop"
                    spentCents <= 0 -> "Tracked automatically as you add items"
                    left >= 0 -> "${pesos(spentCents, country)} spent · ${pesos(left, country)} remaining"
                    else -> "${pesos(spentCents, country)} spent · ${pesos(-left, country)} over budget"
                },
                style = font(15), color = if (cents > 0 && left < 0) c.red else c.subtitle, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            val share = if (cents > 0) (spentCents.toFloat() / cents).coerceIn(0f, 1f) else 0f
            if (spentCents > 0) LinearProgressIndicator(
                progress = { share }, modifier = Modifier.padding(top = 14.dp).fillMaxWidth().height(8.dp).clip(CircleShape),
                color = when { left < 0 -> c.red; share >= 0.8f -> c.yellow; else -> c.green }, trackColor = c.glass, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
            )
            Row(Modifier.padding(top = 20.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets(country).forEach { p ->
                    Pill(pesos(p * 100, country).let { if (country.decimals > 0) it.replace(NoCents, "") else it }, selected = cents == p * 100, onClick = { text = "$p"; fresh = true })
                }
            }
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(if (country.decimals > 0) "." else "", "0", "<")).forEach { keys ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        keys.forEach { key ->
                            if (key.isEmpty()) Spacer(Modifier.weight(1f)) else Box(
                                Modifier.weight(1f).bouncy().height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (key == "<" || key == ".") Color.Transparent else c.glass)
                                    .clickable(role = Role.Button) { if (key == "<") { text = text.dropLast(1); fresh = false } else type(key) }
                                    .semantics { contentDescription = if (key == "<") "Delete digit" else "Key $key" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (key == "<") Icon(painterResource(R.drawable.ic_sf_chevron_left), null, tint = c.text, modifier = Modifier.size(11.dp, 19.dp))
                                else Text(key, style = font(24, FontWeight.SemiBold), color = c.text)
                            }
                        }
                    }
                }
            }
        }
        CapsuleButton(if (budgetCents > 0) "Update Budget" else "Set Budget", { onSave(cents); dismiss() }, Modifier.fillMaxWidth().padding(20.dp), enabled = cents > 0)
    }
}
