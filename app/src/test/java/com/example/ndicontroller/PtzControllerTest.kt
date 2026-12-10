package com.example.ndicontroller

import com.example.ndicontroller.camera.Direction
import com.example.ndicontroller.camera.FakePtzControl
import com.example.ndicontroller.camera.PtzController
import com.example.ndicontroller.camera.ZoomDirection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PtzControllerTest {
    private val fake = FakePtzControl()
    private val controller = PtzController(fake, TestScope(UnconfinedTestDispatcher()))

    @Test fun redundantCommandsAreSuppressed() {
        controller.setPanTilt(Direction.UP)
        controller.setPanTilt(Direction.UP)
        assertEquals(1, fake.log.value.size)
    }

    @Test fun releaseSendsStop() {
        controller.setPanTilt(Direction.LEFT)
        controller.setPanTilt(null)
        assertEquals("panTiltStop", fake.log.value.last())
    }

    @Test fun zoomCancelsPanTilt() {
        controller.setPanTilt(Direction.LEFT)
        controller.setZoom(ZoomDirection.IN)
        val log = fake.log.value
        assertEquals("panTiltStop", log[1])
        assert(log[2].startsWith("zoomStart IN"))
    }

    @Test fun stopAllAlwaysSendsStops() {
        controller.stopAll()
        assertEquals(listOf("panTiltStop", "zoomStop"), fake.log.value)
    }
}
