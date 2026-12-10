package com.example.ndicontroller.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.example.ndicontroller.camera.Direction

@Composable
fun ActiveDirectionHint(direction: Direction?) {
    if (direction == null) return
    val (arrow, align) = when (direction) {
        Direction.UP -> "▲" to Alignment.TopCenter
        Direction.DOWN -> "▼" to Alignment.BottomCenter
        Direction.LEFT -> "◀" to Alignment.CenterStart
        Direction.RIGHT -> "▶" to Alignment.CenterEnd
    }
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Text(arrow, color = Color.White.copy(alpha = 0.6f), fontSize = 48.sp, modifier = Modifier.align(align))
    }
}
