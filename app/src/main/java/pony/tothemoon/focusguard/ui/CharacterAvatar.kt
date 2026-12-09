package pony.tothemoon.focusguard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pony.tothemoon.core.friendalarm.Accessory
import pony.tothemoon.core.friendalarm.ProfileCharacter

/**
 * The profile character (design v6): a rounded cube with two eyes, drawn still (the live eye tracking of the
 * mockup comes with the polished screens). [asleep] closes the eyes to lines.
 */
@Composable
fun CharacterAvatar(
    character: ProfileCharacter,
    size: Dp,
    modifier: Modifier = Modifier,
    asleep: Boolean = false,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "캐릭터 ${character.koreanName}" },
    ) {
        // The design draws in a 100 box with the body from (10,8) to (90,92); accessories reach above it.
        val u = this.size.minDimension / 120f
        val ox = (this.size.width - 100f * u) / 2f
        val oy = this.size.height * 0.12f
        fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        val body = Brush.verticalGradient(
            listOf(Color(character.bodyTop), Color(character.bodyBottom)),
            startY = oy, endY = oy + 100f * u,
        )
        val ink = Color(character.eye)
        // accessories behind the body
        when (character.accessory) {
            Accessory.ANTENNA -> {
                drawLine(Color(0xFF0B0501), p(50f, 7f), p(50f, -5f), 3f * u)
                drawCircle(Color(0xFFFD340F), 5.5f * u, p(50f, -9f))
            }
            Accessory.HORNS -> {
                val horn = Path().apply { moveTo(p(14f, 24f).x, p(14f, 24f).y); lineTo(p(12f, -6f).x, p(12f, -6f).y); lineTo(p(38f, 8f).x, p(38f, 8f).y); close() }
                val horn2 = Path().apply { moveTo(p(86f, 24f).x, p(86f, 24f).y); lineTo(p(88f, -6f).x, p(88f, -6f).y); lineTo(p(62f, 8f).x, p(62f, 8f).y); close() }
                drawPath(horn, Color(0xFF0B0501)); drawPath(horn2, Color(0xFF0B0501))
                drawPath(horn, Color(0xFFFD340F), style = Stroke(1.6f * u)); drawPath(horn2, Color(0xFFFD340F), style = Stroke(1.6f * u))
            }
            Accessory.SPROUT -> {
                drawLine(ink, p(50f, 7f), p(50f, -4f), 3f * u)
                drawCircle(ink, 6f * u, p(42f, -9f)); drawCircle(ink, 6f * u, p(58f, -9f))
            }
            else -> Unit
        }
        drawRoundRect(body, p(10f, 8f), Size(80f * u, 84f * u), CornerRadius(24f * u, 24f * u))
        // eyes: two rounded rectangles, tilted as a pair
        val shape = character.eyeShape
        val ew = shape.width * 1.3f * u
        val eh = (if (asleep) 2.2f else shape.height * 1.3f) * u
        for (side in listOf(-1, 1)) {
            val c = p(50f + side * 15f, 52f)
            rotate(degrees = shape.tiltDeg * side * -1f * 0.5f, pivot = c) {
                drawRoundRect(ink, Offset(c.x - ew / 2f, c.y - eh / 2f), Size(ew, eh), CornerRadius(ew / 2f, ew / 2f))
            }
        }
        // accessories in front
        when (character.accessory) {
            Accessory.CROWN -> {
                val crown = Path().apply {
                    moveTo(p(28f, 10f).x, p(28f, 10f).y); lineTo(p(24f, -8f).x, p(24f, -8f).y); lineTo(p(38f, 2f).x, p(38f, 2f).y)
                    lineTo(p(50f, -12f).x, p(50f, -12f).y); lineTo(p(62f, 2f).x, p(62f, 2f).y); lineTo(p(76f, -8f).x, p(76f, -8f).y)
                    lineTo(p(72f, 10f).x, p(72f, 10f).y); close()
                }
                drawPath(crown, Color(0xFFFD340F))
            }
            Accessory.HALO ->
                drawOval(Color(0xFFF4EDE8).copy(alpha = 0.9f), p(31f, -11f), Size(38f * u, 11f * u), style = Stroke(3f * u))
            else -> Unit
        }
    }
}
