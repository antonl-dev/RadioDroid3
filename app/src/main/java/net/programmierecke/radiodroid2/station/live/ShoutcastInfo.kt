package net.programmierecke.radiodroid2.station.live

import android.os.Parcel
import android.os.Parcelable
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.icy.IcyHeaders
import net.programmierecke.radiodroid2.Utils.parseIntWithDefault
import okhttp3.Response
import java.util.LinkedHashMap

@UnstableApi
class ShoutcastInfo : Parcelable {
    @JvmField var metadataOffset: Int = 0
    @JvmField var bitrate: Int = 0
    @JvmField var audioInfo: String? = null
    @JvmField var audioDesc: String? = null
    @JvmField var audioGenre: String? = null
    @JvmField var audioName: String? = null
    @JvmField var audioHomePage: String? = null
    @JvmField var serverName: String? = null
    @JvmField var serverPublic: Boolean = false
    @JvmField var channels: Int = 0
    @JvmField var sampleRate: Int = 0

    constructor()

    constructor(icyHeaders: IcyHeaders) {
        bitrate = icyHeaders.bitrate
        audioGenre = icyHeaders.genre
        serverPublic = icyHeaders.isPublic
        audioName = icyHeaders.name
        audioHomePage = icyHeaders.url
    }

    protected constructor(`in`: Parcel) {
        metadataOffset = `in`.readInt()
        bitrate = `in`.readInt()
        audioInfo = `in`.readString()
        audioDesc = `in`.readString()
        audioGenre = `in`.readString()
        audioName = `in`.readString()
        audioHomePage = `in`.readString()
        serverName = `in`.readString()
        serverPublic = `in`.readByte().toInt() != 0
        channels = `in`.readInt()
        sampleRate = `in`.readInt()
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(metadataOffset)
        dest.writeInt(bitrate)
        dest.writeString(audioInfo)
        dest.writeString(audioDesc)
        dest.writeString(audioGenre)
        dest.writeString(audioName)
        dest.writeString(audioHomePage)
        dest.writeString(serverName)
        dest.writeByte(if (serverPublic) 1 else 0)
        dest.writeInt(channels)
        dest.writeInt(sampleRate)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ShoutcastInfo> = object : Parcelable.Creator<ShoutcastInfo> {
            override fun createFromParcel(`in`: Parcel): ShoutcastInfo {
                return ShoutcastInfo(`in`)
            }

            override fun newArray(size: Int): Array<ShoutcastInfo?> {
                return arrayOfNulls(size)
            }
        }

        @JvmStatic
        fun Decode(response: Response): ShoutcastInfo? {
            val info = ShoutcastInfo()
            info.metadataOffset = parseIntWithDefault(response.header("icy-metaint"), 0)
            info.bitrate = parseIntWithDefault(response.header("icy-br"), 0)
            info.audioInfo = response.header("ice-audio-info")
            info.audioDesc = response.header("icy-description")
            info.audioGenre = response.header("icy-genre")
            info.audioName = response.header("icy-name")
            info.audioHomePage = response.header("icy-url")
            info.serverName = response.header("Server")
            info.serverPublic = parseIntWithDefault(response.header("icy-pub"), 0) > 0

            info.audioInfo?.let { audioInfo ->
                val audioInfoParams = splitAudioInfo(audioInfo)
                info.channels = parseIntWithDefault(audioInfoParams["ice-channels"], 0)
                if (info.channels == 0) {
                    info.channels = parseIntWithDefault(audioInfoParams["channels"], 0)
                }

                info.sampleRate = parseIntWithDefault(audioInfoParams["ice-samplerate"], 0)
                if (info.sampleRate == 0) {
                    info.sampleRate = parseIntWithDefault(audioInfoParams["samplerate"], 0)
                }

                if (info.bitrate == 0) {
                    info.bitrate = parseIntWithDefault(audioInfoParams["ice-bitrate"], 0)
                    if (info.bitrate == 0) {
                        info.bitrate = parseIntWithDefault(audioInfoParams["bitrate"], 0)
                    }
                }
            }

            if (info.metadataOffset == 0) {
                return null
            }

            return info
        }

        private fun splitAudioInfo(audioInfo: String): Map<String, String> {
            val params = LinkedHashMap<String, String>()
            val pairs = audioInfo.split(";")
            for (pair in pairs) {
                val idx = pair.indexOf("=")
                if (idx != -1) {
                    params[pair.substring(0, idx)] = pair.substring(idx + 1)
                }
            }
            return params
        }
    }
}
