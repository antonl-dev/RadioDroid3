package net.programmierecke.radiodroid2.playlist

import java.io.BufferedReader
import java.io.IOException
import java.io.StringReader
import java.net.MalformedURLException
import java.net.URL

class PlaylistM3U(private val path: URL, private val fullText: String) {
    private var extended = false
    private val entryList = ArrayList<PlaylistM3UEntry>()
    private var header: String? = null

    init {
        decode()
    }

    private fun decode() {
        val lines = getLines()
        for (line in lines) {
            try {
                decodeLine(line)
            } catch (_: MalformedURLException) {
            }
        }
    }

    @Throws(MalformedURLException::class)
    private fun resolveToBase(file: String): URL {
        val oldPath = path.path
        val filePath = getBasePath(oldPath) + "/" + file
        return URL(path.protocol, path.host, path.port, filePath)
    }

    @Throws(MalformedURLException::class)
    private fun decodeLine(line: String) {
        if (line.startsWith(EXTENDED)) {
            extended = true
        } else if (line.startsWith(COMMENTMARKER)) {
            if (extended) {
                header = line
            }
        } else {
            val lineLower = line.lowercase()
            if (lineLower.startsWith("http://") || lineLower.startsWith("https://")) {
                entryList.add(PlaylistM3UEntry(header, line))
            } else {
                entryList.add(PlaylistM3UEntry(header, resolveToBase(line).toString()))
            }
            header = null
        }
    }

    private fun getBasePath(fullPath: String): String {
        val sep = fullPath.lastIndexOf('/')
        return if (sep >= 0) fullPath.substring(0, sep) else ""
    }

    private fun getLines(): Array<String> {
        val br = BufferedReader(StringReader(fullText))
        val list = ArrayList<String>()
        try {
            var line: String?
            while (br.readLine().also { line = it } != null) {
                list.add(line!!)
            }
        } catch (_: IOException) {
        }
        return list.toTypedArray()
    }

    fun getEntries(): Array<PlaylistM3UEntry> {
        return entryList.toTypedArray()
    }

    companion object {
        internal const val COMMENTMARKER = "#"
        internal const val EXTENDED = "#EXTM3U"
    }
}
