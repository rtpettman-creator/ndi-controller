package com.example.ndicontroller.ndi

import com.example.ndicontroller.camera.Capabilities
import com.example.ndicontroller.camera.CameraControl
import com.example.ndicontroller.camera.Direction
import com.example.ndicontroller.camera.ZoomDirection
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [CameraControl] over the NDI connection of an [NdiReceiver].
 * NDI conventions: pan +1 = left / -1 = right; tilt +1 = up / -1 = down; zoom +1 = in / -1 = out.
 */
class NdiPtzControl(
    private val receiver: NdiReceiver,
    /** When set and configured, presets use the camera's web CGI instead of NDI presets. */
    private val http: com.example.ndicontroller.http.CameraHttp? = null,
) : CameraControl {

    override suspend fun getCapabilities(): Capabilities {
        val supported = receiver.ptzSupported.value
        // Presets/home availability depends on the camera; refine once tested on the RL500.
        return Capabilities(panTilt = supported, zoom = supported, presets = supported, home = supported)
    }

    override suspend fun panTiltStart(direction: Direction, speed: Float) {
        val s = speed.coerceIn(0f, 1f)
        val (pan, tilt) = when (direction) {
            Direction.UP -> 0f to s
            Direction.DOWN -> 0f to -s
            Direction.LEFT -> s to 0f
            Direction.RIGHT -> -s to 0f
        }
        Log.i(TAG, "panTiltStart $direction pan=$pan tilt=$tilt")
        withContext(Dispatchers.IO) { receiver.panTiltSpeed(pan, tilt) }
    }

    override suspend fun panTiltStop() {
        val ok = withContext(Dispatchers.IO) { receiver.panTiltSpeed(0f, 0f) }
        Log.i(TAG, "panTiltStop sent=$ok")
    }

    override suspend fun zoomStart(direction: ZoomDirection, speed: Float) {
        val s = speed.coerceIn(0f, 1f)
        Log.i(TAG, "zoomStart $direction speed=$s")
        withContext(Dispatchers.IO) { receiver.zoomSpeed(if (direction == ZoomDirection.IN) s else -s) }
    }

    override suspend fun zoomStop() {
        val ok = withContext(Dispatchers.IO) { receiver.zoomSpeed(0f) }
        Log.i(TAG, "zoomStop sent=$ok")
    }

    override suspend fun storePreset(number: Int) {
        if (http != null && http.isConfigured) { http.storePreset(number); return }
        withContext(Dispatchers.IO) { receiver.storePreset(number) }
    }

    override suspend fun recallPreset(number: Int, speed: Float) {
        if (http != null && http.isConfigured) { http.recallPreset(number); return }
        withContext(Dispatchers.IO) { receiver.recallPreset(number, speed.coerceIn(0f, 1f)) }
    }

    /** Centres pan/tilt. TODO: use a stored preset once we know how the RL500 handles "home". */
    override suspend fun goHome() {
        withContext(Dispatchers.IO) { receiver.panTiltAbsolute(0f, 0f) }
    }

    private companion object { const val TAG = "NdiPtz" }
}
