package io.github.antonldev.radiodroid3.recording

interface RecordableListener {
    fun onBytesAvailable(buffer: ByteArray, offset: Int, length: Int)
    fun onRecordingEnded()
}
