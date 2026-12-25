package io.github.antonldev.radiodroid3.players.exoplayer

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.min

/**
 * Time-shift ring buffer for live radio (rewind feature).
 *
 * Wraps [IcyDataSource]. A single background reader thread continuously pulls the
 * live stream into a fixed-size ring buffer (retaining the most recent [capacityBytes],
 * i.e. exactly the raw bytes ExoPlayer would otherwise read, ICY metadata frames included).
 * ExoPlayer's own [read] always serves from the ring at its current read position,
 * which may lag behind the live edge after a backward seek.
 */
@UnstableApi
class RingBufferDataSource(
    private val delegate: IcyDataSource,
    private val capacityBytes: Int
) : DataSource {

    private val ring = ByteArray(capacityBytes)

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val lock = Object()

    /** How many bytes the live stream has produced so far (the live edge). Guarded by lock. */
    private var liveBytePos: Long = 0

    /** Oldest byte position still retained in the ring. Guarded by lock. */
    private var oldestRetainedBytePos: Long = 0

    /** ExoPlayer's current read position within the exposed window. Guarded by lock. */
    private var readBytePos: Long = 0

    /**
     * When >= 0, the position the next open() should read from instead of the DataSpec's
     * position. Set by [rewindBy] so a player restart resumes from the rewound point.
     */
    private var pendingReadPos: Long = -1

    // Latched "playback is rewound" flag: set on rewind, cleared on go-live.
    private var rewound = false

    // Byte-rate measurement, for mapping a rewind duration to a byte offset. Guarded by lock.
    private var firstByteWallClockMs: Long = 0

    // --- ICY metadata frame alignment ---
    private var metaint = 0
    private var nextSegmentBoundaryPos: Long = 0
    private var metaParseState = 0 // 0=in audio, 1=expect length byte, 2=in metadata
    private var metaBytesRemaining = 0
    private val segmentBoundaries = ArrayDeque<Long>()

    @Volatile
    private var started = false

    @Volatile
    private var closed = false

    @Volatile
    private var readerError: IOException? = null

    private var readerThread: Thread? = null

    /**
     * Provide the ICY metadata interval (bytes of audio between metadata frames) so the ring
     * can track frame boundaries for rewind alignment. Called once metadata size is known.
     * 0 disables alignment (no ICY metadata in the stream).
     */
    fun setMetaint(metaint: Int) {
        synchronized(lock) {
            this.metaint = metaint
            if (metaint > 0) {
                metaParseState = 0
                metaBytesRemaining = metaint
                nextSegmentBoundaryPos = liveBytePos
                segmentBoundaries.clear()
                segmentBoundaries.addLast(liveBytePos)
            }
        }
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        val requestedPos = dataSpec.position

        if (!started) {
            val result = delegate.open(dataSpec)
            synchronized(lock) {
                liveBytePos = requestedPos
                oldestRetainedBytePos = requestedPos
                readBytePos = requestedPos
            }
            startReaderThread()
            started = true
            return result
        }

        synchronized(lock) {
            val desired = if (pendingReadPos >= 0) pendingReadPos else requestedPos
            pendingReadPos = -1
            val clamped = max(oldestRetainedBytePos, min(desired, liveBytePos))
            if (clamped != desired) {
                Log.w(
                    TAG,
                    "open(): desired $desired clamped to $clamped (window $oldestRetainedBytePos..$liveBytePos)"
                )
            }
            readBytePos = clamped
        }
        return C.LENGTH_UNSET.toLong()
    }

    private fun startReaderThread() {
        val thread = Thread({
            val tmp = ByteArray(READ_CHUNK_BYTES)
            try {
                var reading = true
                while (!closed && reading) {
                    val n = try {
                        delegate.read(tmp, 0, tmp.size)
                    } catch (e: IOException) {
                        if (!closed) {
                            readerError = e
                        }
                        C.RESULT_END_OF_INPUT
                    }
                    if (n == C.RESULT_END_OF_INPUT || n < 0) {
                        reading = false
                    } else if (n > 0) {
                        synchronized(lock) {
                            appendToRing(tmp, 0, n)
                            lock.notifyAll()
                        }
                    }
                }
            } finally {
                try {
                    delegate.close()
                } catch (e: IOException) {
                    Log.w(TAG, "Error closing delegate in reader thread", e)
                }
                synchronized(lock) {
                    lock.notifyAll()
                }
            }
        }, "RadioRingBufferReader")
        thread.isDaemon = true
        thread.start()
        readerThread = thread
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (readLength == 0) {
            return 0
        }
        synchronized(lock) {
            while (liveBytePos <= readBytePos && !closed) {
                readerError?.let { throw it }
                try {
                    lock.wait()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted while waiting for live data", e)
                }
            }
            readerError?.let { throw it }

            var available = liveBytePos - readBytePos
            return if (available > 0) {
                if (readBytePos < oldestRetainedBytePos) {
                    readBytePos = oldestRetainedBytePos
                    available = liveBytePos - readBytePos
                }
                val toCopy = min(readLength.toLong(), available).toInt()
                val ringStart = (readBytePos % capacityBytes).toInt()
                val firstChunk = min(toCopy, capacityBytes - ringStart)
                System.arraycopy(ring, ringStart, buffer, offset, firstChunk)
                if (firstChunk < toCopy) {
                    System.arraycopy(ring, 0, buffer, offset + firstChunk, toCopy - firstChunk)
                }
                readBytePos += toCopy
                toCopy
            } else {
                C.RESULT_END_OF_INPUT
            }
        }
    }

    /**
     * Rewind the read cursor by [ms] of audio and return how many ms we actually moved back.
     */
    fun rewindBy(ms: Long): Long {
        synchronized(lock) {
            val bytesPerSecond = measuredBytesPerSecond()
            if (bytesPerSecond <= 0) {
                Log.w(TAG, "rewindBy: no byte-rate yet, cannot rewind")
                return 0
            }
            val rewindBytes = bytesPerSecond * ms / MS_PER_SECOND
            var target = max(oldestRetainedBytePos, readBytePos - rewindBytes)

            if (metaint > 0) {
                val snapped = snapToSegmentBoundary(target)
                target = if (snapped >= 0) {
                    snapped
                } else {
                    Log.w(TAG, "rewindBy: no segment boundary <= target, using oldest retained")
                    segmentBoundaries.peekFirst() ?: oldestRetainedBytePos
                }
            }

            val movedBytes = readBytePos - target
            pendingReadPos = target
            rewound = true
            val movedMs = movedBytes * MS_PER_SECOND / bytesPerSecond
            Log.d(TAG, "rewindBy: requested ${ms}ms, moved ${movedMs}ms")
            return movedMs
        }
    }

    /**
     * Jump the read cursor forward to the live edge (undo a rewind).
     */
    fun seekToLive(): Long {
        synchronized(lock) {
            if (!rewound) {
                return 0
            }
            val bytesPerSecond = measuredBytesPerSecond()
            var target = liveBytePos
            if (metaint > 0) {
                val snapped = snapToSegmentBoundary(target)
                if (snapped >= 0) {
                    target = snapped
                }
            }
            rewound = false
            pendingReadPos = target
            Log.d(TAG, "seekToLive: repositioning to live edge $target")
            val discardMs = if (bytesPerSecond > 0) {
                (liveBytePos - target) * MS_PER_SECOND / bytesPerSecond
            } else {
                1
            }
            return max(1, discardMs)
        }
    }

    /**
     * Whether playback is currently rewound (behind live).
     */
    val isBehindLive: Boolean
        get() = synchronized(lock) { rewound }

    private fun measuredBytesPerSecond(): Long {
        val elapsedMs = if (firstByteWallClockMs == 0L) 0L else System.currentTimeMillis() - firstByteWallClockMs
        return if (elapsedMs >= MS_PER_SECOND) liveBytePos * MS_PER_SECOND / elapsedMs else 0L
    }

    private fun trackFrameBoundaries(buffer: ByteArray, offset: Int, length: Int, startPos: Long) {
        if (metaint <= 0) {
            return
        }
        for (i in 0 until length) {
            val pos = startPos + i
            when (metaParseState) {
                0 -> {
                    if (--metaBytesRemaining == 0) {
                        metaParseState = 1
                    }
                }
                1 -> {
                    val lenByte = buffer[offset + i].toInt() and BYTE_MASK
                    if (lenByte == 0) {
                        recordSegmentStart(pos + 1)
                        metaParseState = 0
                        metaBytesRemaining = metaint
                    } else {
                        metaParseState = 2
                        metaBytesRemaining = lenByte * ICY_META_BLOCK_BYTES
                    }
                }
                2 -> {
                    if (--metaBytesRemaining == 0) {
                        recordSegmentStart(pos + 1)
                        metaParseState = 0
                        metaBytesRemaining = metaint
                    }
                }
            }
        }
    }

    private fun recordSegmentStart(pos: Long) {
        segmentBoundaries.addLast(pos)
        while (!segmentBoundaries.isEmpty() && segmentBoundaries.peekFirst()!! < oldestRetainedBytePos) {
            segmentBoundaries.pollFirst()
        }
    }

    private fun snapToSegmentBoundary(desired: Long): Long {
        var best: Long = -1
        for (b in segmentBoundaries) {
            if (b <= desired && b > best) {
                best = b
            }
        }
        return best
    }

    private fun appendToRing(buffer: ByteArray, offset: Int, length: Int) {
        if (firstByteWallClockMs == 0L) {
            firstByteWallClockMs = System.currentTimeMillis()
        }
        trackFrameBoundaries(buffer, offset, length, liveBytePos)
        if (length >= capacityBytes) {
            System.arraycopy(buffer, offset + length - capacityBytes, ring, 0, capacityBytes)
            liveBytePos += length
            oldestRetainedBytePos = liveBytePos - capacityBytes
            return
        }
        val ringStart = (liveBytePos % capacityBytes).toInt()
        val firstChunk = min(length, capacityBytes - ringStart)
        System.arraycopy(buffer, offset, ring, ringStart, firstChunk)
        if (firstChunk < length) {
            System.arraycopy(buffer, offset + firstChunk, ring, 0, length - firstChunk)
        }
        liveBytePos += length
        if (liveBytePos - oldestRetainedBytePos > capacityBytes) {
            oldestRetainedBytePos = liveBytePos - capacityBytes
        }
    }

    fun behindLiveBytes(): Long = synchronized(lock) { liveBytePos - readBytePos }

    val retainedBytes: Long
        get() = synchronized(lock) { liveBytePos - oldestRetainedBytePos }

    val rewindableMs: Long
        get() = synchronized(lock) {
            val bytesPerSecond = measuredBytesPerSecond()
            if (bytesPerSecond <= 0) {
                return 0
            }
            val rewindableBytes = readBytePos - oldestRetainedBytePos
            return rewindableBytes * MS_PER_SECOND / bytesPerSecond
        }

    override fun getUri(): Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

    override fun addTransferListener(transferListener: TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun close() {
        // IMPORTANT: media3 calls close() between seeks on the same DataSource instance.
        // Full teardown happens in release(), called by the player when playback ends.
    }

    /**
     * Fully tear down: stop the background reader and close the live connection.
     */
    fun release() {
        closed = true
        synchronized(lock) {
            lock.notifyAll()
        }
        readerThread?.interrupt()
    }

    companion object {
        private const val TAG = "RingBufferDataSource"
        private const val READ_CHUNK_BYTES = 16 * 1024
        private const val MS_PER_SECOND = 1000L
        private const val BYTE_MASK = 0xFF
        private const val ICY_META_BLOCK_BYTES = 16
    }
}
