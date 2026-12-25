package io.github.antonldev.radiodroid3.players.mediaplayer

import android.util.Log
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.recording.Recordable
import io.github.antonldev.radiodroid3.recording.RecordableListener
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ProtocolException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.min

internal class StreamProxy(
    private val httpClient: OkHttpClient,
    private val uri: String,
    private val callback: StreamProxyListener
) : Recordable {

    private var recordableListener: RecordableListener? = null
    private val readBuffer = ByteArray(256 * 16)

    @Volatile
    var localAddress: String? = null
        private set

    @Volatile
    private var isStopped = false

    init {
        createProxy()
    }

    private fun createProxy() {
        if (BuildConfig.DEBUG) Log.d(TAG, "thread started")

        Thread({
            try {
                connectToStream()
                if (BuildConfig.DEBUG) Log.d(TAG, "createProxy() ended")
            } catch (e: IOException) {
                Log.e(TAG, "", e)
            } catch (e: IllegalStateException) {
                Log.e(TAG, "", e)
            }
        }, "StreamProxy").start()
    }

    @Throws(Exception::class)
    private fun proxyDefaultStream(
        info: ShoutcastInfo?,
        responseBody: ResponseBody,
        outStream: OutputStream
    ) {
        var bytesUntilMetaData = 0
        var streamHasMetaData = false

        if (info != null) {
            callback.onFoundShoutcastStream(info, false)
            bytesUntilMetaData = info.metadataOffset
            streamHasMetaData = true
        }

        val inputStream = responseBody.byteStream()

        while (!isStopped) {
            if (!streamHasMetaData || bytesUntilMetaData > 0) {
                var bytesToRead = min(readBuffer.size, inputStream.available())
                if (streamHasMetaData) {
                    bytesToRead = min(bytesUntilMetaData, bytesToRead)
                }

                val readBytes = inputStream.read(readBuffer, 0, bytesToRead)
                if (readBytes == 0) {
                    continue
                }
                if (readBytes < 0) {
                    break
                }

                if (streamHasMetaData) {
                    bytesUntilMetaData -= readBytes
                }

                outStream.write(readBuffer, 0, readBytes)

                recordableListener?.let { listener ->
                    // Create a copy of the buffer to avoid race conditions with buffer reuse
                    val recordingBuffer = ByteArray(readBytes)
                    System.arraycopy(readBuffer, 0, recordingBuffer, 0, readBytes)
                    listener.onBytesAvailable(recordingBuffer, 0, readBytes)
                }

                callback.onBytesRead(readBuffer, 0, readBytes)
            } else {
                readMetaData(inputStream)
                bytesUntilMetaData = info!!.metadataOffset
            }
        }

        stopRecording()
    }

    @Throws(IOException::class)
    private fun readMetaData(inputStream: InputStream): Int {
        val metadataBytes = inputStream.read() * 16
        var metadataBytesToRead = metadataBytes
        var readBytesBufferMetadata = 0

        if (BuildConfig.DEBUG) Log.d(TAG, "metadata size:$metadataBytes")
        if (metadataBytes > 0) {
            readBuffer.fill(0)
            while (metadataBytesToRead > 0) {
                val readBytes = inputStream.read(readBuffer, readBytesBufferMetadata, metadataBytesToRead)
                if (readBytes < 0) {
                    break
                }
                metadataBytesToRead -= readBytes
                readBytesBufferMetadata += readBytes
            }
            if (metadataBytesToRead <= 0) {
                val s = String(readBuffer, 0, metadataBytes, StandardCharsets.UTF_8)
                if (BuildConfig.DEBUG) Log.d(TAG, "METADATA:$s")
                val rawMetadata = decodeShoutcastMetadata(s)
                val streamLiveInfo = StreamLiveInfo(rawMetadata)
                if (BuildConfig.DEBUG) Log.d(TAG, "META:${streamLiveInfo.title}")
                callback.onFoundLiveStreamInfo(streamLiveInfo)
            }
        }
        return readBytesBufferMetadata + 1
    }

    private fun connectToStream() {
        isStopped = false
        var retry = MAX_RETRIES

        var socketProxy: Socket? = null
        var outputStream: OutputStream? = null
        val proxyServer: ServerSocket

        try {
            if (BuildConfig.DEBUG) Log.d(TAG, "creating local proxy")

            try {
                proxyServer = ServerSocket(0, 1, InetAddress.getLocalHost())
            } catch (e: IOException) {
                Log.e(TAG, "Failed to open local proxy socket", e)
                return
            }

            try {
                val port = proxyServer.localPort
                localAddress = String.format(Locale.US, "http://localhost:%d", port)

                val request = Request.Builder().url(uri)
                    .addHeader("Icy-MetaData", "1")
                    .build()

                while (!isStopped && retry > 0) {
                    var responseBody: ResponseBody? = null

                    try {
                        if (BuildConfig.DEBUG) {
                            Log.d(TAG, "connecting to stream (try=$retry):$uri")
                        }

                        val response = httpClient.newCall(request).execute()
                        val body = response.body
                        responseBody = body

                        val contentType = body.contentType()

                        if (BuildConfig.DEBUG) Log.d(TAG, "waiting...")

                        if (isStopped) {
                            if (BuildConfig.DEBUG) Log.d(TAG, "stopped from the outside")
                            break
                        }

                        socketProxy?.close()
                        socketProxy = null

                        outputStream?.close()
                        outputStream = null

                        callback.onStreamCreated(localAddress!!)
                        proxyServer.soTimeout = 2000
                        socketProxy = proxyServer.accept()

                        // send ok message to local mediaplayer
                        if (BuildConfig.DEBUG) Log.d(TAG, "sending OK to the local media player")
                        outputStream = socketProxy.getOutputStream()
                        outputStream.write(
                            ("HTTP/1.0 200 OK\r\n" +
                                "Pragma: no-cache\r\n" +
                                "Content-Type: $contentType" +
                                "\r\n\r\n").toByteArray(StandardCharsets.UTF_8)
                        )

                        val type = contentType.toString().lowercase(Locale.ROOT)
                        if (BuildConfig.DEBUG) Log.d(TAG, "Content Type: $type")

                        if (type == "application/vnd.apple.mpegurl" || type == "application/x-mpegurl") {
                            Log.e(TAG, "Cannot play HLS streams through proxy!")
                        } else {
                            // try to get shoutcast information from stream connection
                            val info = ShoutcastInfo.Decode(response)
                            proxyDefaultStream(info, body, outputStream)
                        }
                        // reset retry count, if connection was ok
                        retry = MAX_RETRIES
                    } catch (protocolException: ProtocolException) {
                        Log.e(
                            TAG,
                            "connecting to stream failed due to protocol exception, will NOT retry.",
                            protocolException
                        )
                        retry = 0
                    } catch (_: SocketTimeoutException) {
                    } catch (e: IOException) {
                        Log.e(TAG, "exception occurred inside the connection loop, retry.", e)
                    } catch (e: IllegalStateException) {
                        Log.e(TAG, "exception occurred inside the connection loop, retry.", e)
                    } finally {
                        responseBody?.close()
                    }

                    if (!isStopped && retry > 0) {
                        retry--
                        Thread.sleep(1000)
                    }
                }
            } finally {
                try {
                    proxyServer.close()
                    socketProxy?.close()
                    outputStream?.close()
                } catch (e: IOException) {
                    Log.e(TAG, "exception occurred while closing resources.", e)
                }
            }
        } catch (e: InterruptedException) {
            Log.e(TAG, "Interrupted ex Proxy() ", e)
        }

        // inform outside if stream stopped, only if outside did not initiate stop
        if (!isStopped) {
            callback.onStreamStopped()
        }

        stop()
    }

    private fun decodeShoutcastMetadata(metadataStr: String): Map<String, String> {
        val metadata = HashMap<String, String>()
        val kvs = metadataStr.split(";")

        for (kv in kvs) {
            val n = kv.indexOf('=')
            if (n < 1) continue

            val isString = n + 1 < kv.length &&
                kv[kv.length - 1] == '\'' &&
                kv[n + 1] == '\''

            val key = kv.substring(0, n)
            val valStr = when {
                isString -> kv.substring(n + 2, kv.length - 1)
                n + 1 < kv.length -> kv.substring(n + 1)
                else -> ""
            }

            metadata[key] = valStr
        }

        return metadata
    }

    fun stop() {
        if (BuildConfig.DEBUG) Log.d(TAG, "stopping proxy.")
        isStopped = true
        stopRecording()
    }

    override fun canRecord(): Boolean = true

    override fun startRecording(recordableListener: RecordableListener) {
        this.recordableListener = recordableListener
    }

    override fun stopRecording() {
        recordableListener?.onRecordingEnded()
        recordableListener = null
    }

    override fun isRecording(): Boolean = recordableListener != null

    override fun getRecordNameFormattingArgs(): Map<String, String>? = null

    override fun getExtension(): String = "mp3"

    companion object {
        private const val TAG = "PROXY"
        private const val MAX_RETRIES = 100
    }
}
