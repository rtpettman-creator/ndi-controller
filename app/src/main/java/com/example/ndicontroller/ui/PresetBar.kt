package com.example.ndicontroller.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Row of preset buttons: tap to move to a saved position, long-press to save the current view into it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetBar(
    count: Int,
    onRecall: (Int) -> Unit,
    onStore: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    spacing: Dp = 10.dp,
) {
    val haptics = LocalHapticFeedback.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        for (n in 1..count) {
            Box(
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .combinedClickable(
                        onClick = { onRecall(n) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStore(n)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) { Text("$n", color = Color.White, fontSize = 18.sp) }
        }
    }
}

/** Round press-and-hold button: [onPress] fires on touch down, [onRelease] on release or cancel. */
@Composable
fun HoldButton(
    label: String,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onPress()
                    try { tryAwaitRelease() } finally { onRelease() }
                })
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 22.sp) }
}
