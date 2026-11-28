package net.programmierecke.radiodroid2.station.live

import android.os.Parcel
import android.os.Parcelable

class StreamLiveInfo : Parcelable {

    var title: String = ""
        private set
    var artist: String = ""
        private set
    var track: String = ""
        private set
    var rawMetadata: Map<String, String>? = null
        private set

    constructor(rawMetadata: Map<String, String>?) {
        this.rawMetadata = rawMetadata

        if (rawMetadata != null && rawMetadata.containsKey("StreamTitle")) {
            val streamTitle = rawMetadata["StreamTitle"]
            if (!streamTitle.isNullOrEmpty()) {
                title = streamTitle
                val artistAndTrack = streamTitle.split(" - ", limit = 2)
                artist = artistAndTrack[0]
                if (artistAndTrack.size == 2) {
                    track = artistAndTrack[1]
                }
            }
        }
    }

    fun hasArtistAndTrack(): Boolean {
        return artist.isNotEmpty() && track.isNotEmpty()
    }

    protected constructor(`in`: Parcel) {
        title = `in`.readString() ?: ""
        artist = `in`.readString() ?: ""
        track = `in`.readString() ?: ""
        val map = HashMap<String, String>()
        `in`.readMap(map, String::class.java.classLoader)
        rawMetadata = map
    }

    override fun describeContents(): Int = 0

    override fun writeToParcel(parcel: Parcel, i: Int) {
        parcel.writeString(title)
        parcel.writeString(artist)
        parcel.writeString(track)
        parcel.writeMap(rawMetadata)
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<StreamLiveInfo> = object : Parcelable.Creator<StreamLiveInfo> {
            override fun createFromParcel(`in`: Parcel): StreamLiveInfo {
                return StreamLiveInfo(`in`)
            }

            override fun newArray(size: Int): Array<StreamLiveInfo?> {
                return arrayOfNulls(size)
            }
        }
    }
}
