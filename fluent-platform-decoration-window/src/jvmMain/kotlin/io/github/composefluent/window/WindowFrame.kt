package io.github.composefluent.window

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.FontLoadResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.delay
import org.jetbrains.skiko.disableTitleBar
import org.jetbrains.skiko.hostOs
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.FileAlreadyExistsException
import java.security.MessageDigest
import java.util.HexFormat

internal object NativeWindow {
    val loaded = runCatching {
        val os = if (hostOs.isWindows) "windows" else "macos"
        val arch = when (System.getProperty("os.arch")) {
            "amd64", "x86_64" -> "x86_64"
            "arm64", "aarch64" -> "aarch64"
            else -> error("Unsupported CPU")
        }
        val name = System.mapLibraryName("fluent-window")
        val bundled = Path.of(System.getProperty("java.home"), "bin", name)
        val file = if (Files.isRegularFile(bundled)) bundled else {
            val bytes = requireNotNull(javaClass.getResourceAsStream("/io/github/composefluent/window/$os-$arch/$name"))
                .use { it.readBytes() }
            // Windows locks loaded DLLs, so use a stable, versioned path across runs.
            val hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
            val home = System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home")
            val directory = Files.createDirectories(Path.of(home, ".compose-fluent", "window", hash))
            val target = directory.resolve(name)
            if (!Files.isRegularFile(target)) {
                val temp = Files.createTempFile(directory, "extract", ".tmp")
                try {
                    Files.write(temp, bytes)
                    Files.move(temp, target)
                } catch (_: FileAlreadyExistsException) {
                    // Another process finished extracting the same binary.
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
            target
        }
        System.load(file.toAbsolutePath().toString())
    }.onFailure { System.err.println("Window decoration unavailable: $it") }.isSuccess

    external fun install(handle: Long, callbacks: WindowCallbacks): Boolean
    external fun setFullScreen(handle: Long, enabled: Boolean)
    external fun uninstall(handle: Long)
    external fun frameAccent(): Int
    external fun colorRevision(): Int
}

internal class WindowCallbacks(
    private val owner: LayoutHitTestOwner,
    private val onColorsChanged: () -> Unit
) {
    var maximizeInteraction by mutableIntStateOf(0)
        private set

    fun maximizeState(state: Int) {
        maximizeInteraction = state
    }

    @Volatile var caption = Rect.Zero
    @Volatile var maximize = Rect.Zero
    @Volatile var controls = Rect.Zero
    @Volatile var captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto }
    val regions = CaptionRegions()

    // Called by the AWT native window procedure. Never wait for the EDT here.
    fun colorsChanged() = onColorsChanged()

    fun hitTest(x: Int, y: Int): Int {
        val point = Offset(x.toFloat(), y.toFloat())
        if (point !in caption) return HTCLIENT
        if (point in maximize) return HTMAXBUTTON
        if (point in controls) return HTCLIENT
        return when (regions.at(point) ?: captionHitTest(point)) {
            CaptionHitTest.Drag -> HTCAPTION
            CaptionHitTest.Client -> HTCLIENT
            CaptionHitTest.Auto -> if (owner.hitTest(point.x, point.y)) HTCLIENT else HTCAPTION
        }
    }

    private companion object {
        const val HTCLIENT = 1
        const val HTCAPTION = 2
        const val HTMAXBUTTON = 9
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
internal fun rememberCaptionFont(): FontFamily? {
    val resolver = LocalFontFamilyResolver.current
    return remember(resolver) {
        sequenceOf("Segoe Fluent Icons", "Segoe MDL2 Assets").firstNotNullOfOrNull { name ->
            val family = FontFamily(name)
            runCatching {
                val result = resolver.resolve(family).value as FontLoadResult
                family.takeIf { result.typeface?.familyName == name }
            }.getOrNull()
        }
    }
}

/**
 * Overlay a desktop title bar. The two insets reserve the bar and its system buttons respectively.
 * In Windows fullscreen, [isFullScreen] hides the bar until the pointer reaches the top pixel.
 * [onExitFullScreenClick] replaces maximize in the overlay. Both insets follow the slide.
 * [leading] supplies application content before the icon and title.
 * On Windows, [captionHitTest] receives window-relative pixels on the native window thread.
 * Keep it fast and non-blocking. Explicit [Modifier.captionHitTest] regions take precedence.
 */
@Composable
fun FrameWindowScope.WindowFrame(
    onCloseRequest: () -> Unit,
    state: WindowState,
    icon: Painter? = null,
    title: String = "",
    leading: (@Composable () -> Unit)? = null,
    captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto },
    captionBarHeight: Dp = 48.dp,
    foreground: Color = if (isSystemInDarkTheme()) Color.White else Color(0xE4000000),
    onSystemColorsChanged: () -> Unit = {},
    isFullScreen: Boolean = state.placement == WindowPlacement.Fullscreen,
    onExitFullScreenClick: () -> Unit = { state.placement = WindowPlacement.Floating },
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val colorsChanged by rememberUpdatedState(onSystemColorsChanged)
    if (hostOs.isMacOS) {
        DisposableEffect(window) {
            val pane = window.rootPane
            val properties = mapOf("apple.awt.fullWindowContent" to true,
                "apple.awt.transparentTitleBar" to true, "apple.awt.windowTitleVisible" to false)
            val previous = properties.keys.associateWith { pane.getClientProperty(it) }
            properties.forEach { (key, value) -> pane.putClientProperty(key, value) }
            onDispose { previous.forEach { (key, value) -> pane.putClientProperty(key, value) } }
        }
        LaunchedEffect(window, captionBarHeight) {
            // Skiko's JNI header layout can abort on macOS 26 with non-JBR JDKs.
            val major = System.getProperty("os.version").substringBefore('.').toIntOrNull()
            if (System.getProperty("java.vendor") == "JetBrains s.r.o." || (major != null && major < 26)) {
                window.findSkiaLayer()?.disableTitleBar(captionBarHeight.value)
            }
        }
        LaunchedEffect(window) {
            if (NativeWindow.loaded) {
                var revision = NativeWindow.colorRevision()
                while (true) {
                    delay(350)
                    val next = NativeWindow.colorRevision()
                    if (revision != next) colorsChanged()
                    revision = next
                }
            }
        }
        MacTitleBarFrame(isFullScreen, leading, title, icon, captionBarHeight, foreground, content)
        return
    }
    if (!hostOs.isWindows || !NativeWindow.loaded) {
        content(WindowInsets(0), WindowInsets(0))
        return
    }
    val owner = rememberLayoutHitTestOwner()
    var accent by remember(window) { mutableIntStateOf(NativeWindow.frameAccent()) }
    val callbacks = remember(window, owner) {
        WindowCallbacks(owner) {
            accent = NativeWindow.frameAccent()
            colorsChanged()
        }
    }
    SideEffect { callbacks.captionHitTest = captionHitTest }
    val style = CaptionStyle(
        foreground, rememberCaptionFont(), LocalWindowInfo.current.isWindowFocused,
        if (accent == 0) Color.Unspecified else Color(accent)
    )
    var installed by remember(callbacks) { mutableStateOf(false) }
    val handle = window.windowHandle
    DisposableEffect(callbacks, handle) {
        val attached = handle != 0L && NativeWindow.install(handle, callbacks)
        installed = attached
        onDispose { if (attached) NativeWindow.uninstall(handle) }
    }
    LaunchedEffect(installed, handle, isFullScreen) {
        if (installed) {
            callbacks.maximize = Rect.Zero
            callbacks.maximizeState(0)
            NativeWindow.setFullScreen(handle, isFullScreen)
        }
    }
    val maximized = state.placement == WindowPlacement.Maximized
    val overlay = remember(window, isFullScreen) { FullScreenCaption() }
    val observeEdge = if (isFullScreen) {
        LaunchedEffect(style.active) { if (!style.active) overlay.hide() }
        Modifier.fillMaxSize().observeCaptionEdge(overlay, captionBarHeight)
    } else Modifier
    CompositionLocalProvider(LocalCaptionRegions provides callbacks.regions) {
        Box(observeEdge) {
            val progress = when {
                isFullScreen -> animateFloatAsState(if (overlay.visible) 1f else 0f, tween(160)).value
                installed -> 1f
                else -> 0f
            }
            val geometry = CaptionGeometry(LocalDensity.current, captionBarHeight, progress)
            content(geometry.windowInsets, geometry.buttonInsets)
            if (geometry.visibleHeight == 0) return@Box
            val barModifier = if (isFullScreen) {
                Modifier.offset { IntOffset(0, geometry.offset) }
            } else {
                Modifier.onGloballyPositioned { callbacks.caption = it.boundsInWindow() }
            }
            TitleBar(captionBarHeight, title, icon, style, leading, barModifier) {
                Row(Modifier.align(Alignment.Top).onGloballyPositioned {
                    callbacks.controls = it.boundsInWindow()
                }) {
                    CaptionButton(Action.Minimize, style) { state.isMinimized = true }
                    if (isFullScreen) {
                        CaptionButton(Action.ExitFullScreen, style, onClick = onExitFullScreenClick)
                    } else {
                        CaptionButton(if (maximized) Action.Restore else Action.Maximize, style,
                            enabled = window.isResizable, nativeState = callbacks.maximizeInteraction,
                            modifier = Modifier.onGloballyPositioned {
                                callbacks.maximize = if (window.isResizable) it.boundsInWindow() else Rect.Zero
                            }) {
                            state.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                        }
                    }
                    CaptionButton(Action.Close, style, onClick = onCloseRequest)
                }
            }
        }
    }
}
