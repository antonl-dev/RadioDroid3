package io.github.antonldev.radiodroid3.station.live.metadata.lastfm.data

import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName

class LfmTrackMetadata {
    @SerializedName("track")
    @Expose
    var track: Track? = null
}
