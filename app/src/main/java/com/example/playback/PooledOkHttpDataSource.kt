package com.example.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Shared OkHttp streaming pool for Media3 ExoPlayer.
 * Uses persistent TLS + HTTP/2 connection pooling to eliminate per-segment TCP/TLS
 * handshake delays and fail fast on hung IPTV edges.
 */
object StreamingHttpPool {
    const val CONNECT_TIMEOUT_MS = 5_500L
    const val READ_TIMEOUT_MS = 8_000L
    const val WRITE_TIMEOUT_MS = 8_000L
    const val MAX_ERROR_BODY_BYTES = 4_096

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .build()
    }
}

@OptIn(UnstableApi::class)
class PooledOkHttpDataSourceFactory(
    private val callFactory: Call.Factory = StreamingHttpPool.client
) : HttpDataSource.Factory {

    private val defaultRequestProperties = HttpDataSource.RequestProperties()
    private var userAgent: String? = null

    fun setUserAgent(userAgent: String?): PooledOkHttpDataSourceFactory {
        this.userAgent = userAgent
        return this
    }

    override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
        this.defaultRequestProperties.clearAndSet(defaultRequestProperties)
        return this
    }

    override fun createDataSource(): HttpDataSource =
        PooledOkHttpDataSource(
            callFactory = callFactory,
            userAgent = userAgent,
            defaultRequestProperties = defaultRequestProperties
        )
}

@OptIn(UnstableApi::class)
class PooledOkHttpDataSource(
    private val callFactory: Call.Factory,
    private val userAgent: String?,
    private val defaultRequestProperties: HttpDataSource.RequestProperties?
) : BaseDataSource(/* isNetwork= */ true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = 0
    private var bytesRead: Long = 0

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun getResponseCode(): Int =
        response?.takeIf { it.code > 0 }?.code ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.toUri() ?: dataSpec?.uri

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesRead = 0
        bytesToRead = 0
        transferInitializing(dataSpec)

        val request = makeRequest(dataSpec)
        val executedResponse: Response = try {
            callFactory.newCall(request).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        response = executedResponse
        val body: ResponseBody? = executedResponse.body
        responseByteStream = body?.byteStream()

        val responseCode = executedResponse.code
        if (!executedResponse.isSuccessful) {
            val headers = executedResponse.headers.toMultimap()
            val errorBodyBytes = runCatching {
                readBoundedBytes(responseByteStream, StreamingHttpPool.MAX_ERROR_BODY_BYTES)
            }.getOrElse { ByteArray(0) }
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                responseCode,
                executedResponse.message,
                null,
                headers,
                dataSpec,
                errorBodyBytes
            )
        }

        val contentType = body?.contentType()?.toString() ?: ""
        val contentLength = body?.contentLength() ?: -1L
        val bytesToSkip = if (responseCode == 200 && dataSpec.position != 0L) dataSpec.position else 0L
        bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (contentLength != -1L) {
            contentLength - bytesToSkip
        } else {
            C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)

        if (bytesToSkip > 0L) {
            try {
                skipFully(bytesToSkip, dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                closeConnectionQuietly()
                throw e
            }
        }

        if (contentType.isNotEmpty()) {
            // Retain content-type awareness if inspected via headers
        }

        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        return try {
            readInternal(buffer, offset, length)
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec!!,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        closeConnectionQuietly()
        dataSpec = null
    }

    private fun makeRequest(dataSpec: DataSpec): Request {
        val builder = Request.Builder().url(dataSpec.uri.toString())

        val mergedByLower = LinkedHashMap<String, Pair<String, String>>()
        fun putCaseInsensitive(map: Map<String, String>) {
            map.forEach { (k, v) ->
                val cleanKey = k.trim()
                val cleanVal = v.replace("\r", "").replace("\n", "").trim()
                if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
                    mergedByLower[cleanKey.lowercase()] = cleanKey to cleanVal
                }
            }
        }
        defaultRequestProperties?.snapshot?.let { putCaseInsensitive(it) }
        putCaseInsensitive(requestProperties.snapshot)
        putCaseInsensitive(dataSpec.httpRequestHeaders)

        mergedByLower.values.forEach { (key, value) ->
            builder.header(key, value)
        }
        if (!mergedByLower.containsKey("user-agent") && !userAgent.isNullOrBlank()) {
            builder.header("User-Agent", userAgent.replace("\r", "").replace("\n", "").trim())
        }

        val rangeHeader = HttpUtil.buildRangeRequestHeader(dataSpec.position, dataSpec.length)
        if (rangeHeader != null) {
            builder.header("Range", rangeHeader)
        }
        if (!dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP) &&
            !mergedByLower.containsKey("accept-encoding")
        ) {
            builder.header("Accept-Encoding", "identity")
        }

        val reqBody = when {
            dataSpec.httpBody != null -> dataSpec.httpBody!!.toRequestBody(null)
            dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        builder.method(dataSpec.httpMethodString, reqBody)
        return builder.build()
    }

    private fun skipFully(bytesToSkipInput: Long, dataSpec: DataSpec) {
        var remaining = bytesToSkipInput
        if (remaining == 0L) return
        val skipBuffer = ByteArray(4096)
        try {
            while (remaining > 0L) {
                val readSize = min(remaining, skipBuffer.size.toLong()).toInt()
                val read = responseByteStream?.read(skipBuffer, 0, readSize) ?: -1
                if (Thread.currentThread().isInterrupted) {
                    throw InterruptedIOException()
                }
                if (read == -1) {
                    throw HttpDataSource.HttpDataSourceException(
                        dataSpec,
                        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                        HttpDataSource.HttpDataSourceException.TYPE_OPEN
                    )
                }
                remaining -= read
                bytesTransferred(read)
            }
        } catch (e: IOException) {
            if (e is HttpDataSource.HttpDataSourceException) throw e
            throw HttpDataSource.HttpDataSourceException(
                dataSpec,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
    }

    private fun readInternal(buffer: ByteArray, offset: Int, lengthInput: Int): Int {
        var readLen = lengthInput
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining == 0L) return C.RESULT_END_OF_INPUT
            readLen = min(readLen.toLong(), remaining).toInt()
        }
        val read = responseByteStream?.read(buffer, offset, readLen) ?: -1
        if (read == -1) {
            if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead < bytesToRead) {
                throw EOFException()
            }
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    private fun readBoundedBytes(stream: InputStream?, maxBytes: Int): ByteArray {
        if (stream == null || maxBytes <= 0) return ByteArray(0)
        val out = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(out, total, maxBytes - total)
            if (read == -1) break
            total += read
        }
        return if (total == maxBytes) out else out.copyOf(total)
    }

    private fun closeConnectionQuietly() {
        runCatching { responseByteStream?.close() }
        responseByteStream = null
        runCatching { response?.close() }
        response = null
    }
}
