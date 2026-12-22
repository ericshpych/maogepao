package com.ericshpy.maogepao.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ericshpy.maogepao.data.ConnectionState
import com.ericshpy.maogepao.data.skin.SkinAnchor
import com.ericshpy.maogepao.data.skin.SkinBadgeStyle
import com.ericshpy.maogepao.data.skin.SkinPack
import com.ericshpy.maogepao.data.skin.SkinRenderer
import com.ericshpy.maogepao.data.skin.SkinRepository
import com.ericshpy.maogepao.data.skin.SkinStatusStyle
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * Shared breath curve with a small overshoot at the top of the inhale. Passing
 * a start offset shifts the phase, which is how the chest follow and the four
 * personalities avoid breathing in lockstep while keeping the same period.
 */
private fun breathSpec(offsetMs: Int): InfiniteRepeatableSpec<Float> {
    val inhale = PetMotionTiming.BREATH_INHALE_MS
    val hold = PetMotionTiming.BREATH_HOLD_MS
    val exhale = PetMotionTiming.BREATH_EXHALE_MS
    return infiniteRepeatable(
        animation = keyframes {
            durationMillis = PetMotionTiming.BREATH_PERIOD_MS
            0f at 0
            1.015f at inhale using PetEasing.Arrive
            1f at inhale + 140 using PetEasing.Glide
            1f at inhale + hold
            0f at inhale + hold + exhale using PetEasing.Glide
            0f at PetMotionTiming.BREATH_PERIOD_MS
        },
        repeatMode = RepeatMode.Restart,
        initialStartOffset = StartOffset(offsetMs),
    )
}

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
internal fun SkinPet(
    skin: SkinPack,
    skins: SkinRepository,
    status: ConnectionState,
    unreadCount: Int,
    pulse: Int,
    idle: Boolean,
    presencePose: PetCompanionship.Pose,
    canInteract: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val interactionAllowed by rememberUpdatedState(canInteract)
    val latestTap by rememberUpdatedState(onTap)
    val latestDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestLongPress by rememberUpdatedState(onLongPress)
    val settle by animateFloatAsState(
        if (presencePose == PetCompanionship.Pose.Rest) 1f else 0f,
        tween(540, easing = PetEasing.Glide), label = "pet_rest",
    )
    val stretch by animateFloatAsState(
        if (presencePose == PetCompanionship.Pose.Stretch) 1f else 0f,
        tween(400, easing = PetEasing.Glide), label = "pet_stretch",
    )
    val notice by animateFloatAsState(
        if (presencePose == PetCompanionship.Pose.Notice) 1f else 0f,
        tween(260, easing = PetEasing.Arrive), label = "pet_curious",
    )
    val greet by animateFloatAsState(
        if (presencePose == PetCompanionship.Pose.Greet) 1f else 0f,
        tween(if (presencePose == PetCompanionship.Pose.Greet) 220 else 380, easing = PetEasing.Glide),
        label = "pet_greet",
    )
    // A notification cuts through a doze or greeting immediately, even while
    // the ambient animation is easing. Preserve the original notification beat.
    val restMix = if (canInteract) settle else 0f
    val stretchMix = if (canInteract) stretch else 0f
    val noticeMix = if (canInteract) notice else 0f
    val greetMix = if (canInteract) greet else 0f
    val motion = skin.motionProfile()
    val infinite = rememberInfiniteTransition(label = "skin_${skin.id}")

    // Asymmetric breath: a quick cushioned inhale, a short hold, a longer
    // exhale and a rest at the bottom. The chest (scaleX) follows the belly
    // (scaleY) by a few frames, so the body never inflates as one rigid balloon.
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = remember(motion.breathPhaseMs) {
            breathSpec(motion.breathPhaseMs)
        },
        label = "breath",
    )
    val breathFollow by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = remember(motion.breathPhaseMs, motion.breathFollowLagMs) {
            breathSpec(motion.breathPhaseMs + motion.breathFollowLagMs)
        },
        label = "breath_follow",
    )
    // A slow wave nudges each breath's depth, so no two breaths are identical.
    val breathGainPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = remember(motion.breathPhaseMs) {
            infiniteRepeatable(
                animation = tween(
                    durationMillis = PetMotionTiming.BREATH_GAIN_PERIOD_MS,
                    easing = PetEasing.Sine,
                ),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(
                    (motion.breathPhaseMs + 1_300) % PetMotionTiming.BREATH_GAIN_PERIOD_MS,
                ),
            )
        },
        label = "breath_gain",
    )
    val breathGain = 1f + (breathGainPhase * 2f - 1f) * motion.breathGain

    // Two incommensurate micro oscillators keep a faint drift alive between
    // authored beats; they are what stop the pet from ever looking frozen.
    val microSwayPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = remember(motion.microPhaseMs) {
            infiniteRepeatable(
                animation = tween(
                    durationMillis = PetMotionTiming.MICRO_SWAY_PERIOD_MS,
                    easing = PetEasing.Sine,
                ),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(motion.microPhaseMs),
            )
        },
        label = "micro_sway",
    )
    val microTiltPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = remember(motion.microPhaseMs) {
            infiniteRepeatable(
                animation = tween(
                    durationMillis = PetMotionTiming.MICRO_TILT_PERIOD_MS,
                    easing = PetEasing.Sine,
                ),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(motion.microPhaseMs + 2_300),
            )
        },
        label = "micro_tilt",
    )
    val microSway = (microSwayPhase * 2f - 1f) * motion.microSwayDp
    val microTilt = (microTiltPhase * 2f - 1f) * motion.microTiltDeg

    // 飘飘 keeps a continuous slow float; the other three stay grounded.
    // The rise is longer than the fall so the arc reads as buoyancy, not a sine.
    val floatPhase by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = remember(motion.floatPeriodMs, motion.microPhaseMs) {
            val duration = motion.floatPeriodMs.coerceAtLeast(4_600)
            infiniteRepeatable(
                animation = keyframes {
                    durationMillis = duration
                    -1f at 0
                    1f at duration * 58 / 100 using PetEasing.Glide
                    -1f at duration using PetEasing.Glide
                },
                repeatMode = RepeatMode.Restart,
                initialStartOffset = StartOffset((motion.microPhaseMs + 600) % duration),
            )
        },
        label = "float",
    )
    val floatTilt = if (motion.style == PetMotionStyle.Float) {
        floatPhase * motion.floatTiltDeg
    } else {
        0f
    }

    val statusPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (status == ConnectionState.Connecting) 2_600 else 3_200,
                easing = PetEasing.Sine,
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
    val tapSquash = remember { Animatable(0f) }
    val tapLift = remember { Animatable(0f) }
    val statusTilt = remember { Animatable(0f) }
    val statusLift = remember { Animatable(0f) }
    val statusSway = remember { Animatable(0f) }
    val unreadTilt = remember { Animatable(0f) }

    // Secondary motion: the head/eyes arrive after the body, and the blink
    // carries a tiny nod so the lid never moves in isolation.
    val blinkDip = remember { Animatable(0f) }
    val followX = remember { Animatable(0f) }
    val followY = remember { Animatable(0f) }
    val blinkMutex = remember { Mutex() }

    val blinkOnce: suspend (BlinkPlan) -> Unit = remember(motion) {
        { plan ->
            blinkMutex.withLock {
                blink.snapTo(1f)
                val target = 1f - (1f - motion.blinkClose) * plan.closure.coerceIn(0.5f, 1f)
                coroutineScope {
                    launch {
                        blinkDip.animateTo(
                            targetValue = motion.blinkDipDp * plan.closure,
                            animationSpec = tween(plan.closeMs, easing = PetEasing.Depart),
                        )
                        blinkDip.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(plan.openMs, easing = PetEasing.Arrive),
                        )
                    }
                    // Rest for a beat on the closed frame instead of snapping
                    // open the instant the lid reaches the bottom.
                    blink.animateTo(target, tween(plan.closeMs, easing = PetEasing.Depart))
                    delay(plan.holdMs)
                    blink.animateTo(1f, tween(plan.openMs, easing = PetEasing.Arrive))
                }
                // Hold the open eye briefly so the next close can never stack
                // into an accidental triple blink.
                delay(plan.openHoldMs)
            }
            Unit
        }
    }

    val flashHappy: suspend () -> Unit = remember {
        suspend {
            if (skin.layers.containsKey("eyesHappy")) {
                happy.snapTo(0f)
                happy.animateTo(1f, tween(120, easing = PetEasing.Arrive))
                delay(430)
                happy.animateTo(0f, tween(200, easing = PetEasing.Glide))
            }
        }
    }

    LaunchedEffect(motion) {
        while (true) {
            val plan = PetBlinkRhythm.nextPlan(profile = motion)
            delay(plan.delayMs)
            blinkOnce(plan)
            if (plan.doubleBlink) {
                // Rare accent: a quick second blink after a short open beat.
                blinkOnce(
                    plan.copy(
                        closure = 0.85f,
                        closeMs = PetMotionTiming.BLINK_CLOSE_MS,
                        holdMs = PetMotionTiming.BLINK_CLOSED_HOLD_MS,
                        openMs = PetMotionTiming.BLINK_OPEN_MS,
                        openHoldMs = PetMotionTiming.BLINK_OPEN_HOLD_MS,
                        doubleBlink = false,
                    ),
                )
            }
        }
    }

    // One personality beat every 9-16 s; glances and double-takes fill the gaps.
    LaunchedEffect(motion) {
        delay(Random.nextLong(1_500L, 2_700L))
        while (true) {
            when (Random.nextInt(100)) {
                in 0..61 -> personalityIdle(
                    motion = motion,
                    tilt = idleTilt,
                    squash = idleSquash,
                    lift = idleLift,
                    sway = idleSway,
                    followX = followX,
                    followY = followY,
                )
                in 62..86 -> idleGlance(look)
                else -> {
                    idleGlance(look)
                    delay(420)
                    idleGlance(look)
                }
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
        statusTilt.animateTo(targetTilt, tween(900, easing = PetEasing.Glide))
        statusLift.animateTo(targetLift, tween(900, easing = PetEasing.Glide))
        // The lower body drifts into the lean a few frames after the head.
        launch {
            delay(140)
            statusSway.animateTo(
                targetValue = targetTilt * 0.35f,
                animationSpec = tween(1_100, easing = PetEasing.Glide),
            )
        }
    }

    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        dim.animateTo(1f, tween(200))
        // The eyes notice first, then lift and brighten; the body answers in
        // notificationReaction on the same shared beat.
        launch {
            headUp.animateTo(0.35f, tween(90, easing = PetEasing.Arrive))
            delay(60)
            headUp.animateTo(1f, tween(110, easing = PetEasing.Arrive))
            delay(120)
            headUp.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 220f))
        }
        launch {
            delay(50)
            look.animateTo(Offset(0.15f, -0.32f), tween(100, easing = PetEasing.Arrive))
            delay(180)
            look.animateTo(Offset.Zero, tween(360, easing = PetEasing.Glide))
        }
        launch {
            delay(40)
            flashHappy()
        }
        notificationReaction(
            motion = motion,
            tilt = reactTilt,
            squash = reactSquash,
            lift = reactLift,
            sway = reactSway,
            followX = followX,
            followY = followY,
        )
    }

    LaunchedEffect(unreadCount) {
        if (unreadCount > 0) {
            badgePop.snapTo(0.86f)
            badgePop.animateTo(1.10f, spring(dampingRatio = 0.50f, stiffness = 380f))
            badgePop.animateTo(1f, spring(dampingRatio = 0.70f, stiffness = 300f))
            launch {
                unreadTilt.animateTo(
                    targetValue = motion.unreadTiltDeg,
                    animationSpec = tween(150, easing = PetEasing.Arrive),
                )
                delay(210)
                unreadTilt.animateTo(
                    targetValue = -motion.unreadTiltDeg * 0.28f,
                    animationSpec = tween(170, easing = PetEasing.Glide),
                )
                unreadTilt.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 200f))
            }
            launch {
                delay(55)
                trail(
                    channel = followX,
                    displacement = motion.unreadTiltDeg,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.60f,
                )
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
                val companionTilt = 1.2f * noticeMix - 1.6f * greetMix + 0.6f * restMix
                val companionSquash = -0.043f * stretchMix + 0.035f * restMix
                val totalTilt = (
                    idleTilt.value + reactTilt.value + (if (canInteract) tapTilt.value else 0f) +
                        statusTilt.value + unreadTilt.value + microTilt + floatTilt + companionTilt
                    ).coerceIn(
                    -PetMotionTiming.MAX_ROTATION_DEG,
                    PetMotionTiming.MAX_ROTATION_DEG,
                )
                val totalSquash = (
                    idleSquash.value + reactSquash.value + (if (canInteract) tapSquash.value else 0f) + companionSquash
                    ).coerceIn(
                    -PetMotionTiming.MAX_SQUASH,
                    PetMotionTiming.MAX_SQUASH,
                )
                val totalLift = (
                    idleLift.value + reactLift.value + (if (canInteract) tapLift.value else 0f) +
                        statusLift.value + blinkDip.value
                    ).coerceIn(
                    -PetMotionTiming.MAX_LIFT_DP,
                    PetMotionTiming.MAX_LIFT_DP,
                )
                val totalSway = (
                    idleSway.value + reactSway.value + statusSway.value + microSway
                    ).coerceIn(-2.2f, 2.2f)
                val continuousFloat = if (motion.style == PetMotionStyle.Float &&
                    presencePose != PetCompanionship.Pose.Stroll
                ) {
                    -(0.45f + (floatPhase + 1f) * 0.48f) * (motion.idleLiftDp / 1.4f)
                } else {
                    0f
                }
                // Belly and chest expand a few frames apart.
                scaleX = 1f + breathFollow * breathGain * motion.breathScale * 0.8f +
                    totalSquash * 0.55f
                scaleY = 1f + breath * breathGain * motion.breathScale - totalSquash
                rotationZ = (totalTilt + look.value.x * 0.25f).coerceIn(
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
                // Accessibility users keep the old history action, with a
                // separate explicit action to greet the pet.
                onClick(label = "打开通知历史") {
                    latestDoubleTap()
                    true
                }
                if (canInteract) customActions = listOf(CustomAccessibilityAction("和宠物打招呼") {
                    latestTap()
                    true
                })
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = tap@{
                        if (!interactionAllowed) return@tap
                        latestTap()
                        scope.launch {
                            coroutineScope {
                                launch {
                                    tapTilt.snapTo(0f)
                                    tapTilt.animateTo(2.0f, tween(80, easing = PetEasing.Arrive))
                                    tapTilt.animateTo(-1.25f, tween(100, easing = PetEasing.Glide))
                                    tapTilt.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.50f, stiffness = 240f),
                                    )
                                }
                                launch {
                                    // A tap also presses the body down a touch,
                                    // then lets the same spring bring it back.
                                    tapSquash.snapTo(0f)
                                    tapSquash.animateTo(0.030f, tween(70, easing = PetEasing.Depart))
                                    tapSquash.animateTo(-0.020f, tween(90, easing = PetEasing.Arrive))
                                    tapSquash.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.55f, stiffness = 240f),
                                    )
                                }
                                launch {
                                    tapLift.snapTo(0f)
                                    tapLift.animateTo(0.40f, tween(60, easing = PetEasing.Depart))
                                    tapLift.animateTo(-0.55f, tween(100, easing = PetEasing.Arrive))
                                    tapLift.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.55f, stiffness = 250f),
                                    )
                                }
                                launch {
                                    delay(40)
                                    trail(
                                        channel = followY,
                                        displacement = 0.40f,
                                        coefficient = motion.followLiftFactor,
                                        lagMs = 40L,
                                        damping = 0.60f,
                                    )
                                }
                            }
                            if (interactionAllowed) flashHappy()
                        }
                    },
                    onDoubleTap = {
                        latestDoubleTap()
                        scope.launch { if (interactionAllowed) flashHappy() }
                    },
                    onLongPress = { latestLongPress() },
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
            blink = minOf(blink.value, 1f - (1f - motion.blinkClose) * restMix),
            look = look.value + Offset(1.1f * noticeMix, -0.4f * noticeMix - 0.8f * greetMix),
            follow = Offset(followX.value, followY.value),
            happy = maxOf(happy.value, greetMix),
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
    follow: Offset = Offset.Zero,
    happy: Float,
    headUp: Float,
    modifier: Modifier = Modifier,
) {
    if (skin.renderer == SkinRenderer.Onigiri) {
        OnigiriArtwork(
            blink = blink,
            look = look,
            follow = follow,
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
                    follow = follow,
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
    follow: Offset,
    happy: Float,
    headUp: Float,
) {
    val open = skins.image(skin, "eyesOpen")
    val closed = skins.image(skin, "eyesClosed")
    val happyBitmap = skins.image(skin, "eyesHappy")
    val piaopiaoEyes = if (skin.id == "piaopiao" && open != null && closed != null) {
        PiaopiaoEyes.frame(blink, happy)
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = (look.x + follow.x).dp.toPx()
                translationY = (look.y + follow.y - headUp * 0.55f).dp.toPx()
            },
    ) {
        if (piaopiaoEyes != null) {
            val bitmap = if (piaopiaoEyes.closed) checkNotNull(closed) else checkNotNull(open)
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // The midpoint of the two eyes on Piaopiao's 240px artwork.
                    transformOrigin = TransformOrigin(0.5f, 0.47f)
                    scaleY = piaopiaoEyes.scaleY
                },
                contentScale = ContentScale.Fit,
            )
            return@Box
        }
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

/**
 * A quick, slightly overshooting saccade. Real eyes jump in ~100 ms and then
 * settle; the old 420 ms slide is what made the glance read as a camera pan.
 */
private suspend fun idleGlance(look: Animatable<Offset, AnimationVector2D>) {
    val dx = if (Random.nextBoolean()) 1.25f else -1.25f
    val dy = Random.nextFloat() * 0.4f - 0.2f
    look.animateTo(Offset(dx, dy), tween(120, easing = PetEasing.Arrive))
    delay(250)
    look.animateTo(Offset(dx * 0.35f, dy * 0.6f), tween(90, easing = PetEasing.Arrive))
    delay(130)
    look.animateTo(Offset.Zero, tween(420, easing = PetEasing.Glide))
}

/**
 * Secondary follow: a channel starts after [lagMs], trails the body by
 * `-displacement * coefficient`, then springs back. This is the drag that makes
 * the eyes feel attached to the body with a little weight.
 */
private suspend fun trail(
    channel: Animatable<Float, AnimationVector1D>,
    displacement: Float,
    coefficient: Float,
    lagMs: Long,
    damping: Float = 0.58f,
) {
    if (displacement == 0f || coefficient == 0f) return
    delay(lagMs)
    channel.animateTo(
        targetValue = -displacement * coefficient,
        animationSpec = tween(110, easing = PetEasing.Arrive),
    )
    channel.animateTo(
        targetValue = 0f,
        animationSpec = spring(dampingRatio = damping, stiffness = 220f),
    )
}

private suspend fun personalityIdle(
    motion: PetMotionProfile,
    tilt: Animatable<Float, AnimationVector1D>,
    squash: Animatable<Float, AnimationVector1D>,
    lift: Animatable<Float, AnimationVector1D>,
    sway: Animatable<Float, AnimationVector1D>,
    followX: Animatable<Float, AnimationVector1D>,
    followY: Animatable<Float, AnimationVector1D>,
) {
    when (motion.style) {
        // 七七: head leads, the body answers late and the pendulum decays in
        // three shrinking swings instead of a single ease back.
        PetMotionStyle.Bell -> coroutineScope {
            launch {
                tilt.animateTo(motion.idleTiltDeg, tween(340, easing = PetEasing.Arrive))
                tilt.animateTo(-motion.idleTiltDeg * 0.62f, tween(250, easing = PetEasing.Glide))
                tilt.animateTo(motion.idleTiltDeg * 0.24f, tween(220, easing = PetEasing.Glide))
                tilt.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 210f))
            }
            launch {
                delay(70)
                sway.animateTo(motion.idleSwayDp, tween(300, easing = PetEasing.Glide))
                sway.animateTo(
                    -motion.idleSwayDp * 0.35f,
                    spring(dampingRatio = 0.55f, stiffness = 220f),
                )
                sway.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 200f))
            }
            launch {
                delay(60)
                lift.animateTo(-motion.idleLiftDp, tween(220, easing = PetEasing.Arrive))
                lift.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 230f))
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.idleTiltDeg,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs.toLong(),
                )
            }
        }

        // 绵绵: squash travels through the body first; lift and sway arrive
        // after it, so the dough appears to settle rather than bounce.
        PetMotionStyle.Squish -> coroutineScope {
            launch {
                squash.animateTo(
                    motion.idleSquash * 0.65f,
                    tween(180, easing = PetEasing.Depart),
                )
                squash.animateTo(-motion.idleSquash, tween(160, easing = PetEasing.Arrive))
                squash.animateTo(
                    motion.idleSquash * 0.35f,
                    tween(140, easing = PetEasing.Glide),
                )
                squash.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = 200f))
            }
            launch {
                delay(40)
                lift.animateTo(
                    motion.idleLiftDp * 0.4f,
                    tween(150, easing = PetEasing.Depart),
                )
                lift.animateTo(-motion.idleLiftDp, tween(220, easing = PetEasing.Arrive))
                lift.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 210f))
            }
            launch {
                delay(90)
                sway.animateTo(motion.idleSwayDp, tween(260, easing = PetEasing.Glide))
                sway.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 180f))
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.idleLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.50f,
                )
            }
        }

        // 飘飘: a long horizontal arc leads, the lean and lift follow much
        // later; nothing snaps, everything keeps travelling.
        PetMotionStyle.Float -> coroutineScope {
            launch {
                sway.animateTo(motion.idleSwayDp, tween(1_300, easing = PetEasing.Glide))
                sway.animateTo(
                    -motion.idleSwayDp * 0.30f,
                    tween(1_400, easing = PetEasing.Glide),
                )
                sway.animateTo(0f, tween(1_100, easing = PetEasing.Glide))
            }
            launch {
                delay(160)
                tilt.animateTo(motion.idleTiltDeg, tween(1_000, easing = PetEasing.Glide))
                tilt.animateTo(
                    -motion.idleTiltDeg * 0.65f,
                    tween(1_100, easing = PetEasing.Glide),
                )
                tilt.animateTo(0f, tween(900, easing = PetEasing.Glide))
            }
            launch {
                delay(80)
                lift.animateTo(-motion.idleLiftDp, tween(1_150, easing = PetEasing.Glide))
                lift.animateTo(0f, tween(1_350, easing = PetEasing.Glide))
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.idleSwayDp * 0.7f + motion.idleTiltDeg * 0.4f,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.72f,
                )
            }
        }

        // 饭团: crouch, pop, land, rebound. A full little hop that still stays
        // inside the shared amplitude caps.
        PetMotionStyle.Bounce -> coroutineScope {
            launch {
                squash.animateTo(
                    motion.idleSquash * 0.85f,
                    tween(110, easing = PetEasing.Depart),
                )
                squash.animateTo(
                    -motion.idleSquash * 0.75f,
                    tween(90, easing = PetEasing.Arrive),
                )
                squash.animateTo(motion.idleSquash, tween(80, easing = PetEasing.Depart))
                squash.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = 260f))
            }
            launch {
                delay(30)
                lift.animateTo(
                    motion.idleLiftDp * 0.30f,
                    tween(95, easing = PetEasing.Depart),
                )
                lift.animateTo(-motion.idleLiftDp, tween(140, easing = PetEasing.Arrive))
                lift.animateTo(0f, spring(dampingRatio = 0.38f, stiffness = 300f))
                lift.animateTo(
                    -motion.idleLiftDp * 0.26f,
                    tween(80, easing = PetEasing.Arrive),
                )
                lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 250f))
            }
            launch {
                delay(80)
                tilt.animateTo(motion.idleTiltDeg, tween(110, easing = PetEasing.Arrive))
                tilt.animateTo(
                    -motion.idleTiltDeg * 0.42f,
                    tween(130, easing = PetEasing.Glide),
                )
                tilt.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 230f))
            }
            launch {
                delay(60)
                sway.animateTo(motion.idleSwayDp, tween(130, easing = PetEasing.Arrive))
                sway.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f))
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.idleLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.50f,
                )
            }
        }
    }
}

/**
 * Layered notification beat, shared by all four skins:
 *
 *   0-70 ms    anticipation (crouch / lean the other way)
 *   70-220 ms  primary pop, body first
 *   85-300 ms  head and lateral trail follow a few frames later
 *   300-700 ms overshoot, counter-swing and spring settle
 *
 * The eyes always arrive after the body via [trail], never on the same frame.
 */
private suspend fun notificationReaction(
    motion: PetMotionProfile,
    tilt: Animatable<Float, AnimationVector1D>,
    squash: Animatable<Float, AnimationVector1D>,
    lift: Animatable<Float, AnimationVector1D>,
    sway: Animatable<Float, AnimationVector1D>,
    followX: Animatable<Float, AnimationVector1D>,
    followY: Animatable<Float, AnimationVector1D>,
) {
    when (motion.style) {
        // 七七: a three-beat bell swing. The head commits first; lift and sway
        // are small supporting instruments, not the main event.
        PetMotionStyle.Bell -> coroutineScope {
            launch {
                tilt.animateTo(
                    -motion.reactionTiltDeg * 0.18f,
                    tween(PetMotionTiming.NOTIFICATION_ANTICIPATION_MS, easing = PetEasing.Depart),
                )
                tilt.animateTo(
                    motion.reactionTiltDeg,
                    tween(PetMotionTiming.NOTIFICATION_POP_MS, easing = PetEasing.Arrive),
                )
                tilt.animateTo(
                    -motion.reactionTiltDeg * 0.58f,
                    tween(150, easing = PetEasing.Glide),
                )
                tilt.animateTo(
                    motion.reactionTiltDeg * 0.20f,
                    tween(140, easing = PetEasing.Glide),
                )
                tilt.animateTo(0f, spring(dampingRatio = 0.54f, stiffness = 200f))
            }
            launch {
                delay(35)
                lift.animateTo(
                    motion.reactionLiftDp * 0.12f,
                    tween(60, easing = PetEasing.Depart),
                )
                lift.animateTo(-motion.reactionLiftDp, tween(150, easing = PetEasing.Arrive))
                delay(40)
                lift.animateTo(0f, spring(dampingRatio = 0.48f, stiffness = 230f))
            }
            launch {
                delay(85)
                sway.animateTo(motion.reactionSwayDp, tween(120, easing = PetEasing.Arrive))
                sway.animateTo(
                    -motion.reactionSwayDp * 0.32f,
                    tween(150, easing = PetEasing.Glide),
                )
                sway.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 200f))
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.reactionTiltDeg,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs.toLong(),
                )
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.reactionLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs + 15L,
                )
            }
        }

        // 绵绵: squash is the lead instrument. It caves, stretches tall, lands
        // in a splat and then wobbles back to round.
        PetMotionStyle.Squish -> coroutineScope {
            launch {
                squash.animateTo(
                    motion.reactionSquash * 0.65f,
                    tween(70, easing = PetEasing.Depart),
                )
                squash.animateTo(
                    -motion.reactionSquash * 1.05f,
                    tween(140, easing = PetEasing.Arrive),
                )
                squash.animateTo(
                    motion.reactionSquash * 0.55f,
                    tween(90, easing = PetEasing.Depart),
                )
                squash.animateTo(
                    -motion.reactionSquash * 0.18f,
                    tween(100, easing = PetEasing.Glide),
                )
                squash.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 190f))
            }
            launch {
                delay(40)
                lift.animateTo(
                    motion.reactionLiftDp * 0.18f,
                    tween(70, easing = PetEasing.Depart),
                )
                lift.animateTo(-motion.reactionLiftDp, tween(150, easing = PetEasing.Arrive))
                delay(30)
                lift.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 210f))
            }
            launch {
                delay(90)
                sway.animateTo(motion.reactionSwayDp, tween(160, easing = PetEasing.Glide))
                sway.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 180f))
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.reactionLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.50f,
                )
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.reactionSwayDp + motion.reactionTiltDeg * 0.4f,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.50f,
                )
            }
        }

        // 飘飘: sink, long buoyant rise, a hang at the top and a slow fall with
        // a residual bob. Nothing overshoots; the follow-through carries it.
        PetMotionStyle.Float -> coroutineScope {
            launch {
                lift.animateTo(
                    motion.reactionLiftDp * 0.12f,
                    tween(90, easing = PetEasing.Glide),
                )
                lift.animateTo(-motion.reactionLiftDp, tween(260, easing = PetEasing.Glide))
                delay(50)
                lift.animateTo(0f, tween(330, easing = PetEasing.Glide))
                delay(40)
                lift.animateTo(
                    -motion.reactionLiftDp * 0.10f,
                    tween(160, easing = PetEasing.Glide),
                )
                lift.animateTo(0f, tween(200, easing = PetEasing.Glide))
            }
            launch {
                delay(90)
                sway.animateTo(motion.reactionSwayDp, tween(300, easing = PetEasing.Glide))
                sway.animateTo(
                    -motion.reactionSwayDp * 0.26f,
                    tween(340, easing = PetEasing.Glide),
                )
                sway.animateTo(0f, tween(280, easing = PetEasing.Glide))
            }
            launch {
                delay(130)
                tilt.animateTo(motion.reactionTiltDeg, tween(300, easing = PetEasing.Glide))
                tilt.animateTo(
                    -motion.reactionTiltDeg * 0.48f,
                    tween(320, easing = PetEasing.Glide),
                )
                tilt.animateTo(0f, tween(260, easing = PetEasing.Glide))
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.reactionLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.72f,
                )
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.reactionTiltDeg,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs + 20L,
                    damping = 0.72f,
                )
            }
        }

        // 饭团: crouch, pop, land, rebound. The squash stretches on the way up,
        // flattens on impact and the roll continues a beat after landing.
        PetMotionStyle.Bounce -> coroutineScope {
            launch {
                squash.animateTo(
                    motion.reactionSquash * 0.85f,
                    tween(70, easing = PetEasing.Depart),
                )
                squash.animateTo(
                    -motion.reactionSquash * 1.05f,
                    tween(90, easing = PetEasing.Arrive),
                )
                squash.animateTo(
                    motion.reactionSquash * 1.05f,
                    tween(70, easing = PetEasing.Depart),
                )
                squash.animateTo(
                    -motion.reactionSquash * 0.22f,
                    tween(90, easing = PetEasing.Arrive),
                )
                squash.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = 250f))
            }
            launch {
                delay(55)
                lift.animateTo(
                    motion.reactionLiftDp * 0.22f,
                    tween(60, easing = PetEasing.Depart),
                )
                lift.animateTo(-motion.reactionLiftDp, tween(140, easing = PetEasing.Arrive))
                delay(20)
                lift.animateTo(0f, spring(dampingRatio = 0.38f, stiffness = 300f))
                delay(70)
                lift.animateTo(
                    -motion.reactionLiftDp * 0.26f,
                    tween(90, easing = PetEasing.Arrive),
                )
                lift.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 260f))
            }
            launch {
                delay(75)
                tilt.animateTo(
                    motion.reactionTiltDeg,
                    tween(110, easing = PetEasing.Arrive),
                )
                tilt.animateTo(
                    -motion.reactionTiltDeg * 0.45f,
                    tween(120, easing = PetEasing.Glide),
                )
                tilt.animateTo(
                    motion.reactionTiltDeg * 0.16f,
                    tween(100, easing = PetEasing.Glide),
                )
                tilt.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 230f))
            }
            launch {
                delay(95)
                sway.animateTo(motion.reactionSwayDp, tween(110, easing = PetEasing.Arrive))
                sway.animateTo(
                    -motion.reactionSwayDp * 0.30f,
                    tween(130, easing = PetEasing.Glide),
                )
                sway.animateTo(0f, spring(dampingRatio = 0.60f, stiffness = 220f))
            }
            launch {
                trail(
                    channel = followY,
                    displacement = -motion.reactionLiftDp,
                    coefficient = motion.followLiftFactor,
                    lagMs = motion.followLagMs.toLong(),
                    damping = 0.50f,
                )
            }
            launch {
                trail(
                    channel = followX,
                    displacement = motion.reactionTiltDeg,
                    coefficient = motion.followTiltDpPerDeg,
                    lagMs = motion.followLagMs + 10L,
                    damping = 0.50f,
                )
            }
        }
    }
}
