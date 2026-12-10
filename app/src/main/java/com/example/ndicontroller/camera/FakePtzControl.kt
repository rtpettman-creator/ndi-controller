package com.example.ndicontroller.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Development stand-in: records every command so the UI and tests can inspect them. */
class FakePtzControl(
    private val capabilities: Capabilities = Capabilities(),
) : CameraControl {

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private fun record(entry: String) {
        _log.value = (_log.value + entry).takeLast(MAX_LOG)
    }

    override suspend fun getCapabilities() = capabilities
    override suspend fun panTiltStart(direction: Direction, speed: Float) =
        record("panTiltStart $direction %.2f".format(speed))
    override suspend fun panTiltStop() = record("panTiltStop")
    override suspend fun zoomStart(direction: ZoomDirection, speed: Float) =
        record("zoomStart $direction %.2f".format(speed))
    override suspend fun zoomStop() = record("zoomStop")
    override suspend fun goHome() = record("goHome")
    override suspend fun storePreset(number: Int) = record("storePreset $number")
    override suspend fun recallPreset(number: Int, speed: Float) = record("recallPreset $number")

    private companion object { const val MAX_LOG = 50 }
}
