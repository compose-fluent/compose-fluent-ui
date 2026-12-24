package io.github.composefluent.background

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import kotlin.concurrent.Volatile

/**
 * Applies a [Material] effect to the content.
 *
 * This composable allows you to apply a material overlay to its content.
 * The material effect is defined by the [material] parameter and can be
 * enabled or disabled using the [enabled] lambda. When enabled, the
 * composable applies a haze effect based on the material's style.
 * When disabled, it fills the background with [Material.fallbackColor].
 *
 * @param material The [Material] to apply to the content.
 * @param modifier The modifier to be applied to the container.
 * @param enabled A lambda that returns true if the material effect should be
 *   enabled, false otherwise. Defaults to `supportMaterial()`.
 * @param border An optional [BorderStroke] to draw around the material.
 * @param content The content to be displayed with the material effect.
 */
@ExperimentalFluentApi
@Composable
fun MaterialContainerScope.Material(
    material: Material,
    modifier: Modifier = Modifier,
    enabled: () -> Boolean = { supportMaterial() },
    border: BorderStroke? = null,
    content: @Composable () -> Unit
) {
    val active = enabled()
    Layer(
        modifier = if (active) modifier.materialOverlay(material) else modifier,
        color = if (active) Color.Transparent else material.fallbackColor,
        border = border,
        backgroundSizing = BackgroundSizing.InnerBorderEdge
    ) {
        content()
    }
}

/**
 * A composable function that provides a container for applying material effects.
 *
 * This function creates a [Box] that acts as a container for material-related components.
 * It utilizes the [MaterialContainerScope] to provide access to material-specific modifiers and properties
 * within the content lambda.
 *
 * @param modifier The modifier to be applied to the container.
 * @param content The composable content to be placed inside the material container.
 *                This content lambda has access to the [MaterialContainerScope].
 */
@ExperimentalFluentApi
@Composable
fun MaterialContainer(
    modifier: Modifier = Modifier,
    content: @Composable MaterialContainerScope.() -> Unit
) {
    Box(modifier) {
        val scope = remember(this) { MaterialContainerScopeImpl(this) }
        scope.content()
    }
}

@OptIn(ExperimentalFluentApi::class)
private class MaterialContainerScopeImpl(boxScope: BoxScope) : MaterialContainerScope,
    BoxScope by boxScope {
    private val hazeState = HazeState()
    private val input = HazeInput.Sources(hazeState)

    override fun Modifier.behindMaterial(): Modifier {
        return then(Modifier.hazeSource(state = hazeState))
    }

    override fun Modifier.materialOverlay(material: Material, enabled: () -> Boolean): Modifier {
        return when {
            !enabled() -> this
            material.opaqueTint != Color.Unspecified -> drawBehind {
                drawRect(material.opaqueTint)
                materialNoise?.let { drawRect(it.brush) }
            }
            else -> hazeBlur(
                input = input,
                style = material.overlayStyle
            )
        }
    }
}

/**
 * A scope interface for applying material-related modifiers within a [MaterialContainer].
 *
 * This interface provides a set of functions that can be used to apply material design
 * effects, such as behind-material blurring and material overlays, to composable
 * elements within a [MaterialContainer].
 *
 * The [MaterialContainerScope] is designed to be used as the receiver scope within the
 * content lambda of [MaterialContainer]. This allows you to directly use the provided
 * extension functions (e.g., [behindMaterial], [materialOverlay]) on [Modifier] instances
 * within the content lambda, making it easier to apply material effects to individual
 * components.
 *
 * Example:
 * ```
 * MaterialContainer {
 *     // Background layer
 *     Column(
 *         Modifier
 *             .fillMaxSize()
 *             .behindMaterial() // Applies a behind-material effect
 *     ) {
 *         // Content goes here
 *     }
 *
 *     // Popup layer
 *     Layer(
 *         Modifier.materialOverlay(MaterialDefaults.acrylicDefault()) // Applies a material overlay
 *     ) {
 *        // Content goes here
 *     }
 * ```
 */
@ExperimentalFluentApi
interface MaterialContainerScope : BoxScope {

    /**
     * Places the content behind the material source.
     *
     * By using this modifier, the content it's applied to will be
     * treated as a source for the [HazeState]. It allows for the
     * content behind to contribute to the material effect.
     *
     * @return A [Modifier] that positions the content as a source behind the material.
     */
    fun Modifier.behindMaterial(): Modifier

    @Deprecated("Use materialOverlay instead")
    fun Modifier.acrylicOverlay(
        tint: Color,
        shape: Shape,
        enabled: () -> Boolean = { true }
    ): Modifier {
        return materialOverlay(
            material = MaterialDefaults.customAcrylic(tint),
            enabled = enabled
        )
    }

    /**
     * Applies a material overlay effect to this [Modifier].
     *
     * This function adds a visual effect that simulates a material overlay,
     * such as acrylic or mica, to the composable element. The appearance of the
     * overlay is determined by the provided [material].
     *
     * @param material The [Material] to be applied as an overlay. This determines
     *                 the style and appearance of the overlay.
     * @param enabled A lambda that returns `true` if the material overlay should
     *                be applied, `false` otherwise. This allows for conditional
     *                application of the effect. By default, it's enabled.
     * @return A new [Modifier] that includes the material overlay effect.
     */
    fun Modifier.materialOverlay(
        material: Material,
        enabled: () -> Boolean = { true }
    ): Modifier

}

// HazeBlurStyle is opaque. Keep the resolved inputs for drawing a material inside a draw node.
internal class MaterialLayers(
    val blurRadius: Dp,
    val background: Color,
    val luminosity: Color,
    val tint: Color,
)

/**
 * A blur [style] and its [fallbackColor], used when the material effect is disabled or unavailable.
 *
 * [fallbackColor] is stored separately because [HazeBlurStyle] does not expose its colors.
 */
@Immutable
data class Material(
    val style: HazeBlurStyle,
    val fallbackColor: Color = Color.Transparent
) {
    // Optional fast path. A copy with a caller-supplied style always uses that style.
    internal var opaqueTint: Color = Color.Unspecified
        private set
    internal var layers: MaterialLayers? = null
        private set

    // A custom material can be remembered before the web resource finishes loading.
    private var pendingStyle: State<HazeBlurStyle>? = null
    internal val overlayStyle: HazeBlurStyle get() = pendingStyle?.value ?: style

    internal constructor(
        style: HazeBlurStyle,
        fallback: Color,
        tint: Color,
        layers: MaterialLayers,
        pendingStyle: State<HazeBlurStyle>?
    ) : this(style, fallback) {
        opaqueTint = tint
        this.layers = layers
        this.pendingStyle = pendingStyle
    }
}

// One entry per preset and mode. A palette change replaces the old entry;
// custom slider values are never retained. Concurrent misses can safely rebuild.
private enum class Preset {
    Thin, AccentBase, AccentDefault, Base, Default, Mica, MicaAlt;

    private class Entry(val tint: Color, val material: Material)

    @Volatile private var light: Entry? = null
    @Volatile private var dark: Entry? = null

    fun get(tint: Color, fallback: Color, isDark: Boolean): Material? {
        val entry = (if (isDark) dark else light) ?: return null
        return entry.material.takeIf { entry.tint == tint && it.fallbackColor == fallback }
    }

    fun store(tint: Color, isDark: Boolean, material: Material) {
        val entry = Entry(tint, material)
        if (isDark) dark = entry else light = entry
    }
}

/**
 * Provides default [Material] configurations for common scenarios.
 *
 * This object includes predefined styles for various acrylic and mica materials,
 * as well as utility functions to create custom acrylic materials. These defaults
 * are designed to match the Fluent Design System's material styles.
 */
object MaterialDefaults {

    private val acrylicBlurRadius = 60.dp

    private val micaBlurRadius = 240.dp

    /**
     * A [Material] representing a thin, translucent acrylic material.
     *
     * This material is designed to provide a subtle, semi-transparent overlay effect,
     * suitable for layering over other content without fully obscuring it.
     * It adapts to dark and light modes, changing its base color and luminosity
     * to ensure readability and aesthetic consistency.
     *
     * @param isDark `true` if the material should be rendered in dark mode,
     *   `false` for light mode. Defaults to the current `darkMode` state of the [FluentTheme].
     * @return A [Material] object representing the thin acrylic material.
     */
    @Composable
    @ReadOnlyComposable
    fun thinAcrylic(
        isDark: Boolean = FluentTheme.colors.darkMode,
    ): Material = acrylicMaterial(
        preset = Preset.Thin,
        containerColor = if (isDark) {
            Color(0xFF545454)
        } else {
            Color(0xFFD3D3D3)
        },
        fallbackColor = if (isDark) {
            Color(0x545454, 0.64f)
        } else {
            Color(0xD3D3D3, 0.6f)
        },
        isDark = isDark,
        lightTintOpacity = 0f,
        lightLuminosityOpacity = 0.44f,
        darkTintOpacity = 0f,
        darkLuminosityOpacity = 0.64f,
    )

    /**
     * A [Material] representing an acrylic material with accent color, designed for the most translucent layer.
     *
     * This function creates a material that simulates the appearance of translucent acrylic, incorporating
     * an accent color. It's intended for use in UI layers where a high degree of translucency and
     * visual depth are desired. This material adapts to light and dark color schemes, adjusting its
     * tint and luminosity to maintain a consistent appearance.
     *
     * @param tint The primary accent color for the material. Defaults to the `accentAcrylic.base` color
     *             from the current [FluentTheme].
     * @param fallback The fallback color used when the acrylic effect is not supported. Defaults to
     *                 the `accentAcrylic.baseFallback` color from the current [FluentTheme].
     * @param isDark Determines whether to apply dark mode settings to the material. Defaults to the
     *               current `darkMode` setting from [FluentTheme].
     * @return A [Material] object configured with the specified accent acrylic style.
     */
    @Composable
    @ReadOnlyComposable
    fun accentAcrylicBase(
        tint: Color = FluentTheme.colors.background.accentAcrylic.base,
        fallback: Color = FluentTheme.colors.background.accentAcrylic.baseFallback,
        isDark: Boolean = FluentTheme.colors.darkMode
    ): Material = acrylicMaterial(
        preset = Preset.AccentBase,
        containerColor = tint,
        fallbackColor = fallback,
        isDark = isDark,
        lightTintOpacity = 0.8f,
        lightLuminosityOpacity = 0.8f,
        darkTintOpacity = 0.8f,
        darkLuminosityOpacity = 0.8f,
    )

    /**
     * A [Material] which implements a translucent material with accent color, intended for use as a popup container background.
     *
     * This material applies an acrylic effect with the specified accent color, providing a subtle
     * visual distinction for popup elements. It adapts to both light and dark themes and provides
     * fallback colors for environments where the acrylic effect may not be supported.
     *
     * @param tint The accent color to use for the acrylic effect. Defaults to the `accentAcrylic.default` color in [FluentTheme].
     * @param fallback The fallback color to use if the acrylic effect is not supported. Defaults to the `accentAcrylic.defaultFallback` color in [FluentTheme].
     * @param isDark `true` if the dark theme is active, `false` otherwise. Determines the opacity levels of the acrylic effect. Defaults to [FluentTheme]'s `darkMode` setting.
     */
    @Composable
    @ReadOnlyComposable
    fun accentAcrylicDefault(
        tint: Color = FluentTheme.colors.background.accentAcrylic.default,
        fallback: Color = FluentTheme.colors.background.accentAcrylic.defaultFallback,
        isDark: Boolean = FluentTheme.colors.darkMode
    ): Material = acrylicMaterial(
        preset = Preset.AccentDefault,
        containerColor = tint,
        fallbackColor = fallback,
        isDark = isDark,
        lightTintOpacity = 0.8f,
        lightLuminosityOpacity = 0.9f,
        darkTintOpacity = 0.8f,
        darkLuminosityOpacity = 0.8f,
    )

    /**
     * A [Material] representing a translucent acrylic material intended for use as the most translucent background layer.
     *
     * This function provides a material style suitable for backgrounds where a high degree of translucency is desired.
     * It adapts to dark and light modes by adjusting tint and luminosity opacities, creating a subtle visual effect.
     *
     * @param isDark Determines whether the material should be rendered in dark mode.
     *   Defaults to `FluentTheme.colors.darkMode`. When `true`, the material uses darker tint and luminosity settings.
     * @return A [Material] object configured for a highly translucent acrylic effect.
     */
    @Composable
    @ReadOnlyComposable
    fun acrylicBase(
        isDark: Boolean = FluentTheme.colors.darkMode,
    ): Material = acrylicMaterial(
        preset = Preset.Base,
        containerColor = FluentTheme.colors.background.acrylic.base,
        fallbackColor = FluentTheme.colors.background.acrylic.baseFallback,
        isDark = isDark,
        lightTintOpacity = 0f,
        lightLuminosityOpacity = 0.9f,
        darkTintOpacity = 0.5f,
        darkLuminosityOpacity = 0.96f,
    )

    /**
     * A [Material] which implements a translucent material, suitable for popup container backgrounds.
     *
     * This material provides a semi-transparent effect, ideal for use behind popups or dialogs.
     * It adapts to light and dark themes, adjusting its opacity and luminosity to ensure
     * consistency and readability. In light mode, it has a subtle luminosity effect without any tint, while
     * in dark mode, it uses a slight tint and luminosity.
     *
     * @param isDark `true` if the dark theme is active, `false` otherwise. This determines the
     *               opacity and luminosity levels. Defaults to [FluentTheme]'s `darkMode` setting.
     */
    @Composable
    @ReadOnlyComposable
    fun acrylicDefault(
        isDark: Boolean = FluentTheme.colors.darkMode,
    ): Material = acrylicMaterial(
        preset = Preset.Default,
        containerColor = FluentTheme.colors.background.acrylic.default,
        fallbackColor = FluentTheme.colors.background.acrylic.defaultFallback,
        isDark = isDark,
        lightTintOpacity = 0f,
        lightLuminosityOpacity = 0.85f,
        darkTintOpacity = 0.15f,
        darkLuminosityOpacity = 0.96f,
    )

    /**
     * A [Material] which implements a translucent application background material.
     *
     * This material provides a subtle translucent effect, suitable for application backgrounds.
     * It adapts its appearance based on whether the app is in dark mode or light mode.
     *
     * @param isDark `true` if dark mode is enabled, `false` otherwise. Determines the colors
     *               and opacities used for the effect. Defaults to the current dark mode
     *               setting from [FluentTheme.colors.darkMode].
     */
    @Composable
    @ReadOnlyComposable
    fun mica(
        isDark: Boolean = FluentTheme.colors.darkMode,
    ): Material = micaMaterial(
        preset = Preset.Mica,
        containerColor = FluentTheme.colors.background.mica.base,
        fallbackColor = FluentTheme.colors.background.mica.baseFallback,
        isDark = isDark,
        lightTintOpacity = 0.5f,
        lightLuminosityOpacity = 1f,
        darkTintOpacity = 0.8f,
        darkLuminosityOpacity = 1f,
    )

    /**
     * A [Material] which implements a translucent application background material specifically designed for
     * tab experiences. It provides an alternative to [mica] with adjusted opacity for improved tab
     * separation and visibility. The dark mode uses no tint, while light mode retains a tint, ensuring
     * appropriate contrast and visual appeal across both themes.
     */
    @Composable
    @ReadOnlyComposable
    fun micaAlt(
        isDark: Boolean = FluentTheme.colors.darkMode,
    ): Material = micaMaterial(
        preset = Preset.MicaAlt,
        containerColor = FluentTheme.colors.background.mica.baseAlt,
        fallbackColor = FluentTheme.colors.background.mica.baseAltFallback,
        isDark = isDark,
        lightTintOpacity = 0.5f,
        lightLuminosityOpacity = 1f,
        darkTintOpacity = 0.0f,
        darkLuminosityOpacity = 1f,
    )

    /**
     * Creates a custom acrylic material with the specified properties.
     *
     * @param tint The base color for the acrylic effect.
     * @param fallback The fallback color to use if the acrylic effect is not supported. Defaults to `tint`.
     * @param backgroundColor Color behind the blur source. Defaults to an opaque `fallback`.
     * @param isDark Determines if the material should be rendered in dark mode. Defaults to `true` if the luminance of `tint` is less than 0.5, otherwise `false`.
     * @param lightTintOpacity The opacity of the tint color when in light mode. Defaults to `0.8f`.
     * @param lightLuminosityOpacity The opacity of the luminosity effect when in light mode. Defaults to `0.8f`.
     * @param darkTintOpacity The opacity of the tint color when in dark mode. Defaults to `lightTintOpacity`.
     * @param darkLuminosityOpacity The opacity of the luminosity effect when in dark mode. Defaults to `darkTintOpacity`.
     * @return A [Material] object representing the custom acrylic material.
     */
    fun customAcrylic(
        tint: Color,
        fallback: Color = tint,
        backgroundColor: Color = fallback.copy(alpha = 1f),
        isDark: Boolean = tint.luminance() < 0.5f,
        lightTintOpacity: Float = 0.8f,
        lightLuminosityOpacity: Float = 0.8f,
        darkTintOpacity: Float = lightTintOpacity,
        darkLuminosityOpacity: Float = darkTintOpacity,
    ): Material {
        return acrylicMaterial(
            containerColor = tint,
            fallbackColor = fallback,
            backgroundColor = backgroundColor,
            isDark = isDark,
            lightTintOpacity = lightTintOpacity,
            lightLuminosityOpacity = lightLuminosityOpacity,
            darkTintOpacity = darkTintOpacity,
            darkLuminosityOpacity = darkLuminosityOpacity,
        )
    }

    private fun acrylicMaterial(
        preset: Preset? = null,
        containerColor: Color,
        fallbackColor: Color = containerColor,
        // Seal gaps in sparse backdrop sources before blurring. A translucent fallback
        // (Thin Acrylic) would otherwise reveal the sharp source underneath the blur.
        backgroundColor: Color = fallbackColor.copy(alpha = 1f),
        isDark: Boolean,
        lightTintOpacity: Float,
        lightLuminosityOpacity: Float,
        darkTintOpacity: Float,
        darkLuminosityOpacity: Float,
    ): Material = material(
        preset = preset,
        containerColor = containerColor,
        fallbackColor = fallbackColor,
        backgroundColor = backgroundColor,
        isDark = isDark,
        lightTintOpacity = lightTintOpacity,
        lightLuminosityOpacity = lightLuminosityOpacity,
        darkTintOpacity = darkTintOpacity,
        darkLuminosityOpacity = darkLuminosityOpacity,
        blurRadius = acrylicBlurRadius,
    )

    @ReadOnlyComposable
    @Composable
    private fun micaMaterial(
        preset: Preset,
        containerColor: Color = FluentTheme.colors.background.mica.base,
        fallbackColor: Color = FluentTheme.colors.background.solid.base,
        isDark: Boolean = FluentTheme.colors.darkMode,
        lightTintOpacity: Float,
        lightLuminosityOpacity: Float,
        darkTintOpacity: Float,
        darkLuminosityOpacity: Float,
    ): Material = material(
        preset = preset,
        containerColor = containerColor,
        fallbackColor = fallbackColor,
        isDark = isDark,
        lightTintOpacity = lightTintOpacity,
        lightLuminosityOpacity = lightLuminosityOpacity,
        darkTintOpacity = darkTintOpacity,
        darkLuminosityOpacity = darkLuminosityOpacity,
        blurRadius = micaBlurRadius,
    )

    private fun material(
        preset: Preset?,
        containerColor: Color,
        isDark: Boolean,
        fallbackColor: Color = containerColor,
        backgroundColor: Color = fallbackColor,
        blurRadius: Dp,
        lightTintOpacity: Float,
        lightLuminosityOpacity: Float,
        darkTintOpacity: Float,
        darkLuminosityOpacity: Float,
    ): Material {
        preset?.get(containerColor, fallbackColor, isDark)?.let { return it }
        val tintOpacity = if (isDark) darkTintOpacity else lightTintOpacity
        val tintColor = containerColor.copy(alpha = containerColor.alpha * tintOpacity)
        // WinUI uses the tint directly when fully opaque, irrespective of luminosity.
        val opaque = tintColor.alpha == 1f
        val layers = MaterialLayers(
            blurRadius = if (opaque) 0.dp else blurRadius,
            background = backgroundColor,
            luminosity = containerColor.copy(alpha = if (isDark) darkLuminosityOpacity else lightLuminosityOpacity),
            tint = tintColor,
        )
        val noise = materialNoise
        fun styleWith(grain: MaterialNoise?): HazeBlurStyle {
            val effects = buildList {
                if (opaque) {
                    add(HazeColorEffect.tint(tintColor, BlendMode.SrcOver))
                } else {
                    add(HazeColorEffect.tint(layers.luminosity, BlendMode.Luminosity))
                    add(HazeColorEffect.tint(layers.tint, BlendMode.Color))
                }
                grain?.let { add(it.effect) }
            }
            return HazeBlurStyle {
                blurRadius(layers.blurRadius)
                noiseFactor(0f)
                backgroundColor(layers.background)
                colorEffects(effects)
                fallbackColorEffect(HazeColorEffect.tint(fallbackColor))
            }
        }
        val style = styleWith(noise)
        return Material(
            style = style,
            fallback = fallbackColor,
            tint = if (opaque) tintColor else Color.Unspecified,
            layers = layers,
            pendingStyle = if (noise == null && !opaque) {
                derivedStateOf { materialNoise?.let(::styleWith) ?: style }
            } else null
        ).also { if (noise != null) preset?.store(containerColor, isDark, it) }
    }

    private fun Color(color: Int, alpha: Float): Color {
        return Color(color).copy(alpha = alpha)
    }
}

internal expect fun supportMaterial(): Boolean
