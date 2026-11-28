package net.programmierecke.radiodroid2.players.mpd

import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.util.LinkedList

open class MPDAsyncTask : Runnable {

    fun interface ReadStage {
        fun onRead(task: MPDAsyncTask, result: String): Boolean
    }

    fun interface WriteStage {
        @Throws(IOException::class)
        fun onWrite(task: MPDAsyncTask, bufferedWriter: BufferedWriter): Boolean
    }

    fun interface FailureCallback {
        fun onFailure(task: MPDAsyncTask)
    }

    private var readStages: LinkedList<ReadStage> = LinkedList()
    private var writeStages: LinkedList<WriteStage> = LinkedList()
    private var failureCallback: FailureCallback? = null

    private var timeoutMs: Long = 0

    private lateinit var mpdServerData: MPDServerData
    private lateinit var mpdClient: MPDClient

    protected fun setStages(
        readStages: Array<ReadStage>,
        writeStages: Array<WriteStage>,
        failureCallback: FailureCallback?
    ) {
        this.readStages = LinkedList(readStages.toList())
        this.writeStages = LinkedList(writeStages.toList())
        this.failureCallback = failureCallback
    }

    protected fun setTimeout(timeoutMs: Long) {
        this.timeoutMs = timeoutMs
    }

    protected fun fail() {
        failureCallback?.onFailure(this)
    }

    override fun run() {
        try {
            val password = mpdServerData.password
            if (!password.isNullOrEmpty()) {
                this.readStages.addFirst(okReadStage())
                this.writeStages.addFirst(loginWriteStage(password))
            }

            val s = Socket()
            s.connect(InetSocketAddress(mpdServerData.hostname, mpdServerData.port), timeoutMs.toInt())
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))

            onConnected(reader, writer)

            reader.close()
            writer.close()
            s.close()
        } catch (ex: IOException) {
            fail()
        }
    }

    @Throws(IOException::class)
    private fun onConnected(reader: BufferedReader, writer: BufferedWriter) {
        val readBuffer = CharBuffer.allocate(1024)
        var c = true
        while (c) {
            readBuffer.clear()

            val readStage = this.readStages.poll()
            c = if (readStage != null) {
                reader.read(readBuffer)
                readBuffer.position(0)
                Log.d(TAG, readBuffer.toString())
                readStage.onRead(this, readBuffer.toString())
            } else {
                false
            }

            if (c) {
                val writeStage = this.writeStages.poll()
                c = if (writeStage != null) {
                    val result = writeStage.onWrite(this, writer)
                    writer.flush()
                    result
                } else {
                    false
                }
            }
        }
    }

    fun setParams(mpdClient: MPDClient, mpdServerData: MPDServerData) {
        this.mpdClient = mpdClient
        this.mpdServerData = MPDServerData(mpdServerData)
    }

    fun getMpdServerData(): MPDServerData {
        return mpdServerData
    }

    fun notifyServerUpdated() {
        mpdClient.notifyServerUpdate(mpdServerData)
    }

    companion object {
        private const val TAG = "MPDAsyncTask"

        @JvmStatic
        protected fun okReadStage(): ReadStage {
            return ReadStage { task, result ->
                val ok = result.startsWith("OK")
                if (!ok) {
                    task.fail()
                }
                ok
            }
        }

        @JvmStatic
        protected fun statusWriteStage(): WriteStage {
            return WriteStage { _, bufferedWriter ->
                bufferedWriter.write("status\n")
                true
            }
        }

        @JvmStatic
        protected fun loginWriteStage(password: String): WriteStage {
            return WriteStage { _, bufferedWriter ->
                bufferedWriter.write("password $password\n")
                true
            }
        }

        @JvmStatic
        protected fun statusReadStage(c: Boolean): ReadStage {
            return ReadStage { task, result ->
                task.getMpdServerData().updateStatus(result)
                task.notifyServerUpdated()
                c
            }
        }
    }
}
