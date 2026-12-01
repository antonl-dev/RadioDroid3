package io.github.antonldev.radiodroid3.station.live.metadata

class TrackMetadata {
    enum class AlbumArtSize {
        SMALL,
        MEDIUM,
        LARGE,
        EXTRA_LARGE
    }

    class AlbumArt(
        @JvmField var size: AlbumArtSize? = null,
        @JvmField var url: String? = null
    )

    var artist: String? = null
    var album: String? = null
    var track: String? = null
    var tags: ArrayList<String>? = null
    var albumArts: List<AlbumArt>? = null
}
