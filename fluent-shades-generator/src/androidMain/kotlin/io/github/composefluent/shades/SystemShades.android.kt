package io.github.composefluent.shades

import android.os.Build
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades

@OptIn(ExperimentalFluentApi::class)
@Composable
internal actual fun systemShades(revision: Int): Shades {
    val accent = if (Build.VERSION.SDK_INT >= 31) {
        colorResource(android.R.color.system_accent1_500)
    } else {
        val theme = LocalContext.current.theme
        val value = remember(theme, LocalConfiguration.current, revision) {
            TypedValue().takeIf { theme.resolveAttribute(android.R.attr.colorAccent, it, true) }
        }
        when {
            value == null -> Color.Unspecified
            value.resourceId != 0 -> colorResource(value.resourceId)
            else -> Color(value.data)
        }
    }
    return rememberShades(accent)
}
