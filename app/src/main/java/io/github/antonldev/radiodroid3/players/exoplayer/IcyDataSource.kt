package io.github.antonldev.radiodroid3.players.exoplayer

import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util.closeQuietly
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpDataSource.HttpDataSourceException
import androidx.media3.datasource.HttpDataSource.InvalidContentTypeException
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.HttpDataSource.REJECT_PAYWALL_TYPES
import androidx.media3.datasource.TransferListener
import io.github.antonldev.radiodroid3.Utils.getMimeType
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.util.Locale
import kotlin.math.min

/**
 * An [HttpDataSource] that uses [OkHttpClient],
 * retrieves stream's [ShoutcastInfo] and [StreamLiveInfo] if any,
 * attempts to reconnect if connection is lost.
 */
@UnstableApi
class IcyDataSource(
    private val httpClient: OkHttpClient,
    private val transferListener: TransferListener,
    private val dataSourceListener: IcyDataSourceListener
) : HttpDataSource {

    interface IcyDataSourceListener {
        /**
         * Called on first connection and after successful reconnection.
         */
        fun onDataSourceConnected()

        /**
         * Called when connection is lost and reconnection attempts will be made.
         */
        fun onDataSourceConnectionLost()

        /**
         * Called when data source gives up reconnecting.
         */
        fun onDataSourceConnectionLostIrrecoverably()

        fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?)

        fun onDataSourceStreamLiveInfo(streamLiveInfo: StreamLiveInfo?)

        fun onDataSourceBytesRead(buffer: ByteArray, offset: Int, length: Int)
    }

    private var dataSpec: DataSpec? = null
    private var request: Request? = null
    private var responseBody: ResponseBody? = null
    private var responseHeaders: Map<String, List<String>> = emptyMap()

    @JvmField
    var metadataBytesToSkip = 0

    @JvmField
    var remainingUntilMetadata = Int.MAX_VALUE

    private var opened = false

    @JvmField
    var shoutcastInfo: ShoutcastInfo? = null

    @Throws(HttpDataSourceException::class)
    override fun open(dataSpec: DataSpec): Long {
        close()

        this.dataSpec = dataSpec

        val allowGzip = (dataSpec.flags and DataSpec.FLAG_ALLOW_GZIP) != 0
        val url = dataSpec.uri.toString().toHttpUrlOrNull()
            ?: throw HttpDataSourceException(
                "Invalid URL: ${dataSpec.uri}",
                dataSpec,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSourceException.TYPE_OPEN
            )

        val builder = Request.Builder()
            .url(url)
            .addHeader("Icy-MetaData", "1")

        if (!allowGzip) {
            builder.addHeader("Accept-Encoding", "identity")
        }

        request = builder.build()

        return try {
            connect()
        } catch (e: HttpDataSourceException) {
            throw e
        } catch (e: IOException) {
            throw HttpDataSourceException(
                "Unable to open ${dataSpec.uri}",
                e,
                dataSpec,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSourceException.TYPE_OPEN
            )
        }
    }

    @Throws(IOException::class)
    private fun executeHttpCall(currentRequest: Request, currentDataSpec: DataSpec): Response {
        val response = try {
            httpClient.newCall(currentRequest).execute()
        } catch (e: IOException) {
            throw HttpDataSourceException(
                "Unable to connect to ${currentDataSpec.uri}",
                e,
                currentDataSpec,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSourceException.TYPE_OPEN
            )
        }
        if (!response.isSuccessful) {
            val headers = currentRequest.headers.toMultimap()
            val errorBody = response.body.bytes()
            throw InvalidResponseCodeException(
                response.code,
                response.message,
                null,
                headers,
                currentDataSpec,
                errorBody
            )
        }
        return response
    }

    @Throws(IOException::class)
    private fun connect(): Long {
        val currentDataSpec = dataSpec!!
        val currentRequest = request!!
        val response = executeHttpCall(currentRequest, currentDataSpec)

        val body = response.body
        responseBody = body
        responseHeaders = response.headers.toMultimap()

        val contentType = body.contentType()
        val type = if (contentType == null) {
            getMimeType(currentDataSpec.uri.toString(), "audio/mpeg")
        } else {
            contentType.toString().lowercase(Locale.ROOT)
        }

        if (!REJECT_PAYWALL_TYPES.apply(type)) {
            close()
            throw InvalidContentTypeException(type, currentDataSpec)
        }

        opened = true

        dataSourceListener.onDataSourceConnected()
        transferListener.onTransferStart(this, currentDataSpec, true)

        return if (type == "application/vnd.apple.mpegurl" || type == "application/x-mpegurl") {
            body.contentLength()
        } else {
            // try to get shoutcast information from stream connection
            val info = ShoutcastInfo.decode(response)
            shoutcastInfo = info
            dataSourceListener.onDataSourceShoutcastInfo(info)

            metadataBytesToSkip = 0
            val metaint = info?.metadataOffset ?: 0
            remainingUntilMetadata = if (metaint > 0) metaint else Int.MAX_VALUE

            body.contentLength()
        }
    }

    @Throws(HttpDataSourceException::class)
    override fun close() {
        if (opened) {
            opened = false
            dataSpec?.let { transferListener.onTransferEnd(this, it, true) }
        }

        responseBody?.let {
            @Suppress("DEPRECATION")
            closeQuietly(it)
            responseBody = null
        }
    }

    @Throws(HttpDataSourceException::class)
    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        return try {
            val bytesTransferred = readInternal(buffer, offset, readLength)
            dataSpec?.let { transferListener.onBytesTransferred(this, it, true, bytesTransferred) }
            bytesTransferred
        } catch (readError: HttpDataSourceException) {
            dataSourceListener.onDataSourceConnectionLost()
            throw readError
        }
    }

    fun sendToDataSourceListenersWithoutMetadata(
        buffer: ByteArray,
        initialOffset: Int,
        initialBytesAvailable: Int
    ) {
        val metaint = shoutcastInfo?.metadataOffset ?: 0
        if (metaint <= 0) {
            if (initialBytesAvailable > 0) {
                dataSourceListener.onDataSourceBytesRead(buffer, initialOffset, initialBytesAvailable)
            }
            return
        }

        var offset = initialOffset
        var bytesAvailable = initialBytesAvailable

        val canSkip = min(metadataBytesToSkip, bytesAvailable)
        offset += canSkip
        bytesAvailable -= canSkip
        remainingUntilMetadata -= canSkip

        while (bytesAvailable > 0) {
            if (bytesAvailable > remainingUntilMetadata) { // do we need to handle a metadata frame at all?
                if (remainingUntilMetadata > 0) { // is there any audio data before the metadata frame?
                    dataSourceListener.onDataSourceBytesRead(buffer, offset, remainingUntilMetadata)
                    offset += remainingUntilMetadata
                    bytesAvailable -= remainingUntilMetadata
                }
                metadataBytesToSkip = (buffer[offset].toInt() and BYTE_MASK) * ICY_META_BLOCK_BYTES + 1
                remainingUntilMetadata = metaint + metadataBytesToSkip
            }

            val bytesLeft = min(bytesAvailable, remainingUntilMetadata)
            if (bytesLeft > metadataBytesToSkip) { // is there audio data left we need to send?
                dataSourceListener.onDataSourceBytesRead(
                    buffer,
                    offset + metadataBytesToSkip,
                    bytesLeft - metadataBytesToSkip
                )
                metadataBytesToSkip = 0
            } else {
                metadataBytesToSkip -= bytesLeft
            }
            offset += bytesLeft
            bytesAvailable -= bytesLeft
            remainingUntilMetadata -= bytesLeft
        }
    }

    @Throws(HttpDataSourceException::class)
    private fun readInternal(buffer: ByteArray, offset: Int, readLength: Int): Int {
        val currentDataSpec = dataSpec
        val body = responseBody ?: throw HttpDataSourceException(
            currentDataSpec!!,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            HttpDataSourceException.TYPE_READ
        )

        val stream = body.byteStream()
        val bytesRead = try {
            stream.read(buffer, offset, readLength)
        } catch (e: IOException) {
            throw HttpDataSourceException.createForIOException(
                e,
                currentDataSpec!!,
                HttpDataSourceException.TYPE_READ
            )
        }

        sendToDataSourceListenersWithoutMetadata(buffer, offset, bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = dataSpec?.uri

    override fun setRequestProperty(name: String, value: String) {
        // Ignored
    }

    override fun clearRequestProperty(name: String) {
        // Ignored
    }

    override fun clearAllRequestProperties() {
        // Ignored
    }

    override fun getResponseHeaders(): Map<String, List<String>> = responseHeaders

    override fun getResponseCode(): Int = 0

    override fun addTransferListener(transferListener: TransferListener) {
        // No-op
    }

    companion object {
        const val DEFAULT_TIME_UNTIL_STOP_RECONNECTING: Long = 2 * 60 * 1000 // 2 minutes
        const val DEFAULT_DELAY_BETWEEN_RECONNECTIONS: Long = 0
        private const val BYTE_MASK = 0xFF
        private const val ICY_META_BLOCK_BYTES = 16
    }
}
