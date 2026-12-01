package io.github.antonldev.radiodroid3.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

@Entity(tableName = "track_history")
class TrackHistoryEntry {
    @PrimaryKey(autoGenerate = true)
    @JvmField
    var uid: Int = 0

    @ColumnInfo(name = "station_uuid")
    @JvmField
    var stationUuid: String = ""

    @ColumnInfo(name = "station_icon_url")
    @JvmField
    var stationIconUrl: String = ""

    @ColumnInfo(name = "track")
    @JvmField
    var track: String = ""

    @ColumnInfo(name = "artist")
    @JvmField
    var artist: String = ""

    @ColumnInfo(name = "title")
    @JvmField
    var title: String = ""

    @ColumnInfo(name = "art_url")
    @JvmField
    var artUrl: String? = null

    @ColumnInfo(name = "start_time")
    @JvmField
    var startTime: Date = Date(0)

    @ColumnInfo(name = "end_time")
    @JvmField
    var endTime: Date = Date(0)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TrackHistoryEntry) return false

        if (uid != other.uid) return false
        if (stationUuid != other.stationUuid) return false
        if (track != other.track) return false
        if (artist != other.artist) return false
        if (title != other.title) return false
        if (artUrl != other.artUrl) return false
        if (startTime != other.startTime) return false
        return endTime == other.endTime
    }

    override fun hashCode(): Int {
        var result = uid
        result = 31 * result + stationUuid.hashCode()
        result = 31 * result + track.hashCode()
        result = 31 * result + artist.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + (artUrl?.hashCode() ?: 0)
        result = 31 * result + startTime.hashCode()
        result = 31 * result + endTime.hashCode()
        return result
    }

    companion object {
        const val MAX_HISTORY_ITEMS_IN_TABLE = 1000
        const val MAX_UNKNOWN_TRACK_DURATION = 3 * 60 * 1000 // 3 minutes
    }
}
