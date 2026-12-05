package com.pico.notificationpet.content

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

private val RiceHighlight = Color(0xFFFFFEFB)
private val RiceLight = Color(0xFFFCF5E8)
private val RiceShade = Color(0xFFF3E5CF)
private val RiceRim = Color(0xFFE8D7BE)
private val Nori = Color(0xFF303A32)
private val NoriEdge = Color(0xFF46524A)
private val Ink = Color(0xFF4A3B32)
private val BlushColor = Color(0xFFEFA9AE)

/**
 * Static onigiri artwork used by the fourth skin. All motion is applied by the
 * shared skin animation wrapper; this composable only renders the character.
 *
 * @param blink 1 = eyes open, 0 = eyes closed.
 * @param look eye offset in dp.
 * @param headUp 0..1, raises the eyes slightly when a notification arrives.
 */
@Composable
fun OnigiriArtwork(
    blink: Float,
    look: Offset,
    headUp: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val topY = h * 0.12f
        val bottomY = h * 0.85f
        val halfWidth = w * 0.38f

        val bodyH = bottomY - topY
        val a = Offset(cx + w * 0.008f, topY)
        val b = Offset(cx + halfWidth, bottomY - h * 0.010f)
        val c = Offset(cx - halfWidth * 0.975f, bottomY)
        val centroid = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f)
        val corner = w * 0.220f

        fun toward(point: Offset, target: Offset, distance: Float): Offset {
            val dx = target.x - point.x
            val dy = target.y - point.y
            val length = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            return Offset(
                point.x + dx * distance / length,
                point.y + dy * distance / length,
            )
        }

        fun bowedControl(point: Offset, target: Offset, bow: Float): Offset {
            val midX = (point.x + target.x) / 2f
            val midY = (point.y + target.y) / 2f
            val dx = midX - centroid.x
            val dy = midY - centroid.y
            val length = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            return Offset(midX + dx * bow / length, midY + dy * bow / length)
        }

        val a1 = toward(a, b, corner)
        val a2 = toward(a, c, corner)
        val b1 = toward(b, a, corner)
        val b2 = toward(b, c, corner)
        val c1 = toward(c, b, corner)
        val c2 = toward(c, a, corner)

        // Rounded triangle with a faint hand-drawn bow on the two long sides.
        val ricePath = Path().apply {
            moveTo(a2.x, a2.y)
            quadraticTo(a.x, a.y, a1.x, a1.y)
            val rightBow = bowedControl(a1, b1, w * 0.038f)
            quadraticTo(rightBow.x, rightBow.y, b1.x, b1.y)
            quadraticTo(b.x, b.y, b2.x, b2.y)
            val bottomBow = Offset(cx + w * 0.004f, bottomY + h * 0.012f)
            quadraticTo(bottomBow.x, bottomBow.y, c1.x, c1.y)
            quadraticTo(c.x, c.y, c2.x, c2.y)
            val leftBow = bowedControl(c2, a2, w * 0.034f)
            quadraticTo(leftBow.x, leftBow.y, a2.x, a2.y)
            close()
        }

        // Soft contact shadow.
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x242A211A), Color(0x002A211A)),
                center = Offset(cx, bottomY + h * 0.035f),
                radius = halfWidth * 0.90f,
            ),
            topLeft = Offset(cx - halfWidth * 0.94f, bottomY + h * 0.002f),
            size = Size(halfWidth * 1.88f, h * 0.075f),
        )

        // Rice body.
        drawPath(
            path = ricePath,
            brush = Brush.radialGradient(
                colors = listOf(RiceHighlight, RiceLight, RiceShade),
                center = Offset(cx - halfWidth * 0.24f, topY + (bottomY - topY) * 0.24f),
                radius = halfWidth * 2.0f,
            ),
        )
        drawPath(
            path = ricePath,
            color = Color.White.copy(alpha = 0.50f),
            style = Stroke(width = 0.9.dp.toPx()),
        )
        drawPath(
            path = ricePath,
            color = RiceRim.copy(alpha = 0.40f),
            style = Stroke(width = 0.7.dp.toPx()),
        )

        // A single soft highlight, no rice-grain texture.
        clipPath(ricePath) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(cx - halfWidth * 0.36f, topY + bodyH * 0.16f),
                    radius = halfWidth * 0.54f,
                ),
                topLeft = Offset(cx - halfWidth * 0.62f, topY + bodyH * 0.055f),
                size = Size(halfWidth * 0.80f, bodyH * 0.20f),
            )
        }

        // Nori: lower-middle band, about 45% of the bottom edge, slightly uneven.
        val noriTop = topY + bodyH * 0.72f
        val noriHalf = halfWidth * 0.43f
        val noriCorner = 2.dp.toPx()
        val noriPath = Path().apply {
            moveTo(cx - noriHalf, noriTop + noriCorner * 1.4f)
            quadraticTo(cx - noriHalf, noriTop, cx - noriHalf + noriCorner, noriTop)
            lineTo(cx + noriHalf - noriCorner, noriTop - 0.5f)
            quadraticTo(cx + noriHalf, noriTop, cx + noriHalf, noriTop + noriCorner * 1.4f)
            lineTo(cx + noriHalf * 0.96f, bottomY + 2.dp.toPx())
            lineTo(cx - noriHalf * 0.96f, bottomY + 2.dp.toPx())
            close()
        }
        clipPath(ricePath) {
            drawPath(path = noriPath, color = Nori)
            drawLine(
                color = NoriEdge.copy(alpha = 0.50f),
                start = Offset(cx - noriHalf * 0.86f, noriTop + 1.0f),
                end = Offset(cx + noriHalf * 0.82f, noriTop + 0.2f),
                strokeWidth = 0.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Face, kept above the nori.
        val eyeY = topY + bodyH * 0.34f
        val eyeRadius = w * 0.025f
        val lookOffset = Offset(
            look.x.dp.toPx(),
            look.y.dp.toPx() - headUp * 1.3.dp.toPx(),
        )
        val eyeOpen = blink.coerceIn(0f, 1f)
        listOf(-1f, 1f).forEach { side ->
            val eyeCenter = Offset(
                cx + side * halfWidth * 0.28f + lookOffset.x,
                eyeY + lookOffset.y,
            )
            if (eyeOpen > 0.22f) {
                drawOval(
                    color = Ink,
                    topLeft = Offset(eyeCenter.x - eyeRadius, eyeCenter.y - eyeRadius * eyeOpen),
                    size = Size(eyeRadius * 2f, eyeRadius * 2f * eyeOpen),
                )
            } else {
                drawLine(
                    color = Ink,
                    start = Offset(eyeCenter.x - eyeRadius * 0.85f, eyeCenter.y),
                    end = Offset(eyeCenter.x + eyeRadius * 0.85f, eyeCenter.y),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Barely there blush.
        listOf(-1f, 1f).forEach { side ->
            val cheek = Offset(cx + side * halfWidth * 0.49f, eyeY + bodyH * 0.10f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(BlushColor.copy(alpha = 0.13f), Color.Transparent),
                    center = cheek,
                    radius = halfWidth * 0.19f,
                ),
                topLeft = Offset(cheek.x - halfWidth * 0.15f, cheek.y - h * 0.014f),
                size = Size(halfWidth * 0.30f, h * 0.030f),
            )
        }

        // Tiny mouth.
        val mouthY = topY + bodyH * 0.49f
        val mouthHalf = w * 0.038f
        val mouthPath = Path().apply {
            moveTo(cx - mouthHalf, mouthY)
            quadraticTo(cx, mouthY + h * 0.035f, cx + mouthHalf, mouthY)
        }
        drawPath(
            path = mouthPath,
            color = Ink.copy(alpha = 0.80f),
            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
