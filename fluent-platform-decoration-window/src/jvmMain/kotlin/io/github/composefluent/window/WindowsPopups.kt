package io.github.composefluent.window

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.IntOffset
import io.github.composefluent.window.windows.CaptionSlideEasing
import io.github.composefluent.window.windows.LocalWindowsPopupHost

internal val PopupFadeOut = tween<Float>(83, easing = LinearEasing)
internal val TooltipFadeIn = tween<Float>(150, easing = LinearEasing)
internal val MenuReveal = tween<Float>(250, easing = CubicBezierEasing(0f, 0f, 0f, 1f))

/**
 * A focusable context menu for Windows with the caption menu's surface and reveal animation.
 * Only displays inside a [WindowFrame] with native Windows decoration enabled.
 *
 * [anchor] is the preferred top start in window pixels, e.g.
 * `coordinates.localToWindow(pointerPosition).round()`.
 *
 * Each call owns a separate popup. Supply your own [content], padding and actions.
 * Set [expanded] to false in [onDismissRequest] to handle Escape or an outside click.
 * Keep the call in composition while closing to allow the exit animation to finish.
 */
@ExperimentalWindowApi
@Composable
fun WindowsContextMenu(
    expanded: Boolean,
    anchor: IntOffset,
    onDismissRequest: () -> Unit,
    darkMode: Boolean = LocalWindowsPopupHost.current?.darkMode == true,
    content: @Composable () -> Unit
) {
    WindowPopup(expanded, anchor, true, darkMode, onDismissRequest) {
        WindowsMenuDefaults(darkMode, content)
    }
}

/**
 * A non-focusable tooltip for Windows with arbitrary [content].
 * Only displays inside a [WindowFrame] with native Windows decoration enabled.
 *
 * [anchor] is the preferred top center in window pixels.
 * Control [visible], hover delay and spacing at the call site.
 * Each tooltip can move and close independently.
 */
@ExperimentalWindowApi
@Composable
fun WindowsTooltip(
    visible: Boolean,
    anchor: IntOffset,
    darkMode: Boolean = LocalWindowsPopupHost.current?.darkMode == true,
    content: @Composable () -> Unit
) {
    WindowPopup(visible, anchor, false, darkMode, {}, content)
}

@Composable
private fun WindowPopup(
    visible: Boolean, anchor: IntOffset, menu: Boolean, dark: Boolean,
    onDismissRequest: () -> Unit, content: @Composable () -> Unit
) {
    val host = LocalWindowsPopupHost.current ?: return
    var mounted by remember { mutableStateOf(false) }
    if (!visible && !mounted) return
    val motion = host.motionEnabled
    val opacity = remember { Animatable(if (motion && !menu) 0f else 1f) }
    val reveal = remember { Animatable(if (motion && menu) .5f else 1f) }
    LaunchedEffect(visible, motion) {
        if (visible) {
            mounted = true
            if (motion && !menu) opacity.animateTo(1f, TooltipFadeIn) else opacity.snapTo(1f)
            if (motion && menu) reveal.animateTo(1f, MenuReveal) else reveal.snapTo(1f)
        } else {
            if (motion) opacity.animateTo(0f, PopupFadeOut)
            mounted = false
        }
    }
    val point = if (menu || !motion) anchor else animateIntOffsetAsState(
        anchor, animationSpec = tween(250, easing = CaptionSlideEasing)
    ).value
    host.Popup(point, menu, dark, onDismissRequest, opacity.value, reveal.value, content)
}
