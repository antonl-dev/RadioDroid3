package io.github.antonldev.radiodroid3.players.mpd

class MPDServerData {
    enum class Status {
        Idle,
        Paused,
        Playing
    }

    // Persistent data
    @JvmField var id: Int = -1
    @JvmField var name: String
    @JvmField var hostname: String
    @JvmField var port: Int = 0
    @JvmField var password: String?

    // Runtime status
    @JvmField var isReachable: Boolean = false
    @JvmField var status: Status = Status.Idle
    @JvmField var volume: Int = 0
    @JvmField var connected: Boolean = false

    constructor(name: String, hostname: String, port: Int, password: String?) {
        this.name = name
        this.hostname = hostname
        this.port = port
        this.password = password
    }

    constructor(other: MPDServerData) {
        this.id = other.id
        this.name = other.name
        this.hostname = other.hostname
        this.password = other.password
        this.port = other.port
        this.isReachable = other.isReachable
        this.status = other.status
        this.volume = other.volume
        this.connected = other.connected
    }

    fun updateStatus(str: String) {
        val statusMap = HashMap<String, String>()
        val lines = str.split(Regex("\\R"))
        for (line in lines) {
            val keyAndValue = line.split(": ", limit = 2)
            if (keyAndValue.size == 2) {
                statusMap[keyAndValue[0]] = keyAndValue[1]
            }
        }

        volume = statusMap["volume"]?.toIntOrNull() ?: 0

        statusMap["state"]?.let { stateStr ->
            status = when (stateStr) {
                "stop" -> Status.Idle
                "pause" -> Status.Paused
                "play" -> Status.Playing
                else -> status
            }
        }

        connected = true
    }

    fun contentEquals(o: MPDServerData?): Boolean {
        if (o == null) return false
        if (id != o.id) return false
        if (port != o.port) return false
        if (isReachable != o.isReachable) return false
        if (volume != o.volume) return false
        if (connected != o.connected) return false
        if (password != o.password) return false
        if (name != o.name) return false
        if (hostname != o.hostname) return false
        return status == o.status
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as MPDServerData
        return id == that.id
    }

    override fun hashCode(): Int {
        return id
    }
}
