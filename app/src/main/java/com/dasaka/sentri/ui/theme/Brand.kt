package com.dasaka.sentri.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dasaka.sentri.R
import kotlinx.coroutines.delay

/** Consistent Sentri bus + signal emblem used across the splash screen, top bar, and sign-in. */
@Composable
fun SentriLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Surface(
        shape = RoundedCornerShape(size * 0.28f),
        color = MaterialTheme.colorScheme.primary,
        border = if (SentriThemeDefaults.colors.highContrast) {
            SentriThemeDefaults.cardBorder(MaterialTheme.colorScheme.onPrimary)
        } else null,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(size * 0.1f)) {
            Image(
                painter = painterResource(R.drawable.ic_sentri_logo),
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Short, lightweight launch animation using the Sentri logo. Renders as an overlay so app data
 * loads in parallel and transitions cleanly into Home without adding artificial delay.
 */
@Composable
fun SentriSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit
) {
    val scale = remember { Animatable(0.84f) }
    val contentAlpha = remember { Animatable(0f) }
    var keepShowing by remember(visible) { mutableStateOf(visible) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        contentAlpha.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        scale.animateTo(1f, animationSpec = tween(320, easing = FastOutSlowInEasing))
        delay(260)
        keepShowing = false
        delay(240)
        onFinished()
    }

    AnimatedVisibility(
        visible = keepShowing,
        exit = fadeOut(animationSpec = tween(240))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .scale(scale.value)
                    .alpha(contentAlpha.value)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.12f),
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_sentri_logo),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                )
            }
        }
    }
}
