package io.github.composefluent.color

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades

@OptIn(ExperimentalFluentApi::class)
@Composable
internal actual fun systemPalette(): Shades = rememberColorPalette(remember { Color(browserAccent()) })

// Resolve the browser's CSS system color into sRGB bytes, including non-rgb() CSS formats.
@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun browserAccent(): Int = js("""
    (function() {
        var node = document.createElement('span');
        node.style.color = CSS.supports('color', 'AccentColor') ? 'AccentColor' : 'Highlight';
        document.body.appendChild(node);
        var color = getComputedStyle(node).color;
        node.remove();
        var ctx = document.createElement('canvas').getContext('2d');
        ctx.fillStyle = color;
        ctx.fillRect(0, 0, 1, 1);
        var c = ctx.getImageData(0, 0, 1, 1).data;
        return (255 << 24) | (c[0] << 16) | (c[1] << 8) | c[2];
    })()
""")
