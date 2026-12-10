package com.example.ndicontroller.camera

enum class Direction { UP, DOWN, LEFT, RIGHT }

enum class ZoomDirection { IN, OUT }

data class Capabilities(
    val panTilt: Boolean = true,
    val zoom: Boolean = true,
    val presets: Boolean = false,
    val home: Boolean = true,
)

/**
 * Vendor-neutral camera control. Implementations: [FakePtzControl] (development),
 * and later an HTTP adapter for the RL500 (and optionally NDI SDK PTZ).
 * Speeds are normalised to 0.0..1.0; adapters map them to the camera's native range.
 */
interface CameraControl {
    suspend fun getCapabilities(): Capabilities
    suspend fun panTiltStart(direction: Direction, speed: Float)
    suspend fun panTiltStop()
    suspend fun zoomStart(direction: ZoomDirection, speed: Float)
    suspend fun zoomStop()
    suspend fun goHome()
    /** Saves the camera's current position (and focus) as preset [number] on the camera. */
    suspend fun storePreset(number: Int)
    suspend fun recallPreset(number: Int, speed: Float)
}
