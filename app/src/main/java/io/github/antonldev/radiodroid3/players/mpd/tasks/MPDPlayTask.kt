package io.github.antonldev.radiodroid3.players.mpd.tasks

import io.github.antonldev.radiodroid3.players.mpd.MPDAsyncTask

class MPDPlayTask(url: String, failureCallback: FailureCallback?) : MPDAsyncTask() {
    private var songId = -1

    init {
        setStages(
            arrayOf(
                okReadStage(),
                ReadStage { _, result ->
                    if (result.startsWith("Id:")) {
                        songId = result.removePrefix("Id:").substringBefore("\n").trim().toInt()
                    }
                    true
                },
                statusReadStage(false)
            ),
            arrayOf(
                WriteStage { _, bufferedWriter ->
                    bufferedWriter.write("addid $url\n")
                    true
                },
                WriteStage { _, bufferedWriter ->
                    bufferedWriter.write("command_list_begin\nplayid $songId\nstatus\ncommand_list_end\n")
                    true
                }
            ),
            failureCallback
        )
    }
}
