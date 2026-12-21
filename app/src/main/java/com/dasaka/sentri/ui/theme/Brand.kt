package com.dasaka.sentri.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.dasaka.sentri.R
import com.dasaka.sentri.ui.account.Account
import com.dasaka.sentri.ui.account.SignInError
import com.dasaka.sentri.ui.account.SignInProblem
import com.dasaka.sentri.ui.account.needsNotice

/** Consistent Sentri bus + signal orb emblem used across welcome, top bar, and account headers. */
@Composable
fun SentriLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val ext = SentriThemeDefaults.colors
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(
            width = if (ext.highContrast) 2.dp else 1.2.dp,
            color = MaterialTheme.colorScheme.primary
        ),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(size * 0.16f)) {
            Image(
                painter = painterResource(R.drawable.ic_sentri_logo),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private enum class WelcomeStep { INTRO, START, CHOOSE_ACCESS, VERIFIED }

/**
 * Full-screen Midnight-Teal launch flow:
 * 1) Brief moving-bus intro animation (~1.35s) driving along the Ormoc–Baybay corridor.
 * 2) Editorial hero with the Sentri corridor pulse and "Start Riding" pill button.
 * 3) Guest / Google Sign-In (plus Demo Account when enabled in debug builds).
 * 4) Post-sign-in verification confirmation (+ one-tap Privacy Notice acceptance if needed).
 */
@Composable
fun SentriWelcomeGate(
    visible: Boolean,
    account: Account,
    onGoogleSignIn: () -> Unit,
    onContinueGuest: () -> Unit,
    onDemoSignIn: (() -> Unit)? = null,
    onAcceptNotice: (() -> Unit)? = null,
    demoData: Boolean = false,
    onDismiss: () -> Unit,
    skipIntro: Boolean = false
) {
    var step by rememberSaveable {
        mutableStateOf(if (skipIntro) WelcomeStep.START else WelcomeStep.INTRO)
    }

    // Reset to Start Riding whenever the welcome gate is re-opened (e.g. after sign-out).
    LaunchedEffect(visible) {
        if (visible) {
            step = if (skipIntro) WelcomeStep.START else WelcomeStep.INTRO
        }
    }

    // Move to the Account Verified confirmation card as soon as Google/Demo sign-in succeeds.
    LaunchedEffect(visible, step, account) {
        if (visible && step == WelcomeStep.CHOOSE_ACCESS && account is Account.SignedIn) {
            step = WelcomeStep.VERIFIED
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing))
    ) {
        val scheme = MaterialTheme.colorScheme
        val ext = SentriThemeDefaults.colors
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (ext.highContrast) {
                        Brush.verticalGradient(listOf(scheme.background, scheme.background))
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(
                                scheme.background,
                                scheme.surface,
                                scheme.background
                            )
                        )
                    }
                )
        ) {
            if (!ext.highContrast) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.5f, size.height * 0.55f)
                    listOf(130.dp.toPx(), 200.dp.toPx(), 270.dp.toPx()).forEachIndexed { idx, radius ->
                        drawCircle(
                            color = scheme.primary.copy(alpha = 0.08f - idx * 0.02f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (initialState == WelcomeStep.INTRO) {
                        fadeIn(tween(300)) togetherWith fadeOut(tween(240))
                    } else {
                        val forward = targetState == WelcomeStep.CHOOSE_ACCESS
                        (fadeIn(tween(220)) + slideInHorizontally(tween(240)) {
                            if (forward) it / 4 else -it / 4
                        }) togetherWith (fadeOut(tween(180)) + slideOutHorizontally(tween(200)) {
                            if (forward) -it / 4 else it / 4
                        })
                    }
                },
                label = "welcomeStep",
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) { currentStep ->
                when (currentStep) {
                    WelcomeStep.INTRO -> OpeningBusIntro(
                        onFinished = { step = WelcomeStep.START }
                    )

                    WelcomeStep.START -> WelcomeStartContent(
                        demoData = demoData,
                        onStartRiding = {
                            if (account is Account.SignedIn) {
                                onDismiss()
                            } else {
                                step = WelcomeStep.CHOOSE_ACCESS
                            }
                        }
                    )

                    WelcomeStep.CHOOSE_ACCESS -> WelcomeAccessContent(
                        account = account,
                        onBack = { step = WelcomeStep.START },
                        onGoogleSignIn = onGoogleSignIn,
                        onContinueGuest = {
                            onContinueGuest()
                            onDismiss()
                        },
                        onDemoSignIn = onDemoSignIn,
                    )

                    WelcomeStep.VERIFIED -> {
                        val signedIn = account as? Account.SignedIn
                        if (signedIn == null) {
                            step = WelcomeStep.CHOOSE_ACCESS
                        } else {
                            WelcomeVerifiedContent(
                                signedIn = signedIn,
                                onAcceptNotice = onAcceptNotice,
                                onContinue = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight opening animation (~1.35s): a stylized Sentri bus drives smoothly from Ormoc to
 * Baybay along a glowing corridor road with pulsing signal arcs before revealing "Start Riding".
 */
@Composable
private fun OpeningBusIntro(onFinished: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    val progress = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        titleAlpha.animateTo(1f, animationSpec = tween(260, easing = FastOutSlowInEasing))
        progress.animateTo(1f, animationSpec = tween(1050, easing = FastOutSlowInEasing))
        delay(220)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .alpha(titleAlpha.value)
        ) {
            Text(
                text = stringResource(R.string.welcome_corridor_tag),
                color = scheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )

            // Animated moving bus driving along the glowing corridor line
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                val w = size.width
                val h = size.height
                val roadY = h * 0.76f
                val startX = w * 0.08f
                val endX = w * 0.92f
                val busCenterX = startX + (endX - startX) * progress.value

                // Base dashed corridor road
                drawLine(
                    color = scheme.outlineVariant,
                    start = Offset(startX, roadY),
                    end = Offset(endX, roadY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
                )

                // Glowing teal trail behind the moving bus
                drawLine(
                    color = scheme.primary.copy(alpha = 0.28f),
                    start = Offset(startX, roadY),
                    end = Offset(busCenterX, roadY),
                    strokeWidth = 10.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = scheme.primary,
                    start = Offset(startX, roadY),
                    end = Offset(busCenterX, roadY),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Origin (Ormoc) & Destination (Baybay) terminal dots
                drawCircle(scheme.primary, radius = 6.dp.toPx(), center = Offset(startX, roadY))
                drawCircle(scheme.background, radius = 2.6.dp.toPx(), center = Offset(startX, roadY))
                val destRadius = if (progress.value > 0.9f) 7.5.dp.toPx() else 6.dp.toPx()
                drawCircle(ext.accent, radius = destRadius, center = Offset(endX, roadY))
                drawCircle(scheme.background, radius = 2.6.dp.toPx(), center = Offset(endX, roadY))

                // Subtle headlight cone ahead of the bus
                val busW = 54.dp.toPx()
                val busH = 28.dp.toPx()
                val busLeft = busCenterX - busW * 0.5f
                val busTop = roadY - busH - 7.dp.toPx()
                if (!ext.highContrast) {
                    val beam = Path().apply {
                        moveTo(busLeft + busW, busTop + busH * 0.62f)
                        lineTo(busLeft + busW + 30.dp.toPx(), busTop + busH * 0.30f)
                        lineTo(busLeft + busW + 30.dp.toPx(), roadY)
                        lineTo(busLeft + busW, busTop + busH * 0.90f)
                        close()
                    }
                    drawPath(
                        path = beam,
                        brush = Brush.horizontalGradient(
                            colors = listOf(ext.accent.copy(alpha = 0.38f), Color.Transparent),
                            startX = busLeft + busW,
                            endX = busLeft + busW + 30.dp.toPx()
                        )
                    )
                }

                // Pulsing live-signal arcs above the moving bus roof
                val pulse = (progress.value * 3f) % 1f
                listOf(0f, 0.5f).forEach { offset ->
                    val wave = (pulse + offset) % 1f
                    val arcR = 10.dp.toPx() + wave * 14.dp.toPx()
                    drawArc(
                        color = scheme.primary.copy(alpha = (1f - wave).coerceIn(0f, 0.85f)),
                        startAngle = 215f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(busCenterX - arcR, busTop - arcR * 0.65f),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Stylized side-profile Sentri bus body
                drawRoundRect(
                    color = scheme.onBackground,
                    topLeft = Offset(busLeft, busTop),
                    size = Size(busW, busH),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
                // Coastal teal side stripe
                drawRoundRect(
                    color = scheme.primary,
                    topLeft = Offset(busLeft + 3.dp.toPx(), busTop + busH * 0.56f),
                    size = Size(busW - 6.dp.toPx(), 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                // Windows
                val winTop = busTop + 5.dp.toPx()
                val winH = 9.dp.toPx()
                val winW = 11.dp.toPx()
                for (i in 0..2) {
                    drawRoundRect(
                        color = ext.deepBrand,
                        topLeft = Offset(busLeft + 5.dp.toPx() + i * (winW + 3.dp.toPx()), winTop),
                        size = Size(winW, winH),
                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                    )
                }
                // Front windshield & amber headlight dot
                drawRoundRect(
                    color = ext.deepBrand,
                    topLeft = Offset(busLeft + busW - 8.dp.toPx(), winTop),
                    size = Size(5.dp.toPx(), winH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                drawCircle(
                    color = ext.accent,
                    radius = 2.4.dp.toPx(),
                    center = Offset(busLeft + busW - 3.dp.toPx(), busTop + busH - 5.dp.toPx())
                )
                // Wheels rolling on the corridor road
                val wheelY = roadY - 5.dp.toPx()
                listOf(busLeft + 12.dp.toPx(), busLeft + busW - 12.dp.toPx()).forEach { wx ->
                    drawCircle(scheme.background, radius = 6.dp.toPx(), center = Offset(wx, wheelY))
                    drawCircle(scheme.primary, radius = 4.2.dp.toPx(), center = Offset(wx, wheelY))
                    drawCircle(scheme.background, radius = 1.6.dp.toPx(), center = Offset(wx, wheelY))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onBackground
                )
                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WelcomeStartContent(demoData: Boolean, onStartRiding: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SentriLogoBadge(size = 46.dp)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.surface,
                border = SentriThemeDefaults.cardBorder()
            ) {
                Text(
                    text = stringResource(R.string.welcome_corridor_tag),
                    color = scheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.splash_tagline),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = scheme.onBackground)) {
                        append(stringResource(R.string.welcome_headline_top))
                        append("\n")
                    }
                    withStyle(SpanStyle(color = scheme.primary)) {
                        append(stringResource(R.string.welcome_headline_accent))
                    }
                },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 42.sp,
                modifier = Modifier.semantics { heading() }
            )
        }

        CorridorHeroStage()

        if (demoData) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ext.warningContainer,
                border = BorderStroke(ext.borderWidth, ext.warning.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_status_warn),
                        contentDescription = null,
                        tint = ext.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.demo_banner),
                        color = ext.onWarningContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Swipeable (and tappable) Start Riding pill CTA
        SwipeToStartPill(onStartRiding = onStartRiding)
    }
}

/**
 * Interactive slide-to-start pill: riders can drag the glowing teal orb left-to-right to enter,
 * or tap anywhere on the pill for quick / TalkBack access.
 */
@Composable
private fun SwipeToStartPill(onStartRiding: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dragOffset = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val trackShape = RoundedCornerShape(36.dp)
    val thumbSize = 52.dp
    val trackPadding = 7.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(trackShape)
            .background(scheme.surfaceVariant)
            .border(
                width = ext.borderWidth,
                color = if (ext.highContrast) scheme.outline else scheme.primary.copy(alpha = 0.5f),
                shape = trackShape
            )
            .clickable(role = Role.Button) {
                if (!triggered) {
                    triggered = true
                    onStartRiding()
                }
            }
    ) {
        val maxDragPx = with(density) {
            (maxWidth - thumbSize - trackPadding * 2).toPx().coerceAtLeast(1f)
        }
        val progress = (dragOffset.value / maxDragPx).coerceIn(0f, 1f)

        // Glowing teal fill trail following the dragged orb
        if (progress > 0.01f && !ext.highContrast) {
            val fillWidth = with(density) {
                (dragOffset.value + thumbSize.toPx() + trackPadding.toPx() * 2).toDp()
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(fillWidth)
                    .clip(trackShape)
                    .background(scheme.primary.copy(alpha = 0.22f + 0.18f * progress))
            )
        }

        // Centered label + trailing chevrons fade smoothly as the orb slides across
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = thumbSize + trackPadding * 2 + 6.dp, end = 18.dp)
                .alpha((1f - progress * 1.4f).coerceIn(0f, 1f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.welcome_start_riding),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.welcome_start_sub),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = scheme.primary.copy(alpha = 0.45f),
                    modifier = Modifier.size(16.dp)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Draggable glowing circular thumb orb
        Surface(
            shape = CircleShape,
            color = scheme.primary,
            shadowElevation = if (ext.highContrast) 0.dp else 6.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = trackPadding)
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .size(thumbSize)
                .pointerInput(maxDragPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            if (triggered) return@detectHorizontalDragGestures
                            val next = (dragOffset.value + dragAmount).coerceIn(0f, maxDragPx)
                            scope.launch { dragOffset.snapTo(next) }
                        },
                        onDragEnd = {
                            if (triggered) return@detectHorizontalDragGestures
                            scope.launch {
                                if (dragOffset.value >= maxDragPx * 0.6f) {
                                    triggered = true
                                    dragOffset.animateTo(
                                        maxDragPx,
                                        animationSpec = tween(140, easing = FastOutSlowInEasing)
                                    )
                                    onStartRiding()
                                } else {
                                    dragOffset.animateTo(
                                        0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (triggered) return@detectHorizontalDragGestures
                            scope.launch {
                                dragOffset.animateTo(
                                    0f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                                )
                            }
                        }
                    )
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun CorridorHeroStage() {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    val infinite = rememberInfiniteTransition(label = "corridorPulse")
    val dashPhase by infinite.animateFloat(
        initialValue = 28f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase"
    )
    val haloScale by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloScale"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(212.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                if (ext.highContrast) {
                    Brush.verticalGradient(listOf(scheme.surface, scheme.surface))
                } else {
                    Brush.radialGradient(
                        colors = listOf(
                            ext.deepBrand.copy(alpha = 0.72f),
                            scheme.surface,
                            scheme.background
                        )
                    )
                }
            )
            .border(
                width = ext.borderWidth,
                color = if (ext.highContrast) scheme.outline else scheme.primary.copy(alpha = 0.28f),
                shape = RoundedCornerShape(28.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val road = Path().apply {
                moveTo(w * 0.08f, h * 0.74f)
                cubicTo(w * 0.32f, h * 0.56f, w * 0.66f, h * 0.80f, w * 0.92f, h * 0.30f)
            }
            drawPath(
                path = road,
                color = scheme.primary.copy(alpha = 0.24f),
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = road,
                color = scheme.primary,
                style = Stroke(
                    width = 2.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(16f, 12f),
                        phase = if (ext.highContrast) 0f else dashPhase
                    )
                )
            )
            if (!ext.highContrast) {
                drawCircle(
                    color = scheme.primary.copy(alpha = 0.16f),
                    radius = 54.dp.toPx() * haloScale,
                    center = Offset(w * 0.5f, h * 0.52f)
                )
            }
            drawCircle(scheme.primary, radius = 8.dp.toPx(), center = Offset(w * 0.12f, h * 0.70f))
            drawCircle(scheme.background, radius = 3.5.dp.toPx(), center = Offset(w * 0.12f, h * 0.70f))
            drawCircle(ext.accent, radius = 8.dp.toPx(), center = Offset(w * 0.88f, h * 0.35f))
            drawCircle(scheme.background, radius = 3.5.dp.toPx(), center = Offset(w * 0.88f, h * 0.35f))
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.welcome_pulse_label),
                color = scheme.primary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.primaryContainer,
                border = BorderStroke(1.5.dp, scheme.primary),
                shadowElevation = if (ext.highContrast) 0.dp else 12.dp,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_sentri_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun WelcomeAccessContent(
    account: Account,
    onBack: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onContinueGuest: () -> Unit,
    onDemoSignIn: (() -> Unit)?
) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    val busy = account is Account.Checking ||
        account is Account.SigningIn ||
        account is Account.SigningOut
    val signInError: SignInError? = (account as? Account.SignedOut)?.error

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceVariant,
                border = SentriThemeDefaults.cardBorder()
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = scheme.onSurface
                    )
                }
            }
            SentriLogoBadge(size = 44.dp)
        }

        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            border = SentriThemeDefaults.cardBorder(),
            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.welcome_auth_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.welcome_auth_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )

                if (signInError != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.dangerContainer,
                        border = BorderStroke(ext.borderWidth, ext.danger)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_status_danger),
                                contentDescription = null,
                                tint = ext.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = welcomeErrorText(signInError),
                                color = ext.onDangerContainer,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = scheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.account_signing_in),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Button(
                        onClick = onGoogleSignIn,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.account_sign_in),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onContinueGuest,
                        shape = RoundedCornerShape(24.dp),
                        border = SentriThemeDefaults.buttonBorder(color = scheme.primary),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ext.chipFill,
                            contentColor = scheme.onSurface
                        ),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_continue_guest),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (onDemoSignIn != null) {
                        OutlinedButton(
                            onClick = onDemoSignIn,
                            shape = RoundedCornerShape(24.dp),
                            border = SentriThemeDefaults.buttonBorder(color = ext.accent),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ext.warningContainer,
                                contentColor = ext.onWarningContainer
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.account_demo_sign_in),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun welcomeErrorText(error: SignInError): String = when (error.problem) {
    SignInProblem.OFFLINE -> stringResource(R.string.error_offline)
    SignInProblem.BAD_REPLY -> stringResource(R.string.error_bad_reply)
    SignInProblem.CONFLICT -> stringResource(R.string.sign_in_err_conflict)
    SignInProblem.UNAVAILABLE -> stringResource(R.string.report_err_unavailable)
    SignInProblem.SERVER -> error.message ?: stringResource(R.string.error_bad_reply)
    SignInProblem.NOT_CONFIGURED -> stringResource(R.string.sign_in_not_configured)
    SignInProblem.NO_GOOGLE_ACCOUNT -> stringResource(R.string.sign_in_no_account)
    SignInProblem.GOOGLE_FAILED -> {
        val base = stringResource(R.string.sign_in_google_failed)
        error.message?.takeIf { it.isNotBlank() }?.let { "$base ($it)" } ?: base
    }
    SignInProblem.SESSION_ENDED -> stringResource(R.string.sign_in_session_ended)
}

@Composable
private fun WelcomeVerifiedContent(
    signedIn: Account.SignedIn,
    onAcceptNotice: (() -> Unit)?,
    onContinue: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    val needsNotice = signedIn.profile.needsNotice() && onAcceptNotice != null
    var acceptedHere by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(acceptedHere, signedIn.busy, needsNotice, signedIn.error) {
        if (acceptedHere && !signedIn.busy && !needsNotice && signedIn.error == null) {
            onContinue()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SentriLogoBadge(size = 44.dp)
        }

        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            border = SentriThemeDefaults.cardBorder(ext.success.copy(alpha = 0.55f)),
            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = ext.successContainer,
                    border = BorderStroke(ext.borderWidth, ext.success),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_status_ok),
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.welcome_verified_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = signedIn.profile.displayName?.let {
                        stringResource(R.string.account_hello, it)
                    } ?: stringResource(R.string.account_hello_unnamed),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary
                )
                Text(
                    text = stringResource(
                        if (needsNotice) R.string.welcome_verified_notice_body
                        else R.string.welcome_verified_body
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )

                signedIn.error?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.dangerContainer,
                        border = BorderStroke(ext.borderWidth, ext.danger)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_status_danger),
                                contentDescription = null,
                                tint = ext.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = welcomeErrorText(err),
                                color = ext.onDangerContainer,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (signedIn.busy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = scheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.loading))
                    }
                } else if (needsNotice) {
                    Button(
                        onClick = {
                            acceptedHere = true
                            onAcceptNotice?.invoke()
                        },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_accept_and_enter),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onContinue,
                        shape = RoundedCornerShape(24.dp),
                        border = SentriThemeDefaults.buttonBorder(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_continue_app),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onContinue,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_continue_app),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

/**
 * Full-screen modal loading screen displayed during sensitive account actions
 * (Sign in, Sign out, Delete account, and Privacy notice acceptance).
 * Consumes pointer events so riders cannot accidentally double-tap behind it.
 */
@Composable
fun ActionLoadingOverlay(
    visible: Boolean,
    message: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val ext = SentriThemeDefaults.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.background.copy(alpha = if (ext.highContrast) 0.96f else 0.86f))
                .pointerInput(Unit) {
                    // Consume all touch events while the sensitive action is in flight.
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                border = SentriThemeDefaults.cardBorder(scheme.primary),
                elevation = CardDefaults.cardElevation(defaultElevation = if (ext.highContrast) 0.dp else 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SentriLogoBadge(size = 52.dp)
                    CircularProgressIndicator(
                        color = scheme.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.account_loading_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
