package com.example.ndicontroller.camera

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sits between the UI and a [CameraControl]. Responsibilities:
 *  - suppress redundant commands (only send on change),
 *  - keep pan/tilt and zoom mutually exclusive (pinch cancels pan/tilt),
 *  - guarantee a stop on [stopAll] (call on release, cancel, onStop, network loss).
 * Commands are serialised so a stop can never be reordered ahead of a start.
 *
 * TODO: with no server-side watchdog, add a keep-alive/timeout once the RL500 HTTP API
 * semantics are known (e.g. bounded moves).
 */
class PtzController(
    private val camera: CameraControl,
    private val scope: CoroutineScope,
) {
    private val lock = Mutex()
    private var panTilt: Pair<Direction, Float>? = null
    private var zoom: Pair<ZoomDirection, Float>? = null

    var speed: Float = 0.45f
    private val PRESET_SPEED = 0.7f

    fun setPanTilt(direction: Direction?) {
        scope.launch {
            lock.withLock {
                val wanted = direction?.let { it to speed }
                if (wanted == panTilt) return@withLock
                if (wanted == null) {
                    camera.panTiltStop()
                } else {
                    if (zoom != null) { camera.zoomStop(); zoom = null }
                    camera.panTiltStart(wanted.first, wanted.second)
                }
                panTilt = wanted
            }
        }
    }

    fun setZoom(direction: ZoomDirection?, zoomSpeed: Float = 0.5f) {
        scope.launch {
            lock.withLock {
                val wanted = direction?.let { it to zoomSpeed }
                if (wanted == zoom) return@withLock
                if (wanted == null) {
                    camera.zoomStop()
                } else {
                    if (panTilt != null) { camera.panTiltStop(); panTilt = null }
                    camera.zoomStart(wanted.first, wanted.second)
                }
                zoom = wanted
            }
        }
    }

    /** Always sends explicit stops, even if we believe nothing is moving. */
    fun stopAll() {
        scope.launch {
            lock.withLock {
                camera.panTiltStop()
                camera.zoomStop()
                panTilt = null
                zoom = null
            }
        }
    }

    /** Saves the camera's current view as a preset stored on the camera. */
    fun storePreset(number: Int) {
        scope.launch { lock.withLock { camera.storePreset(number) } }
    }

    /** Moves to a stored preset. Any manual movement is stopped first. */
    fun recallPreset(number: Int) {
        scope.launch {
            lock.withLock {
                if (panTilt != null) { camera.panTiltStop(); panTilt = null }
                if (zoom != null) { camera.zoomStop(); zoom = null }
                camera.recallPreset(number, PRESET_SPEED)
            }
        }
    }

    fun home() {
        scope.launch { lock.withLock { camera.goHome() } }
    }
}
