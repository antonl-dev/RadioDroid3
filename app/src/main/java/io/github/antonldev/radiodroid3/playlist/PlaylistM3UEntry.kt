package io.github.antonldev.radiodroid3.playlist

import android.util.Log
import io.github.antonldev.radiodroid3.BuildConfig

class PlaylistM3UEntry {
    internal var header: String?
    var content: String
        private set
    var length: Int = -1
        private set
    var title: String? = null
        private set
    var bitrate: Int = -1
        private set
    var programId: Int = -1
        private set
    var isStreamInformation: Boolean = false
        private set

    constructor(header: String?, content: String) {
        this.header = header
        this.content = content
        decode()
    }

    constructor(content: String) {
        this.header = null
        this.content = content
    }

    internal fun decode() {
        val hdr = header ?: return
        if (hdr.startsWith(EXTINF)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "found EXTINF:$hdr")
            }
            val attributes = hdr.substring(EXTINF.length)
            val sep = attributes.indexOf(",")
            if (sep >= 0) {
                val timeStr = attributes.substring(0, sep)
                length = timeStr.trim().toIntOrNull() ?: -1
                title = attributes.substring(sep + 1)
            }
        } else if (hdr.startsWith(STREAMINF)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "found STREAMINFO:$hdr")
            }
            isStreamInformation = true
            val attributes = hdr.substring(STREAMINF.length)
            val attributesList = attributes.split(",")
            for (attr in attributesList) {
                if (attr.startsWith(STREAMINF_BANDWIDTH)) {
                    val paramStr = attr.substring(STREAMINF_BANDWIDTH.length)
                    bitrate = paramStr.trim().toIntOrNull() ?: -1
                }
                if (attr.startsWith(STREAMINF_PROGRAM)) {
                    val paramStr = attr.substring(STREAMINF_PROGRAM.length)
                    programId = paramStr.trim().toIntOrNull() ?: -1
                }
            }
        }
    }

    companion object {
        internal const val EXTINF = "#EXTINF:"
        internal const val STREAMINF = "#EXT-X-STREAM-INF:"
        internal const val STREAMINF_PROGRAM = "PROGRAM-ID="
        internal const val STREAMINF_BANDWIDTH = "BANDWIDTH="
        internal const val STREAMINF_CODECS = "CODECS="
        internal const val TAG = "M3U"
    }
}
