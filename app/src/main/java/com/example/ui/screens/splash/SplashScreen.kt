package com.example.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.MidnightMuted
import com.example.ui.theme.MidnightText
import com.example.ui.theme.SignalTeal
import com.example.ui.theme.SoraFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 1.6-second signature Campus Mesh animated splash:
 * teal dot pulses -> rings ripple -> 5 nodes appear & link -> condense into "C" -> wordmark fades in.
 */
@Composable
fun AnimatedMeshSplashScreen(
    onFinished: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    val rippleProgress = remember { Animatable(0f) }
    val nodesProgress = remember { Animatable(0f) }
    val condenseProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            rippleProgress.snapTo(1f)
            nodesProgress.snapTo(1f)
            condenseProgress.snapTo(1f)
            textAlpha.snapTo(1f)
            delay(500L)
            onFinished()
            return@LaunchedEffect
        }

        // Phase A (0–450ms): teal center dot pulses & rings ripple out
        launch {
            rippleProgress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        delay(220L)
        // Phase B (220–760ms): 5 peripheral nodes bloom and connect with thin teal links
        nodesProgress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        // Phase C (700–1180ms): network condenses into the 5-node "C" emblem
        condenseProgress.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
        // Phase D (1180–1600ms): wordmark + tagline fade in with light haptic tick
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        textAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        delay(240L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(modifier = Modifier.size(210.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.minDimension * 0.46f

                // Concentric ripple rings
                val rProg = rippleProgress.value
                if (rProg > 0f) {
                    listOf(0f, 0.25f, 0.5f).forEach { lag ->
                        val local = ((rProg - lag) / (1f - lag)).coerceIn(0f, 1f)
                        if (local > 0f && local < 1f) {
                            drawCircle(
                                color = SignalTeal.copy(alpha = (1f - local) * 0.35f),
                                radius = maxR * (0.15f + local * 0.9f),
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                }

                // Scattered initial network positions -> final 5-node "C" positions
                val scattered = listOf(
                    Offset(size.width * 0.84f, size.height * 0.14f),
                    Offset(size.width * 0.28f, size.height * 0.12f),
                    Offset(size.width * 0.10f, size.height * 0.52f),
                    Offset(size.width * 0.26f, size.height * 0.88f),
                    Offset(size.width * 0.86f, size.height * 0.84f),
                )
                val targetC = listOf(
                    Offset(size.width * 0.70f, size.height * 0.27f),
                    Offset(size.width * 0.44f, size.height * 0.24f),
                    Offset(size.width * 0.27f, size.height * 0.50f),
                    Offset(size.width * 0.44f, size.height * 0.76f),
                    Offset(size.width * 0.70f, size.height * 0.73f),
                )

                val nProg = nodesProgress.value
                val cProg = condenseProgress.value

                // Center pulse dot fades out as C condenses
                val centerAlpha = (1f - cProg * 0.85f).coerceAtLeast(0f)
                if (centerAlpha > 0.02f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(SignalTeal.copy(alpha = 0.5f * centerAlpha), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = 28.dp.toPx(),
                        ),
                        radius = 28.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = SignalTeal.copy(alpha = centerAlpha),
                        radius = 7.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }

                if (nProg > 0f) {
                    val currentNodes = List(5) { idx ->
                        val start = scattered[idx]
                        val end = targetC[idx]
                        Offset(
                            x = start.x + (end.x - start.x) * cProg,
                            y = start.y + (end.y - start.y) * cProg,
                        )
                    }

                    // Thin glowing links between nodes
                    for (i in 0 until currentNodes.lastIndex) {
                        val a = currentNodes[i]
                        val b = currentNodes[i + 1]
                        val tip = Offset(
                            a.x + (b.x - a.x) * nProg,
                            a.y + (b.y - a.y) * nProg,
                        )
                        drawLine(
                            color = SignalTeal.copy(alpha = 0.82f * nProg),
                            start = a,
                            end = tip,
                            strokeWidth = 3.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Draw the 5 glowing nodes
                    currentNodes.forEach { pos ->
                        val r = 9.5.dp.toPx() * nProg
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(SignalTeal.copy(alpha = 0.45f * nProg), Color.Transparent),
                                center = pos,
                                radius = r * 2.8f,
                            ),
                            radius = r * 2.8f,
                            center = pos,
                        )
                        drawCircle(
                            color = SignalTeal.copy(alpha = nProg),
                            radius = r,
                            center = pos,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.app_wordmark),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                letterSpacing = 3.sp,
                color = MidnightText.copy(alpha = textAlpha.value),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MidnightMuted.copy(alpha = textAlpha.value),
            )
        }
    }
}
