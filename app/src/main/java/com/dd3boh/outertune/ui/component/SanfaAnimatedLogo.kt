/*
 * Copyright (C) 2026 SanfaLyra Project
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dd3boh.outertune.ui.screens.recap.RecapMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Silky-smooth symmetric SanfaLyra curves (100x100 viewport):
 * - Lead (back): solid off-white delta/arrow shifted slightly right
 * - Follow (front): translucent frosted glass delta/arrow shifted slightly left
 */
internal const val SANFA_SMOOTH_LEAD_PATH =
    "M78.5,50 C78.5,55.2 73.8,58.8 66.2,63.2 C56.4,68.8 48.2,75.0 41.2,77.6 " +
        "C33.5,80.4 28.4,75.4 29.4,67.8 C30.5,60.2 31.6,55.2 31.6,50 " +
        "C31.6,44.8 30.5,39.8 29.4,32.2 C28.4,24.6 33.5,19.6 41.2,22.4 " +
        "C48.2,25.0 56.4,31.2 66.2,36.8 C73.8,41.2 78.5,44.8 78.5,50 Z"

internal const val SANFA_SMOOTH_FOLLOW_PATH =
    "M69.6,50 C69.6,54.8 65.2,58.0 58.2,62.0 C49.2,67.1 41.8,72.8 35.4,75.2 " +
        "C28.2,77.8 22.8,73.2 23.8,66.2 C24.9,59.2 26.2,54.8 26.2,50 " +
        "C26.2,45.2 24.9,40.8 23.8,33.8 C22.8,26.8 28.2,22.2 35.4,24.8 " +
        "C41.8,27.2 49.2,32.9 58.2,38.0 C65.2,42.0 69.6,45.2 69.6,50 Z"

/**
 * Animated two-layer SanfaLyra logo: both rounded delta wings sweep in from left to right chasing
 * each other before settling into the layered white + frosted-glass mark, followed by a soft glide
 * and glass sheen.
 */
@Composable
fun SanfaAnimatedLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    showBadgeCircle: Boolean = true,
    badgeColor: Color = Color(0xFF0C0D10),
    badgeBorderAlpha: Float = 0.22f,
    replayKey: Any = Unit,
) {
    val leadPath = remember { PathParser().parsePathString(SANFA_SMOOTH_LEAD_PATH).toPath() }
    val followPath = remember { PathParser().parsePathString(SANFA_SMOOTH_FOLLOW_PATH).toPath() }

    var entered by remember(replayKey) { mutableStateOf(false) }
    var followEntered by remember(replayKey) { mutableStateOf(false) }
    LaunchedEffect(replayKey) {
        entered = false
        followEntered = false
        delay(45)
        entered = true
        delay(110)
        followEntered = true
    }

    val leadProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 720, easing = RecapMotion.Spring),
        label = "sanfaLeadChase",
    )
    val followProgress by animateFloatAsState(
        targetValue = if (followEntered) 1f else 0f,
        animationSpec = tween(durationMillis = 780, easing = RecapMotion.Spring),
        label = "sanfaFollowChase",
    )

    val loop = rememberInfiniteTransition(label = "sanfaGlideLoop")
    val glidePhase by loop.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "glidePhase",
    )
    val sheenProgress by loop.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "sheen",
    )

    val containerMod = modifier
        .size(size)
        .let { m ->
            if (showBadgeCircle) {
                m.clip(CircleShape)
                    .background(badgeColor)
                    .border(1.dp, Color.White.copy(alpha = badgeBorderAlpha), CircleShape)
            } else {
                m
            }
        }

    Box(contentAlignment = Alignment.Center, modifier = containerMod) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = this.size.minDimension / 100f * (if (showBadgeCircle) 0.90f else 1f)
            val originX = (this.size.width - 100f * scale) / 2f
            val originY = (this.size.height - 100f * scale) / 2f

            val leadIdleX = 1.8f * sin(glidePhase)
            val leadIdleY = -1.0f * sin(glidePhase)
            val leadAlpha = (leadProgress * 2.2f).coerceIn(0f, 1f)
            val leadScale = (0.84f + 0.16f * leadProgress) * scale

            // 1. Lead Plane (Back): Solid off-white #F4F4F0
            withTransform({
                translate(
                    left = originX + (1f - leadProgress) * -78f * scale + leadIdleX * scale,
                    top = originY + leadIdleY * scale,
                )
                rotate(degrees = (1f - leadProgress) * -6f, pivot = Offset(50f * leadScale, 50f * leadScale))
                scale(scaleX = leadScale, scaleY = leadScale, pivot = Offset.Zero)
            }) {
                drawPath(
                    path = leadPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFF6F6F2).copy(alpha = leadAlpha),
                            Color(0xFFECECE7).copy(alpha = leadAlpha),
                        ),
                        start = Offset(28f, 20f),
                        end = Offset(78f, 80f),
                    ),
                )
            }

            // 2. Follow Plane (Front): Frosted translucent glass shifted left
            val followIdleX = -1.4f * sin(glidePhase - 0.35f)
            val followIdleY = 0.8f * sin(glidePhase - 0.35f)
            val followAlpha = (followProgress * 2.2f).coerceIn(0f, 1f)
            val followScale = (0.80f + 0.20f * followProgress) * scale

            withTransform({
                translate(
                    left = originX + (1f - followProgress) * -96f * scale + followIdleX * scale,
                    top = originY + followIdleY * scale,
                )
                rotate(degrees = (1f - followProgress) * -9f, pivot = Offset(50f * followScale, 50f * followScale))
                scale(scaleX = followScale, scaleY = followScale, pivot = Offset.Zero)
            }) {
                drawPath(
                    path = followPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFA8B0BC).copy(alpha = 0.22f * followAlpha),
                            Color(0xFFBCC3CE).copy(alpha = 0.46f * followAlpha),
                            Color(0xFFD6DBE2).copy(alpha = 0.72f * followAlpha),
                        ),
                        startX = 23f,
                        endX = 70f,
                    ),
                )
                drawPath(
                    path = followPath,
                    color = Color.White.copy(alpha = 0.36f * followAlpha),
                    style = Stroke(width = 1.05f),
                )
            }

            // 3. Soft glass diagonal shimmer across badge
            if (showBadgeCircle && sheenProgress in -0.2f..1.2f) {
                val cx = this.size.width * sheenProgress
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.13f),
                            Color.Transparent,
                        ),
                        start = Offset(cx - this.size.width * 0.28f, 0f),
                        end = Offset(cx + this.size.width * 0.28f, this.size.height),
                    )
                )
            }
        }
    }
}
