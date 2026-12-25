package com.redminavigator.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.redminavigator.core.model.ManeuverType
import kotlin.math.cos
import kotlin.math.sin

/** Turn arrow drawn with Canvas (no icon library needed). */
@Composable
fun ManeuverIcon(type: ManeuverType?, modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier) {
        val w = size.minDimension
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val cx = size.width / 2
        val bottom = size.height * 0.92f
        val mid = size.height * 0.52f
        if (type == ManeuverType.ARRIVE || type == ManeuverType.VIA) {
            drawCircle(color, radius = w * 0.22f, center = Offset(cx, size.height * 0.42f), style = stroke)
            drawCircle(color, radius = w * 0.07f, center = Offset(cx, size.height * 0.42f))
            drawLine(color, Offset(cx, size.height * 0.64f), Offset(cx, bottom), strokeWidth = stroke.width, cap = StrokeCap.Round)
            return@Canvas
        }
        if (type == ManeuverType.ROUNDABOUT || type == ManeuverType.EXIT_ROUNDABOUT) {
            drawCircle(color, radius = w * 0.18f, center = Offset(cx, mid), style = stroke)
            drawLine(color, Offset(cx, mid + w * 0.18f), Offset(cx, bottom), strokeWidth = stroke.width, cap = StrokeCap.Round)
            arrowHead(cx + w * 0.18f, mid - w * 0.05f, -60.0, w, color)
            return@Canvas
        }
        val angle = when (type) {
            ManeuverType.SLIGHT_LEFT -> -45.0
            ManeuverType.LEFT -> -90.0
            ManeuverType.SHARP_LEFT -> -135.0
            ManeuverType.SLIGHT_RIGHT -> 45.0
            ManeuverType.RIGHT -> 90.0
            ManeuverType.SHARP_RIGHT -> 135.0
            ManeuverType.KEEP_LEFT -> -25.0
            ManeuverType.KEEP_RIGHT -> 25.0
            else -> 0.0
        }
        if (type == ManeuverType.UTURN_LEFT || type == ManeuverType.UTURN_RIGHT) {
            // U-turn left (common in Vietnam): go up on the right, loop over the top, come down on the left.
            val dir = if (type == ManeuverType.UTURN_RIGHT) 1f else -1f
            val r = w * 0.2f
            val startX = cx - dir * r
            val endX = cx + dir * r
            val path = Path().apply {
                moveTo(startX, bottom)
                lineTo(startX, mid)
                cubicTo(startX, mid - r * 2.6f, endX, mid - r * 2.6f, endX, mid)
                lineTo(endX, mid + r * 0.6f)
            }
            drawPath(path, color, style = stroke)
            arrowHead(endX, mid + r * 0.9f, 180.0, w, color)
            return@Canvas
        }
        val len = w * 0.36f
        val rad = Math.toRadians(angle)
        val endX = cx + (len * sin(rad)).toFloat()
        val endY = mid - (len * cos(rad)).toFloat()
        val path = Path().apply {
            moveTo(cx, bottom)
            lineTo(cx, mid)
            lineTo(endX, endY)
        }
        drawPath(path, color, style = stroke)
        arrowHead(endX, endY, angle, w, color)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.arrowHead(x: Float, y: Float, angleDeg: Double, w: Float, color: Color) {
    val size = w * 0.2f
    val a = Math.toRadians(angleDeg)
    fun pt(along: Float, side: Float): Offset {
        // along: forward direction; side: perpendicular to the right
        val fx = sin(a).toFloat(); val fy = -cos(a).toFloat()
        val rx = cos(a).toFloat(); val ry = sin(a).toFloat()
        return Offset(x + fx * along + rx * side, y + fy * along + ry * side)
    }
    val tip = pt(size * 0.9f, 0f)
    val l = pt(-size * 0.4f, -size * 0.75f)
    val r = pt(-size * 0.4f, size * 0.75f)
    drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(r.x, r.y); close() }, color)
}
