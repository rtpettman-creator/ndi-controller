package com.example.ndicontroller.camera

/** Lets the app swap the active camera (fake <-> NDI) without rebuilding the controller. */
class DelegatingCameraControl(@Volatile var target: CameraControl) : CameraControl {
    override suspend fun getCapabilities() = target.getCapabilities()
    override suspend fun panTiltStart(direction: Direction, speed: Float) = target.panTiltStart(direction, speed)
    override suspend fun panTiltStop() = target.panTiltStop()
    override suspend fun zoomStart(direction: ZoomDirection, speed: Float) = target.zoomStart(direction, speed)
    override suspend fun zoomStop() = target.zoomStop()
    override suspend fun goHome() = target.goHome()
    override suspend fun storePreset(number: Int) = target.storePreset(number)
    override suspend fun recallPreset(number: Int, speed: Float) = target.recallPreset(number, speed)
}
