package io.github.antonldev.radiodroid3.players.exoplayer

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

internal class IcyDataSourceTest {

    @BeforeEach
    fun init() {
        transferredBytesWithoutMetadata = StringBuffer()
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_canHandleMultipleMetadataFrames() {
        val buffer = (
            "OFFSETaudio1audio2\u0001METADATAMETADATAaudio3audio4audio5" +
                "\u0002METADATAMETADATAMETADATAMETADATAaudio6"
            ).toByteArray()
        val offset = 6
        icyDataSource.remainingUntilMetadata = "audioN".length * 2
        icyDataSource.shoutcastInfo!!.metadataOffset = "audioN".length * 3
        icyDataSource.metadataBytesToSkip = 0
        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, offset, buffer.size - offset)
        assertEquals("audio1audio2audio3audio4audio5audio6", transferredBytesWithoutMetadata.toString())
        assertEquals(
            icyDataSource.shoutcastInfo!!.metadataOffset - "audioN".length,
            icyDataSource.remainingUntilMetadata
        )
        assertEquals(0, icyDataSource.metadataBytesToSkip)
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_canHandleIncompleteMetaDataFrames() {
        val buffer = "OFFSETaudio7audio8\u0001METADATAMETADATAaudio9audioAaudioB\u0001META".toByteArray()
        val offset = 6
        icyDataSource.remainingUntilMetadata = "audioN".length * 2
        icyDataSource.shoutcastInfo!!.metadataOffset = "audioN".length * 3
        icyDataSource.metadataBytesToSkip = 0
        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, offset, buffer.size - offset)
        assertEquals("audio7audio8audio9audioAaudioB", transferredBytesWithoutMetadata.toString())
        assertEquals(16 - "META".length, icyDataSource.metadataBytesToSkip)
        assertEquals(
            icyDataSource.shoutcastInfo!!.metadataOffset + 16 - "META".length,
            icyDataSource.remainingUntilMetadata
        )
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_canHandleInterruptedMetadata() {
        sendToDataSourceListenersWithoutMetadata_canHandleIncompleteMetaDataFrames()
        val buffer = "DATAMETADATAaudioCaudioDaudioE\u0001METADATAMETADATAaudioF".toByteArray()
        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.size)
        assertEquals(
            "audio7audio8audio9audioAaudioBaudioCaudioDaudioEaudioF",
            transferredBytesWithoutMetadata.toString()
        )
        assertEquals(0, icyDataSource.metadataBytesToSkip)
        assertEquals("audioN".length * 2, icyDataSource.remainingUntilMetadata)
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_canHandleInterruptedAudioData() {
        sendToDataSourceListenersWithoutMetadata_canHandleMultipleMetadataFrames()
        val buffer = "audio7audio8".toByteArray()
        icyDataSource.sendToDataSourceListenersWithoutMetadata(buffer, 0, buffer.size)
        assertEquals("audio1audio2audio3audio4audio5audio6audio7audio8", transferredBytesWithoutMetadata.toString())
        assertEquals(0, icyDataSource.metadataBytesToSkip)
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_ignoresNonPositiveMetaint() {
        val output = StringBuilder()
        val localSource = IcyDataSource(
            OkHttpClient(),
            TestTransferListener(),
            object : IcyDataSource.IcyDataSourceListener {
                override fun onDataSourceConnected() { /* No-op */ }
                override fun onDataSourceConnectionLost() { /* No-op */ }
                override fun onDataSourceConnectionLostIrrecoverably() { /* No-op */ }
                override fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?) { /* No-op */ }
                override fun onDataSourceStreamLiveInfo(streamLiveInfo: StreamLiveInfo?) { /* No-op */ }
                override fun onDataSourceBytesRead(buffer: ByteArray, offset: Int, length: Int) {
                    output.append(String(buffer, offset, length))
                }
            }
        )
        localSource.shoutcastInfo = ShoutcastInfo().apply { metadataOffset = -1 }
        localSource.remainingUntilMetadata = 0

        val data = byteArrayOf(0, 'A'.code.toByte(), 'B'.code.toByte(), 'C'.code.toByte())
        localSource.sendToDataSourceListenersWithoutMetadata(data, 0, data.size)
        assertEquals(4, output.length)
    }

    @Test
    fun sendToDataSourceListenersWithoutMetadata_treatsLengthByteAsUnsigned() {
        val localSource = IcyDataSource(OkHttpClient(), TestTransferListener(), TestDataSourceListener())
        localSource.shoutcastInfo = ShoutcastInfo().apply { metadataOffset = 4 }
        localSource.remainingUntilMetadata = 4

        val payload = byteArrayOf(
            'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 'd'.code.toByte(),
            0x80.toByte(), 'X'.code.toByte(), 'Y'.code.toByte()
        )
        localSource.sendToDataSourceListenersWithoutMetadata(payload, 0, payload.size)
        assertEquals(128 * 16 + 1 - 3, localSource.metadataBytesToSkip)
    }

    private class TestDataSourceListener : IcyDataSource.IcyDataSourceListener {
        override fun onDataSourceConnected() { /* No-op */ }
        override fun onDataSourceConnectionLost() { /* No-op */ }
        override fun onDataSourceConnectionLostIrrecoverably() { /* No-op */ }
        override fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?) { /* No-op */ }
        override fun onDataSourceStreamLiveInfo(streamLiveInfo: StreamLiveInfo?) { /* No-op */ }
        override fun onDataSourceBytesRead(buffer: ByteArray, offset: Int, length: Int) {
            transferredBytesWithoutMetadata.append(String(buffer, offset, length))
        }
    }

    private class TestTransferListener : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) { /* No-op */ }
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) { /* No-op */ }
        override fun onBytesTransferred(
            source: DataSource,
            dataSpec: DataSpec,
            isNetwork: Boolean,
            bytesTransferred: Int
        ) { /* No-op */ }
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) { /* No-op */ }
    }

    companion object {
        private lateinit var icyDataSource: IcyDataSource
        private lateinit var transferredBytesWithoutMetadata: StringBuffer

        @JvmStatic
        @BeforeAll
        fun setup() {
            icyDataSource = IcyDataSource(OkHttpClient(), TestTransferListener(), TestDataSourceListener())
            icyDataSource.shoutcastInfo = ShoutcastInfo().apply {
                metadataOffset = 16000
            }
        }
    }
}
