package io.github.antonldev.radiodroid3.players.mpd.tasks

import io.github.antonldev.radiodroid3.players.mpd.MPDAsyncTask

class MPDResumeTask(failureCallback: FailureCallback?) : MPDAsyncTask() {
    init {
        setStages(
            arrayOf(
                okReadStage(),
                statusReadStage(false)
            ),
            arrayOf(
                WriteStage { _, bufferedWriter ->
                    bufferedWriter.write("command_list_begin\npause 0\nstatus\ncommand_list_end\n")
                    true
                }
            ),
            failureCallback
        )
    }
}
