package com.rix.mugenx.core.player

import com.rix.mugenx.core.common.AppLog
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.io.File

/**
 * The part of libmpv's C API (client.h and render.h) the desktop player uses, through JNA.
 * Structs are read at their offsets ([MpvEvent]) instead of being mapped as JNA Structures, and
 * strings are UTF-8 both ways.
 */
@Suppress("FunctionName")
internal interface LibMpv : Library {
    fun mpv_client_api_version(): NativeLong
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_observe_property(ctx: Pointer, replyUserdata: Long, name: String, format: Int): Int
    fun mpv_request_log_messages(ctx: Pointer, minLevel: String): Int
    fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer
    fun mpv_wakeup(ctx: Pointer)
    fun mpv_free(data: Pointer)
    fun mpv_error_string(error: Int): String

    fun mpv_render_context_create(result: PointerByReference, mpv: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(ctx: Pointer, callback: UpdateCallback?, data: Pointer?)
    fun mpv_render_context_update(ctx: Pointer): Long
    fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_free(ctx: Pointer)

    fun interface UpdateCallback : Callback {
        fun invoke(data: Pointer?)
    }

    companion object {
        const val FORMAT_NONE = 0
        const val FORMAT_STRING = 1
        const val FORMAT_FLAG = 3
        const val FORMAT_INT64 = 4
        const val FORMAT_DOUBLE = 5

        const val EVENT_NONE = 0
        const val EVENT_SHUTDOWN = 1
        const val EVENT_LOG_MESSAGE = 2
        const val EVENT_START_FILE = 6
        const val EVENT_END_FILE = 7
        const val EVENT_FILE_LOADED = 8
        const val EVENT_PLAYBACK_RESTART = 21
        const val EVENT_PROPERTY_CHANGE = 22

        const val END_FILE_EOF = 0
        const val END_FILE_STOP = 2
        const val END_FILE_QUIT = 3
        const val END_FILE_ERROR = 4

        const val RENDER_PARAM_INVALID = 0
        const val RENDER_PARAM_API_TYPE = 1
        const val RENDER_PARAM_SW_SIZE = 17
        const val RENDER_PARAM_SW_FORMAT = 18
        const val RENDER_PARAM_SW_STRIDE = 19
        const val RENDER_PARAM_SW_POINTER = 20
        const val RENDER_UPDATE_FRAME = 1L

        private const val TAG = "LibMpv"

        private val LIBRARY_NAMES = listOf("mpv", "mpv-2", "libmpv-2", "mpv.2")

        fun load(bundledDir: File?): LibMpv? {
            bundledDir?.let { dir -> LIBRARY_NAMES.forEach { NativeLibrary.addSearchPath(it, dir.absolutePath) } }
            val options = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
            for (name in LIBRARY_NAMES) {
                val lib = runCatching { Native.load(name, LibMpv::class.java, options) }.getOrNull() ?: continue
                val version = runCatching { lib.mpv_client_api_version().toLong() }.getOrDefault(0L)
                if (version shr 16 < 2) {
                    AppLog.w(TAG, "libmpv '$name' too old (client API ${version shr 16}.${version and 0xFFFF})")
                    continue
                }
                AppLog.d(TAG, "libmpv '$name' loaded (client API ${version shr 16}.${version and 0xFFFF})${bundledDir?.let { " from $it" }.orEmpty()}")
                return lib
            }
            return null
        }
    }
}

private interface CLibrary : Library {
    fun setlocale(category: Int, locale: String?): String?
}

internal fun useCNumericLocale() {
    val os = System.getProperty("os.name").orEmpty()
    if (os.startsWith("Windows", ignoreCase = true)) return
    val lcNumeric = if (os.startsWith("Mac", ignoreCase = true)) LC_NUMERIC_MACOS else LC_NUMERIC_GLIBC
    runCatching { Native.load("c", CLibrary::class.java).setlocale(lcNumeric, "C") }
        .onFailure { AppLog.w("LibMpv", "cannot set LC_NUMERIC=C", it) }
}

private const val LC_NUMERIC_GLIBC = 1
private const val LC_NUMERIC_MACOS = 4

internal class MpvEvent(private val p: Pointer) {
    val id: Int get() = p.getInt(0)
    val error: Int get() = p.getInt(4)
    val replyUserdata: Long get() = p.getLong(8)
    val data: Pointer? get() = p.getPointer(16)

    val propertyName: String? get() = data?.getPointer(0)?.getString(0, "UTF-8")
    val propertyFormat: Int get() = data?.getInt(Native.POINTER_SIZE.toLong()) ?: LibMpv.FORMAT_NONE
    private val propertyData: Pointer? get() = data?.getPointer(2L * Native.POINTER_SIZE)

    val propertyDouble: Double?
        get() = propertyData?.takeIf { propertyFormat == LibMpv.FORMAT_DOUBLE }?.getDouble(0)
    val propertyLong: Long?
        get() = propertyData?.takeIf { propertyFormat == LibMpv.FORMAT_INT64 }?.getLong(0)
    val propertyFlag: Boolean?
        get() = propertyData?.takeIf { propertyFormat == LibMpv.FORMAT_FLAG }?.getInt(0)?.let { it != 0 }
    val propertyString: String?
        get() = propertyData?.takeIf { propertyFormat == LibMpv.FORMAT_STRING }?.getPointer(0)?.getString(0, "UTF-8")

    val endReason: Int get() = data?.getInt(0) ?: -1
    val endError: Int get() = data?.getInt(4) ?: 0

    val startEntryId: Long get() = data?.getLong(0) ?: -1
    val endEntryId: Long get() = data?.getLong(8) ?: -1

    val logPrefix: String? get() = data?.getPointer(0)?.getString(0, "UTF-8")
    val logLevel: String? get() = data?.getPointer(Native.POINTER_SIZE.toLong())?.getString(0, "UTF-8")
    val logText: String? get() = data?.getPointer(2L * Native.POINTER_SIZE)?.getString(0, "UTF-8")
}

internal fun renderParams(vararg params: Pair<Int, Pointer?>): Memory {
    val entry = 2L * Native.POINTER_SIZE
    val memory = Memory(entry * (params.size + 1))
    memory.clear()
    params.forEachIndexed { i, (type, data) ->
        memory.setInt(i * entry, type)
        memory.setPointer(i * entry + Native.POINTER_SIZE, data)
    }
    return memory
}

internal fun nativeString(value: String): Memory {
    val bytes = value.toByteArray(Charsets.UTF_8)
    return Memory(bytes.size + 1L).apply {
        write(0, bytes, 0, bytes.size)
        setByte(bytes.size.toLong(), 0)
    }
}
