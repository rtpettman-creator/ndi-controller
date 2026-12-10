package com.example.ndicontroller.ui

import com.example.ndicontroller.camera.Direction
import kotlin.math.abs

/**
 * Maps a touch point to a direction. The video is split into a central neutral
 * ellipse (no movement) and four surrounding zones divided along the diagonals.
 *
 * @param neutralFraction size of the neutral ellipse as a fraction of width/height (0..1)
 */
fun zoneFor(x: Float, y: Float, width: Float, height: Float, neutralFraction: Float = 0.3f): Direction? {
    if (width <= 0f || height <= 0f) return null
    val dx = (x - width / 2f) / (width / 2f)   // -1..1
    val dy = (y - height / 2f) / (height / 2f) // -1..1
    if (dx * dx + dy * dy <= neutralFraction * neutralFraction) return null
    return if (abs(dx) > abs(dy)) {
        if (dx < 0) Direction.LEFT else Direction.RIGHT
    } else {
        if (dy < 0) Direction.UP else Direction.DOWN
    }
}
