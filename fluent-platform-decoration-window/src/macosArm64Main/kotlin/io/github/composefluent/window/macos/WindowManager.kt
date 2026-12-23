package io.github.composefluent.window.macos

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.AppKit.NSEvent
import platform.AppKit.NSLayoutConstraint
import platform.AppKit.NSTextField
import platform.AppKit.NSView
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowBelow
import platform.AppKit.NSWindowCloseButton
import platform.AppKit.NSWindowDidExitFullScreenNotification
import platform.AppKit.NSWindowMiniaturizeButton
import platform.AppKit.NSWindowStyleMaskFullScreen
import platform.AppKit.NSWindowStyleMaskFullSizeContentView
import platform.AppKit.NSWindowTitleHidden
import platform.AppKit.NSWindowWillEnterFullScreenNotification
import platform.AppKit.NSWindowWillExitFullScreenNotification
import platform.AppKit.NSWindowZoomButton
import platform.AppKit.bottomAnchor
import platform.AppKit.centerXAnchor
import platform.AppKit.centerYAnchor
import platform.AppKit.heightAnchor
import platform.AppKit.leftAnchor
import platform.AppKit.rightAnchor
import platform.AppKit.topAnchor
import platform.AppKit.translatesAutoresizingMaskIntoConstraints
import platform.AppKit.widthAnchor
import platform.CoreGraphics.CGFloat
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSRect
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
private class WindowDragView(framerRect: CValue<NSRect> = CGRectZero.readValue()) : NSView(framerRect) {

    override fun mouseDown(event: NSEvent) {
        window?.performWindowDragWithEvent(event)
        super.mouseDown(event)
    }

    override fun mouseUp(event: NSEvent) {
        if (event.clickCount == 2.toLong()) { // clickCount is NSInteger (Long)
            window?.performZoom(null) // nil becomes null
        }
        super.mouseUp(event)
    }
}

// Fork from https://github.com/JetBrains/skiko/blob/master/skiko/src/awtMain/objectiveC/macos/Drawlayer.mm
internal class WindowManager(
    private val window: NSWindow
) {

    private var headerConstraints = emptyList<NSLayoutConstraint>()
    private var originalAutoresizing = emptyMap<NSView, Boolean>()
    private var dragView: WindowDragView? = null
    private var _customHeaderHeight: CGFloat = 0.0

    @OptIn(ExperimentalForeignApi::class)
    fun buttonsOnRight(): Boolean {
        val close = window.standardWindowButton(NSWindowCloseButton) ?: return false
        val zoom = window.standardWindowButton(NSWindowZoomButton) ?: return false
        return close.frame.useContents { origin.x } > zoom.frame.useContents { origin.x }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun setUpCustomHeader(buttonsOnRight: Boolean) {
        resetHeader()
        val themeFrame = window.contentView?.superview ?: return
        val closeButton = window.standardWindowButton(NSWindowCloseButton) ?: return
        // AppKit may insert a background before the titlebar. Follow the buttons instead of indices.
        val titlebar = closeButton.superview ?: return
        val container = titlebar.superview ?: return
        if (container.superview != themeFrame) return

        val dragger = WindowDragView()
        titlebar.addSubview(dragger, positioned = NSWindowBelow, relativeTo = closeButton)
        dragView = dragger
        val buttons = listOfNotNull(
            closeButton,
            window.standardWindowButton(NSWindowMiniaturizeButton),
            window.standardWindowButton(NSWindowZoomButton)
        )
        val title = titlebar.subviews.filterIsInstance<NSTextField>().firstOrNull()
        val overlays = container.subviews.filterIsInstance<NSView>().filter { it != titlebar }
        val alignedViews = overlays + container + dragger
        val managedViews = alignedViews + titlebar + buttons + listOfNotNull(title)
        originalAutoresizing = managedViews.associateWith { it.translatesAutoresizingMaskIntoConstraints }
        managedViews.forEach { it.translatesAutoresizingMaskIntoConstraints = false }

        val newConstraints = mutableListOf<NSLayoutConstraint>()
        newConstraints.addAll(
            listOf(
                titlebar.leftAnchor.constraintEqualToAnchor(themeFrame.leftAnchor),
                titlebar.widthAnchor.constraintEqualToAnchor(themeFrame.widthAnchor),
                titlebar.topAnchor.constraintEqualToAnchor(themeFrame.topAnchor),
                titlebar.heightAnchor.constraintEqualToConstant(_customHeaderHeight) // This is the important one
            )
        )

        for (view in alignedViews) {
            newConstraints.addAll(
                listOf(
                    view.leftAnchor.constraintEqualToAnchor(titlebar.leftAnchor),
                    view.rightAnchor.constraintEqualToAnchor(titlebar.rightAnchor),
                    view.topAnchor.constraintEqualToAnchor(titlebar.topAnchor),
                    view.bottomAnchor.constraintEqualToAnchor(titlebar.bottomAnchor)
                )
            )
        }

        // In some scenarios, we still have an `NSTextField` inside the `NSTitlebar` containing the window title, even
        // though we called `setTitleVisibility` with `NSWindowTitleHidden`. We need to make it zero size because otherwise,
        // it would swallow click events.
        if (title != null) {
            newConstraints.addAll(
                listOf(
                    title.heightAnchor.constraintEqualToConstant(0.0),
                    title.widthAnchor.constraintEqualToConstant(0.0)
                )
            )
        }

        val horizontalButtonOffset: CGFloat = 20.0
        buttons.forEachIndexed { i, button ->
            newConstraints.addAll(
                listOf(
                    button.centerYAnchor.constraintEqualToAnchor(titlebar.centerYAnchor),
                    button.centerXAnchor.constraintEqualToAnchor(
                        if (buttonsOnRight) titlebar.rightAnchor else titlebar.leftAnchor,
                        constant = (_customHeaderHeight / 2.0 + i * horizontalButtonOffset) *
                            (if (buttonsOnRight) -1.0 else 1.0)
                    )
                )
            )
        }
        headerConstraints = newConstraints
        NSLayoutConstraint.activateConstraints(headerConstraints)
    }

    private fun resetHeader() {
        // Only undo constraints installed by this manager, leaving AppKit's constraints intact.
        NSLayoutConstraint.deactivateConstraints(headerConstraints)
        headerConstraints = emptyList()
        originalAutoresizing.forEach { (view, original) ->
            view.translatesAutoresizingMaskIntoConstraints = original
        }
        originalAutoresizing = emptyMap()
        dragView?.removeFromSuperview()
        dragView = null
    }

    private fun setWindowControlsHidden(hidden: Boolean) {
        this.window.standardWindowButton(NSWindowCloseButton)?.superview?.setHidden(hidden)
    }

    @OptIn(ExperimentalForeignApi::class)
    fun disableTitlebar(customHeaderHeight: CGFloat, buttonsOnRight: Boolean): () -> Unit {
        var disposed = false
        _customHeaderHeight = customHeaderHeight
        dispatch_async(dispatch_get_main_queue()) {
            if (disposed) return@dispatch_async
            val window = this.window
            window.setStyleMask(window.styleMask() or NSWindowStyleMaskFullSizeContentView)
            window.setTitlebarAppearsTransparent(true)
            window.setTitleVisibility(NSWindowTitleHidden)
            window.contentView?.apply {
                layer?.setBounds(bounds())
                setNeedsDisplay(true)
            }
            if (!isFullScreen()) {
                setUpCustomHeader(buttonsOnRight)
            }
        }

        val defaultCenter = NSNotificationCenter.defaultCenter()
        val mainQueue = NSOperationQueue.mainQueue()


        val willEnter = defaultCenter.addObserverForName(
            NSWindowWillEnterFullScreenNotification,
            `object` = window, // 'object' is a reserved word, use backticks
            queue = mainQueue
        ) {
            resetHeader()
        }
        val willExit = defaultCenter.addObserverForName(
            NSWindowWillExitFullScreenNotification,
            `object` = window,
            queue = mainQueue
        ) {
            setWindowControlsHidden(true)
        }
        val didExit = defaultCenter.addObserverForName(
            NSWindowDidExitFullScreenNotification,
            `object` = window,
            queue = mainQueue
        ) {
            setUpCustomHeader(buttonsOnRight)
            setWindowControlsHidden(false)
        }
        return {
            disposed = true
            defaultCenter.removeObserver(willEnter)
            defaultCenter.removeObserver(willExit)
            defaultCenter.removeObserver(didExit)
            resetHeader()
            setWindowControlsHidden(false)
        }
    }

    fun isFullScreen(): Boolean {
        val window = this.window
        val masks = window.styleMask()
        return (masks and NSWindowStyleMaskFullScreen) != 0uL
    }
}
