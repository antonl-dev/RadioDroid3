package net.programmierecke.radiodroid2.utils

import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference

/**
 * Periodical refreshes which allows the object it refreshes be garbage collected
 */
class RefreshHandler {
    private val handler: Handler = Handler(Looper.getMainLooper())
    private var runnableDecorator: RunnableDecorator? = null

    fun executePeriodically(task: ObjectBoundRunnable<*>, interval: Long) {
        runnableDecorator?.let { handler.removeCallbacks(it) }

        val decorator = RunnableDecorator(task, interval)
        runnableDecorator = decorator
        handler.post(decorator)
    }

    fun cancel() {
        runnableDecorator?.let { handler.removeCallbacks(it) }
        runnableDecorator = null
    }

    private inner class RunnableDecorator(
        private val runnable: ObjectBoundRunnable<*>,
        private val interval: Long
    ) : Runnable {
        override fun run() {
            runnable.run()
            if (runnable.objectRef.get() != null && !runnable.terminate) {
                handler.postDelayed(this, interval)
            } else {
                handler.removeCallbacks(this)
                runnableDecorator = null
            }
        }
    }

    abstract class ObjectBoundRunnable<T>(obj: T) : Runnable {
        internal val objectRef: WeakReference<T> = WeakReference(obj)
        internal var terminate: Boolean = false

        override fun run() {
            val obj = objectRef.get()
            if (obj != null) {
                run(obj)
            }
        }

        protected fun terminate() {
            terminate = true
        }

        protected abstract fun run(obj: T)
    }
}
