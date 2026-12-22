import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeContent
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.gallery.App
import io.github.composefluent.gallery.GalleryTheme
import io.github.composefluent.shades.rememberSystemShades
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.UIKit.UIViewController

@OptIn(ExperimentalFluentApi::class, ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController = ComposeUIViewController {
    val host = LocalUIViewController.current.view
    val changes = remember(host) {
        callbackFlow<Unit> {
            val observer = TintObserverView { trySend(Unit) }
            host.addSubview(observer)
            awaitClose { observer.removeFromSuperview() }
        }
    }
    GalleryTheme(shades = rememberSystemShades(changes)) {
        App(windowInset = WindowInsets.safeContent, collapseWindowInset = WindowInsets.safeContent)
    }
}

// Inherit the Compose host's tint without changing its view hierarchy's layout.
@OptIn(ExperimentalForeignApi::class)
private class TintObserverView(private val onChange: () -> Unit) : UIView(frame = CGRectZero.readValue()) {
    override fun tintColorDidChange() {
        super.tintColorDidChange()
        onChange()
    }
}
