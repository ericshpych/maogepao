package com.ericshpy.maogepao.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ericshpy.maogepao.data.NotificationEvent
import com.pico.spatial.ui.design.Text

private val BubbleTop = Color(0xFFFFFDF8)
private val BubbleBottom = Color(0xFFFBF2E3)
private val InkStrong = Color(0xFF3B342D)
private val InkSoft = Color(0xFF6D6256)
private val InkFaint = Color(0xFF988B7C)

@Composable
fun NotificationBubble(
    event: NotificationEvent,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onDismiss: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) BubbleTail()
        Column(
            modifier = Modifier
                .width(if (compact) 264.dp else 296.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color(0x335B4A36),
                    spotColor = Color(0x335B4A36),
                )
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.verticalGradient(listOf(BubbleTop, BubbleBottom)))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(
                    horizontal = if (compact) 12.dp else 16.dp,
                    vertical = if (compact) 7.dp else 13.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(sourceColor(event.source)),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = event.appName,
                    modifier = Modifier.weight(1f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onDismiss != null) {
                    Box(
                        Modifier.size(32.dp, 24.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics { contentDescription = "关闭当前通知" }
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("×", fontSize = 17.sp, color = InkSoft)
                    }
                }
            }

            if (event.title.isNotBlank()) {
                Text(
                    text = event.title,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkStrong,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val subtitle = event.subtitle
            if (!compact && !subtitle.isNullOrBlank() && subtitle != event.title) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = InkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (event.body.isNotBlank()) {
                Text(
                    text = event.body,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = InkSoft,
                    maxLines = if (compact) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BubbleTail() {
    Canvas(
        modifier = Modifier
            .width(12.dp)
            .height(26.dp),
    ) {
        val path = Path().apply {
            moveTo(size.width, 0f)
            lineTo(0f, size.height * 0.5f)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path = path, color = BubbleTop)
    }
}

private fun sourceColor(source: String): Color = when (source) {
    "feishu" -> Color(0xFF7D9AE6)
    "wechat" -> Color(0xFF6FB47A)
    "trae" -> Color(0xFF9686E0)
    else -> Color(0xFFC0AC93)
}
