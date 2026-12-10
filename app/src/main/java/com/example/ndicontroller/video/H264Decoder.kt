package com.example.ndicontroller.video

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import android.view.Surface

/** Hardware H.264 decoder rendering straight to a [Surface]. Feed it Annex-B access units. */
class H264Decoder(private val surface: Surface, private val onFirstFrame: () -> Unit) {
    private var codec: MediaCodec? = null
    private var drainThread: Thread? = null
    @Volatile private var running = false

    fun start(width: Int = 1920, height: Int = 1080) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
        if (Build.VERSION.SDK_INT >= 30) format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        format.setInteger(MediaFormat.KEY_PRIORITY, 0) // real-time
        val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        c.configure(format, surface, null, 0)
        c.start()
        codec = c
        running = true
        drainThread = Thread({ drain(c) }, "h264-drain").also { it.start() }
    }

    /** Returns false if the decoder had no free input buffer (frame dropped). */
    fun queue(data: ByteArray, rtpTimestamp: Long): Boolean {
        val c = codec ?: return false
        return try {
            val index = c.dequeueInputBuffer(20_000)
            if (index < 0) return false
            val buf = c.getInputBuffer(index) ?: return false
            buf.clear()
            if (data.size > buf.capacity()) { c.queueInputBuffer(index, 0, 0, 0, 0); return false }
            buf.put(data)
            c.queueInputBuffer(index, 0, data.size, rtpTimestamp * 100 / 9, 0) // 90 kHz -> microseconds
            true
        } catch (e: Exception) {
            Log.w(TAG, "queue failed", e)
            false
        }
    }

    private fun drain(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var first = true
        while (running) {
            try {
                val index = c.dequeueOutputBuffer(info, 10_000)
                if (index >= 0) {
                    c.releaseOutputBuffer(index, true)
                    if (first) { first = false; onFirstFrame() }
                }
            } catch (e: Exception) {
                if (running) Log.w(TAG, "drain failed", e)
                return
            }
        }
    }

    fun stop() {
        running = false
        drainThread?.join(500)
        drainThread = null
        try { codec?.stop() } catch (_: Exception) {}
        try { codec?.release() } catch (_: Exception) {}
        codec = null
    }

    private companion object { const val TAG = "H264Decoder" }
}
