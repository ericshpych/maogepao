package com.pico.notificationpet.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.notificationpet.data.ConnectionState
import com.pico.notificationpet.data.skin.SkinAnchor
import com.pico.notificationpet.data.skin.SkinBadgeStyle
import com.pico.notificationpet.data.skin.SkinPack
import com.pico.notificationpet.data.skin.SkinRenderer
import com.pico.notificationpet.data.skin.SkinRepository
import com.pico.notificationpet.data.skin.SkinStatusStyle
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * Skin-agnostic pet renderer.
 *
 * All skins share the same behavior: status indication, unread badge, idle
 * breathing/blinking, short hops, notification jump and click wobble. Qiqi
 * supplies bell/ear-side layers for status and badge; the other skins use the
 * generic dot/overlay drawing.
 */
@Composable
fun SkinPet(
    skin: SkinPack,
    skins: SkinRepository,
    status: ConnectionState,
    unreadCount: Int,
    pulse: Int,
    idle: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val animation = skin.animation
    val infinite = rememberInfiniteTransition(label = "skin_${skin.id}")

    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = animation.breathPeriodMs
                0f at 0 using FastOutSlowInEasing
                1f at (animation.breathPeriodMs * 0.42f).toInt() using LinearOutSlowInEasing
                0.9f at (animation.breathPeriodMs * 0.56f).toInt()
                0.35f at (animation.breathPeriodMs * 0.80f).toInt() using FastOutSlowInEasing
                0f at animation.breathPeriodMs
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "breath",
    )

    val floatPhase by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "float",
    )

    val statusPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (status == ConnectionState.Connecting) 1100 else 3000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "status_pulse",
    )

    val blink = remember { Animatable(1f) }
    val look = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val jumpX = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val squash = remember { Animatable(0f) }
    val wobble = remember { Animatable(0f) }
    val headUp = remember { Animatable(0f) }
    val happy = remember { Animatable(0f) }
    val dim = remember { Animatable(1f) }
    val badgePop = remember { Animatable(1f) }
    val blinkMutex = remember { Mutex() }

    val blinkOnce: suspend () -> Unit = remember {
        suspend {
            blinkMutex.withLock {
                blink.snapTo(1f)
                blink.animateTo(0.05f, tween(85, easing = FastOutLinearInEasing))
                blink.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
            }
            Unit
        }
    }

    val flashHappy: suspend () -> Unit = remember {
        suspend {
            if (skin.layers.containsKey("eyesHappy")) {
                happy.snapTo(0f)
                happy.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
                delay(420)
                happy.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(animation.blinkMinMs, animation.blinkMaxMs))
            blinkOnce()
        }
    }

    // Shared small roaming: short hops, glances and pauses.
    LaunchedEffect(Unit) {
        delay(Random.nextLong(1_300, 2_600))
        while (true) {
            when (Random.nextInt(100)) {
                in 0..34 -> {
                    val targetX = (Random.nextFloat() * 2f - 1f) * animation.roamRadiusDp
                    squash.animateTo(1f, tween((animation.hopDurationMs * 0.22f).toInt(), easing = FastOutSlowInEasing))
                    coroutineScope {
                        launch {
                            jumpX.animateTo(
                                targetValue = targetX,
                                animationSpec = tween(animation.hopDurationMs, easing = FastOutSlowInEasing),
                            )
                        }
                        launch {
                            lift.animateTo(
                                targetValue = -animation.hopHeightDp,
                                animationSpec = tween(
                                    (animation.hopDurationMs * 0.32f).toInt(),
                                    easing = FastOutLinearInEasing,
                                ),
                            )
                            lift.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    (animation.hopDurationMs * 0.68f).toInt(),
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                    }
                    squash.animateTo(1.2f, tween(85, easing = FastOutLinearInEasing))
                    squash.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f))
                }
                in 35..64 -> {
                    val dx = if (Random.nextBoolean()) 1.8f else -1.8f
                    look.animateTo(Offset(dx, 0f), tween(460, easing = FastOutSlowInEasing))
                    delay(Random.nextLong(750, 1_150))
                    look.animateTo(Offset.Zero, tween(620, easing = FastOutSlowInEasing))
                }
                in 65..80 -> blinkOnce()
                else -> delay(Random.nextLong(700, 1_500))
            }
            delay(Random.nextLong(animation.roamPauseMinMs, animation.roamPauseMaxMs))
        }
    }

    LaunchedEffect(idle) {
        dim.animateTo(
            targetValue = if (idle) 0.7f else 1f,
            animationSpec = tween(if (idle) 2_200 else 260),
        )
    }

    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        dim.animateTo(1f, tween(200))
        launch {
            headUp.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
            delay(150)
            headUp.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        }
        launch {
            squash.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
            lift.animateTo(
                targetValue = -animation.notifyHopHeightDp,
                animationSpec = tween(180, easing = FastOutLinearInEasing),
            )
            lift.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 260f))
            squash.animateTo(1.25f, tween(80, easing = FastOutLinearInEasing))
            squash.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f))
        }
        launch { flashHappy() }
    }

    LaunchedEffect(unreadCount) {
        if (unreadCount > 0) {
            badgePop.snapTo(0.4f)
            badgePop.animateTo(1.18f, spring(dampingRatio = 0.40f, stiffness = 500f))
            badgePop.animateTo(1f, spring(dampingRatio = 0.60f, stiffness = 350f))
        }
    }

    val canvasWidth = skin.canvas.widthDp.dp
    val canvasHeight = skin.canvas.heightDp.dp
    val layeredStatus = skin.status as? SkinStatusStyle.Layered
    val glowKey = when (status) {
        ConnectionState.Connected -> layeredStatus?.glowConnected
        ConnectionState.Connecting -> layeredStatus?.glowConnecting
        ConnectionState.Disconnected -> null
    }
    val glowAlpha = when (status) {
        ConnectionState.Connected -> 0.65f + 0.35f * statusPulse
        ConnectionState.Connecting -> 0.35f + 0.65f * statusPulse
        ConnectionState.Disconnected -> 0f
    }

    Box(
        modifier = modifier
            .size(canvasWidth, canvasHeight)
            .graphicsLayer {
                val floatY = -(0.45f + (floatPhase + 1f) * 0.48f) * (animation.floatDp / 1.4f)
                scaleX = 1f + breath * animation.breathScale * 0.7f + squash.value * 0.05f
                scaleY = 1f + breath * animation.breathScale - squash.value * 0.07f
                rotationZ = wobble.value + look.value.x * 0.35f
                translationX = jumpX.value.dp.toPx()
                translationY = (lift.value.dp + floatY.dp).toPx()
                alpha = dim.value
                transformOrigin = TransformOrigin(0.5f, 0.92f)
            }
            .semantics {
                contentDescription = "通知宠物"
                onClick(label = "打开通知历史") {
                    onDoubleTap()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        onTap()
                        scope.launch {
                            wobble.snapTo(0f)
                            wobble.animateTo(3.0f, tween(90, easing = FastOutSlowInEasing))
                            wobble.animateTo(-2.2f, tween(110, easing = FastOutSlowInEasing))
                            wobble.animateTo(1.0f, tween(90, easing = FastOutSlowInEasing))
                            wobble.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 260f))
                            flashHappy()
                        }
                    },
                    onDoubleTap = {
                        onDoubleTap()
                        scope.launch { flashHappy() }
                    },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        if (glowKey != null) {
            skins.image(skin, glowKey)?.let { glow ->
                Image(
                    bitmap = glow,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    alpha = glowAlpha,
                )
            }
        }

        SkinArtwork(
            skin = skin,
            skins = skins,
            blink = blink.value,
            look = look.value,
            happy = happy.value,
            headUp = headUp.value,
            modifier = Modifier.fillMaxSize(),
        )

        StatusOverlay(
            skin = skin,
            skins = skins,
            status = status,
            pulse = statusPulse,
        )

        BadgeOverlay(
            skin = skin,
            skins = skins,
            count = unreadCount,
            pop = badgePop.value,
        )
    }
}

@Composable
fun SkinThumbnail(
    skin: SkinPack,
    skins: SkinRepository,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        SkinArtwork(
            skin = skin,
            skins = skins,
            blink = 1f,
            look = Offset.Zero,
            happy = 0f,
            headUp = 0f,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun SkinArtwork(
    skin: SkinPack,
    skins: SkinRepository,
    blink: Float,
    look: Offset,
    happy: Float,
    headUp: Float,
    modifier: Modifier = Modifier,
) {
    if (skin.renderer == SkinRenderer.Onigiri) {
        OnigiriArtwork(
            blink = blink,
            look = look,
            headUp = headUp,
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = skin.scale
            scaleY = skin.scale
            transformOrigin = TransformOrigin(0.5f, 0.9f)
        },
    ) {
        ShadowAndHalo(skin = skin)
        skin.layerOrder.forEach { key ->
            when (key) {
                "eyes" -> EyeLayers(
                    skin = skin,
                    skins = skins,
                    blink = blink,
                    look = look,
                    happy = happy,
                    headUp = headUp,
                )
                else -> {
                    val bitmap = skins.image(skin, key) ?: return@forEach
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShadowAndHalo(skin: SkinPack) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val bottom = size.height * 0.93f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x262A211A), Color(0x002A211A)),
                center = Offset(cx, bottom),
                radius = size.width * 0.34f,
            ),
            topLeft = Offset(cx - size.width * 0.33f, bottom - size.height * 0.035f),
            size = Size(size.width * 0.66f, size.height * 0.07f),
        )
        if (skin.halo) {
            val center = Offset(cx, size.height * 0.50f)
            val radius = size.width * 0.54f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.06f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

@Composable
private fun EyeLayers(
    skin: SkinPack,
    skins: SkinRepository,
    blink: Float,
    look: Offset,
    happy: Float,
    headUp: Float,
) {
    val open = skins.image(skin, "eyesOpen")
    val closed = skins.image(skin, "eyesClosed")
    val happyBitmap = skins.image(skin, "eyesHappy")
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = look.x.dp.toPx()
                translationY = (look.y - headUp * 1.2f).dp.toPx()
            },
    ) {
        if (closed != null) {
            Image(
                bitmap = closed,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alpha = (1f - blink).coerceIn(0f, 1f),
            )
        }
        if (open != null) {
            Image(
                bitmap = open,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alpha = (blink * (1f - happy)).coerceIn(0f, 1f),
            )
        }
        if (happyBitmap != null && happy > 0f) {
            Image(
                bitmap = happyBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alpha = happy.coerceIn(0f, 1f),
            )
        }
    }
}

@Composable
private fun StatusOverlay(
    skin: SkinPack,
    skins: SkinRepository,
    status: ConnectionState,
    pulse: Float,
) {
    when (val style = skin.status) {
        is SkinStatusStyle.Layered -> {
            val key = when (status) {
                ConnectionState.Connected -> style.connected
                ConnectionState.Connecting -> style.connecting
                ConnectionState.Disconnected -> style.disconnected
            }
            val bitmap = skins.image(skin, key) ?: return
            val alpha = if (status == ConnectionState.Connecting) 0.55f + 0.45f * pulse else 1f
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                alpha = alpha,
            )
        }
        is SkinStatusStyle.Dot -> {
            val color = when (status) {
                ConnectionState.Connected -> Color(style.connected)
                ConnectionState.Connecting -> Color(style.connecting)
                ConnectionState.Disconnected -> Color(style.disconnected)
            }
            val alpha = if (status == ConnectionState.Connecting) {
                0.35f + 0.65f * pulse
            } else {
                1f
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(
                    size.width * style.anchor.x,
                    size.height * style.anchor.y,
                )
                val radius = style.sizeDp.dp.toPx() / 2f
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = radius + 0.9.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = radius,
                    center = center,
                )
            }
        }
    }
}

@Composable
private fun BadgeOverlay(
    skin: SkinPack,
    skins: SkinRepository,
    count: Int,
    pop: Float,
) {
    if (count <= 0) return
    val wide = count > 9
    val label = if (wide) "9+" else count.toString()

    when (val style = skin.badge) {
        is SkinBadgeStyle.Layered -> {
            val key = if (wide) style.wide else style.regular
            val bitmap = skins.image(skin, key) ?: return
            val badgeWidthDp = if (wide) 18f else 14f
            val badgeHeightDp = 14f
            val textSize = if (wide) style.wideTextSizeSp else style.textSizeSp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                        transformOrigin = TransformOrigin(style.anchor.x, style.anchor.y)
                    },
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                BadgeText(
                    label = label,
                    anchor = style.anchor,
                    widthDp = badgeWidthDp,
                    heightDp = badgeHeightDp,
                    textSizeSp = textSize,
                    color = Color(style.textColor),
                    canvasWidthDp = skin.canvas.widthDp,
                    canvasHeightDp = skin.canvas.heightDp,
                )
            }
        }
        is SkinBadgeStyle.Dot -> {
            val widthDp = if (wide) style.wideSizeDp else style.sizeDp
            val heightDp = style.sizeDp
            val shape = if (wide) RoundedCornerShape((heightDp / 2f).dp) else CircleShape
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                        transformOrigin = TransformOrigin(style.anchor.x, style.anchor.y)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .offset(
                            x = (skin.canvas.widthDp * style.anchor.x - widthDp / 2f).dp,
                            y = (skin.canvas.heightDp * style.anchor.y - heightDp / 2f).dp,
                        )
                        .size(widthDp.dp, heightDp.dp)
                        .clip(shape)
                        .background(Color(style.background))
                        .border(1.2.dp, Color(style.border), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = (if (wide) style.wideTextSizeSp else style.textSizeSp).sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(style.textColor),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgeText(
    label: String,
    anchor: SkinAnchor,
    widthDp: Float,
    heightDp: Float,
    textSizeSp: Float,
    color: Color,
    canvasWidthDp: Float,
    canvasHeightDp: Float,
) {
    Box(
        modifier = Modifier
            .offset(
                x = (canvasWidthDp * anchor.x - widthDp / 2f).dp,
                y = (canvasHeightDp * anchor.y - heightDp / 2f).dp,
            )
            .size(widthDp.dp, heightDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = textSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}
