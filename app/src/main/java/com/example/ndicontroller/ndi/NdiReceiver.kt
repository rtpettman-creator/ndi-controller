package com.example.ndicontroller.ndi

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class VideoFrame(val bitmap: Bitmap, val tick: Long)

/**
 * Receives video from one NDI source on a background thread and exposes PTZ calls for it.
 * Video frames alternate between two bitmaps so the UI never draws the one being written.
 */
class NdiReceiver {
    private val lock = Any()
    private var handle = 0L
    private var thread: Thread? = null
    @Volatile private var running = false

    private val _frame = MutableStateFlow<VideoFrame?>(null)
    val frame: StateFlow<VideoFrame?> = _frame

    private val _connected = MutableStateFlow(false)
    /** True while frames are arriving. */
    val connected: StateFlow<Boolean> = _connected

    private val _ptzSupported = MutableStateFlow(false)
    val ptzSupported: StateFlow<Boolean> = _ptzSupported

    /** NDI receive modes (values are NDIlib_recv_bandwidth_e). */
    enum class Mode(val bandwidth: Int) {
        /** PTZ/metadata only: no video is requested, so no video decoder is needed (works with NDI|HX). */
        CONTROL_ONLY(-10),
        VIDEO_LOW(0),
        VIDEO_HIGH(100),
    }

    fun connect(source: NdiSource, mode: Mode = Mode.CONTROL_ONLY) {
        disconnect()
        if (!NdiNative.initialize()) return
        val h = NdiNative.recvCreate(source.name, source.url, mode.bandwidth)
        if (h == 0L) return
        synchronized(lock) { handle = h }
        running = true
        thread = Thread({ captureLoop(h) }, "ndi-capture").also { it.start() }
    }

    fun disconnect() {
        running = false
        thread?.join(2000)
        thread = null
        // Capture thread has ended, so no one is inside recvCapture. PTZ calls take [lock].
        synchronized(lock) {
            if (handle != 0L) NdiNative.recvDestroy(handle)
            handle = 0L
        }
        _connected.value = false
        _ptzSupported.value = false
        _frame.value = null
    }

    private fun captureLoop(h: Long) {
        val info = IntArray(2)
        var buffers = arrayOfNulls<Bitmap>(2)
        var index = 0
        var tick = 0L
        var lastPoll = 0L
        while (running) {
            // With no video (control-only) there are no frames to trigger polling, so poll on a timer.
            val now = System.nanoTime()
            if (now - lastPoll > 1_000_000_000L) {
                lastPoll = now
                val ptz = NdiNative.ptzIsSupported(h)
                _ptzSupported.value = ptz
                if (ptz) _connected.value = true
            }
            when (NdiNative.recvCapture(h, buffers[index], 100, info)) {
                NdiNative.CAP_VIDEO -> {
                    tick++
                    _frame.value = VideoFrame(buffers[index]!!, tick)
                    index = index xor 1
                    _connected.value = true
                    if (tick % 60L == 1L) _ptzSupported.value = NdiNative.ptzIsSupported(h)
                }
                NdiNative.CAP_RESIZE -> {
                    buffers = Array(2) {
                        Bitmap.createBitmap(info[0], info[1], Bitmap.Config.ARGB_8888).also { b -> b.setHasAlpha(false) }
                    }
                    index = 0
                }
                NdiNative.CAP_STATUS -> _ptzSupported.value = NdiNative.ptzIsSupported(h)
                NdiNative.CAP_ERROR -> {
                    _connected.value = false
                    try { Thread.sleep(200) } catch (_: InterruptedException) { return }
                }
            }
        }
    }

    // ---- PTZ (safe to call from any thread; no-ops when disconnected) --------------------------

    fun panTiltSpeed(pan: Float, tilt: Float) = synchronized(lock) {
        handle != 0L && NdiNative.ptzPanTiltSpeed(handle, pan, tilt)
    }

    fun zoomSpeed(zoom: Float) = synchronized(lock) {
        handle != 0L && NdiNative.ptzZoomSpeed(handle, zoom)
    }

    fun panTiltAbsolute(pan: Float, tilt: Float) = synchronized(lock) {
        handle != 0L && NdiNative.ptzPanTilt(handle, pan, tilt)
    }

    fun storePreset(preset: Int) = synchronized(lock) {
        handle != 0L && NdiNative.ptzStorePreset(handle, preset)
    }

    fun recallPreset(preset: Int, speed: Float) = synchronized(lock) {
        handle != 0L && NdiNative.ptzRecallPreset(handle, preset, speed)
    }
}
