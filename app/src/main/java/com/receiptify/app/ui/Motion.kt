package com.receiptify.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Sinks a little under the finger and springs back. */
fun Modifier.bouncy(pressed: Float = 0.95f): Modifier = composed {
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) pressed else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }.pointerInput(Unit) {
        awaitEachGesture { awaitFirstDown(requireUnconsumed = false); down = true; waitForUpOrCancellation(); down = false }
    }
}

/** An amount that rolls over to its new value. */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = AnimatedContent(
    text, modifier, label = "roll",
    transitionSpec = {
        (slideInVertically(spring(0.8f, 500f)) { it / 2 } + fadeIn(tween(180))) togetherWith
            (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120))) using SizeTransform(clip = false)
    },
) { Text(it, style = style, color = color, maxLines = 1) }

/** Sheets opened from inside a page are drawn here, over the whole app. Without it a sheet draws where it's called. */
val LocalSheets = staticCompositionLocalOf<SnapshotStateList<@Composable () -> Unit>?> { null }

/**
 * A card that slides up from the bottom. It's part of the app's own window, not a dialog's, so it always sits right
 * on top of the keyboard and none of it is ever covered.
 */
@Composable
fun ReceiptifySheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit) {
    val host = LocalSheets.current
    if (host == null) { SheetBody(onDismiss, content); return }
    val close by rememberUpdatedState(onDismiss)
    val body by rememberUpdatedState(content)
    DisposableEffect(host) {
        val sheet: @Composable () -> Unit = { SheetBody({ close() }) { body(it) } }
        host.add(sheet)
        onDispose { host.remove(sheet) }
    }
}

@Composable
private fun SheetBody(onDismiss: () -> Unit, content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var closing by remember { mutableStateOf(false) }
    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            focus.clearFocus(); keyboard?.hide()
            scope.launch { shown.animateTo(0f, tween(200)); onDismiss() }
        }
    }
    LaunchedEffect(Unit) { focus.clearFocus(); shown.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 380f)) }
    BackHandler(onBack = dismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize().graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.3f))
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = dismiss),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 10.dp)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .widthIn(max = 640.dp).fillMaxWidth()
                .graphicsLayer { translationY = (1f - shown.value) * (size.height + 200.dp.toPx()) + drag.value }
                .draggable(
                    rememberDraggableState { by -> scope.launch { drag.snapTo((drag.value + by).coerceAtLeast(0f)) } }, Orientation.Vertical,
                    onDragStopped = { v -> if (drag.value > 110.dp.value * 3 || v > 1800f) dismiss() else drag.animateTo(0f, spring(0.8f, 500f)) },
                )
                .clip(RoundedCornerShape(38.dp)).background(Receiptify.colors.card)
                .clickable(remember { MutableInteractionSource() }, null) {},
        ) { content(dismiss) }
    }
}

/** Focuses a field as its sheet opens, with the keyboard up and ready to type. */
@Composable
fun rememberOpenKeyboard(): FocusRequester {
    val requester = remember { FocusRequester() }
    val window = LocalWindowInfo.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        // A menu that was just open may still hold the window's focus.
        withTimeoutOrNull(600) { snapshotFlow { window.isWindowFocused }.first { it } }
        withFrameNanos {}
        runCatching { requester.requestFocus() }
        keyboard?.show()
    }
    return requester
}
