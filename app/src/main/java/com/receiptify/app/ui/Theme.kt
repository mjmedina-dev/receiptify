package com.receiptify.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.receiptify.app.R

/** Barya's light and OLED-dark palettes, plus the receipt paper. */
@Immutable
data class ReceiptifyColors(
    val isDark: Boolean,
    val page: Color,
    val card: Color,
    val outline: Color,
    val text: Color,
    val subtitle: Color,
    val faint: Color,
    val button: Color,
    val onButton: Color,
    val green: Color,
    val red: Color,
    val yellow: Color,
    val paper: Color,
    val ink: Color,
    val inkFaded: Color,
    /** The navigation bar's picked icon and the others, and a switch that's on. */
    val icon: Color = if (isDark) Color(0xFFFBFBFB) else Color(0xFF3D3D3D),
    val iconOff: Color = if (isDark) Color(0x8CDADADA) else Color(0xFF8A8A93),
    val switchOn: Color = if (isDark) Color(0xFF30D158) else Color(0xFF34C759),
    /** The scanner's main button (white words on it), and its prices and links on a card. */
    val scan: Color = Color(0xFF1E8A4F),
    val scanInk: Color = if (isDark) Color(0xFF4CCB83) else scan,
) {
    /** Barya's glass tint behind round buttons and fields. */
    val glass: Color get() = text.copy(alpha = 0.08f)
}

private val Light = ReceiptifyColors(
    isDark = false,
    page = Color(0xFFE6E7EC),
    card = Color(0xFFFFFFFF),
    outline = Color(0xFFD3D5DC),
    text = Color(0xFF010101),
    subtitle = Color(0xFF606068),
    faint = Color(0xFF74747C),
    button = Color(0xFF3C3C3C),
    onButton = Color(0xFFFFFFFF),
    green = Color(0xFF007A50),
    red = Color(0xFFC43A3C),
    yellow = Color(0xFFFDCC41),
    paper = Color(0xFFFFFFFF),
    ink = Color(0xFF1E1E21),
    inkFaded = Color(0xFF55555C),
)

private val Dark = ReceiptifyColors(
    isDark = true,
    page = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    outline = Color(0xFF38383A),
    text = Color(0xFFFFFFFF),
    subtitle = Color(0xFF9C9CA2),
    faint = Color(0xFF8E8E93),
    button = Color(0xFFFFFFFF),
    onButton = Color(0xFF1C1C1E),
    green = Color(0xFF0FFFA9),
    red = Color(0xFFF17879),
    yellow = Color(0xFFFDCC41),
    paper = Color(0xFF1C1C1E),
    ink = Color(0xFFF2F2F2),
    inkFaded = Color(0xFFB4B4BA),
)

/** Barya's Pink: blush, cream and raspberry. */
private val Pink = ReceiptifyColors(
    isDark = false,
    page = Color(0xFFFCF5EE),
    card = Color(0xFFFFFAF6),
    outline = Color(0xFFF7D3D0),
    text = Color(0xFF3A1424),
    subtitle = Color(0xFF884A62),
    faint = Color(0xFFA0687F),
    button = Color(0xFFC83B70),
    onButton = Color(0xFFFFFFFF),
    green = Color(0xFF007A50),
    red = Color(0xFFB81F47),
    yellow = Color(0xFFFDCC41),
    // A touch of blush, so receipts stand apart from the cream page.
    paper = Color(0xFFFFECE6),
    ink = Color(0xFF3A1424),
    inkFaded = Color(0xFF884A62),
    icon = Color(0xFF5A2338),
    iconOff = Color(0xFFC07A92),
    switchOn = Color(0xFFD4497D),
    scan = Color(0xFFC83B70),
)

/** Barya's Coastal: sand, dusty blue and navy. */
private val Coastal = ReceiptifyColors(
    isDark = false,
    page = Color(0xFFEAE0CF),
    card = Color(0xFFF7F2E8),
    outline = Color(0xFFD3C7B1),
    text = Color(0xFF213448),
    subtitle = Color(0xFF4A5D6E),
    faint = Color(0xFF55687A),
    button = Color(0xFF213448),
    onButton = Color(0xFFFFFFFF),
    green = Color(0xFF006B46),
    red = Color(0xFF9E2F3A),
    yellow = Color(0xFFFDCC41),
    paper = Color(0xFFF7F2E8),
    ink = Color(0xFF213448),
    inkFaded = Color(0xFF4A5D6E),
    icon = Color(0xFF2B4058),
    iconOff = Color(0xFF6F8494),
    switchOn = Color(0xFF3E6479),
    scan = Color(0xFF213448),
)

/** The palette called [name] in Settings; "system" follows the phone's light or dark mode. */
fun palette(name: String, systemDark: Boolean): ReceiptifyColors = when (name) {
    "dark" -> Dark
    "pink" -> Pink
    "coastal" -> Coastal
    "system" -> if (systemDark) Dark else Light
    else -> Light
}

val LocalReceiptifyColors = staticCompositionLocalOf { Light }

object Receiptify {
    val colors: ReceiptifyColors
        @Composable @ReadOnlyComposable get() = LocalReceiptifyColors.current
}

/** Barya's rounded font. */
val Allo = FontFamily(
    Font(R.font.allo_regular, FontWeight.Normal),
    Font(R.font.allo_medium, FontWeight.Medium),
    Font(R.font.allo_semibold, FontWeight.SemiBold),
    Font(R.font.allo_bold, FontWeight.Bold),
)

/** Receipt-printer type. */
val Mono: FontFamily = FontFamily(
    androidx.compose.ui.text.font.Font(com.receiptify.app.R.font.noto_mono_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(com.receiptify.app.R.font.noto_mono_bold, FontWeight.Bold),
)

/** Each style is made once: there are only a few dozen, asked for all the time. */
private val fonts = java.util.concurrent.ConcurrentHashMap<Int, TextStyle>()

fun font(size: Int, weight: FontWeight = FontWeight.Medium): TextStyle = fonts.getOrPut(size * 1000 + weight.weight) {
    TextStyle(fontFamily = Allo, fontSize = size.sp, fontWeight = weight, fontFeatureSettings = "tnum")
}

fun mono(size: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, fontWeight = weight, lineHeight = (size + 5).sp)

@Composable
fun ReceiptifyTheme(c: ReceiptifyColors = Light, content: @Composable () -> Unit) {
    // A new scheme redraws everything under it, so it's kept until the colours change.
    val scheme = remember(c) { if (c.isDark) {
        darkColorScheme(primary = c.button, onPrimary = c.onButton, background = c.page, surface = c.page, onSurface = c.text, onBackground = c.text, outline = c.outline, error = c.red)
    } else {
        lightColorScheme(primary = c.button, onPrimary = c.onButton, background = c.page, surface = c.page, onSurface = c.text, onBackground = c.text, outline = c.outline, error = c.red)
    } }
    CompositionLocalProvider(LocalReceiptifyColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
