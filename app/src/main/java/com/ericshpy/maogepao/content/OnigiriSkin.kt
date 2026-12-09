package com.ericshpy.maogepao.content

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

private val RiceHighlight = Color(0xFFFFFEFB)
private val RiceLight = Color(0xFFFCF5E8)
private val RiceShade = Color(0xFFF3E5CF)
private val RiceRim = Color(0xFFE8D7BE)
private val RiceOutline = Color(0xFFFFF6E7)
private val RiceBottomShade = Color(0x3BE8D2B2)
private val Nori = Color(0xFF595F47)
private val NoriEdge = Color(0xFF6C7255)
private val Ink = Color(0xFF3A2D26)
private val BlushColor = Color(0xFFF29A8B)
private val MouthColor = Color(0xFF8F3A47)
private val TongueColor = Color(0xFFF0827E)

/**
 * Static onigiri artwork used by the fourth skin. All motion is applied by the
 * shared skin animation wrapper; this composable only renders the character.
 *
 * The silhouette follows the user's chubby reference: a wide dome on top, soft
 * outward cheeks, a broad bottom belly and a small olive nori mound instead of
 * a full-height band. Our own warm stroke, rim light and bottom shade keep it
 * in the same family as the other three skins. Coordinates are authored on a
 * 240x240 design grid and scaled to the current canvas.
 *
 * @param blink 1 = eyes open, 0 = eyes closed.
 * @param look eye offset in dp.
 * @param follow secondary eye offset in dp; the eyes trail the body.
 * @param headUp 0..1, raises the eyes slightly when a notification arrives.
 */
@Composable
fun OnigiriArtwork(
    blink: Float,
    look: Offset,
    follow: Offset = Offset.Zero,
    headUp: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val design = 240f
        fun x(value: Float): Float = w * value / design
        fun y(value: Float): Float = h * value / design

        // Soft contact shadow (the layered skins get the shared one from SkinPet).
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x242A211A), Color(0x002A211A)),
                center = Offset(cx, y(212f)),
                radius = w * 0.30f,
            ),
            topLeft = Offset(cx - w * 0.32f, y(204f)),
            size = Size(w * 0.64f, h * 0.060f),
        )

        // Plump, rounded rice-ball silhouette: a wide dome, bulging cheeks
        // and a broad curved bottom, matching the reference's chubby read.
        val ricePath = Path().apply {
            moveTo(x(120f), y(40f))
            cubicTo(x(77f), y(40f), x(61f), y(56f), x(50f), y(79f))
            cubicTo(x(36f), y(108f), x(24f), y(126f), x(24f), y(150f))
            cubicTo(x(24f), y(174f), x(42f), y(194f), x(66f), y(202f))
            cubicTo(x(90f), y(211f), x(150f), y(211f), x(174f), y(202f))
            cubicTo(x(198f), y(194f), x(216f), y(174f), x(216f), y(150f))
            cubicTo(x(216f), y(126f), x(204f), y(108f), x(190f), y(79f))
            cubicTo(x(179f), y(56f), x(163f), y(40f), x(120f), y(40f))
            close()
        }

        // Rice body.
        drawPath(
            path = ricePath,
            brush = Brush.radialGradient(
                colors = listOf(RiceHighlight, RiceLight, RiceShade),
                center = Offset(x(120f), y(66f)),
                radius = w * 118f / design,
            ),
        )
        drawPath(
            path = ricePath,
            color = RiceOutline,
            style = Stroke(width = 0.8.dp.toPx(), join = StrokeJoin.Round),
        )
        drawPath(
            path = ricePath,
            color = RiceRim.copy(alpha = 0.35f),
            style = Stroke(width = 0.4.dp.toPx(), join = StrokeJoin.Round),
        )

        // Soft bottom shade for volume.
        clipPath(ricePath) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, RiceBottomShade),
                    startY = y(118f),
                    endY = y(220f),
                ),
            )
        }

        // Soft elliptical sheen, kept well inside the contour. A contour-
        // following stroke used to leave a white notch at the shoulder.
        val highlightCenter = Offset(x(82f), y(82f))
        val highlightRx = w * 34f / design
        val highlightRy = h * 8.5f / design
        clipPath(ricePath) {
            rotate(degrees = -40f, pivot = highlightCenter) {
                scale(
                    scaleX = 1f,
                    scaleY = highlightRy / highlightRx,
                    pivot = highlightCenter,
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = 0.68f),
                            0.5f to Color.White.copy(alpha = 0.28f),
                            1.0f to Color.Transparent,
                            center = highlightCenter,
                            radius = highlightRx,
                        ),
                        radius = highlightRx,
                        center = highlightCenter,
                    )
                }
            }
        }

        // Small olive nori mound at the bottom center, as in the reference.
        val noriPath = Path().apply {
            moveTo(x(86f), y(208f))
            cubicTo(x(87f), y(199f), x(98f), y(192f), x(110f), y(189f))
            cubicTo(x(116f), y(187.6f), x(124f), y(187.6f), x(130f), y(189f))
            cubicTo(x(142f), y(192f), x(153f), y(199f), x(154f), y(208f))
            close()
        }
        clipPath(ricePath) {
            drawPath(path = noriPath, color = Nori)
            val noriTopEdge = Path().apply {
                moveTo(x(90f), y(202f))
                quadraticTo(x(102f), y(193f), x(120f), y(188.5f))
                quadraticTo(x(138f), y(193f), x(150f), y(202f))
            }
            drawPath(
                path = noriTopEdge,
                color = NoriEdge.copy(alpha = 0.59f),
                style = Stroke(width = 0.4.dp.toPx(), cap = StrokeCap.Round),
            )
            listOf(108f, 132f).forEach { gx ->
                drawLine(
                    color = Color.Black.copy(alpha = 0.13f),
                    start = Offset(x(gx), y(198f)),
                    end = Offset(x(gx + 1f), y(204f)),
                    strokeWidth = 0.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Blush: same placement and warmth as the other three skins.
        fun blush(cheekX: Float, cheekY: Float) {
            val rx = w * 19f / design
            val ry = h * 13f / design
            val center = Offset(cheekX, cheekY)
            scale(scaleX = 1f, scaleY = ry / rx, pivot = center) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(BlushColor.copy(alpha = 0.62f), Color.Transparent),
                        center = center,
                        radius = rx,
                    ),
                    radius = rx,
                    center = center,
                )
            }
        }
        blush(x(78f), y(140f))
        blush(x(162f), y(140f))

        // Large, soft eyes with the same catchlight language as the other skins.
        val eyeOpen = blink.coerceIn(0f, 1f)
        val eyeRx = w * 12f / design
        val eyeRy = h * 14.5f / design
        val lookOffset = Offset(
            (look.x + follow.x).dp.toPx(),
            (look.y + follow.y).dp.toPx() - headUp * 0.60.dp.toPx(),
        )
        val eyeBaseY = y(120.5f)
        listOf(x(85f), x(155f)).forEach { baseX ->
            val eyeCenter = Offset(baseX + lookOffset.x, eyeBaseY + lookOffset.y)
            if (eyeOpen > 0.22f) {
                drawOval(
                    color = Ink,
                    topLeft = Offset(eyeCenter.x - eyeRx, eyeCenter.y - eyeRy * eyeOpen),
                    size = Size(eyeRx * 2f, eyeRy * 2f * eyeOpen),
                )
                val highlightRadius = w * 3.3f / design
                drawCircle(
                    color = Color(0xFFFFFAF1),
                    radius = highlightRadius,
                    center = Offset(
                        eyeCenter.x - eyeRx * 0.38f - highlightRadius,
                        eyeCenter.y - eyeRy * eyeOpen * 0.38f - highlightRadius,
                    ),
                )
                drawCircle(
                    color = Color(0xFFFFFAF1).copy(alpha = 0.82f),
                    radius = w * 1.5f / design,
                    center = Offset(
                        eyeCenter.x + eyeRx * 0.34f,
                        eyeCenter.y + eyeRy * eyeOpen * 0.36f,
                    ),
                )
            } else {
                drawLine(
                    color = Ink,
                    start = Offset(eyeCenter.x - eyeRx * 0.85f, eyeCenter.y),
                    end = Offset(eyeCenter.x + eyeRx * 0.85f, eyeCenter.y),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Small two-tone open smile from the reference: dark rose top,
        // coral lower lip.
        val mouthPath = Path().apply {
            moveTo(x(105f), y(128f))
            cubicTo(x(105f), y(127f), x(108f), y(127f), x(111f), y(127f))
            cubicTo(x(123f), y(127f), x(132f), y(127f), x(135f), y(128f))
            cubicTo(x(134f), y(139f), x(127f), y(144f), x(120f), y(144f))
            cubicTo(x(113f), y(144f), x(106f), y(139f), x(105f), y(128f))
            close()
        }
        drawPath(path = mouthPath, color = MouthColor)
        clipPath(mouthPath) {
            drawOval(
                color = TongueColor,
                topLeft = Offset(x(105f), y(134f)),
                size = Size(x(30f), y(17f)),
            )
        }
    }
}
