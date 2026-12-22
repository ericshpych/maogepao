package com.ericshpy.maogepao.content

import android.content.ClipData
import android.content.ClipboardManager
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ericshpy.maogepao.openHistoryWindow
import com.ericshpy.maogepao.data.ConnectionState
import com.ericshpy.maogepao.data.EndpointParser
import com.ericshpy.maogepao.data.NotificationEvent
import com.ericshpy.maogepao.data.NotificationRepository
import com.ericshpy.maogepao.data.PairingClipboard
import com.ericshpy.maogepao.data.PetDockMode
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.ericshpy.maogepao.platform.AppNavigation
import com.ericshpy.maogepao.platform.PetWindowVisibility
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.LocalSpatialContainerStateManager
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

private const val BUBBLE_EXIT_MS = 300L
private const val MAC_DOWNLOAD_URL = "https://github.com/ericshpych/maogepao/releases"
private const val IDLE_DIM_AFTER_MS = 3 * 60_000L

private val InkStrong = Color(0xFF3B342D)
private val InkSoft = Color(0xFF6D6256)
private val InkFaint = Color(0xFF9A8D7E)

@Composable
fun PetScreen(
    repository: NotificationRepository,
    skins: SkinRepository,
    inPlacePreviews: SharedFlow<NotificationEvent>,
    onVisibilityChanged: (PetWindowVisibility) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connection by repository.connectionState.collectAsState()
    val lastError by repository.lastError.collectAsState()
    val demoMode by repository.demoMode.collectAsState()
    val unreadCount by repository.unreadCount.collectAsState()
    val bubbleDurationSeconds by repository.bubbleDurationSeconds.collectAsState()
    val patrolEnabled by repository.patrolEnabled.collectAsState()
    val dockMode by repository.dockMode.collectAsState()
    val selectedSkinId by skins.selectedId.collectAsState()
    val selectedSkin = skins.skins.firstOrNull { it.id == selectedSkinId } ?: skins.skins.first()
    val navigator = LocalSpatialNavigator.current
    val containerState = LocalSpatialContainerStateManager.current
    val isSighted by containerState.isSighted
    val isOnstage by containerState.isOnstage
    val isFocused by containerState.isFocused
    val openHistoryRequest by AppNavigation.openHistoryRequest.collectAsState()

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
    var petGreet by remember { mutableStateOf(false) }
    var greetGeneration by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showConnectGuide by remember { mutableStateOf(false) }
    var idle by remember { mutableStateOf(false) }
    var lastActivityAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        inPlacePreviews.collect { event ->
            // Start the configured dwell on each new event; focus changes do not replay it.
            petGreet = false
            currentEvent = event
            lastActivityAt = System.currentTimeMillis()
            pulse += 1
            bubbleGeneration += 1
        }
    }

    val panelOpen = showSettings || showConnectGuide
    LaunchedEffect(containerState) {
        try {
            snapshotFlow {
                PetWindowVisibility(
                    isSighted, isOnstage, isFocused,
                    previewAvailable = !(showSettings || showConnectGuide),
                )
            }.collect { onVisibilityChanged(it) }
        } finally {
            onVisibilityChanged(PetWindowVisibility.Hidden)
        }
    }

    val canShowBubble = isSighted && !panelOpen
    val gaitPhase = remember { Animatable(0f) }
    var gaitPath by remember { mutableStateOf<PetGait.Path?>(null) }
    var plantedX by remember { mutableFloatStateOf(dockMode.homeDp) }

    fun gaitFrame(): PetGait.Frame = gaitPath?.frame(gaitPhase.value) ?: PetGait.Frame(plantedX)

    suspend fun hopTo(destination: Float, duration: Int, urgent: Boolean = false) {
        val current = gaitFrame().xDp
        if (kotlin.math.abs(current - destination) < 0.25f) {
            plantedX = destination
            gaitPath = null
            return
        }
        gaitPhase.snapTo(0f)
        val step = PetGait.Path(current, destination, urgent, PetGait.profileFor(selectedSkin.id))
        gaitPath = step
        try {
            val travelMs = if (urgent) duration else dockMode.travelDuration(duration, step.hops)
            gaitPhase.animateTo(1f, tween(travelMs, easing = LinearEasing))
        } finally {
            // A touch or delivery cancels the leg from its current x, not
            // the intended destination. Never jump to the far endpoint.
            if (gaitPath === step) {
                plantedX = step.frame(gaitPhase.value).xDp
                gaitPath = null
            }
        }
    }

    val allowPatrol = PetPatrol.canRoam(
        enabled = patrolEnabled,
        sighted = isSighted,
        panelOpen = panelOpen,
        hasPreview = currentEvent != null,
    )
    val canInteract = PetCompanionship.canInteract(isSighted, panelOpen, currentEvent != null)
    var ambientPose by remember { mutableStateOf(PetCompanionship.Pose.Neutral) }
    var direction by remember { mutableIntStateOf(1) }
    val presencePose = when {
        !canInteract -> PetCompanionship.Pose.Neutral
        petGreet -> PetCompanionship.Pose.Greet
        else -> ambientPose
    }
    LaunchedEffect(greetGeneration) {
        if (greetGeneration > 0) {
            delay(PetCompanionship.GREET_MS)
            petGreet = false
        }
    }
    LaunchedEffect(canInteract) {
        if (!canInteract) petGreet = false
    }
    LaunchedEffect(allowPatrol, petGreet, selectedSkin.id, dockMode) {
        ambientPose = PetCompanionship.Pose.Neutral
        if (!allowPatrol) {
            hopTo(dockMode.homeDp, PetPatrol.RETURN_MS, urgent = true)
            return@LaunchedEffect
        }
        // A greeting pauses at the point of contact instead of running away.
        if (petGreet) return@LaunchedEffect
        // Switching modes never recreates or moves the OS window.
        // Recenter only the art if it is outside the newly selected patrol band.
        if (kotlin.math.abs(gaitFrame().xDp - dockMode.homeDp) > dockMode.radiusDp) {
            hopTo(dockMode.homeDp, 520)
        }
        var previous = PetCompanionship.Pose.Neutral
        delay(1_250L)
        while (true) {
            val beat = PetCompanionship.nextBeat(previous, direction)
            if (beat.leg != null) {
                delay(1_200L)
                ambientPose = beat.pose
                hopTo(dockMode.patrolDestination(beat.leg.destinationDp), beat.leg.travelMs)
                direction = -direction
                ambientPose = PetCompanionship.Pose.Neutral
            } else {
                ambientPose = beat.pose
            }
            delay(beat.holdMs)
            previous = beat.pose
            ambientPose = PetCompanionship.Pose.Neutral
            delay(750L)
        }
    }
    val showPreview = bubbleVisible && canShowBubble && currentEvent != null
    LaunchedEffect(showPreview) {
        Log.d("NotificationPet", "in-place preview: visible=$showPreview")
    }

    LaunchedEffect(bubbleGeneration) {
        if (bubbleGeneration == 0) return@LaunchedEffect
        // Let the pet look up before the bubble pops in; already-visible bubbles update in place.
        if (!bubbleVisible) {
            delay(PetPatrol.PREVIEW_LEAD_MS)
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
                    text = when {
                        demoMode -> "演示模式 · 接入真实通知"
                        connection == ConnectionState.Connecting -> "连接中 · 查看设置"
                        else -> "未连接 · 接入真实通知"
                    },
                    fontSize = 10.sp,
                    color = InkSoft,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .offset {
                    val frame = gaitFrame()
                    IntOffset(frame.xDp.dp.roundToPx(), (-frame.liftDp).dp.roundToPx())
                }
                .graphicsLayer {
                    val frame = gaitFrame()
                    transformOrigin = TransformOrigin(0.5f, 0.91f)
                    scaleX = 1f + frame.squash * 0.55f
                    scaleY = 1f - frame.squash
                    rotationZ = frame.tiltDeg
                },
        ) {
            key(selectedSkin.id) {
                SkinPet(
                    skin = selectedSkin,
                    skins = skins,
                    status = connection,
                    unreadCount = unreadCount,
                    pulse = pulse,
                    idle = idle && !patrolEnabled && !panelOpen,
                    presencePose = presencePose,
                    canInteract = canInteract,
                    onTap = {
                        lastActivityAt = System.currentTimeMillis()
                        idle = false
                        if (canInteract) {
                            petGreet = true
                            greetGeneration += 1
                        }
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
                NotificationBubble(event = event, compact = true, onDismiss = {
                    if (currentEvent == event) {
                        bubbleVisible = false
                        currentEvent = null
                    }
                })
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
            GuideStep("1", "到设置里的“Mac 下载”获取冒泡 Bridge，打开后等服务运行。")
            GuideStep("2", "确认 PICO 与 Mac 连同一个 Wi-Fi，Mac 应用里会显示本机 IP。")
            GuideCode("maopao://192.168.1.100:8787?token=…")
            GuideStep("3", "点“去填写”，粘贴 Mac 的连接串；剪贴板未同步时可手填。")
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
                MiniButton(text = "返回", primary = false, onClick = onDismiss)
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
    var showMacDownload by remember { mutableStateOf(false) }
    var showCompanionSpace by remember { mutableStateOf(false) }
    val patrolEnabled by repository.patrolEnabled.collectAsState()
    val context = LocalContext.current

    if (showMacDownload) {
        MacDownloadPanel(onBack = { showMacDownload = false })
        return
    }

    if (showCompanionSpace) {
        CompanionSpacePanel(repository, onBack = { showCompanionSpace = false })
        return
    }

    fun fillConnection(raw: CharSequence?) {
        when (val parsed = PairingClipboard.parse(raw)) {
            is PairingClipboard.Result.Valid -> {
                host = parsed.host
                port = parsed.port.toString()
                token = parsed.token
                inputError = null
            }
            is PairingClipboard.Result.Invalid -> inputError = parsed.message
        }
    }

    fun pasteConnection() {
        // Read once, only upon an explicit click. Never log the address or token.
        val raw = runCatching {
            context.getSystemService(ClipboardManager::class.java)
                ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
        }.getOrNull()
        fillConnection(raw)
    }

    fun applyInput(field: String, raw: String) {
        if (raw.contains("://")) {
            // A focused field is also a paste target, so apply the same strict
            // rules there. A Release URL must never become a Bridge host.
            fillConnection(raw)
            return
        }
        val parsed = EndpointParser.parse(raw, preferToken = field != "host")
        if (parsed.recognized) {
            if (parsed.error == null) {
                parsed.host?.let { host = it }
                parsed.port?.let { port = it.toString() }
                parsed.token?.let { token = it }
            }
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
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "通知采集器",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkStrong,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "陪伴：${if (patrolEnabled) "开" else "关"}",
                        modifier = Modifier
                            .clickable { repository.setPatrolEnabled(!patrolEnabled) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        fontSize = 10.sp,
                        color = InkFaint,
                    )
                }
                Spacer(Modifier.height(4.dp))
                MiniButton(text = "空间陪伴 · 停靠 / 自由", primary = false) { showCompanionSpace = true }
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
                    text = inputError ?: "同一个 Wi-Fi；剪贴板未互通时，可以手填。",
                    fontSize = 9.sp,
                    color = if (inputError == null) InkFaint else Color(0xFFC0503C),
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniButton(text = "Mac 下载", primary = false, padding = 8) { showMacDownload = true }
                Spacer(Modifier.width(4.dp))
                MiniButton(text = "粘贴连接串", primary = false, padding = 8) { pasteConnection() }
                Spacer(Modifier.weight(1f))
                MiniButton(text = "取消", primary = false, padding = 8, onClick = onDismiss)
                Spacer(Modifier.width(6.dp))
                MiniButton(text = "保存", primary = true, padding = 8) {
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
private fun CompanionSpacePanel(repository: NotificationRepository, onBack: () -> Unit) {
    val mode by repository.dockMode.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xF2FFF9F0))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text("空间陪伴 · 手动停靠", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkStrong)
        Spacer(Modifier.height(6.dp))
        Text("先用系统拖动条把冒泡放到串流窗口旁，再选择靠左、靠右或自由。", fontSize = 11.sp, color = InkSoft)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniButton("靠左", primary = mode == PetDockMode.Left) { repository.setDockMode(PetDockMode.Left) }
            MiniButton("自由", primary = mode == PetDockMode.Free) { repository.setDockMode(PetDockMode.Free) }
            MiniButton("靠右", primary = mode == PetDockMode.Right) { repository.setDockMode(PetDockMode.Right) }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            when (mode) {
                PetDockMode.Free -> "自由：在原活动区域溜达。"
                PetDockMode.Left -> "靠左：在冒泡窗口左侧小范围活动，来信回到停靠点。"
                PetDockMode.Right -> "靠右：在冒泡窗口右侧小范围活动，来信回到停靠点。"
            },
            fontSize = 10.sp, color = InkSoft,
        )
        Text("选择即生效；暂不自动跟随外部窗口。", fontSize = 9.sp, color = InkFaint)
        Spacer(Modifier.weight(1f))
        MiniButton("返回设置", primary = true, onClick = onBack)
    }
}

@Composable
private fun MacDownloadPanel(onBack: () -> Unit) {
    val context = LocalContext.current
    var copyStatus by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xF2FFF9F0))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text("下载冒泡 Bridge", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = InkStrong)
        Spacer(Modifier.height(6.dp))
        Text("用 Mac 浏览器打开下方地址，下载 Releases 里的 .dmg（不是源码 ZIP）。", fontSize = 11.sp, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        GuideCode(MAC_DOWNLOAD_URL)
        Spacer(Modifier.height(6.dp))
        Text(
            copyStatus ?: "测试包适用于 Apple 芯片 Mac（macOS 26+）。装好后返回填写连接信息。",
            fontSize = 10.sp,
            color = InkSoft,
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniButton(text = "返回配对", primary = false, onClick = onBack)
            Spacer(Modifier.weight(1f))
            MiniButton(text = "复制下载链接", primary = true) {
                val copied = runCatching {
                    val clipboard = checkNotNull(context.getSystemService(ClipboardManager::class.java))
                    clipboard.setPrimaryClip(ClipData.newPlainText("冒泡 Bridge 下载", MAC_DOWNLOAD_URL))
                }.isSuccess
                copyStatus = if (copied) "已复制到头显剪贴板；Mac 未同步时，可手动打开上面的地址。"
                    else "无法写入头显剪贴板，请在 Mac 手动打开上面的地址。"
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
private fun MiniButton(text: String, primary: Boolean, padding: Int = 14, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (primary) Color(0xFF6F6255) else Color(0x146F6255),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = padding.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (primary) Color(0xFFFFFBF4) else InkSoft,
        )
    }
}
