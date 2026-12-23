// Adapted from Barya, itself adapted from the Android port of Dime (rafsoh/dimeApp). GPL-3.0.
package com.receiptify.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.receiptify.app.R

enum class Tab(val icon: Int, val title: String) {
    RECEIPTS(R.drawable.tab_log, "Receipts"), SPENDING(R.drawable.tab_insights, "Spending"), SETTINGS(R.drawable.tab_settings, "Settings")
}

@Composable
private fun barBottom(): Dp {
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return (if (inset == 0.dp) 15.dp else inset) + 4.dp
}

/** How far a page pads its bottom to scroll clear of the bar. */
@Composable
fun tabBarClearance(): Dp = 122.dp + barBottom()

/** Barya's tab bar: plain icons over a fade to the page's own colour. The picked one darkens and pops a little. */
@Composable
fun TabBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val colors = Receiptify.colors
    val bg = Receiptify.colors.page
    val fade = remember(bg) { Brush.verticalGradient(0f to bg.copy(alpha = 0f), 0.36f to bg.copy(alpha = 0.92f), 1f to bg) }
    Box(
        modifier.fillMaxWidth()
            .background(fade)
            // Swallows taps so they don't reach the list behind the bar.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Row(
            Modifier.align(Alignment.Center).widthIn(max = 640.dp).fillMaxWidth().padding(top = 30.dp).padding(horizontal = 15.dp).padding(bottom = barBottom()),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { tab ->
                val on = tab == selected
                val pop by animateFloatAsState(if (on) 1.08f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "tabPop")
                val tint by animateColorAsState(if (on) colors.icon else colors.iconOff, tween(180), label = "tabTint")
                Box(
                    Modifier.weight(1f).height(58.dp).semantics { this.selected = on }
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(tab.icon), tab.title, tint = tint, modifier = Modifier.size(28.dp).graphicsLayer { scaleX = pop; scaleY = pop }) }
            }
        }
    }
}
