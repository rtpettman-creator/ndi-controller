package com.example.ndicontroller

import com.example.ndicontroller.camera.Direction
import com.example.ndicontroller.ui.zoneFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZonesTest {
    private val w = 1000f
    private val h = 500f

    @Test fun centerIsNeutral() = assertNull(zoneFor(500f, 250f, w, h))
    @Test fun top() = assertEquals(Direction.UP, zoneFor(500f, 20f, w, h))
    @Test fun bottom() = assertEquals(Direction.DOWN, zoneFor(500f, 480f, w, h))
    @Test fun left() = assertEquals(Direction.LEFT, zoneFor(20f, 250f, w, h))
    @Test fun right() = assertEquals(Direction.RIGHT, zoneFor(980f, 250f, w, h))
    @Test fun zeroSizeIsNeutral() = assertNull(zoneFor(1f, 1f, 0f, 0f))
}
