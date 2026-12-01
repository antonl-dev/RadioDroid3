package io.github.antonldev.radiodroid3.station

/**
 * Parses M3U / M3U8 playlists supporting both RadioDroid `#RADIOBROWSERUUID:` entries
 * and standard `#EXTINF` or bare stream URLs without a RadioBrowser UUID.
 */
object M3uParser {

    const val M3U_UUID_PREFIX = "#RADIOBROWSERUUID:"
    private const val EXTINF_PREFIX = "#EXTINF:"

    data class Entry(
        val uuid: String? = null,
        val name: String? = null,
        val streamUrl: String? = null
    )

    fun parse(lines: Sequence<String>): List<Entry> {
        val entries = ArrayList<Entry>()
        var pendingUuid: String? = null
        var pendingName: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            when {
                line.startsWith(M3U_UUID_PREFIX) -> {
                    val nextUuid = line.substring(M3U_UUID_PREFIX.length).trim().takeIf { it.isNotEmpty() }
                    if (pendingUuid != null) {
                        // Previous #RADIOBROWSERUUID had no trailing URL line; preserve it as UUID-only entry.
                        entries.add(Entry(uuid = pendingUuid, name = pendingName, streamUrl = null))
                        pendingName = null
                    }
                    pendingUuid = nextUuid
                }

                line.startsWith(EXTINF_PREFIX) -> {
                    val commaIdx = line.indexOf(',')
                    if (commaIdx in 0 until line.length - 1) {
                        pendingName = line.substring(commaIdx + 1).trim().takeIf { it.isNotEmpty() }
                    }
                }

                line.startsWith("#") -> {
                    // Ignore other M3U directives (#EXTM3U, comments, etc.)
                }

                else -> {
                    entries.add(Entry(uuid = pendingUuid, name = pendingName, streamUrl = line))
                    pendingUuid = null
                    pendingName = null
                }
            }
        }

        if (pendingUuid != null) {
            entries.add(Entry(uuid = pendingUuid, name = pendingName, streamUrl = null))
        }

        return entries
    }
}
