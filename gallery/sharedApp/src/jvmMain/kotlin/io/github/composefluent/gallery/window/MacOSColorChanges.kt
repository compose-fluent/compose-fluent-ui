package io.github.composefluent.gallery.window

import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.mac.CoreFoundation.CFStringRef
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

internal fun macOSColorChanges() = callbackFlow<Unit> {
    val notifications = Native.load("CoreFoundation", ColorNotifications::class.java)
    val center = notifications.CFNotificationCenterGetLocalCenter()
    val name = CFStringRef.createCFString("NSSystemColorsDidChangeNotification")
    val callback = ColorCallback { _, _, _, _, _ -> trySend(Unit) }
    notifications.CFNotificationCenterAddObserver(
        center, CallbackReference.getFunctionPointer(callback), callback, name, null, DELIVERY_IMMEDIATE
    )
    awaitClose {
        notifications.CFNotificationCenterRemoveObserver(
            center, CallbackReference.getFunctionPointer(callback), name, null
        )
        name.release()
    }
}

private const val DELIVERY_IMMEDIATE = 4L

private fun interface ColorCallback : Callback {
    fun invoke(center: Pointer, observer: Pointer, name: Pointer, sender: Pointer?, userInfo: Pointer?)
}

private interface ColorNotifications : Library {
    fun CFNotificationCenterGetLocalCenter(): Pointer
    fun CFNotificationCenterAddObserver(
        center: Pointer, observer: Pointer, callback: ColorCallback, name: CFStringRef,
        sender: Pointer?, suspensionBehavior: Long
    )
    fun CFNotificationCenterRemoveObserver(center: Pointer, observer: Pointer, name: CFStringRef, sender: Pointer?)
}
