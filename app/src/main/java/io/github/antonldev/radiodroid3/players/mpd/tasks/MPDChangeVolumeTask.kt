package io.github.antonldev.radiodroid3.players.mpd.tasks

import io.github.antonldev.radiodroid3.players.mpd.MPDAsyncTask
import java.util.Locale

class MPDChangeVolumeTask(
    deltaVolume: Int,
    failureCallback: FailureCallback?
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
                    val newVolume = (task.getMpdServerData().volume + deltaVolume).coerceIn(0, MAX_VOLUME_PERCENT)
                    bufferedWriter.write(
                        String.format(
                            Locale.ROOT,
                            "command_list_begin\nsetvol %d\nstatus\ncommand_list_end\n",
                            newVolume
                        )
                    )
                    true
                }
            ),
            failureCallback
        )
    }

    companion object {
        private const val MAX_VOLUME_PERCENT = 100
    }
}
