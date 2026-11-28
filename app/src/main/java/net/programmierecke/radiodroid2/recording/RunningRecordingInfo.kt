package net.programmierecke.radiodroid2.recording

import android.net.Uri
import java.io.OutputStream

class RunningRecordingInfo {
    var recordable: Recordable? = null
    var title: String? = null
    var fileName: String? = null
    var outputStream: OutputStream? = null
    var bytesWritten: Long = 0
    var mediaStoreUri: Uri? = null
}
