package com.gyrodrive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** A touch button that is "down" for exactly as long as a finger is on it (multi-touch safe). */
@Composable
fun HoldButton(
    label: String,
    sublabel: String?,
    pressed: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onPressChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val callback by rememberUpdatedState(onPressChange)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (pressed) color else color.copy(alpha = 0.16f))
            .border(2.dp, color, shape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    callback(true)
                    try {
                        tryAwaitRelease()
                    } finally {
                        callback(false)
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                color = if (pressed) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
            )
            if (sublabel != null) {
                Text(
                    sublabel,
                    color = if (pressed) Color.Black.copy(alpha = 0.7f) else color,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** Steering wheel graphic that rotates with the steering value, plus a horizontal bar gauge. */
@Composable
fun SteeringIndicator(
    steering: Float,
    angleDeg: Float,
    calibrating: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(150.dp)) {
                val r = size.minDimension / 2f * 0.92f
                val c = center
                val w = r * 0.14f
                drawCircle(Color(0xFF263041), r, c, style = Stroke(w))
                rotate(steering * 90f, pivot = c) {
                    drawCircle(
                        if (abs(steering) > 0.02f) GdColors.Accent else Color(0xFF55627A),
                        r, c, style = Stroke(w),
                    )
                    val spoke = w * 0.8f
                    drawLine(Color(0xFF8793AA), Offset(c.x - r, c.y), Offset(c.x + r, c.y), spoke, StrokeCap.Round)
                    drawLine(Color(0xFF8793AA), c, Offset(c.x, c.y + r), spoke, StrokeCap.Round)
                    drawLine(GdColors.Cyan, Offset(c.x, c.y - r), Offset(c.x, c.y - r * 0.72f), spoke * 1.2f, StrokeCap.Round)
                    drawCircle(Color(0xFF8793AA), r * 0.18f, c)
                }
            }
        }
        Text(
            if (calibrating) "CALIBRATING - hold phone still" else "${(steering * 100).roundToInt()}%   (${angleDeg.roundToInt()}\u00B0)",
            color = if (calibrating) GdColors.Warn else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
        SteeringBar(steering, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}

@Composable
fun SteeringBar(steering: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(16.dp).clip(RoundedCornerShape(8.dp))) {
        drawRect(Color(0xFF1E2531), size = size)
        val mid = size.width / 2f
        val end = mid + steering.coerceIn(-1f, 1f) * mid
        val left = minOf(mid, end)
        drawRect(
            if (steering >= 0) GdColors.Cyan else GdColors.Accent,
            topLeft = Offset(left, 0f),
            size = Size(abs(end - mid), size.height),
        )
        drawRect(Color.White, topLeft = Offset(mid - 1.5f, 0f), size = Size(3f, size.height))
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(color))
}

@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusDot(color)
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
