package com.example.ndicontroller.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import com.example.ndicontroller.camera.Direction
import com.example.ndicontroller.camera.PtzController
import com.example.ndicontroller.camera.ZoomDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val PINCH_DEAD_ZONE = 0.0015f // smoothed per-event distance change below which we stop zooming
private const val PINCH_GAIN = 30f          // maps pinch speed to camera zoom speed (0.25..1.0)

/**
 * Owns all touch interaction over the video.
 *  - one finger: direction from [zoneFor]; sliding between zones changes direction
 *  - two fingers: pinch zoom; cancels pan/tilt; remaining finger never pans afterwards
 *  - release / cancel: stop
 */
@Composable
fun VideoTouchSurface(
    controller: PtzController,
    zoomEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var active by remember { mutableStateOf<Direction?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(controller, zoomEnabled) {
                awaitPointerEventScope {
                    while (true) {
                        var pinched = false
                        var lastDist = 0f
                        var ema = 0f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val down = event.changes.filter { it.pressed }
                            when {
                                down.size >= 2 -> {
                                    if (!pinched) {
                                        pinched = true
                                        active = null
                                        controller.setPanTilt(null)
                                        lastDist = 0f
                                        ema = 0f
                                    }
                                    if (zoomEnabled) {
                                        val a = down[0].position
                                        val b = down[1].position
                                        val dx = a.x - b.x
                                        val dy = a.y - b.y
                                        val dist = sqrt(dx * dx + dy * dy)
                                        if (lastDist > 0f) {
                                            // Smooth the per-event change so a steady pinch gives steady zoom instead of
                                            // start/stop stutter, and scale camera zoom speed with how fast the fingers move.
                                            ema = 0.6f * ema + 0.4f * (dist / lastDist - 1f)
                                            val mag = abs(ema)
                                            if (mag < PINCH_DEAD_ZONE) {
                                                controller.setZoom(null)
                                            } else {
                                                val speed = ((mag * PINCH_GAIN).coerceIn(0.25f, 1f) * 4f).roundToInt() / 4f
                                                controller.setZoom(
                                                    if (ema > 0f) ZoomDirection.IN else ZoomDirection.OUT,
                                                    speed.coerceAtLeast(0.25f),
                                                )
                                            }
                                        }
                                        lastDist = dist
                                    }
                                    down.forEach { it.consume() }
                                }
                                down.size == 1 && !pinched -> {
                                    val p = down[0].position
                                    val dir = zoneFor(p.x, p.y, size.width.toFloat(), size.height.toFloat())
                                    active = dir
                                    controller.setPanTilt(dir)
                                    down[0].consume()
                                }
                                else -> {
                                    // pinch finished with one finger left, or nothing pressed
                                    active = null
                                    controller.setPanTilt(null)
                                    if (pinched) controller.setZoom(null)
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        // All fingers up (or gesture cancelled): always stop.
                        active = null
                        controller.stopAll()
                    }
                }
            }
            .drawBehind {
                // Subtle zone guide: neutral ellipse outline plus faint highlight of the active zone.
                drawOval(
                    color = Color.White.copy(alpha = 0.15f),
                    topLeft = Offset(size.width * 0.35f, size.height * 0.35f),
                    size = Size(size.width * 0.3f, size.height * 0.3f),
                    style = Stroke(width = 2f),
                )
            },
    ) {
        content()
        ActiveDirectionHint(active)
    }
}
