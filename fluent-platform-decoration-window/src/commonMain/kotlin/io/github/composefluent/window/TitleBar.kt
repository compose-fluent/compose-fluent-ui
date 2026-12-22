package io.github.composefluent.window

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun TitleBar(
    height: Dp,
    title: String,
    icon: Painter?,
    foreground: Color,
    leading: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    leadingSpace: Dp = 14.dp,
    controls: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) leading() else Spacer(Modifier.width(leadingSpace))
        if (icon != null) Image(icon, null, Modifier.padding(start = 6.dp).size(16.dp))
        BasicText(
            title, Modifier.weight(1f).padding(start = 16.dp),
            style = TextStyle(
                color = foreground, fontSize = 12.sp, lineHeight = 16.sp,
                textAlign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
            ),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        controls()
    }
}
