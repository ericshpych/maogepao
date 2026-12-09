package com.ericshpy.maogepao.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ericshpy.maogepao.HISTORY_WINDOW_ID
import com.ericshpy.maogepao.data.ConnectionState
import com.ericshpy.maogepao.data.NotificationEvent
import com.ericshpy.maogepao.data.NotificationRepository
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.ericshpy.maogepao.platform.AppNavigation
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.geometry.DpOffset3D
import com.pico.spatial.ui.foundation.geometry.NormalizedPoint3D
import com.pico.spatial.ui.foundation.window.Augment
import com.pico.spatial.ui.foundation.window.AugmentContentAlignment
import com.pico.spatial.ui.foundation.window.WindowSizeBehaviors
import com.pico.spatial.ui.platform.LocalSpatialContainerStateManager
import com.pico.spatial.ui.platform.ViewPoint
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
    modifier: Modifier = Modifier,
) {
    val connection by repository.connectionState.collectAsState()
    val demoMode by repository.demoMode.collectAsState()
    val unreadCount by repository.unreadCount.collectAsState()
    val bubbleDurationSeconds by repository.bubbleDurationSeconds.collectAsState()
    val selectedSkinId by skins.selectedId.collectAsState()
    val selectedSkin = skins.skins.firstOrNull { it.id == selectedSkinId } ?: skins.skins.first()
    val navigator = LocalSpatialNavigator.current
    val containerState = LocalSpatialContainerStateManager.current
    val isSighted by containerState.isSighted
    val isOnstage by containerState.isOnstage
    val openHistoryRequest by AppNavigation.openHistoryRequest.collectAsState()

    LaunchedEffect(openHistoryRequest) {
        if (openHistoryRequest) {
            repository.markAllRead()
            navigator.openWindowContainer(HISTORY_WINDOW_ID)
            AppNavigation.consumeHistoryRequest()
        }
    }

    var currentEvent by remember { mutableStateOf<NotificationEvent?>(null) }
    var bubbleVisible by remember { mutableStateOf(false) }
    var bubbleGeneration by remember { mutableIntStateOf(0) }
    var pulse by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var idle by remember { mutableStateOf(false) }
    var lastActivityAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        repository.events.collect { event ->
            // A new notification replaces the visible one immediately and resets the 30 s timer.
            currentEvent = event
            lastActivityAt = System.currentTimeMillis()
            pulse += 1
            bubbleGeneration += 1
        }
    }

    LaunchedEffect(isSighted, isOnstage) {
        // A notification that arrived while the pet was hidden still needs to be
        // visible when the user looks at it again. History is the persistent source;
        // show the latest unread entry once the container is back in view. This is
        // UI-only and never plays the chime again.
        if (!isSighted && !isOnstage) return@LaunchedEffect
        if (currentEvent != null) return@LaunchedEffect
        val unread = repository.latestUnreadEvent() ?: return@LaunchedEffect
        currentEvent = unread
        lastActivityAt = System.currentTimeMillis()
        bubbleGeneration += 1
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
                        showSettings = true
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
                    idle = idle && !showSettings,
                    onTap = {
                        lastActivityAt = System.currentTimeMillis()
                        idle = false
                    },
                    onDoubleTap = {
                        lastActivityAt = System.currentTimeMillis()
                        idle = false
                        repository.markAllRead()
                        navigator.openWindowContainer("NotificationHistory")
                    },
                    onLongPress = {
                        lastActivityAt = System.currentTimeMillis()
                        showSettings = true
                    },
                )
            }
        }

        currentEvent?.let { event ->
            Augment(
                anchor = NormalizedPoint3D(0.60f, 0.62f, 0f),
                alignment = AugmentContentAlignment.CenterLeft,
                offset = DpOffset3D(10.dp, 0.dp, 0.dp),
                followViewpoints = setOf(ViewPoint.Front),
                enableMaterialBackground = false,
                focusable = false,
                windowSizeBehaviors = WindowSizeBehaviors.Adaptive,
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    AnimatedVisibility(
                        visible = bubbleVisible,
                        enter = fadeIn(tween(150)) + scaleIn(
                            animationSpec = spring(
                                dampingRatio = 0.55f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            initialScale = 0.86f,
                            transformOrigin = TransformOrigin(0f, 0.5f),
                        ),
                        exit = fadeOut(tween(180)) + scaleOut(
                            targetScale = 0.92f,
                            animationSpec = tween(180),
                            transformOrigin = TransformOrigin(0f, 0.5f),
                        ),
                    ) {
                        NotificationBubble(event = event)
                    }
                }
            }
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
private fun SettingsPanel(repository: NotificationRepository, onDismiss: () -> Unit) {
    var host by remember { mutableStateOf(repository.host) }
    var port by remember { mutableStateOf(repository.port.toString()) }
    var token by remember { mutableStateOf(repository.token) }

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
                    onValueChange = { host = it },
                    keyboardType = KeyboardType.Uri,
                    modifier = Modifier.weight(1f),
                )
                LabeledField(
                    label = "端口",
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit).take(5) },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.width(76.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            LabeledField(
                label = "Token",
                value = token,
                onValueChange = { token = it.trim() },
                keyboardType = KeyboardType.Text,
                modifier = Modifier.fillMaxWidth(),
            )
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
                    repository.updateEndpoint(
                        newHost = host,
                        newPort = port.toIntOrNull() ?: NotificationRepository.DEFAULT_PORT,
                        newToken = token,
                    )
                    onDismiss()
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
