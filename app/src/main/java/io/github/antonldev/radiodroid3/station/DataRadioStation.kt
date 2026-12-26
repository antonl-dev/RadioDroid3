package io.github.antonldev.radiodroid3.station

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Parcel
import android.os.Parcelable
import android.text.TextUtils
import android.util.Log
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.StationSaveManager
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.service.MediaSessionCallback
import io.github.antonldev.radiodroid3.utils.ImageLoader
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

class DataRadioStation : Parcelable {

    @JvmField var name: String = ""
    @JvmField var stationUuid: String = ""
    @JvmField var changeUuid: String = ""
    @JvmField var streamUrl: String = ""
    @JvmField var homePageUrl: String = ""
    @JvmField var iconUrl: String = ""
    @JvmField var country: String = ""
    @JvmField var countryCode: String = ""
    @JvmField var state: String = ""
    @JvmField var tagsAll: String = ""
    @JvmField var language: String = ""
    @JvmField var clickCount: Int = 0
    @JvmField var clickTrend: Int = 0
    @JvmField var votes: Int = 0
    @JvmField var refreshRetryCount: Int = 0
    @JvmField var bitrate: Int = 0
    @JvmField var codec: String = ""
    @JvmField var working: Boolean = true
    @JvmField var sslError: Boolean = false
    @JvmField var hls: Boolean = false
    @JvmField var deletedOnServer: Boolean = false
    @JvmField var streamUrlResolved: String = ""
    @JvmField var playableUrl: String? = null
    @JvmField var queue: StationSaveManager? = null

    @Deprecated("Use StationUuid instead")
    @JvmField var stationId: String = ""

    constructor()

    private constructor(`in`: Parcel) {
        name = `in`.readString() ?: ""
        stationUuid = `in`.readString() ?: ""
        changeUuid = `in`.readString() ?: ""
        streamUrl = `in`.readString() ?: ""
        homePageUrl = `in`.readString() ?: ""
        iconUrl = `in`.readString() ?: ""
        country = `in`.readString() ?: ""
        countryCode = `in`.readString() ?: ""
        state = `in`.readString() ?: ""
        tagsAll = `in`.readString() ?: ""
        language = `in`.readString() ?: ""
        clickCount = `in`.readInt()
        clickTrend = `in`.readInt()
        votes = `in`.readInt()
        bitrate = `in`.readInt()
        codec = `in`.readString() ?: ""
        working = `in`.readByte().toInt() != 0
        hls = `in`.readByte().toInt() != 0
        playableUrl = `in`.readString()
        stationId = `in`.readString() ?: ""
    }

    fun getShortDetails(ctx: Context): String {
        val list = ArrayList<String>()
        if (deletedOnServer) {
            list.add(ctx.resources.getString(R.string.station_detail_deleted_on_server))
        }
        if (!working) {
            list.add(ctx.resources.getString(R.string.station_detail_broken))
        }
        if (bitrate > 0) {
            list.add(ctx.resources.getString(R.string.station_detail_bitrate, bitrate))
        }
        if (state.trim().isNotEmpty()) {
            list.add(state)
        }
        if (language.trim().isNotEmpty()) {
            list.add(language)
        }
        return TextUtils.join(", ", list)
    }

    fun getLongDetails(ctx: Context): String {
        val list = ArrayList<String>()
        if (deletedOnServer) {
            list.add(ctx.resources.getString(R.string.station_detail_deleted_on_server))
        }
        if (!working) {
            list.add(ctx.resources.getString(R.string.station_detail_broken))
        }
        if (bitrate > 0) {
            list.add(ctx.resources.getString(R.string.station_detail_bitrate, bitrate))
        }
        if (!TextUtils.isEmpty(codec)) {
            list.add(codec)
        }
        if (state.trim().isNotEmpty()) {
            list.add(state)
        }
        if (language.trim().isNotEmpty()) {
            list.add(language)
        }
        return TextUtils.join(", ", list)
    }

    fun hasIcon(): Boolean {
        return !TextUtils.isEmpty(iconUrl)
    }

    private fun fixStationFields() {
        if (TextUtils.isEmpty(iconUrl.trim())) {
            iconUrl = ""
        }
    }

    fun toJson(): JSONObject? {
        val obj = JSONObject()
        return try {
            if (TextUtils.isEmpty(stationUuid)) {
                obj.put("id", stationId)
            } else {
                obj.put("stationuuid", stationUuid)
            }
            obj.put("changeuuid", changeUuid)
            obj.put("name", name)
            obj.put("homepage", homePageUrl)
            obj.put("url", streamUrl)
            obj.put("favicon", iconUrl)
            obj.put("country", country)
            obj.put("countrycode", countryCode)
            obj.put("state", state)
            obj.put("tags", tagsAll)
            obj.put("language", language)
            obj.put("clickcount", clickCount)
            obj.put("clicktrend", clickTrend)
            if (refreshRetryCount > 0) {
                obj.put("refreshretrycount", refreshRetryCount)
            }
            obj.put("votes", votes)
            obj.put("bitrate", "" + bitrate)
            obj.put("codec", codec)
            obj.put("lastcheckok", if (working) "1" else "0")
            obj.put("DeletedOnServer", if (deletedOnServer) "1" else "0")
            obj
        } catch (e: JSONException) {
            Log.e(TAG, "toJson() $e")
            null
        }
    }

    fun refresh(httpClient: OkHttpClient, context: Context): Boolean {
        var success = false
        val refreshedStation = if (!TextUtils.isEmpty(stationUuid)) {
            Utils.getStationByUuid(httpClient, context, stationUuid)
        } else {
            Utils.getStationById(httpClient, context, stationId)
        }

        if (refreshedStation != null && refreshedStation.hasValidUuid()) {
            copyPropertiesFrom(refreshedStation)
            refreshRetryCount = 0
            success = true
        } else if (Utils.hasAnyConnection(context)) {
            refreshRetryCount++
        }
        return success
    }

    fun hasValidUuid(): Boolean {
        return !TextUtils.isEmpty(stationUuid)
    }

    fun isCustomStation(): Boolean {
        return stationUuid.startsWith(CUSTOM_UUID_PREFIX)
    }

    fun copyPropertiesFrom(station: DataRadioStation) {
        stationUuid = station.stationUuid
        stationId = station.stationId
        changeUuid = station.changeUuid
        name = station.name
        homePageUrl = station.homePageUrl
        streamUrl = station.streamUrl
        iconUrl = station.iconUrl
        country = station.country
        countryCode = station.countryCode
        state = station.state
        tagsAll = station.tagsAll
        language = station.language
        clickCount = station.clickCount
        clickTrend = station.clickTrend
        votes = station.votes
        refreshRetryCount = station.refreshRetryCount
        bitrate = station.bitrate
        codec = station.codec
        working = station.working
    }

    /** Returns a copy of this station with [iconUrl] replaced by [newIconUrl]. */
    fun copyWithIconUrl(newIconUrl: String): DataRadioStation =
        DataRadioStation().also { copy ->
            copy.copyPropertiesFrom(this)
            copy.sslError = sslError
            copy.hls = hls
            copy.deletedOnServer = deletedOnServer
            copy.streamUrlResolved = streamUrlResolved
            copy.playableUrl = playableUrl
            copy.queue = queue
            copy.iconUrl = newIconUrl.trim()
        }

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(name)
        dest.writeString(stationUuid)
        dest.writeString(changeUuid)
        dest.writeString(streamUrl)
        dest.writeString(homePageUrl)
        dest.writeString(iconUrl)
        dest.writeString(country)
        dest.writeString(countryCode)
        dest.writeString(state)
        dest.writeString(tagsAll)
        dest.writeString(language)
        dest.writeInt(clickCount)
        dest.writeInt(clickTrend)
        dest.writeInt(votes)
        dest.writeInt(bitrate)
        dest.writeString(codec)
        dest.writeByte(if (working) 1 else 0)
        dest.writeByte(if (hls) 1 else 0)
        dest.writeString(playableUrl)
        dest.writeString(stationId)
    }

    fun interface ShortcutReadyListener {
        fun onShortcutReadyListener(shortcutInfo: ShortcutInfo)
    }

    fun prepareShortcut(ctx: Context, cb: ShortcutReadyListener) {
        val iconUrl = if (hasIcon()) iconUrl else Utils.resourceToUri(ctx.resources, R.drawable.ic_launcher).toString()
        ImageLoader.loadStationIconForBrowser(
            ctx,
            iconUrl,
            SHORTCUT_ICON_SIZE_PX,
            Utils.useCircularIcons(ctx),
            RadioIconTarget(ctx, this, cb)
        )
    }

    class RadioIconTarget(
        var ctx: Context,
        var station: DataRadioStation,
        var cb: ShortcutReadyListener
    ) : ImageLoader.BitmapTarget {

        override fun onBitmapLoaded(bitmap: Bitmap) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                val playByUUIDintent = Intent(
                    MediaSessionCallback.ACTION_PLAY_STATION_BY_UUID,
                    null,
                    ctx,
                    ActivityMain::class.java
                )
                    .putExtra(MediaSessionCallback.EXTRA_STATION_UUID, station.stationUuid)
                val shortcut = ShortcutInfo.Builder(ctx.applicationContext, ctx.packageName + "/" + station.stationUuid)
                    .setShortLabel(formatShortcutLabel(station.name))
                    .setIcon(Icon.createWithBitmap(bitmap))
                    .setIntent(playByUUIDintent)
                    .build()
                cb.onShortcutReadyListener(shortcut)
            }
        }

        override fun onBitmapFailed(errorDrawable: Drawable?) {
            if (errorDrawable is BitmapDrawable) {
                onBitmapLoaded(errorDrawable.bitmap)
            }
        }

        override fun onPrepareLoad(placeHolderDrawable: Drawable?) {
            // No action needed
        }
    }

    companion object {
        private const val TAG = "DATAStation"
        const val MAX_REFRESH_RETRIES = 16
        const val RADIO_STATION_LOCAL_INFO_CHAGED = "io.github.antonldev.radiodroid3.radiostation.changed"
        const val RADIO_STATION_UUID = "UUID"

        @JvmField
        val CREATOR: Parcelable.Creator<DataRadioStation> = object : Parcelable.Creator<DataRadioStation> {
            override fun createFromParcel(source: Parcel): DataRadioStation {
                return DataRadioStation(source)
            }

            override fun newArray(size: Int): Array<DataRadioStation?> {
                return arrayOfNulls(size)
            }
        }

        @JvmStatic
        fun decodeJson(result: String?): List<DataRadioStation> {
            val list = ArrayList<DataRadioStation>()
            if (result == null || !TextUtils.isGraphic(result)) return list
            try {
                val jsonArray = JSONArray(result)
                for (i in 0 until jsonArray.length()) {
                    try {
                        list.add(fromJsonObject(jsonArray.getJSONObject(i), parseHls = true))
                    } catch (e: JSONException) {
                        Log.e(TAG, "DecodeJson() #2 $e")
                    }
                }
            } catch (e: JSONException) {
                Log.e(TAG, "DecodeJson() #1 $e")
            }
            return list
        }

        @JvmStatic
        fun decodeJsonSingle(result: String?): DataRadioStation? {
            if (result == null || !TextUtils.isGraphic(result)) return null
            return try {
                fromJsonObject(JSONObject(result), parseHls = false)
            } catch (e: JSONException) {
                Log.e(TAG, "DecodeJsonSingle() $e")
                null
            }
        }

        private fun fromJsonObject(anObject: JSONObject, parseHls: Boolean): DataRadioStation {
            val aStation = DataRadioStation()
            aStation.name = anObject.getString("name")
            aStation.streamUrl = if (anObject.has("url")) anObject.getString("url") else ""
            if (anObject.has("stationuuid")) {
                aStation.stationUuid = anObject.getString("stationuuid")
            }
            if (!aStation.hasValidUuid()) {
                aStation.stationId = anObject.getString("id")
            }
            if (anObject.has("changeuuid")) {
                aStation.changeUuid = anObject.getString("changeuuid")
            }
            aStation.votes = anObject.getInt("votes")
            aStation.refreshRetryCount = if (anObject.has("refreshretrycount")) {
                anObject.getInt("refreshretrycount")
            } else {
                0
            }
            aStation.homePageUrl = anObject.getString("homepage")
            aStation.tagsAll = anObject.getString("tags")
            aStation.country = anObject.getString("country")
            if (anObject.has("countrycode")) {
                aStation.countryCode = anObject.getString("countrycode")
            }
            aStation.state = anObject.getString("state")
            aStation.iconUrl = anObject.getString("favicon")
            aStation.language = anObject.getString("language")
            aStation.clickCount = anObject.getInt("clickcount")
            populateOptionalPlaybackFields(aStation, anObject, parseHls)
            aStation.fixStationFields()
            return aStation
        }

        private fun populateOptionalPlaybackFields(
            aStation: DataRadioStation,
            anObject: JSONObject,
            parseHls: Boolean
        ) {
            if (anObject.has("clicktrend")) {
                aStation.clickTrend = anObject.getInt("clicktrend")
            }
            if (anObject.has("bitrate")) {
                aStation.bitrate = anObject.getInt("bitrate")
            }
            if (anObject.has("codec")) {
                aStation.codec = anObject.getString("codec")
            }
            if (anObject.has("lastcheckok")) {
                aStation.working = anObject.getInt("lastcheckok") != 0
            }
            if (anObject.has("ssl_error")) {
                aStation.sslError = anObject.optInt("ssl_error", 0) != 0
            }
            if (anObject.has("url_resolved")) {
                aStation.streamUrlResolved = anObject.optString("url_resolved", "")
                if (aStation.streamUrl.isBlank() && aStation.streamUrlResolved.isNotBlank()) {
                    aStation.streamUrl = aStation.streamUrlResolved
                }
            }
            if (parseHls && anObject.has("hls")) {
                aStation.hls = anObject.getInt("hls") != 0
            }
            if (anObject.has("DeletedOnServer")) {
                aStation.deletedOnServer = anObject.getInt("DeletedOnServer") != 0
            }
        }

        const val CUSTOM_UUID_PREFIX = "custom-"
        const val MAX_SHORTCUT_LABEL_LENGTH = 22
        private const val SHORTCUT_ICON_SIZE_PX = 128

        fun formatShortcutLabel(name: String, maxLength: Int = MAX_SHORTCUT_LABEL_LENGTH): String {
            val trimmed = name.trim().ifEmpty { "Radio" }
            if (trimmed.length <= maxLength) return trimmed
            return trimmed.take((maxLength - 1).coerceAtLeast(1)).trimEnd() + "…"
        }

        fun createCustom(
            name: String,
            streamUrl: String,
            tags: String = "",
            iconUrl: String = ""
        ): DataRadioStation {
            val cleanUrl = streamUrl.trim()
            val cleanName = name.trim().ifEmpty { cleanUrl }
            val deterministicId = UUID.nameUUIDFromBytes(cleanUrl.toByteArray(Charsets.UTF_8)).toString()
            return DataRadioStation().apply {
                this.stationUuid = "$CUSTOM_UUID_PREFIX$deterministicId"
                this.name = cleanName
                this.streamUrl = cleanUrl
                this.playableUrl = cleanUrl
                this.tagsAll = tags.trim()
                this.iconUrl = iconUrl.trim()
                this.working = true
            }
        }
    }
}
