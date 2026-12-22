package io.github.composefluent.shades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.runningFold
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt

/** Remembers the result of [Shades] until [color] changes. */
@ExperimentalFluentApi
@Composable
fun rememberShades(color: Color): Shades = remember(color) { Shades(color) }

/** Reads the system shades without subscribing to change notifications. */
@ExperimentalFluentApi
@Composable
fun rememberSystemShades(): Shades = systemShades()

/** Refreshes the system shades when the host emits on [changes]. */
@ExperimentalFluentApi
@Composable
fun rememberSystemShades(changes: Flow<Unit>): Shades {
    return key(changes) {
        val revision = remember { changes.shadeRevisions() }.collectAsState(0)
        key(revision.value) { rememberSystemShades() }
    }
}

// Collecting Unit directly would make consecutive notifications equal in Compose.
internal fun Flow<Unit>.shadeRevisions(): Flow<Int> = runningFold(0) { count, _ -> count + 1 }

@Composable
internal expect fun systemShades(): Shades

// Windows 11 build 26340 uses a distinct interpolation curve for these preset inputs.
private val presets = setOf(
    0xFFB900, 0xFF8C00, 0xF7630C, 0xCA5010, 0xDA3B01, 0xEF6950, 0xD13438, 0xFF4343,
    0xE74856, 0xE81123, 0xEA005E, 0xC30052, 0xE3008C, 0xBF0077, 0xC239B3, 0x9A0089,
    0x0078D4, 0x0063B1, 0x8E8CD8, 0x6B69D6, 0x8764B8, 0x744DA9, 0xB146C2, 0x881798,
    0x0099BC, 0x2D7D9A, 0x00B7C3, 0x038387, 0x00B294, 0x018574, 0x00CC6A, 0x10893E,
    0x7A7574, 0x5D5A58, 0x68768A, 0x515C6B, 0x567C73, 0x486860, 0x498205, 0x107C10,
    0x767676, 0x4C4A48, 0x69797E, 0x4A5459, 0x647C64, 0x525E54, 0x847545, 0x7E735F
)

/**
 * Builds seven opaque Windows 11 shades from [color] without a composition.
 * Alpha is ignored. [Color.Unspecified] selects the default blue preset.
 */
@ExperimentalFluentApi
@Stable
fun Shades(color: Color): Shades {
    val rgb = if (color == Color.Unspecified) 0x0078D4 else color.toArgb() and 0xffffff
    val red = rgb shr 16
    val green = rgb shr 8 and 255
    val blue = rgb and 255
    val preset = rgb in presets
    if (!preset) {
        val r = red / 255f
        val g = green / 255f
        val b = blue / 255f
        val peak = maxOf(r, g, b)
        val low = minOf(r, g, b)
        val delta = peak - low
        val l = (peak + low) / 2f
        val s = if (delta == 0f) 0f else delta / minOf(2f * l, 2f - 2f * l)
        if (s < 0.15f || l !in 0.25f..0.75f) {
            // Float evaluation order and truncation both affect byte boundaries.
            fun distance(c: Float) = (peak - c) / delta / 6f
            var h = when {
                delta == 0f -> 0f
                peak == r -> distance(b) - distance(g)
                peak == g -> 1f / 3f + distance(r) - distance(b)
                else -> 2f / 3f + distance(g) - distance(r)
            }
            if (h < 0f) h += 1f
            if (h > 1f) h -= 1f
            return narrowShades(h, s, l.coerceIn(0.25f, 0.75f))
        }
    }
    return labShades(doubleArrayOf(red.toDouble(), green.toDouble(), blue.toDouble()), preset)
}

private fun narrowShades(h: Float, s: Float, center: Float): Shades {
    val span = abs(0.5f - center)
    fun shade(weight: Float): Color {
        val l = center + weight * span
        val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
        val p = 2f * l - q
        fun channel(hue: Float): Int {
            val t = when {
                hue > 1f -> hue - 1f
                hue < 0f -> hue + 1f
                else -> hue
            }
            val c = when {
                t < 1f / 6f -> p + (q - p) * t * 6f
                t < 0.5f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
            return (c * 255f).toInt()
        }
        return Color(channel(h + 1f / 3f), channel(h), channel(h - 1f / 3f))
    }
    return Shades(shade(0f), shade(.2f), shade(.4f), shade(.68f), shade(-.2f), shade(-.4f), shade(-.68f))
}

private fun labShades(input: DoubleArray, preset: Boolean): Shades {
    val (r, g, b) = input.map {
        val c = it / 255
        if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4)
    }
    fun lab(t: Double) = if (t > .008856) cbrt(t) else 7.787 * t + 16.0 / 116
    val x = lab((.4124 * r + .3576 * g + .1805 * b) / .95047)
    val y = lab(.2126 * r + .7152 * g + .0722 * b)
    val z = lab((.0193 * r + .1192 * g + .9505 * b) / 1.08883)
    // Preserve original a* and b* even when the corrected base clips to sRGB.
    val aStar = 500 * (x - y)
    val bStar = 200 * (y - z)
    fun quantize(c: Double) = if (preset) c else c.roundToInt().toDouble()
    fun endpoint(lightness: Double): DoubleArray {
        val f = (lightness + 16) / 116
        fun inverse(t: Double) = if (t > 6.0 / 29) t.pow(3) else (t - 16.0 / 116) / 7.787
        val xx = .95047 * inverse(f + aStar / 500)
        val yy = inverse(f)
        val zz = 1.08883 * inverse(f - bStar / 200)
        fun encode(c: Double): Double {
            val v = if (c <= .0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - .055
            return quantize(255 * v.coerceIn(0.0, 1.0))
        }
        return doubleArrayOf(
            encode(3.2406 * xx - 1.5372 * yy - .4986 * zz),
            encode(-.9689 * xx + 1.8758 * yy + .0415 * zz),
            encode(.0557 * xx - .2040 * yy + 1.0570 * zz)
        )
    }
    val base = if (preset) input else endpoint((116 * y - 16).coerceIn(49.0, 50.0))
    val sum = base.max() + base.min()
    val saturation = (base.max() - base.min()) / minOf(sum, 510 - sum).coerceAtLeast(1.0)
    fun shade(end: DoubleArray, weight: Double): Color {
        val mixed = DoubleArray(3) { quantize(base[it] + weight * (end[it] - base[it])) }
        if (!preset) return saturateCustom(mixed, saturation)
        val l = (mixed.max() + mixed.min()) / 2
        val delta = mixed.max() - mixed.min()
        if (delta == 0.0) return mixed.color()
        val scale = maxOf(1.0, saturation * 2 * minOf(l, 255 - l) / delta)
        return DoubleArray(3) { l + (mixed[it] - l) * scale }.color()
    }
    val light = endpoint(100.0)
    val dark = endpoint(0.0)
    return Shades(
        base.color(),
        shade(light, if (preset) .15 else .16),
        shade(light, if (preset) .50 else .58),
        shade(light, .82),
        shade(dark, if (preset) .15 else .22),
        shade(dark, .50),
        shade(dark, .82)
    )
}

private fun DoubleArray.color() = Color(this[0].roundToInt(), this[1].roundToInt(), this[2].roundToInt())

// Custom shades recover the hue after quantizing the interpolated channels.
private fun saturateCustom(rgb: DoubleArray, minimum: Double): Color {
    val (r, g, b) = rgb.map { it / 255 }
    val high = maxOf(r, g, b)
    val low = minOf(r, g, b)
    val l = (high + low) / 2
    val d = high - low
    if (d == 0.0 || d >= minimum * 2 * minOf(l, 1 - l)) return rgb.color()
    var h = when (high) {
        r -> (g - b) / d
        g -> 2 + (b - r) / d
        else -> 4 + (r - g) / d
    } / 6
    if (h < 0) h++
    val q = if (l < .5) l * (1 + minimum) else l + minimum - l * minimum
    val p = 2 * l - q
    fun channel(hue: Double): Int {
        val t = when {
            hue > 1 -> hue - 1
            hue < 0 -> hue + 1
            else -> hue
        }
        val c = when {
            t < 1.0 / 6 -> p + (q - p) * 6 * t
            t < .5 -> q
            t < 2.0 / 3 -> p + (q - p) * 6 * (2.0 / 3 - t)
            else -> p
        }
        return (255 * c).roundToInt()
    }
    return Color(channel(h + 1.0 / 3), channel(h), channel(h - 1.0 / 3))
}
