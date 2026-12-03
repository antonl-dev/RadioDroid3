package io.github.antonldev.radiodroid3.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.antonldev.radiodroid3.station.DataRadioStation

@Entity(
    tableName = "directory_stations",
    indices = [
        Index(value = ["clickCount"]),
        Index(value = ["countryCode"]),
        Index(value = ["working", "sslError"])
    ]
)
data class DirectoryStationEntity(
    @PrimaryKey val stationUuid: String,
    val changeUuid: String,
    val name: String,
    val streamUrl: String,
    val streamUrlResolved: String,
    val homePageUrl: String,
    val iconUrl: String,
    val country: String,
    val countryCode: String,
    val state: String,
    val tagsAll: String,
    val language: String,
    val votes: Int,
    val clickCount: Int,
    val clickTrend: Int,
    val bitrate: Int,
    val codec: String,
    val working: Boolean,
    val sslError: Boolean,
    val hls: Boolean
) {
    fun toDataRadioStation(): DataRadioStation {
        return DataRadioStation().apply {
            StationUuid = stationUuid
            ChangeUuid = changeUuid
            Name = name
            StreamUrl = streamUrl.ifBlank { streamUrlResolved }
            StreamUrlResolved = streamUrlResolved
            HomePageUrl = homePageUrl
            IconUrl = iconUrl
            Country = country
            CountryCode = countryCode
            State = state
            TagsAll = tagsAll
            Language = language
            Votes = votes
            ClickCount = clickCount
            ClickTrend = clickTrend
            Bitrate = bitrate
            Codec = codec
            Working = working
            SslError = sslError
            Hls = hls
        }
    }
}
