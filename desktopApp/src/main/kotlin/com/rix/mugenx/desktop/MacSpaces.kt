package com.rix.mugenx.desktop

import com.rix.mugenx.core.common.AppLog
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer

/**
 * macOS: makes the floating panels of the app (the picture-in-picture one) behave like the
 * system's: on every Space, also over apps in full screen, shown while other apps are used, and
 * clicked without activating the app (which would jump to the Space of the main window). AWT has
 * no API for it, so it is set on the NSPanel through the Objective-C runtime, on the AppKit main
 * thread as AppKit requires. The window must be of type UTILITY, which is what makes it a panel.
 */
internal fun floatOverOtherApps() {
    runCatching { allowCursorInBackground() }.onFailure { AppLog.w(TAG, "cursor stays an arrow over the panel", it) }
    runCatching {
        val system = NativeLibrary.getInstance("System")
        system.getFunction("dispatch_async_f").invokeVoid(
            arrayOf(system.getGlobalVariableAddress("_dispatch_main_q"), null, setUpPanels),
        )
    }.onFailure { AppLog.w(TAG, "panel not set up", it) }
}

private fun allowCursorInBackground() {
    val graphics = NativeLibrary.getInstance("CoreGraphics")
    val foundation = NativeLibrary.getInstance("CoreFoundation")
    val connection = graphics.getFunction("_CGSDefaultConnection").invokeInt(emptyArray())
    val key = foundation.getFunction("CFStringCreateWithCString")
        .invokePointer(arrayOf<Any?>(null, "SetsCursorInBackground", UTF8))
    val enabled = foundation.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0)
    graphics.getFunction("CGSSetConnectionProperty").invokeInt(arrayOf(connection, connection, key, enabled))
    foundation.getFunction("CFRelease").invokeVoid(arrayOf(key))
}

private fun interface MainThreadWork : Callback {
    fun invoke(context: Pointer?)
}

private val setUpPanels = MainThreadWork {
    runCatching {
        forEachFloatingWindow { window, send ->
            val className = objc.getFunction("object_getClassName").invokeString(arrayOf(window), false)
            if (className != PANEL_CLASS) return@forEachFloatingWindow
            val mask = send.invokeLong(arrayOf(window, selector("styleMask")))
            send.invokeVoid(arrayOf(window, selector("setStyleMask:"), mask or NON_ACTIVATING))
            val preventsActivation = selector("_setPreventsActivation:")
            if (send.invokeInt(arrayOf(window, selector("respondsToSelector:"), preventsActivation)) and 0xFF != 0) {
                send.invokeVoid(arrayOf(window, preventsActivation, YES))
            }
            send.invokeVoid(arrayOf(window, selector("setHidesOnDeactivate:"), NO))
            send.invokeVoid(arrayOf(window, selector("setCollectionBehavior:"), ALL_SPACES or OVER_FULL_SCREEN))
        }
    }.onFailure { AppLog.w(TAG, "panel not set up", it) }
}

internal fun forEachFloatingWindow(action: (window: Pointer, send: Function) -> Unit) {
    val send = objc.getFunction("objc_msgSend")
    val application = send.invokePointer(
        arrayOf(objc.getFunction("objc_getClass").invokePointer(arrayOf("NSApplication")), selector("sharedApplication")),
    )
    val windows = send.invokePointer(arrayOf(application, selector("windows")))
    val count = send.invokeLong(arrayOf(windows, selector("count")))
    for (index in 0 until count) {
        val window = send.invokePointer(arrayOf(windows, selector("objectAtIndex:"), index))
        if (send.invokeLong(arrayOf(window, selector("level"))) == FLOATING_LEVEL) action(window, send)
    }
}

internal fun selector(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf(name))

private val objc by lazy { NativeLibrary.getInstance("objc") }

private const val TAG = "MacSpaces"
private const val FLOATING_LEVEL = 3L
private const val ALL_SPACES = 1L
private const val OVER_FULL_SCREEN = 256L
private const val NON_ACTIVATING = 128L
private const val PANEL_CLASS = "AWTWindow_Panel"
private const val YES: Byte = 1
private const val NO: Byte = 0
private const val UTF8 = 0x08000100
