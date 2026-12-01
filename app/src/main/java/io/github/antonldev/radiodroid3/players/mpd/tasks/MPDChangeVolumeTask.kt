package io.github.antonldev.radiodroid3.players.mpd.tasks

import android.annotation.SuppressLint
import io.github.antonldev.radiodroid3.players.mpd.MPDAsyncTask
import io.github.antonldev.radiodroid3.players.mpd.MPDServerData

@SuppressLint("DefaultLocale")
class MPDChangeVolumeTask(
    deltaVolume: Int,
    failureCallback: FailureCallback?,
    server: MPDServerData?
) : MPDAsyncTask() {
    init {
        setStages(
            arrayOf(
                okReadStage(),
                statusReadStage(true),
                ReadStage { task, result ->
                    task.getMpdServerData().updateStatus(result)
                    task.notifyServerUpdated()
                    false
                }
            ),
            arrayOf(
                statusWriteStage(),
                WriteStage { task, bufferedWriter ->
                    val newVolume = (task.getMpdServerData().volume + deltaVolume).coerceIn(0, 100)
                    bufferedWriter.write(String.format("command_list_begin\nsetvol %d\nstatus\ncommand_list_end\n", newVolume))
                    true
                }
            ),
            failureCallback
        )
    }
}
