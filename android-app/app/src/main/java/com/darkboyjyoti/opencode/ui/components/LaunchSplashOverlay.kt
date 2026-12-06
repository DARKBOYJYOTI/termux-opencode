package com.darkboyjyoti.opencode.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkboyjyoti.opencode.R
import com.darkboyjyoti.opencode.ui.theme.ClaudeAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ultra-smooth, hardware-accelerated (graphicsLayer-only) opening brand animation.
 * Plays once on cold launch (~820ms total) so it feels modern, snappy, and fluid
 * across low-end Android 8 devices up to 120Hz flagships without blocking startup.
 */
@Composable
fun LaunchSplashOverlay(
    onFinished: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val iconScale = remember { Animatable(0.76f) }
    val iconAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.65f) }
    val ringAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Phase 1: Crisp spring entrance of icon + subtle warm glow ring
        launch {
            iconAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
        }
        launch {
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        launch {
            ringAlpha.animateTo(0.45f, tween(260, easing = FastOutSlowInEasing))
            ringAlpha.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            ringScale.animateTo(1.55f, tween(680, easing = FastOutSlowInEasing))
        }

        // Phase 2: Staggered wordmark reveal
        delay(120)
        launch {
            textAlpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        }

        // Hold briefly so brand registers cleanly, then silky crossfade + lift-off
        delay(480)
        launch {
            overlayScale.animateTo(1.04f, tween(220, easing = FastOutSlowInEasing))
        }
        overlayAlpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                val haloAccent = MaterialTheme.colorScheme.primary
                // Subtle expanding theme-aware ambient halo
                Canvas(
                    modifier = Modifier
                        .size(120.dp)
                        .graphicsLayer {
                            scaleX = ringScale.value
                            scaleY = ringScale.value
                            alpha = ringAlpha.value
                        },
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloAccent.copy(alpha = 0.55f),
                                haloAccent.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                        ),
                    )
                }

                // Rounded adaptive app icon tile
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                            alpha = iconAlpha.value
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF191919)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "OpenCode",
                        modifier = Modifier.size(86.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                },
            ) {
                Text(
                    text = "OpenCode",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "AI Coding Agent",
                    style = MaterialTheme.typography.bodySmall,
                    letterSpacing = 0.8.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
