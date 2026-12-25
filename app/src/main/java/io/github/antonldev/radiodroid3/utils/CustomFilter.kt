package io.github.antonldev.radiodroid3.utils

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Message
import android.os.Process
import android.util.Log

/**
 * This is a copy of [CustomFilter] with @hide removed from delayer.
 */
abstract class CustomFilter {
    private var mThreadHandler: Handler? = null
    private val mResultHandler: Handler = ResultsHandler(Looper.getMainLooper())
    private var mDelayer: Delayer? = null
    private val mLock = Any()

    /**
     * Provide an interface that decides how long to delay the message for a given query. Useful
     * for heuristics such as posting a delay for the delete key to avoid doing any work while the
     * user holds down the delete key.
     *
     * @param delayer The delayer.
     */
    fun setDelayer(delayer: Delayer?) {
        synchronized(mLock) {
            mDelayer = delayer
        }
    }

    /**
     * Starts an asynchronous filtering operation. Calling this method
     * cancels all previous non-executed filtering requests and posts a new
     * filtering request that will be executed later.
     *
     * @param constraint the constraint used to filter the data
     * @see filter
     */
    fun filter(constraint: CharSequence?) {
        filter(constraint, null)
    }

    /**
     * Starts an asynchronous filtering operation. Calling this method
     * cancels all previous non-executed filtering requests and posts a new
     * filtering request that will be executed later.
     *
     * Upon completion, the listener is notified.
     *
     * @param constraint the constraint used to filter the data
     * @param listener a listener notified upon completion of the operation
     */
    fun filter(constraint: CharSequence?, listener: FilterListener?) {
        synchronized(mLock) {
            if (mThreadHandler == null) {
                val thread = HandlerThread(THREAD_NAME, Process.THREAD_PRIORITY_BACKGROUND)
                thread.start()
                mThreadHandler = RequestHandler(thread.looper)
            }

            val delay = mDelayer?.getPostingDelay(constraint) ?: 0L
            val handler = mThreadHandler ?: return
            val message = handler.obtainMessage(FILTER_TOKEN)

            // make sure we use an immutable copy of the constraint, so that
            // it doesn't change while the filter operation is in progress
            val args = RequestArguments(
                constraint = constraint?.toString(),
                listener = listener
            )
            message.obj = args

            handler.removeMessages(FILTER_TOKEN)
            handler.removeMessages(FINISH_TOKEN)
            handler.sendMessageDelayed(message, delay)
        }
    }

    /**
     * Invoked in a worker thread to filter the data according to the constraint.
     */
    protected abstract fun performFiltering(constraint: CharSequence?): FilterResults

    /**
     * Invoked in the UI thread to publish the filtering results in the user interface.
     */
    protected abstract fun publishResults(constraint: CharSequence?, results: FilterResults?)

    /**
     * Converts a value from the filtered set into a CharSequence.
     */
    open fun convertResultToString(resultValue: Any?): CharSequence {
        return resultValue?.toString() ?: ""
    }

    /**
     * Holds the results of a filtering operation.
     */
    protected class FilterResults {
        @JvmField
        var values: Any? = null

        @JvmField
        var count: Int = 0
    }

    /**
     * Listener used to receive a notification upon completion of a filtering operation.
     */
    fun interface FilterListener {
        fun onFilterComplete(count: Int)
    }

    private inner class RequestHandler(looper: Looper) : Handler(looper) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                FILTER_TOKEN -> {
                    val args = msg.obj as RequestArguments
                    try {
                        args.results = performFiltering(args.constraint)
                    } catch (e: IllegalStateException) {
                        args.results = FilterResults()
                        Log.w(LOG_TAG, "An exception occured during performFiltering()!", e)
                    } catch (e: IllegalArgumentException) {
                        args.results = FilterResults()
                        Log.w(LOG_TAG, "An exception occured during performFiltering()!", e)
                    } catch (e: java.io.IOException) {
                        args.results = FilterResults()
                        Log.w(LOG_TAG, "An exception occured during performFiltering()!", e)
                    } finally {
                        val message = mResultHandler.obtainMessage(msg.what)
                        message.obj = args
                        message.sendToTarget()
                    }

                    synchronized(mLock) {
                        mThreadHandler?.let { handler ->
                            val finishMessage = handler.obtainMessage(FINISH_TOKEN)
                            handler.sendMessageDelayed(finishMessage, THREAD_FINISH_DELAY_MS)
                        }
                    }
                }

                FINISH_TOKEN -> {
                    synchronized(mLock) {
                        mThreadHandler?.let { handler ->
                            handler.looper.quit()
                            mThreadHandler = null
                        }
                    }
                }
            }
        }
    }

    private inner class ResultsHandler(looper: Looper) : Handler(looper) {
        override fun handleMessage(msg: Message) {
            val args = msg.obj as RequestArguments
            publishResults(args.constraint, args.results)
            args.listener?.let { listener ->
                val count = args.results?.count ?: -1
                listener.onFilterComplete(count)
            }
        }
    }

    private class RequestArguments(
        val constraint: CharSequence?,
        val listener: FilterListener?
    ) {
        var results: FilterResults? = null
    }

    fun interface Delayer {
        fun getPostingDelay(constraint: CharSequence?): Long
    }

    companion object {
        private const val LOG_TAG = "CustomFilter"
        private const val THREAD_NAME = "CustomFilter"
        private const val FILTER_TOKEN = 0xD0D0F00D.toInt()
        private const val FINISH_TOKEN = 0xDEADBEEF.toInt()
        private const val THREAD_FINISH_DELAY_MS = 3000L
    }
}
