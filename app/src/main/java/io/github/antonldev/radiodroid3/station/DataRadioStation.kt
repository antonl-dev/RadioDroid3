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

    @JvmField var Name: String = ""
    @JvmField var StationUuid: String = ""
    @JvmField var ChangeUuid: String = ""
    @JvmField var StreamUrl: String = ""
    @JvmField var HomePageUrl: String = ""
    @JvmField var IconUrl: String = ""
    @JvmField var Country: String = ""
    @JvmField var CountryCode: String = ""
    @JvmField var State: String = ""
    @JvmField var TagsAll: String = ""
    @JvmField var Language: String = ""
    @JvmField var ClickCount: Int = 0
    @JvmField var ClickTrend: Int = 0
    @JvmField var Votes: Int = 0
    @JvmField var RefreshRetryCount: Int = 0
    @JvmField var Bitrate: Int = 0
    @JvmField var Codec: String = ""
    @JvmField var Working: Boolean = true
    @JvmField var SslError: Boolean = false
    @JvmField var Hls: Boolean = false
    @JvmField var DeletedOnServer: Boolean = false
    @JvmField var StreamUrlResolved: String = ""
    @JvmField var playableUrl: String? = null
    @JvmField var queue: StationSaveManager? = null

    @Deprecated("Use StationUuid instead")
    @JvmField var StationId: String = ""

    constructor()

    private constructor(`in`: Parcel) {
        Name = `in`.readString() ?: ""
        StationUuid = `in`.readString() ?: ""
        ChangeUuid = `in`.readString() ?: ""
        StreamUrl = `in`.readString() ?: ""
        HomePageUrl = `in`.readString() ?: ""
        IconUrl = `in`.readString() ?: ""
        Country = `in`.readString() ?: ""
        CountryCode = `in`.readString() ?: ""
        State = `in`.readString() ?: ""
        TagsAll = `in`.readString() ?: ""
        Language = `in`.readString() ?: ""
        ClickCount = `in`.readInt()
        ClickTrend = `in`.readInt()
        Votes = `in`.readInt()
        Bitrate = `in`.readInt()
        Codec = `in`.readString() ?: ""
        Working = `in`.readByte().toInt() != 0
        Hls = `in`.readByte().toInt() != 0
        playableUrl = `in`.readString()
        StationId = `in`.readString() ?: ""
    }

    fun getShortDetails(ctx: Context): String {
        val list = ArrayList<String>()
        if (DeletedOnServer) {
            list.add(ctx.resources.getString(R.string.station_detail_deleted_on_server))
        }
        if (!Working) {
            list.add(ctx.resources.getString(R.string.station_detail_broken))
        }
        if (Bitrate > 0) {
            list.add(ctx.resources.getString(R.string.station_detail_bitrate, Bitrate))
        }
        if (State.trim().isNotEmpty()) {
            list.add(State)
        }
        if (Language.trim().isNotEmpty()) {
            list.add(Language)
        }
        return TextUtils.join(", ", list)
    }

    fun getLongDetails(ctx: Context): String {
        val list = ArrayList<String>()
        if (DeletedOnServer) {
            list.add(ctx.resources.getString(R.string.station_detail_deleted_on_server))
        }
        if (!Working) {
            list.add(ctx.resources.getString(R.string.station_detail_broken))
        }
        if (Bitrate > 0) {
            list.add(ctx.resources.getString(R.string.station_detail_bitrate, Bitrate))
        }
        if (!TextUtils.isEmpty(Codec)) {
            list.add(Codec)
        }
        if (State.trim().isNotEmpty()) {
            list.add(State)
        }
        if (Language.trim().isNotEmpty()) {
            list.add(Language)
        }
        return TextUtils.join(", ", list)
    }

    fun hasIcon(): Boolean {
        return !TextUtils.isEmpty(IconUrl)
    }

    private fun fixStationFields() {
        if (TextUtils.isEmpty(IconUrl.trim())) {
            IconUrl = ""
        }
    }

    fun toJson(): JSONObject? {
        val obj = JSONObject()
        return try {
            if (TextUtils.isEmpty(StationUuid)) {
                obj.put("id", StationId)
            } else {
                obj.put("stationuuid", StationUuid)
            }
            obj.put("changeuuid", ChangeUuid)
            obj.put("name", Name)
            obj.put("homepage", HomePageUrl)
            obj.put("url", StreamUrl)
            obj.put("favicon", IconUrl)
            obj.put("country", Country)
            obj.put("countrycode", CountryCode)
            obj.put("state", State)
            obj.put("tags", TagsAll)
            obj.put("language", Language)
            obj.put("clickcount", ClickCount)
            obj.put("clicktrend", ClickTrend)
            if (RefreshRetryCount > 0) {
                obj.put("refreshretrycount", RefreshRetryCount)
            }
            obj.put("votes", Votes)
            obj.put("bitrate", "" + Bitrate)
            obj.put("codec", Codec)
            obj.put("lastcheckok", if (Working) "1" else "0")
            obj.put("DeletedOnServer", if (DeletedOnServer) "1" else "0")
            obj
        } catch (e: JSONException) {
            Log.e(TAG, "toJson() $e")
            null
        }
    }

    fun refresh(httpClient: OkHttpClient, context: Context): Boolean {
        var success = false
        val refreshedStation = if (!TextUtils.isEmpty(StationUuid)) {
            Utils.getStationByUuid(httpClient, context, StationUuid)
        } else {
            Utils.getStationById(httpClient, context, StationId)
        }

        if (refreshedStation != null && refreshedStation.hasValidUuid()) {
            copyPropertiesFrom(refreshedStation)
            RefreshRetryCount = 0
            success = true
        } else if (Utils.hasAnyConnection(context)) {
            RefreshRetryCount++
        }
        return success
    }

    fun hasValidUuid(): Boolean {
        return !TextUtils.isEmpty(StationUuid)
    }

    fun isCustomStation(): Boolean {
        return StationUuid.startsWith(CUSTOM_UUID_PREFIX)
    }

    fun copyPropertiesFrom(station: DataRadioStation) {
        StationUuid = station.StationUuid
        StationId = station.StationId
        ChangeUuid = station.ChangeUuid
        Name = station.Name
        HomePageUrl = station.HomePageUrl
        StreamUrl = station.StreamUrl
        IconUrl = station.IconUrl
        Country = station.Country
        CountryCode = station.CountryCode
        State = station.State
        TagsAll = station.TagsAll
        Language = station.Language
        ClickCount = station.ClickCount
        ClickTrend = station.ClickTrend
        Votes = station.Votes
        RefreshRetryCount = station.RefreshRetryCount
        Bitrate = station.Bitrate
        Codec = station.Codec
        Working = station.Working
    }

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(Name)
        dest.writeString(StationUuid)
        dest.writeString(ChangeUuid)
        dest.writeString(StreamUrl)
        dest.writeString(HomePageUrl)
        dest.writeString(IconUrl)
        dest.writeString(Country)
        dest.writeString(CountryCode)
        dest.writeString(State)
        dest.writeString(TagsAll)
        dest.writeString(Language)
        dest.writeInt(ClickCount)
        dest.writeInt(ClickTrend)
        dest.writeInt(Votes)
        dest.writeInt(Bitrate)
        dest.writeString(Codec)
        dest.writeByte(if (Working) 1 else 0)
        dest.writeByte(if (Hls) 1 else 0)
        dest.writeString(playableUrl)
        dest.writeString(StationId)
    }

    fun interface ShortcutReadyListener {
        fun onShortcutReadyListener(shortcutInfo: ShortcutInfo)
    }

    fun prepareShortcut(ctx: Context, cb: ShortcutReadyListener) {
        val iconUrl = if (hasIcon()) IconUrl else Utils.resourceToUri(ctx.resources, R.drawable.ic_launcher).toString()
        ImageLoader.loadStationIconForBrowser(
            ctx,
            iconUrl,
            128,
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
            if (Build.VERSION.SDK_INT >= 25) {
                val playByUUIDintent = Intent(
                    MediaSessionCallback.ACTION_PLAY_STATION_BY_UUID,
                    null,
                    ctx,
                    ActivityMain::class.java
                )
                    .putExtra(MediaSessionCallback.EXTRA_STATION_UUID, station.StationUuid)
                val shortcut = ShortcutInfo.Builder(ctx.applicationContext, ctx.packageName + "/" + station.StationUuid)
                    .setShortLabel(formatShortcutLabel(station.Name))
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
        fun DecodeJson(result: String?): List<DataRadioStation> {
            val list = ArrayList<DataRadioStation>()
            if (result != null && TextUtils.isGraphic(result)) {
                try {
                    val jsonArray = JSONArray(result)
                    for (i in 0 until jsonArray.length()) {
                        try {
                            val anObject = jsonArray.getJSONObject(i)
                            val aStation = DataRadioStation()
                            aStation.Name = anObject.getString("name")
                            aStation.StreamUrl = ""
                            if (anObject.has("url")) {
                                aStation.StreamUrl = anObject.getString("url")
                            }
                            if (anObject.has("stationuuid")) {
                                aStation.StationUuid = anObject.getString("stationuuid")
                            }
                            if (!aStation.hasValidUuid()) {
                                aStation.StationId = anObject.getString("id")
                            }
                            if (anObject.has("changeuuid")) {
                                aStation.ChangeUuid = anObject.getString("changeuuid")
                            }
                            aStation.Votes = anObject.getInt("votes")
                            if (anObject.has("refreshretrycount")) {
                                aStation.RefreshRetryCount = anObject.getInt("refreshretrycount")
                            } else {
                                aStation.RefreshRetryCount = 0
                            }
                            aStation.HomePageUrl = anObject.getString("homepage")
                            aStation.TagsAll = anObject.getString("tags")
                            aStation.Country = anObject.getString("country")
                            if (anObject.has("countrycode")) {
                                aStation.CountryCode = anObject.getString("countrycode")
                            }
                            aStation.State = anObject.getString("state")
                            aStation.IconUrl = anObject.getString("favicon")
                            aStation.Language = anObject.getString("language")
                            aStation.ClickCount = anObject.getInt("clickcount")
                            if (anObject.has("clicktrend")) {
                                aStation.ClickTrend = anObject.getInt("clicktrend")
                            }
                            if (anObject.has("bitrate")) {
                                aStation.Bitrate = anObject.getInt("bitrate")
                            }
                            if (anObject.has("codec")) {
                                aStation.Codec = anObject.getString("codec")
                            }
                            if (anObject.has("lastcheckok")) {
                                aStation.Working = anObject.getInt("lastcheckok") != 0
                            }
                            if (anObject.has("ssl_error")) {
                                aStation.SslError = anObject.optInt("ssl_error", 0) != 0
                            }
                            if (anObject.has("url_resolved")) {
                                aStation.StreamUrlResolved = anObject.optString("url_resolved", "")
                                if (aStation.StreamUrl.isBlank() && aStation.StreamUrlResolved.isNotBlank()) {
                                    aStation.StreamUrl = aStation.StreamUrlResolved
                                }
                            }
                            if (anObject.has("hls")) {
                                aStation.Hls = anObject.getInt("hls") != 0
                            }
                            if (anObject.has("DeletedOnServer")) {
                                aStation.DeletedOnServer = anObject.getInt("DeletedOnServer") != 0
                            }

                            aStation.fixStationFields()
                            list.add(aStation)
                        } catch (e: JSONException) {
                            Log.e(TAG, "DecodeJson() #2 $e")
                        }
                    }
                } catch (e: JSONException) {
                    Log.e(TAG, "DecodeJson() #1 $e")
                }
            }
            return list
        }

        @JvmStatic
        fun DecodeJsonSingle(result: String?): DataRadioStation? {
            if (result != null && TextUtils.isGraphic(result)) {
                try {
                    val anObject = JSONObject(result)
                    val aStation = DataRadioStation()
                    aStation.Name = anObject.getString("name")
                    aStation.StreamUrl = ""
                    if (anObject.has("url")) {
                        aStation.StreamUrl = anObject.getString("url")
                    }
                    if (anObject.has("stationuuid")) {
                        aStation.StationUuid = anObject.getString("stationuuid")
                    }
                    if (!aStation.hasValidUuid()) {
                        aStation.StationId = anObject.getString("id")
                    }
                    if (anObject.has("changeuuid")) {
                        aStation.ChangeUuid = anObject.getString("changeuuid")
                    }
                    aStation.Votes = anObject.getInt("votes")
                    if (anObject.has("refreshretrycount")) {
                        aStation.RefreshRetryCount = anObject.getInt("refreshretrycount")
                    } else {
                        aStation.RefreshRetryCount = 0
                    }
                    aStation.HomePageUrl = anObject.getString("homepage")
                    aStation.TagsAll = anObject.getString("tags")
                    aStation.Country = anObject.getString("country")
                    if (anObject.has("countrycode")) {
                        aStation.CountryCode = anObject.getString("countrycode")
                    }
                    aStation.State = anObject.getString("state")
                    aStation.IconUrl = anObject.getString("favicon")
                    aStation.Language = anObject.getString("language")
                    aStation.ClickCount = anObject.getInt("clickcount")
                    if (anObject.has("clicktrend")) {
                        aStation.ClickTrend = anObject.getInt("clicktrend")
                    }
                    if (anObject.has("bitrate")) {
                        aStation.Bitrate = anObject.getInt("bitrate")
                    }
                    if (anObject.has("codec")) {
                        aStation.Codec = anObject.getString("codec")
                    }
                    if (anObject.has("lastcheckok")) {
                        aStation.Working = anObject.getInt("lastcheckok") != 0
                    }
                    if (anObject.has("ssl_error")) {
                        aStation.SslError = anObject.optInt("ssl_error", 0) != 0
                    }
                    if (anObject.has("url_resolved")) {
                        aStation.StreamUrlResolved = anObject.optString("url_resolved", "")
                        if (aStation.StreamUrl.isBlank() && aStation.StreamUrlResolved.isNotBlank()) {
                            aStation.StreamUrl = aStation.StreamUrlResolved
                        }
                    }
                    if (anObject.has("DeletedOnServer")) {
                        aStation.DeletedOnServer = anObject.getInt("DeletedOnServer") != 0
                    }

                    aStation.fixStationFields()
                    return aStation
                } catch (e: JSONException) {
                    Log.e(TAG, "DecodeJsonSingle() $e")
                }
            }
            return null
        }

        const val CUSTOM_UUID_PREFIX = "custom-"
        const val MAX_SHORTCUT_LABEL_LENGTH = 22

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
                StationUuid = "$CUSTOM_UUID_PREFIX$deterministicId"
                Name = cleanName
                StreamUrl = cleanUrl
                playableUrl = cleanUrl
                TagsAll = tags.trim()
                IconUrl = iconUrl.trim()
                Working = true
            }
        }
    }
}
