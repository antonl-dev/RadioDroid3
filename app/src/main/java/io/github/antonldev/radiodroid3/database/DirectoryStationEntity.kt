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
        // Read through `entity`: inside apply, bare names would resolve to the
        // DataRadioStation receiver and assign each field to itself.
        val entity = this
        return DataRadioStation().apply {
            stationUuid = entity.stationUuid
            changeUuid = entity.changeUuid
            name = entity.name
            streamUrl = entity.streamUrl.ifBlank { entity.streamUrlResolved }
            streamUrlResolved = entity.streamUrlResolved
            homePageUrl = entity.homePageUrl
            iconUrl = entity.iconUrl
            country = entity.country
            countryCode = entity.countryCode
            state = entity.state
            tagsAll = entity.tagsAll
            language = entity.language
            votes = entity.votes
            clickCount = entity.clickCount
            clickTrend = entity.clickTrend
            bitrate = entity.bitrate
            codec = entity.codec
            working = entity.working
            sslError = entity.sslError
            hls = entity.hls
        }
    }
}
