package app.nissen

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private val COLD = Color(0xFF1E6FD9)
private val MID = Color(0xFFF5C400)
private val HOT = Color(0xFFE01B1B)

/** Färgen på en viss höjd: blått längst ner, gult i mitten, eldrött högst upp. */
private fun heat(f: Float): Color = if (f < 0.5f) lerp(COLD, MID, f * 2) else lerp(MID, HOT, (f - 0.5f) * 2)

/** Termometern när barnen letar efter dockan. warmth 0 = iskallt, 1 = dockan är alldeles här. */
@Composable
fun Thermometer(warmth: Float, modifier: Modifier = Modifier) {
    val level by animateFloatAsState(warmth, tween(700), label = "termometer")
    Canvas(modifier.size(width = 44.dp, height = 190.dp)) {
        val w = size.width
        val tube = w * 0.36f
        val bulb = w * 0.42f
        val left = (w - tube) / 2
        val top = tube / 2
        val bulbY = size.height - bulb
        val tubeH = bulbY - top
        val glass = Color.White.copy(alpha = 0.92f)
        val edge = Color(0x66000000)

        // Glaset
        drawRoundRect(glass, Offset(left, 0f), Size(tube, bulbY), CornerRadius(tube / 2))
        drawCircle(glass, bulb, Offset(w / 2, bulbY))

        // Vätskan: färgskala från blått till eldrött, upp till nivån
        val inset = tube * 0.22f
        val fillTop = top + tubeH * (1 - level)
        drawRoundRect(
            Brush.verticalGradient(listOf(HOT, MID, COLD), startY = top, endY = bulbY),
            Offset(left + inset, fillTop),
            Size(tube - 2 * inset, bulbY - fillTop),
            CornerRadius((tube - 2 * inset) / 2),
        )
        drawCircle(heat(level), bulb - inset, Offset(w / 2, bulbY))

        // Streck på glaset
        for (i in 1..4) {
            val y = top + tubeH * i / 5f
            drawLine(edge, Offset(left, y), Offset(left + tube * 0.35f, y), strokeWidth = 1.5f)
        }
        drawRoundRect(edge, Offset(left, 0f), Size(tube, bulbY), CornerRadius(tube / 2), style = Stroke(1.5f))
        drawCircle(edge, bulb, Offset(w / 2, bulbY), style = Stroke(1.5f))
    }
}
