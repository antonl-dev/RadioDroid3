package net.programmierecke.radiodroid2.players.mpd.tasks

import net.programmierecke.radiodroid2.players.mpd.MPDAsyncTask

class MPDStopTask(failureCallback: FailureCallback?) : MPDAsyncTask() {
    init {
        setStages(
            arrayOf(
                okReadStage(),
                statusReadStage(false)
            ),
            arrayOf(
                WriteStage { _, bufferedWriter ->
                    bufferedWriter.write("command_list_begin\nstop\nstatus\ncommand_list_end\n")
                    true
                }
            ),
            failureCallback
        )
    }
}
