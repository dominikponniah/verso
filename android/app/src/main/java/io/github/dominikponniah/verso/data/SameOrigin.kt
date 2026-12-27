package io.github.dominikponniah.verso.data

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Whether two addresses are the same server: scheme, host and port. */
fun sameOrigin(first: URL, second: URL): Boolean {
    fun port(url: URL) = if (url.port == -1) url.defaultPort else url.port
    return first.protocol.equals(second.protocol, ignoreCase = true) &&
        first.host.equals(second.host, ignoreCase = true) && port(first) == port(second)
}

private const val REDIRECTS = 10

/**
 * The video player's way to the server. It sends the sign-in's headers and follows a redirect only on the same server,
 * as the Rust client does (`same_origin_only`): media3's own source would send them wherever it is pointed.
 */
@OptIn(UnstableApi::class)
class SameOriginDataSource(private val headers: Map<String, String>) : BaseDataSource(true) {
    private var connection: HttpURLConnection? = null
    private var stream: InputStream? = null
    private var uri: Uri? = null
    private var left = C.LENGTH_UNSET.toLong()

    class Factory(private val headers: Map<String, String>) : DataSource.Factory {
        override fun createDataSource(): DataSource = SameOriginDataSource(headers)
    }

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        try {
            val answer = request(URL(dataSpec.uri.toString()), dataSpec)
            connection = answer
            uri = Uri.parse(answer.url.toString())
            val status = answer.responseCode
            if (status != HttpURLConnection.HTTP_OK && status != HttpURLConnection.HTTP_PARTIAL) {
                throw DataSourceException("HTTP $status", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
            }
            val body = answer.inputStream
            stream = body
            // A server that ignores the range answers the whole file: read up to the position asked for.
            if (status == HttpURLConnection.HTTP_OK) skip(body, dataSpec.position)
            val served = answer.contentLengthLong
            left = when {
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                served < 0 -> C.LENGTH_UNSET.toLong()
                status == HttpURLConnection.HTTP_OK -> served - dataSpec.position
                else -> served
            }
        } catch (error: IOException) {
            close()
            throw if (error is DataSourceException) error else DataSourceException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        transferStarted(dataSpec)
        return left
    }

    private fun request(start: URL, dataSpec: DataSpec): HttpURLConnection {
        var url = start
        repeat(REDIRECTS) {
            val next = url.openConnection() as HttpURLConnection
            next.instanceFollowRedirects = false
            next.connectTimeout = 15_000
            next.readTimeout = 30_000
            headers.forEach { (name, value) -> next.setRequestProperty(name, value) }
            next.setRequestProperty("Accept-Encoding", "identity")
            if (dataSpec.position > 0 || dataSpec.length != C.LENGTH_UNSET.toLong()) {
                val end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) "" else (dataSpec.position + dataSpec.length - 1).toString()
                next.setRequestProperty("Range", "bytes=${dataSpec.position}-$end")
            }
            if (next.responseCode !in 300..399) return next
            val target = next.getHeaderField("Location")?.let { URL(url, it) }
            next.disconnect()
            if (target == null || !sameOrigin(start, target)) {
                throw DataSourceException("Redirected to another server", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
            }
            url = target
        }
        throw DataSourceException("Too many redirects", PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
    }

    private fun skip(body: InputStream, count: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = count
        while (remaining > 0) {
            val read = body.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
            if (read < 0) throw IOException("The file ends before the position asked for")
            remaining -= read
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        val wanted = if (left < 0) length else minOf(length.toLong(), left).toInt()
        val read = try {
            stream?.read(buffer, offset, wanted) ?: -1
        } catch (error: IOException) {
            throw DataSourceException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        if (read < 0) return C.RESULT_END_OF_INPUT
        if (left > 0) left -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val opened = stream != null
        runCatching { stream?.close() }
        stream = null
        connection?.disconnect()
        connection = null
        uri = null
        if (opened) transferEnded()
    }
}
