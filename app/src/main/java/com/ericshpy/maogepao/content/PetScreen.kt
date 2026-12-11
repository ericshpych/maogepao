package com.ericshpy.maogepao.content

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ericshpy.maogepao.openHistoryWindow
import com.ericshpy.maogepao.data.ConnectionState
import com.ericshpy.maogepao.data.EndpointParser
import com.ericshpy.maogepao.data.NotificationEvent
import com.ericshpy.maogepao.data.NotificationRepository
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.ericshpy.maogepao.platform.AppNavigation
import com.ericshpy.maogepao.platform.PetWindowVisibility
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LocalSpatialContainerStateManager
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.delay

private const val BUBBLE_EXIT_MS = 300L
private const val IDLE_DIM_AFTER_MS = 3 * 60_000L

private val InkStrong = Color(0xFF3B342D)
private val InkSoft = Color(0xFF6D6256)
private val InkFaint = Color(0xFF9A8D7E)

@Composable
fun PetScreen(
    repository: NotificationRepository,
    skins: SkinRepository,
    onVisibilityChanged: (PetWindowVisibility) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connection by repository.connectionState.collectAsState()
    val lastError by repository.lastError.collectAsState()
    val demoMode by repository.demoMode.collectAsState()
    val unreadCount by repository.unreadCount.collectAsState()
    val bubbleDurationSeconds by repository.bubbleDurationSeconds.collectAsState()
    val selectedSkinId by skins.selectedId.collectAsState()
    val selectedSkin = skins.skins.firstOrNull { it.id == selectedSkinId } ?: skins.skins.first()
    val navigator = LocalSpatialNavigator.current
    val containerState = LocalSpatialContainerStateManager.current
    val isSighted by containerState.isSighted
    val isOnstage by containerState.isOnstage
    val isFocused by containerState.isFocused
    val openHistoryRequest by AppNavigation.openHistoryRequest.collectAsState()

    LaunchedEffect(containerState) {
        try {
            snapshotFlow { PetWindowVisibility(isSighted, isOnstage, isFocused) }
                .collect { onVisibilityChanged(it) }
        } finally {
            onVisibilityChanged(PetWindowVisibility.Hidden)
        }
    }

    LaunchedEffect(openHistoryRequest) {
        if (openHistoryRequest) {
            repository.markAllRead()
            openHistoryWindow(navigator)
            AppNavigation.consumeHistoryRequest()
        }
    }

    var currentEvent by remember { mutableStateOf<NotificationEvent?>(null) }
    var bubbleVisible by remember { mutableStateOf(false) }
    var bubbleGeneration by remember { mutableIntStateOf(0) }
    var pulse by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showConnectGuide by remember { mutableStateOf(false) }
    var idle by remember { mutableStateOf(false) }
    var lastActivityAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        repository.events.collect { event ->
            // Start the configured dwell on each new event; focus changes do not replay it.
            currentEvent = event
            lastActivityAt = System.currentTimeMillis()
            pulse += 1
            bubbleGeneration += 1
        }
    }

    val canShowBubble = PetWindowVisibility(isSighted, isOnstage).canShowBubble
    val showPreview = bubbleVisible && canShowBubble && currentEvent != null
    LaunchedEffect(showPreview) {
        Log.d("NotificationPet", "in-place preview: visible=$showPreview")
    }

    LaunchedEffect(bubbleGeneration) {
        if (bubbleGeneration == 0) return@LaunchedEffect
        // Let the pet look up before the bubble pops in; already-visible bubbles update in place.
        if (!bubbleVisible) {
            delay(220)
        }
        bubbleVisible = true
        delay(bubbleDurationSeconds * 1_000L)
        bubbleVisible = false
        delay(BUBBLE_EXIT_MS)
        currentEvent = null
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            idle = System.currentTimeMillis() - lastActivityAt > IDLE_DIM_AFTER_MS
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NotificationPermissionPrompt(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )

        if (demoMode || connection != ConnectionState.Connected) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xE6FFF3DC))
                    .border(1.dp, Color(0x66C9A96B), RoundedCornerShape(10.dp))
                    .clickable {
                        lastActivityAt = System.currentTimeMillis()
                        showConnectGuide = true
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE0A03A)),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (demoMode) {
                        "演示模式 · 接入真实通知"
                    } else {
                        "未连接 · 接入真实通知"
                    },
                    fontSize = 10.sp,
                    color = InkSoft,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
        ) {
            key(selectedSkin.id) {
                SkinPet(
                    skin = selectedSkin,
                    skins = skins,
                    status = connection,
                    unreadCount = unreadCount,
                    pulse = pulse,
                    idle = idle && !showSettings && !showConnectGuide,
                    onTap = {
                        lastActivityAt = System.currentTimeMillis()
                        idle = false
                    },
                    onDoubleTap = {
                        lastActivityAt = System.currentTimeMillis()
                        idle = false
                        repository.markAllRead()
                        openHistoryWindow(navigator)
                    },
                    onLongPress = {
                        lastActivityAt = System.currentTimeMillis()
                        showSettings = true
                    },
                )
            }
        }

        // Render in the existing pet window, at the user's chosen position.
        // Focus changes must never create a surface, move the card or reset its timer.
        currentEvent?.let { event ->
            AnimatedVisibility(
                visible = showPreview,
                modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).padding(top = 8.dp),
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
            ) {
                NotificationBubble(event = event, compact = true)
            }
        }

        if (showConnectGuide) {
            ConnectGuide(
                demoMode = demoMode,
                lastError = lastError,
                onFill = {
                    showConnectGuide = false
                    showSettings = true
                },
                onDismiss = {
                    showConnectGuide = false
                    lastActivityAt = System.currentTimeMillis()
                },
            )
        }

        if (showSettings) {
            SettingsPanel(
                repository = repository,
                onDismiss = {
                    showSettings = false
                    lastActivityAt = System.currentTimeMillis()
                },
            )
        }
    }
}

@Composable
private fun ConnectGuide(
    demoMode: Boolean,
    lastError: String?,
    onFill: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2FFF9F0)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "接入真实通知",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkStrong,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (demoMode) "当前为本地演示" else "当前未连接",
                    fontSize = 9.sp,
                    color = InkFaint,
                )
            }
            Spacer(Modifier.height(4.dp))
            GuideStep("1", "Mac 上打开“冒泡 Bridge”应用，等状态变成“服务运行中”。")
            GuideStep("2", "确认 PICO 与 Mac 连同一个 Wi-Fi，Mac 应用里会显示本机 IP。")
            GuideCode("maopao://192.168.1.100:8787?token=…")
            GuideStep("3", "点“去填写”，把 Mac 应用“复制连接串”的内容粘到任意输入框，会自动填好。")
            GuideStep("4", "关掉 Mac 窗口不会断开桥接；退出请在菜单栏“冒泡”图标里选。")
            if (!lastError.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "最近错误：$lastError",
                    fontSize = 9.sp,
                    color = Color(0xFFC0503C),
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(3.dp))
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "演示消息不写入真实历史",
                    fontSize = 8.sp,
                    color = InkFaint,
                )
                Spacer(Modifier.weight(1f))
                MiniButton(text = "先看演示", primary = false, onClick = onDismiss)
                Spacer(Modifier.width(6.dp))
                MiniButton(text = "去填写", primary = true, onClick = onFill)
            }
        }
    }
}

@Composable
private fun GuideStep(number: String, text: String) {
    Text(
        text = "$number. $text",
        fontSize = 9.sp,
        color = InkSoft,
    )
}

@Composable
private fun GuideCode(code: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0x146F6255))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            text = code,
            fontSize = 8.sp,
            color = InkStrong,
        )
    }
}

@Composable
private fun SettingsPanel(repository: NotificationRepository, onDismiss: () -> Unit) {
    var host by remember { mutableStateOf(repository.host) }
    var port by remember { mutableStateOf(repository.port.toString()) }
    var token by remember { mutableStateOf(repository.token) }
    var inputError by remember { mutableStateOf<String?>(null) }

    fun applyInput(field: String, raw: String) {
        val parsed = EndpointParser.parse(raw, preferToken = field != "host")
        if (parsed.recognized) {
            parsed.host?.let { host = it }
            parsed.port?.let { port = it.toString() }
            parsed.token?.let { token = it }
            inputError = parsed.error
            return
        }
        when (field) {
            "host" -> {
                host = raw
                inputError = if (raw.isBlank()) null else EndpointParser.hostError(raw)
            }
            "port" -> {
                port = raw.filter(Char::isDigit).take(5)
                inputError = null
            }
            else -> {
                token = raw.trim()
                inputError = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEEFFF9F0)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "通知采集器",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkStrong,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "SSE 地址",
                    fontSize = 10.sp,
                    color = InkFaint,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField(
                    label = "IP",
                    value = host,
                    onValueChange = { applyInput("host", it) },
                    keyboardType = KeyboardType.Uri,
                    modifier = Modifier.weight(1f),
                )
                LabeledField(
                    label = "端口",
                    value = port,
                    onValueChange = { applyInput("port", it) },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.width(76.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            LabeledField(
                label = "Token",
                value = token,
                onValueChange = { applyInput("token", it) },
                keyboardType = KeyboardType.Text,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "可直接把 Mac 应用复制的连接串粘到任意输入框，会自动拆分 IP、端口和 Token。",
                fontSize = 8.sp,
                color = InkFaint,
                maxLines = 2,
            )
            if (inputError != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "错误：${inputError}",
                    fontSize = 9.sp,
                    color = Color(0xFFC0503C),
                    maxLines = 2,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "token 需与采集器一致",
                    fontSize = 9.sp,
                    color = InkFaint,
                )
                Spacer(Modifier.weight(1f))
                MiniButton(text = "取消", primary = false, onClick = onDismiss)
                Spacer(Modifier.width(6.dp))
                MiniButton(text = "保存", primary = true) {
                    val cleanHost = host.trim()
                    val hostProblem = EndpointParser.hostError(cleanHost)
                    val portNumber = port.toIntOrNull()
                    val cleanToken = token.trim()
                    when {
                        hostProblem != null -> inputError = hostProblem
                        portNumber == null || portNumber !in 1..65535 ->
                            inputError = "端口需为 1-65535"
                        cleanToken.any { it.isWhitespace() } ->
                            inputError = "Token 不能包含空格"
                        else -> {
                            repository.updateEndpoint(cleanHost, portNumber, cleanToken)
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 9.sp, color = InkFaint)
        Spacer(Modifier.height(3.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = InkStrong),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White.copy(alpha = 0.82f))
                .border(1.dp, Color(0xFFE6D8C4), RoundedCornerShape(9.dp))
                .padding(horizontal = 9.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MiniButton(text: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (primary) Color(0xFF6F6255) else Color(0x146F6255),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (primary) Color(0xFFFFFBF4) else InkSoft,
        )
    }
}
