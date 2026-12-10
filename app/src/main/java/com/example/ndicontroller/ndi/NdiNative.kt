package com.example.ndicontroller.ndi

import android.graphics.Bitmap

/** Raw JNI surface over the NDI SDK. Use [NdiFinder] / [NdiReceiver] instead of calling this directly. */
internal object NdiNative {
    // recvCapture result codes (keep in sync with ndi_jni.cpp)
    const val CAP_NONE = 0
    const val CAP_VIDEO = 1
    const val CAP_RESIZE = 2
    const val CAP_STATUS = 3
    const val CAP_ERROR = 4
    const val CAP_OTHER = 5

    init { System.loadLibrary("ndijni") }

    external fun initialize(): Boolean

    external fun findCreate(extraIps: String?): Long
    /** Returns "name\turl" strings. */
    external fun findSources(handle: Long, waitMs: Int): Array<String>
    external fun findDestroy(handle: Long)

    external fun recvCreate(name: String, url: String, bandwidth: Int): Long
    external fun recvDestroy(handle: Long)
    external fun recvCapture(handle: Long, bitmap: Bitmap?, timeoutMs: Int, info: IntArray): Int

    external fun ptzIsSupported(handle: Long): Boolean
    external fun ptzPanTiltSpeed(handle: Long, pan: Float, tilt: Float): Boolean
    external fun ptzZoomSpeed(handle: Long, zoom: Float): Boolean
    external fun ptzPanTilt(handle: Long, pan: Float, tilt: Float): Boolean
    external fun ptzStorePreset(handle: Long, preset: Int): Boolean
    external fun ptzRecallPreset(handle: Long, preset: Int, speed: Float): Boolean
}
