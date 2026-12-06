package com.pico.notificationpet.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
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
 * All four pets share one restrained time language: the same breath period,
 * blink distribution, notification beat and amplitude caps. Personality lives
 * in the shape of the motion: Qiqi sways like a bell, Mianmian squashes like
 * dough, Piaopiao floats, and the onigiri rolls and bounces. Status, unread and
 * tap reactions use separate channels so they never cancel the idle loop.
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
    val motion = skin.motionProfile()
    val infinite = rememberInfiniteTransition(label = "skin_${skin.id}")

    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = PetMotionTiming.BREATH_PERIOD_MS / 2,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    // 飘飘 keeps a continuous slow float; the other three stay grounded.
    val floatPhase by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = motion.floatPeriodMs.coerceAtLeast(4_600),
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "float",
    )

    val statusPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == ConnectionState.Connecting) 2_600 else 3_200,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "status_pulse",
    )

    // Shared expression channels.
    val blink = remember { Animatable(1f) }
    val look = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val happy = remember { Animatable(0f) }
    val headUp = remember { Animatable(0f) }
    val dim = remember { Animatable(1f) }
    val badgePop = remember { Animatable(1f) }

    // Idle personality channels.
    val idleTilt = remember { Animatable(0f) }
    val idleSquash = remember { Animatable(0f) }
    val idleLift = remember { Animatable(0f) }
    val idleSway = remember { Animatable(0f) }

    // Notification channels stay separate from idle so a reaction never
    // cancels the idle loop (and vice versa).
    val reactTilt = remember { Animatable(0f) }
    val reactSquash = remember { Animatable(0f) }
    val reactLift = remember { Animatable(0f) }
    val reactSway = remember { Animatable(0f) }

    // Tap, connection and unread each have their own channel.
    val tapTilt = remember { Animatable(0f) }
    val statusTilt = remember { Animatable(0f) }
    val statusLift = remember { Animatable(0f) }
    val unreadTilt = remember { Animatable(0f) }
    val blinkMutex = remember { Mutex() }

    val blinkOnce: suspend () -> Unit = remember {
        suspend {
            blinkMutex.withLock {
                blink.snapTo(1f)
                blink.animateTo(
                    targetValue = 0.05f,
                    animationSpec = tween(
                        durationMillis = PetMotionTiming.BLINK_CLOSE_MS,
                        easing = FastOutLinearInEasing,
                    ),
                )
                blink.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = PetMotionTiming.BLINK_OPEN_MS,
                        easing = FastOutSlowInEasing,
                    ),
                )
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
            delay(Random.nextLong(PetMotionTiming.BLINK_MIN_MS, PetMotionTiming.BLINK_MAX_MS))
            blinkOnce()
        }
    }

    // One personality beat every 9-16 s; occasional glances in between.
    LaunchedEffect(motion.style) {
        delay(Random.nextLong(1_400L, 2_600L))
        while (true) {
            when (Random.nextInt(100)) {
                in 0..54 -> personalityIdle(
                    motion = motion,
                    tilt = idleTilt,
                    squash = idleSquash,
                    lift = idleLift,
                    sway = idleSway,
                )
                in 55..79 -> {
                    val dx = if (Random.nextBoolean()) 1.2f else -1.2f
                    look.animateTo(
                        targetValue = Offset(dx, 0f),
                        animationSpec = tween(420, easing = FastOutSlowInEasing),
                    )
                    delay(650)
                    look.animateTo(
                        targetValue = Offset.Zero,
                        animationSpec = tween(520, easing = FastOutSlowInEasing),
                    )
                }
                else -> delay(Random.nextLong(800L, 1_500L))
            }
            delay(Random.nextLong(PetMotionTiming.IDLE_MIN_MS, PetMotionTiming.IDLE_MAX_MS))
        }
    }

    LaunchedEffect(idle) {
        dim.animateTo(
            targetValue = if (idle) 0.7f else 1f,
            animationSpec = tween(if (idle) 2_200 else 260),
        )
    }

    // Streaming keeps a subtle listening lean; connecting leans a little
    // further and turns the status light amber. No flashing loop.
    LaunchedEffect(status) {
        val targetTilt = when (status) {
            ConnectionState.Connecting -> motion.statusTiltDeg * 1.25f
            ConnectionState.Connected -> motion.statusTiltDeg
            ConnectionState.Disconnected -> 0f
        }
        val targetLift = when (status) {
            ConnectionState.Connecting -> motion.statusLiftDp * 1.25f
            ConnectionState.Connected -> motion.statusLiftDp
            ConnectionState.Disconnected -> 0f
        }
        statusTilt.animateTo(targetTilt, tween(900, easing = FastOutSlowInEasing))
        statusLift.animateTo(targetLift, tween(900, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        dim.animateTo(1f, tween(200))
        launch {
            headUp.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
            delay(160)
            headUp.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        }
        launch { flashHappy() }
        notificationReaction(
            motion = motion,
            tilt = reactTilt,
            squash = reactSquash,
            lift = reactLift,
            sway = reactSway,
        )
    }

    LaunchedEffect(unreadCount) {
        if (unreadCount > 0) {
            badgePop.snapTo(0.85f)
            badgePop.animateTo(1.10f, spring(dampingRatio = 0.50f, stiffness = 380f))
            badgePop.animateTo(1f, spring(dampingRatio = 0.70f, stiffness = 300f))
            launch {
                unreadTilt.animateTo(
                    targetValue = motion.unreadTiltDeg,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                )
                delay(260)
                unreadTilt.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 200f))
            }
        } else {
            unreadTilt.animateTo(0f, tween(300))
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
        ConnectionState.Connecting -> 0.62f + 0.28f * statusPulse
        ConnectionState.Disconnected -> 0f
    }

    Box(
        modifier = modifier
            .size(canvasWidth, canvasHeight)
            .graphicsLayer {
                val totalTilt = (
                    idleTilt.value + reactTilt.value + tapTilt.value +
                        statusTilt.value + unreadTilt.value
                    ).coerceIn(
                    -PetMotionTiming.MAX_ROTATION_DEG,
                    PetMotionTiming.MAX_ROTATION_DEG,
                )
                val totalSquash = (idleSquash.value + reactSquash.value).coerceIn(
                    -PetMotionTiming.MAX_SQUASH,
                    PetMotionTiming.MAX_SQUASH,
                )
                val totalLift = (idleLift.value + reactLift.value + statusLift.value).coerceIn(
                    -PetMotionTiming.MAX_LIFT_DP,
                    PetMotionTiming.MAX_LIFT_DP,
                )
                val totalSway = (idleSway.value + reactSway.value).coerceIn(-2f, 2f)
                val continuousFloat = if (motion.style == PetMotionStyle.Float) {
                    -(0.45f + (floatPhase + 1f) * 0.48f) * (motion.idleLiftDp / 1.4f)
                } else {
                    0f
                }
                scaleX = 1f + breath * motion.breathScale * 0.7f + totalSquash * 0.55f
                scaleY = 1f + breath * motion.breathScale - totalSquash
                rotationZ = (totalTilt + look.value.x * 0.35f).coerceIn(
                    -PetMotionTiming.MAX_ROTATION_DEG,
                    PetMotionTiming.MAX_ROTATION_DEG,
                )
                translationX = totalSway.dp.toPx()
                translationY = (totalLift + continuousFloat).coerceIn(
                    -PetMotionTiming.MAX_LIFT_DP,
                    PetMotionTiming.MAX_LIFT_DP,
                ).dp.toPx()
                alpha = dim.value
                transformOrigin = TransformOrigin(0.5f, motion.pivotY)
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
                            tapTilt.snapTo(0f)
                            tapTilt.animateTo(2.0f, tween(90, easing = FastOutSlowInEasing))
                            tapTilt.animateTo(-1.2f, tween(110, easing = FastOutSlowInEasing))
                            tapTilt.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f))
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
            val alpha = if (status == ConnectionState.Connecting) 0.62f + 0.28f * pulse else 1f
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
                0.62f + 0.28f * pulse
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

private suspend fun personalityIdle(
    motion: PetMotionProfile,
    tilt: Animatable<Float, AnimationVector1D>,
    squash: Animatable<Float, AnimationVector1D>,
    lift: Animatable<Float, AnimationVector1D>,
    sway: Animatable<Float, AnimationVector1D>,
) {
    when (motion.style) {
        PetMotionStyle.Bell -> coroutineScope {
            launch {
                sway.animateTo(motion.idleSwayDp, tween(260, easing = FastOutSlowInEasing))
                sway.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 200f))
            }
            tilt.animateTo(motion.idleTiltDeg, tween(420, easing = FastOutSlowInEasing))
            delay(90)
            tilt.animateTo(-motion.idleTiltDeg * 0.55f, tween(360, easing = FastOutSlowInEasing))
            tilt.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 180f))
        }

        PetMotionStyle.Squish -> coroutineScope {
            launch {
                lift.animateTo(-motion.idleLiftDp, tween(300, easing = FastOutSlowInEasing))
                lift.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 200f))
            }
            squash.animateTo(motion.idleSquash, tween(620, easing = FastOutSlowInEasing))
            delay(90)
            squash.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 180f))
        }

        PetMotionStyle.Float -> coroutineScope {
            launch {
                sway.animateTo(motion.idleSwayDp, tween(1_100, easing = LinearOutSlowInEasing))
                sway.animateTo(0f, tween(1_200, easing = FastOutSlowInEasing))
            }
            tilt.animateTo(motion.idleTiltDeg, tween(900, easing = LinearOutSlowInEasing))
            delay(200)
            tilt.animateTo(-motion.idleTiltDeg, tween(900, easing = LinearOutSlowInEasing))
            tilt.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
        }

        PetMotionStyle.Bounce -> coroutineScope {
            launch {
                tilt.animateTo(motion.idleTiltDeg, tween(360, easing = FastOutSlowInEasing))
                tilt.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f))
            }
            launch {
                squash.animateTo(motion.idleSquash, tween(220, easing = FastOutSlowInEasing))
                squash.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 260f))
            }
            lift.animateTo(-motion.idleLiftDp, tween(220, easing = FastOutLinearInEasing))
            lift.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 240f))
        }
    }
}

private suspend fun notificationReaction(
    motion: PetMotionProfile,
    tilt: Animatable<Float, AnimationVector1D>,
    squash: Animatable<Float, AnimationVector1D>,
    lift: Animatable<Float, AnimationVector1D>,
    sway: Animatable<Float, AnimationVector1D>,
) {
    when (motion.style) {
        PetMotionStyle.Bell -> coroutineScope {
            launch {
                lift.animateTo(-motion.reactionLiftDp, tween(150, easing = FastOutLinearInEasing))
                lift.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 240f))
            }
            launch {
                sway.animateTo(motion.reactionSwayDp, tween(100, easing = FastOutSlowInEasing))
                sway.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            }
            tilt.animateTo(motion.reactionTiltDeg, tween(90, easing = FastOutLinearInEasing))
            tilt.animateTo(-motion.reactionTiltDeg * 0.7f, tween(120, easing = FastOutSlowInEasing))
            tilt.animateTo(motion.reactionTiltDeg * 0.33f, tween(100, easing = FastOutSlowInEasing))
            tilt.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 200f))
        }

        PetMotionStyle.Squish -> coroutineScope {
            launch {
                lift.animateTo(-motion.reactionLiftDp, tween(140, easing = FastOutLinearInEasing))
                lift.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 240f))
            }
            squash.animateTo(motion.reactionSquash, tween(110, easing = FastOutSlowInEasing))
            delay(70)
            squash.animateTo(-0.08f, spring(dampingRatio = 0.55f, stiffness = 220f))
            squash.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 200f))
        }

        PetMotionStyle.Float -> coroutineScope {
            launch {
                lift.animateTo(-motion.reactionLiftDp, tween(300, easing = LinearOutSlowInEasing))
                lift.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
            }
            launch {
                sway.animateTo(motion.reactionSwayDp, tween(300, easing = LinearOutSlowInEasing))
                sway.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
            }
            tilt.animateTo(motion.reactionTiltDeg, tween(300, easing = LinearOutSlowInEasing))
            tilt.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        }

        PetMotionStyle.Bounce -> coroutineScope {
            launch {
                tilt.animateTo(motion.reactionTiltDeg, tween(110, easing = FastOutSlowInEasing))
                tilt.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f))
            }
            squash.animateTo(motion.reactionSquash, tween(80, easing = FastOutSlowInEasing))
            lift.animateTo(-motion.reactionLiftDp, tween(130, easing = FastOutLinearInEasing))
            lift.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = 260f))
            lift.animateTo(-motion.reactionLiftDp * 0.23f, tween(80, easing = FastOutSlowInEasing))
            lift.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 240f))
            squash.animateTo(-0.06f, tween(80, easing = FastOutSlowInEasing))
            squash.animateTo(0f, spring(dampingRatio = 0.70f, stiffness = 220f))
        }
    }
}
