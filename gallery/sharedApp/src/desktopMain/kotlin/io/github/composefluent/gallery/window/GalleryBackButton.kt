package io.github.composefluent.gallery.window

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.component.FontIconDefaults
import io.github.composefluent.component.FontIconSize
import io.github.composefluent.component.NavigationDefaults

@OptIn(ExperimentalFluentApi::class)
@Composable
internal fun GalleryBackButton(
    visible: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    spacing: Dp,
    modifier: Modifier = Modifier
) {
    AnimatedContent(visible, transitionSpec = {
        ContentTransform(
            expandHorizontally(), shrinkHorizontally(),
            sizeTransform = SizeTransform { _, _ ->
                tween(FluentDuration.ShortDuration, easing = FluentEasing.FastInvokeEasing)
            }
        )
    }) { show ->
        if (show) {
            val interaction = remember { MutableInteractionSource() }
            NavigationDefaults.BackButton(
                onClick = onClick,
                disabled = !enabled,
                modifier = modifier,
                interaction = interaction,
                icon = {
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    FontIconDefaults.BackIcon(interaction, size = FontIconSize(10f),
                        modifier = Modifier.scale(if (rtl) -1f else 1f, 1f))
                }
            )
        } else {
            Spacer(Modifier.width(spacing).height(36.dp))
        }
    }
}
