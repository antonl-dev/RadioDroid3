package io.github.antonldev.radiodroid3.players.exoplayer

import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.PrivFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import com.google.common.collect.ImmutableList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@UnstableApi
class HlsMetadataParserTest {

    @Test
    fun extractId3StreamTitle_combinesArtistAndTitle() {
        val metadata = Metadata(
            TextInformationFrame("TPE1", null, ImmutableList.of("Miles Davis")),
            TextInformationFrame("TIT2", null, ImmutableList.of("So What"))
        )
        assertEquals("Miles Davis - So What", ExoPlayerWrapper.extractId3StreamTitle(metadata))
    }

    @Test
    fun extractId3StreamTitle_avoidsDuplicatingCombinedTitle() {
        val metadata = Metadata(
            TextInformationFrame("TPE1", null, ImmutableList.of("Miles Davis")),
            TextInformationFrame("TIT2", null, ImmutableList.of("Miles Davis - So What"))
        )
        assertEquals("Miles Davis - So What", ExoPlayerWrapper.extractId3StreamTitle(metadata))
    }

    @Test
    fun extractId3StreamTitle_prefersCustomStreamTitleTxxx() {
        val metadata = Metadata(
            TextInformationFrame("TXXX", "StreamTitle", ImmutableList.of("Custom Show - Track")),
            TextInformationFrame("TIT2", null, ImmutableList.of("Fallback"))
        )
        assertEquals("Custom Show - Track", ExoPlayerWrapper.extractId3StreamTitle(metadata))
    }

    @Test
    fun extractId3StreamTitle_ignoresNonTextOrEmptyFrames() {
        val metadata = Metadata(
            PrivFrame("com.apple.streaming.transportStreamTimestamp", byteArrayOf(1, 2, 3)),
            TextInformationFrame("TIT2", null, ImmutableList.of("   "))
        )
        assertNull(ExoPlayerWrapper.extractId3StreamTitle(metadata))
    }
}
