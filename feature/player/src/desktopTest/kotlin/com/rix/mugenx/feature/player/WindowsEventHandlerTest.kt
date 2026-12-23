package com.rix.mugenx.feature.player

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The COM object made for the events, called as Windows does: through its native vtable. */
class WindowsEventHandlerTest {
    private val id = UUID.fromString("0557e996-7b23-5bae-aa81-ea0d671143a4")

    private fun Pointer.function(slot: Long) = Function.getFunction(getPointer(0).getPointer(slot * Native.POINTER_SIZE))

    @Test
    fun guidsHaveTheLayoutOfWindows() {
        val bytes = WindowsRuntime.guid(UUID.fromString("00112233-4455-6677-8899-aabbccddeeff")).getByteArray(0, 16)
        val expected = listOf(0x33, 0x22, 0x11, 0x00, 0x55, 0x44, 0x77, 0x66, 0x88, 0x99, 0xaa, 0xbb, 0xcc, 0xdd, 0xee, 0xff)
        assertContentEquals(expected.map { it.toByte() }.toByteArray(), bytes)
    }

    @Test
    fun itAnswersOnlyForItsInterfaces() {
        val handler = WindowsEventHandler(id) {}
        listOf(id, WindowsEventHandler.UNKNOWN, WindowsEventHandler.AGILE).forEach {
            assertEquals(handler.pointer, assertNotNull(handler.pointer.queryInterface(it)))
        }
        assertNull(handler.pointer.queryInterface(UUID.randomUUID()))
        val result = PointerByReference(Memory(8))
        val unknown = WindowsRuntime.guid(UUID.randomUUID())
        assertEquals(WindowsEventHandler.NO_INTERFACE, handler.pointer.function(0).invokeInt(arrayOf(handler.pointer, unknown, result)))
        assertNull(result.value)
    }

    @Test
    fun theEventArrivesWithItsArgumentsAndNeverThrows() {
        val args = Memory(8)
        val received = mutableListOf<Pointer>()
        val handler = WindowsEventHandler(id) {
            received += it
            error("must not reach the native caller")
        }
        assertEquals(0, handler.pointer.function(3).invokeInt(arrayOf(handler.pointer, null, args)))
        assertEquals<List<Pointer>>(listOf(args), received)
    }
}
