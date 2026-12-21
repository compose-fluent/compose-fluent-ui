package io.github.composefluent.color

import android.os.Build
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades

@OptIn(ExperimentalFluentApi::class)
@Composable
internal actual fun systemPalette(): Shades {
    val accent = if (Build.VERSION.SDK_INT >= 31) {
        colorResource(android.R.color.system_accent1_500)
    } else {
        val value = TypedValue()
        if (LocalContext.current.theme.resolveAttribute(android.R.attr.colorAccent, value, true)) {
            if (value.resourceId != 0) colorResource(value.resourceId) else Color(value.data)
        } else Color.Unspecified
    }
    return rememberColorPalette(accent)
}
