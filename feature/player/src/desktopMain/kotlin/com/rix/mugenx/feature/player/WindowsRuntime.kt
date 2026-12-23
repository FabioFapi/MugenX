package com.rix.mugenx.feature.player

import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** The few calls of the Windows Runtime the app needs; COM objects are called by vtable slot. */
internal object WindowsRuntime {
    private val combase by lazy { NativeLibrary.getInstance("combase") }

    fun initialize() {
        combase.getFunction("RoInitialize").invokeInt(arrayOf(MULTITHREADED))
    }

    fun activationFactory(className: String, id: UUID): Pointer = withString(className) { name ->
        val factory = PointerByReference()
        check(combase.getFunction("RoGetActivationFactory").invokeInt(arrayOf(name, guid(id), factory)), className)
        factory.value
    }

    fun activate(className: String): Pointer = withString(className) { name ->
        val instance = PointerByReference()
        check(combase.getFunction("RoActivateInstance").invokeInt(arrayOf(name, instance)), className)
        instance.value
    }

    fun <T> withString(text: String, block: (Pointer?) -> T): T {
        val string = PointerByReference()
        check(combase.getFunction("WindowsCreateString").invokeInt(arrayOf(WString(text), text.length, string)), "string")
        return try {
            block(string.value)
        } finally {
            combase.getFunction("WindowsDeleteString").invokeInt(arrayOf(string.value))
        }
    }

    fun guid(id: UUID): Memory = Memory(GUID_SIZE).apply {
        val high = id.mostSignificantBits
        setInt(0, (high ushr 32).toInt())
        setShort(4, (high ushr 16).toShort())
        setShort(6, high.toShort())
        write(8, ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(id.leastSignificantBits).array(), 0, 8)
    }

    fun check(result: Int, what: String) = check(result >= 0) { "$what: HRESULT 0x${result.toUInt().toString(16)}" }

    const val GUID_SIZE = 16L
    private const val MULTITHREADED = 1
}

private fun Pointer.slot(index: Int): Function =
    Function.getFunction(getPointer(0).getPointer(index.toLong() * Native.POINTER_SIZE))

internal fun Pointer.call(index: Int, vararg args: Any?) =
    WindowsRuntime.check(slot(index).invokeInt(arrayOf<Any?>(this, *args)), "method $index")

internal fun Pointer.callForObject(index: Int, vararg args: Any?): Pointer {
    val result = PointerByReference()
    call(index, *args, result)
    return result.value
}

internal fun Pointer.queryInterface(id: UUID): Pointer? {
    val result = PointerByReference()
    val status = slot(QUERY_INTERFACE).invokeInt(arrayOf<Any?>(this, WindowsRuntime.guid(id), result))
    return if (status >= 0) result.value else null
}

internal fun Pointer.release() {
    slot(RELEASE).invokeInt(arrayOf<Any?>(this))
}

internal inline fun <T> Pointer.use(block: (Pointer) -> T): T = try {
    block(this)
} finally {
    release()
}

internal class WindowsEventHandler(id: UUID, private val onEvent: (args: Pointer) -> Unit) {
    private fun interface QueryInterface : Callback {
        fun invoke(self: Pointer?, id: Pointer?, result: Pointer?): Int
    }

    private fun interface CountReferences : Callback {
        fun invoke(self: Pointer?): Int
    }

    private fun interface Invoke : Callback {
        fun invoke(self: Pointer?, sender: Pointer?, args: Pointer?): Int
    }

    private val interfaces = listOf(UNKNOWN, AGILE, id).map { bytesOf(WindowsRuntime.guid(it)) }

    private val queryInterface = QueryInterface { self, wanted, result ->
        if (wanted == null || result == null) return@QueryInterface INVALID_POINTER
        val known = interfaces.any { it.contentEquals(bytesOf(wanted)) }
        result.setPointer(0, if (known) self else null)
        if (known) OK else NO_INTERFACE
    }

    private val countReferences = CountReferences { 1 }

    private val invoke = Invoke { _, _, args ->
        runCatching { args?.let(onEvent) }
        OK
    }

    private val callbacks = listOf<Callback>(queryInterface, countReferences, countReferences, invoke)

    private val table = Memory(callbacks.size.toLong() * Native.POINTER_SIZE).apply {
        callbacks.forEachIndexed { index, callback ->
            setPointer(index.toLong() * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(callback))
        }
    }

    val pointer: Pointer = Memory(Native.POINTER_SIZE.toLong()).apply { setPointer(0, table) }

    private fun bytesOf(id: Pointer) = id.getByteArray(0, WindowsRuntime.GUID_SIZE.toInt())

    companion object {
        val UNKNOWN: UUID = UUID.fromString("00000000-0000-0000-c000-000000000046")

        val AGILE: UUID = UUID.fromString("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90")
        const val OK = 0
        const val NO_INTERFACE = 0x80004002.toInt()
        const val INVALID_POINTER = 0x80004003.toInt()
    }
}

private const val QUERY_INTERFACE = 0
private const val RELEASE = 2
