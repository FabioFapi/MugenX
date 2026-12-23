package eu.kanade.tachiyomi.network

import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer

/** Response body that reports the bytes read to [listener]. */
class ProgressResponseBody(
    private val responseBody: ResponseBody,
    private val listener: ProgressListener,
) : ResponseBody() {
    private val source: BufferedSource by lazy {
        object : ForwardingSource(responseBody.source()) {
            var total = 0L

            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = super.read(sink, byteCount)
                total += if (read != -1L) read else 0
                listener.update(total, responseBody.contentLength(), read == -1L)
                return read
            }
        }.buffer()
    }

    override fun contentType(): MediaType? = responseBody.contentType()

    override fun contentLength(): Long = responseBody.contentLength()

    override fun source(): BufferedSource = source
}
