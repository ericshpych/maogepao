package com.ericshpy.maogepao.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ericshpy.maogepao.R
import com.ericshpy.maogepao.data.NotificationEvent
import com.ericshpy.maogepao.data.NotificationRepository
import com.ericshpy.maogepao.data.skin.SkinPack
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val HistoryInkStrong = Color(0xFF3B342D)
private val HistoryInkSoft = Color(0xFF6D6256)
private val HistoryInkFaint = Color(0xFF9A8D7E)
private val HistoryPaper = Color(0xFFFBF6ED)
private val HistoryPaperBottom = Color(0xFFF2E8D8)
private val SelectionInk = Color(0xFF6F6255)

@Composable
fun HistoryPage(
    repository: NotificationRepository,
    skins: SkinRepository,
    modifier: Modifier = Modifier,
) {
    val history by repository.history.collectAsState()
    val selectedSkinId by skins.selectedId.collectAsState()
    val soundEnabled by repository.soundEnabled.collectAsState()
    val bubbleDurationSeconds by repository.bubbleDurationSeconds.collectAsState()
    val navigator = LocalSpatialNavigator.current
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var showSkinPicker by remember { mutableStateOf(false) }

    LaunchedEffect(history.size) {
        repository.markAllRead()
    }

    LaunchedEffect(history) {
        val keys = history.map { it.key }.toSet()
        selected = selected.intersect(keys)
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val allSelected = history.isNotEmpty() && selected.size == history.size

    fun formatTime(millis: Long): String {
        if (millis <= 0L) return ""
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) timeFormat.format(Date(millis)) else dateFormat.format(Date(millis))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(HistoryPaper, HistoryPaperBottom))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        text = "通知历史",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HistoryInkStrong,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${history.size} 条 · 本地保存",
                        fontSize = 11.sp,
                        color = HistoryInkFaint,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "停留",
                    fontSize = 9.sp,
                    color = HistoryInkFaint,
                )
                Spacer(Modifier.width(5.dp))
                BubbleDurationPicker(
                    selectedSeconds = bubbleDurationSeconds,
                    onSelect = repository::setBubbleDurationSeconds,
                )
                Spacer(Modifier.width(8.dp))
                HistorySoundToggle(
                    checked = soundEnabled,
                    onToggle = { repository.setSoundEnabled(!soundEnabled) },
                )
                Spacer(Modifier.width(8.dp))
                ActionChip(
                    text = "换形象",
                    enabled = true,
                    primary = false,
                    onClick = { showSkinPicker = true },
                )
                Spacer(Modifier.width(8.dp))
                CloseButton(onClick = { navigator.closeWindowContainer() })
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionChip(
                    text = if (allSelected) "取消全选" else "全选",
                    enabled = history.isNotEmpty(),
                    primary = false,
                    onClick = {
                        selected = if (allSelected) emptySet() else history.map { it.key }.toSet()
                    },
                )
                Spacer(Modifier.weight(1f))
                ActionChip(
                    text = if (selected.isEmpty()) "删除所选" else "删除所选 (${selected.size})",
                    enabled = selected.isNotEmpty(),
                    primary = true,
                    onClick = {
                        repository.deleteHistory(selected)
                        selected = emptySet()
                    },
                )
            }

            Spacer(Modifier.height(10.dp))

            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "还没有通知记录",
                            fontSize = 14.sp,
                            color = HistoryInkSoft,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "通知到达后会保存在这里",
                            fontSize = 11.sp,
                            color = HistoryInkFaint,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(history, key = { it.key }) { event ->
                        HistoryRow(
                            event = event,
                            selected = event.key in selected,
                            timeText = formatTime(event.timeMillis),
                            onToggle = {
                                selected = if (event.key in selected) {
                                    selected - event.key
                                } else {
                                    selected + event.key
                                }
                            },
                        )
                    }
                }
            }
        }

        if (showSkinPicker) {
            SkinPickerOverlay(
                skins = skins,
                selectedId = selectedSkinId,
                onSelect = { skins.selectSkin(it) },
                onDismiss = { showSkinPicker = false },
            )
        }
    }
}

@Composable
private fun HistoryRow(
    event: NotificationEvent,
    selected: Boolean,
    timeText: String,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFFFFF0D6) else Color(0xF2FFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFFE2C18B) else Color(0x66FFFFFF),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onToggle)
            .semantics {
                contentDescription = "选择通知：${event.appName}，${event.title.ifBlank { event.body }}"
            }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SelectionMark(selected = selected)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(historySourceColor(event.source)),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = event.appName,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = HistoryInkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                if (timeText.isNotEmpty()) {
                    Text(
                        text = timeText,
                        fontSize = 10.sp,
                        color = HistoryInkFaint,
                    )
                }
            }
            if (event.title.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = event.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HistoryInkStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (event.body.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.body,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = HistoryInkSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) SelectionInk else Color.Transparent)
            .border(
                width = 1.2.dp,
                color = if (selected) SelectionInk else Color(0xFFC9B79C),
                shape = RoundedCornerShape(6.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Canvas(modifier = Modifier.size(10.dp)) {
                val stroke = 1.6.dp.toPx()
                drawLine(
                    color = Color(0xFFFFFBF4),
                    start = Offset(size.width * 0.12f, size.height * 0.56f),
                    end = Offset(size.width * 0.40f, size.height * 0.84f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFFFFFBF4),
                    start = Offset(size.width * 0.40f, size.height * 0.84f),
                    end = Offset(size.width * 0.90f, size.height * 0.18f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun BubbleDurationPicker(
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x66FFFFFF))
            .border(1.dp, Color(0x66C9B79C), RoundedCornerShape(10.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotificationRepository.BUBBLE_DURATION_OPTIONS.forEach { seconds ->
            val selected = seconds == selectedSeconds
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) SelectionInk else Color.Transparent)
                    .clickable { onSelect(seconds) }
                    .semantics { contentDescription = "新消息停留 ${seconds} 秒" }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "${seconds}s",
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color(0xFFFFFBF4) else HistoryInkSoft,
                )
            }
        }
    }
}

@Composable
private fun HistorySoundToggle(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB3FFFFFF))
            .border(1.dp, Color(0x66C9B79C), RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .semantics {
                contentDescription = if (checked) {
                    "提示音已开启，点击关闭"
                } else {
                    "提示音已关闭，点击开启"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                if (checked) R.drawable.ic_sound_on else R.drawable.ic_sound_off,
            ),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ActionChip(
    text: String,
    enabled: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val background = when {
        !enabled -> Color(0x146F6255)
        primary -> Color(0xFF6F6255)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.72f)
    }
    val contentColor = when {
        !enabled -> HistoryInkFaint.copy(alpha = 0.55f)
        primary -> Color(0xFFFFFBF4)
        else -> HistoryInkSoft
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .border(
                width = 1.dp,
                color = if (primary || !enabled) Color.Transparent else Color(0x66C9B79C),
                shape = RoundedCornerShape(9.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .semantics { contentDescription = text },
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor,
        )
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(0x146F6255))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "关闭通知历史" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "×",
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = HistoryInkSoft,
        )
    }
}

private fun historySourceColor(source: String): Color = when (source) {
    "feishu" -> Color(0xFF7D9AE6)
    "wechat" -> Color(0xFF6FB47A)
    "trae" -> Color(0xFF9686E0)
    else -> Color(0xFFC0AC93)
}

@Composable
private fun SkinPickerOverlay(
    skins: SkinRepository,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentName = skins.skins.firstOrNull { it.id == selectedId }?.name.orEmpty()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF7FBF6ED)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        text = "换形象",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HistoryInkStrong,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = "选中立即切换，不影响通知与历史",
                        fontSize = 10.sp,
                        color = HistoryInkFaint,
                    )
                }
                Spacer(Modifier.weight(1f))
                CloseButton(onClick = onDismiss)
            }

            Spacer(Modifier.height(10.dp))

            skins.skins.chunked(2).forEach { rowSkins ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowSkins.forEach { skin ->
                        SkinCard(
                            skin = skin,
                            skins = skins,
                            selected = skin.id == selectedId,
                            modifier = Modifier.weight(1f),
                            onSelect = { onSelect(skin.id) },
                        )
                    }
                    if (rowSkins.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Spacer(Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "当前：$currentName",
                    fontSize = 10.sp,
                    color = HistoryInkSoft,
                )
                Spacer(Modifier.weight(1f))
                ActionChip(
                    text = "完成",
                    enabled = true,
                    primary = true,
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun SkinCard(
    skin: SkinPack,
    skins: SkinRepository,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
) {
    Column(
        modifier = modifier
            .height(146.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFFFFF0D6) else Color.White.copy(alpha = 0.72f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color(0xFFD9B77F) else Color(0x66C9B79C),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onSelect)
            .semantics { contentDescription = "选择形象：${skin.name}" }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            SkinThumbnail(
                skin = skin,
                skins = skins,
                modifier = Modifier.size(74.dp),
            )
        }
        Text(
            text = skin.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = HistoryInkStrong,
        )
        Text(
            text = skin.subtitle,
            fontSize = 9.sp,
            color = HistoryInkFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Text(
                text = "当前形象",
                fontSize = 8.sp,
                color = Color(0xFF8A6B3E),
            )
        }
    }
}
