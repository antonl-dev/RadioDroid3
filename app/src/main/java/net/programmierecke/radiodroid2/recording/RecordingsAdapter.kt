package net.programmierecke.radiodroid2.recording

import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.RecyclerView
import net.programmierecke.radiodroid2.BuildConfig
import net.programmierecke.radiodroid2.R
import java.io.File

class RecordingsAdapter(private val context: Context) :
    RecyclerView.Adapter<RecordingsAdapter.RecordingItemViewHolder>() {

    inner class RecordingItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val viewRoot: ViewGroup = itemView as ViewGroup
        val textViewTitle: TextView = itemView.findViewById(R.id.textViewTitle)
        val textViewTime: TextView = itemView.findViewById(R.id.textViewTime)
    }

    private var recordings: List<DataRecording>? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecordingItemViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val itemView = inflater.inflate(R.layout.list_item_recording, parent, false)
        return RecordingItemViewHolder(itemView)
    }

    override fun onBindViewHolder(holder: RecordingItemViewHolder, position: Int) {
        val recording = recordings!![position]

        holder.textViewTitle.text = recording.Name
        holder.viewRoot.setOnClickListener { openRecording(recording) }
    }

    fun setRecordings(recordings: List<DataRecording>) {
        val current = this.recordings
        if (current != null && recordings.size == current.size) {
            var same = true
            for (i in recordings.indices) {
                if (recordings[i] != current[i]) {
                    same = false
                    break
                }
            }

            if (same) {
                return
            }
        }

        this.recordings = recordings
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int {
        return recordings?.size ?: 0
    }

    internal fun openRecording(theData: DataRecording) {
        val path = "${RecordingsManager.getRecordDir()}/${theData.Name}"
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "play: $path")
        }

        val i = Intent(path).apply {
            action = Intent.ACTION_VIEW
        }

        val file = File(path)
        val fileUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        i.setDataAndType(fileUri, "audio/*")
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)

        context.startActivity(i)
    }

    companion object {
        const val TAG = "RecordingsAdapter"
    }
}
