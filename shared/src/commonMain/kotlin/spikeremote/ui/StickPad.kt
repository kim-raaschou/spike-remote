package spikeremote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Composable
fun StickPad(
    vertical: Boolean,
    position: Offset,
    enabled: Boolean,
    accent: Color,
    track: Color,
    modifier: Modifier = Modifier,
    onMove: (x: Float, y: Float) -> Unit,
) {
    val move by rememberUpdatedState(onMove)

    Canvas(
        modifier.pointerInput(vertical, enabled) {
            if (!enabled) return@pointerInput
            fun place(touch: Offset) {
                val radius = if (vertical) size.height / 2f else min(size.width, size.height) / 2f
                var x = if (vertical) 0f else (touch.x - size.width / 2f) / radius
                var y = -(touch.y - size.height / 2f) / radius
                val length = hypot(x, y)
                if (length > 1f) {
                    x /= length
                    y /= length
                }
                move(x, y)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                place(down.position)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    place(change.position)
                    change.consume()
                }
                move(0f, 0f)
            }
        },
    ) {
        val knob = position / max(1f, position.getDistance())
        val knobRadius = min(size.width, size.height) * if (vertical) 0.22f else 0.14f
        val center = Offset(size.width / 2f, size.height / 2f)
        if (vertical) {
            val width = size.width * 0.5f
            drawRoundRect(
                color = track,
                topLeft = Offset(center.x - width / 2f, 0f),
                size = Size(width, size.height),
                cornerRadius = CornerRadius(width / 2f),
            )
            drawLine(accent.copy(alpha = 0.4f), Offset(center.x - width / 2f, center.y), Offset(center.x + width / 2f, center.y), 3f)
            val tip = size.height / 2f - width * 0.15f
            arrow(center, 0f, 1f, tip, width * 0.2f, knob.y, accent)
            arrow(center, 0f, -1f, tip, width * 0.2f, -knob.y, accent)
            val y = center.y - knob.y * (size.height / 2f - knobRadius)
            drawCircle(if (enabled) accent else accent.copy(alpha = 0.3f), knobRadius, Offset(center.x, y))
        } else {
            val radius = min(size.width, size.height) / 2f
            drawCircle(track, radius, center)
            drawCircle(accent.copy(alpha = 0.4f), radius * 0.5f, center, style = Stroke(3f))
            val tip = radius * 0.94f
            val arrowSize = radius * 0.13f
            arrow(center, 0f, 1f, tip, arrowSize, knob.y, accent)
            arrow(center, 0f, -1f, tip, arrowSize, -knob.y, accent)
            arrow(center, 1f, 0f, tip, arrowSize, knob.x, accent)
            arrow(center, -1f, 0f, tip, arrowSize, -knob.x, accent)
            val travel = radius * 0.78f - knobRadius
            drawCircle(
                if (enabled) accent else accent.copy(alpha = 0.3f),
                knobRadius,
                Offset(center.x + knob.x * travel, center.y - knob.y * travel),
            )
        }
    }
}

private fun DrawScope.arrow(center: Offset, x: Float, y: Float, tip: Float, size: Float, amount: Float, accent: Color) {
    val along = Offset(x, -y)
    val across = Offset(-along.y, along.x)
    val end = center + along * tip
    val base = end - along * size
    val path = Path().apply {
        moveTo(end.x, end.y)
        lineTo(base.x + across.x * size, base.y + across.y * size)
        lineTo(base.x - across.x * size, base.y - across.y * size)
        close()
    }
    drawPath(path, accent.copy(alpha = if (amount > ARROW_THRESHOLD) 0.5f + amount.coerceAtMost(1f) / 2f else 0.15f))
}

private const val ARROW_THRESHOLD = 0.06f
