package com.example.ui.screens.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalCampusColors
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    onContinueToSafety: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val campusColors = LocalCampusColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onContinueToSafety,
                modifier = Modifier.testTag("onboarding_skip_button"),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_skip),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 560.dp),
        ) { page ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when (page) {
                    0 -> MeshBeamIllustration(modifier = Modifier.size(260.dp))
                    1 -> PdfSlideIllustration(modifier = Modifier.size(260.dp))
                    else -> PrivateLockIllustration(modifier = Modifier.size(260.dp))
                }

                Spacer(modifier = Modifier.height(32.dp))

                val titleRes = when (page) {
                    0 -> R.string.onboarding_page1_title
                    1 -> R.string.onboarding_page2_title
                    else -> R.string.onboarding_page3_title
                }
                val bodyRes = when (page) {
                    0 -> R.string.onboarding_page1_body
                    1 -> R.string.onboarding_page2_body
                    else -> R.string.onboarding_page3_body
                }

                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }

        // Glowing-node page indicators
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 20.dp),
        ) {
            repeat(3) { index ->
                val selected = pagerState.currentPage == index
                val width by animateDpAsState(
                    targetValue = if (selected) 28.dp else 10.dp,
                    label = "dot_width",
                )
                Box(
                    modifier = Modifier
                        .height(10.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(
                            if (selected) campusColors.signalTeal
                            else MaterialTheme.colorScheme.outline,
                        ),
                )
            }
        }

        val isLast = pagerState.currentPage == 2
        Button(
            onClick = {
                if (isLast) {
                    onContinueToSafety()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(54.dp)
                .testTag("onboarding_next_button"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(
                text = stringResource(if (isLast) R.string.onboarding_get_started else R.string.onboarding_next),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MeshBeamIllustration(modifier: Modifier = Modifier) {
    val campusColors = LocalCampusColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val reduceMotion = LocalReduceMotion.current

    val infinite = rememberInfiniteTransition(label = "beam")
    val flight by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bubble_flight",
    )
    val t = if (reduceMotion) 0.5f else flight

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Left & right phone bodies
        val phoneW = w * 0.25f
        val phoneH = h * 0.48f
        val leftX = w * 0.08f
        val rightX = w * 0.67f
        val phoneY = h * 0.26f

        // Glowing signal link between phones
        val beamStart = Offset(leftX + phoneW, h * 0.50f)
        val beamEnd = Offset(rightX, h * 0.50f)
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(campusColors.signalTeal, campusColors.indigoAccent, campusColors.signalTeal),
            ),
            start = beamStart,
            end = beamEnd,
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Relay midpoint node
        val mid = Offset((beamStart.x + beamEnd.x) / 2f, h * 0.36f)
        drawLine(
            color = campusColors.signalTeal.copy(alpha = 0.4f),
            start = beamStart,
            end = mid,
            strokeWidth = 2.dp.toPx(),
        )
        drawLine(
            color = campusColors.signalTeal.copy(alpha = 0.4f),
            start = mid,
            end = beamEnd,
            strokeWidth = 2.dp.toPx(),
        )
        drawCircle(
            color = campusColors.signalTeal.copy(alpha = 0.25f),
            radius = 16.dp.toPx(),
            center = mid,
        )
        drawCircle(
            color = campusColors.signalTeal,
            radius = 6.dp.toPx(),
            center = mid,
        )

        // Two stylized phones
        listOf(leftX, rightX).forEach { px ->
            drawRoundRect(
                color = surfaceColor,
                topLeft = Offset(px, phoneY),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(18.dp.toPx()),
            )
            drawRoundRect(
                color = outlineColor,
                topLeft = Offset(px, phoneY),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(18.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
            // Mini chat lines inside phone
            drawRoundRect(
                color = campusColors.signalTeal.copy(alpha = 0.35f),
                topLeft = Offset(px + 10.dp.toPx(), phoneY + 24.dp.toPx()),
                size = Size(phoneW * 0.55f, 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
            drawRoundRect(
                color = campusColors.indigoAccent.copy(alpha = 0.55f),
                topLeft = Offset(px + phoneW * 0.3f, phoneY + 46.dp.toPx()),
                size = Size(phoneW * 0.55f, 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
        }

        // Flying encrypted chat bubble across the beam
        val bubbleX = beamStart.x + (beamEnd.x - beamStart.x) * t - 16.dp.toPx()
        val bubbleY = h * 0.50f - 12.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                listOf(campusColors.signalTeal.copy(alpha = 0.45f), Color.Transparent),
                center = Offset(bubbleX + 16.dp.toPx(), bubbleY + 12.dp.toPx()),
                radius = 28.dp.toPx(),
            ),
            radius = 28.dp.toPx(),
            center = Offset(bubbleX + 16.dp.toPx(), bubbleY + 12.dp.toPx()),
        )
        drawRoundRect(
            color = campusColors.indigoAccent,
            topLeft = Offset(bubbleX, bubbleY),
            size = Size(32.dp.toPx(), 22.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
        drawLine(
            color = Color.White,
            start = Offset(bubbleX + 7.dp.toPx(), bubbleY + 9.dp.toPx()),
            end = Offset(bubbleX + 24.dp.toPx(), bubbleY + 9.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.75f),
            start = Offset(bubbleX + 7.dp.toPx(), bubbleY + 14.dp.toPx()),
            end = Offset(bubbleX + 19.dp.toPx(), bubbleY + 14.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun PdfSlideIllustration(modifier: Modifier = Modifier) {
    val campusColors = LocalCampusColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val reduceMotion = LocalReduceMotion.current

    val infinite = rememberInfiniteTransition(label = "pdf_slide")
    val slide by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "doc_progress",
    )
    val t = if (reduceMotion) 0.5f else slide

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftCenter = Offset(w * 0.22f, h * 0.54f)
        val rightCenter = Offset(w * 0.78f, h * 0.54f)

        // Transfer track
        drawLine(
            color = campusColors.gold.copy(alpha = 0.45f),
            start = leftCenter,
            end = rightCenter,
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Two node rings
        listOf(leftCenter, rightCenter).forEach { c ->
            drawCircle(
                color = surfaceColor,
                radius = 36.dp.toPx(),
                center = c,
            )
            drawCircle(
                color = outlineColor,
                radius = 36.dp.toPx(),
                center = c,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = campusColors.signalTeal,
                radius = 7.dp.toPx(),
                center = c,
            )
        }

        // Sliding PDF note card
        val cardW = 54.dp.toPx()
        val cardH = 68.dp.toPx()
        val cx = leftCenter.x + (rightCenter.x - leftCenter.x) * t
        val topLeft = Offset(cx - cardW / 2f, h * 0.36f - cardH / 2f)

        drawRoundRect(
            color = surfaceColor,
            topLeft = topLeft,
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )
        drawRoundRect(
            color = campusColors.coral,
            topLeft = topLeft,
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(width = 2.2.dp.toPx()),
        )
        // Coral PDF header strip
        drawRoundRect(
            color = campusColors.coral,
            topLeft = Offset(topLeft.x + 8.dp.toPx(), topLeft.y + 10.dp.toPx()),
            size = Size(24.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        // Page lines
        for (line in 0..2) {
            val ly = topLeft.y + (30 + line * 11).dp.toPx()
            drawLine(
                color = outlineColor,
                start = Offset(topLeft.x + 8.dp.toPx(), ly),
                end = Offset(topLeft.x + cardW - (if (line == 2) 18 else 10).dp.toPx(), ly),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PrivateLockIllustration(modifier: Modifier = Modifier) {
    val campusColors = LocalCampusColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val reduceMotion = LocalReduceMotion.current

    val infinite = rememberInfiniteTransition(label = "orbit")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(7000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )
    val deg = if (reduceMotion) 35f else angle

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val orbitR = size.minDimension * 0.38f

        drawCircle(
            brush = Brush.radialGradient(
                listOf(campusColors.signalTeal.copy(alpha = 0.25f), Color.Transparent),
                center = center,
                radius = orbitR * 1.15f,
            ),
            radius = orbitR * 1.15f,
            center = center,
        )

        drawCircle(
            color = campusColors.signalTeal.copy(alpha = 0.35f),
            radius = orbitR,
            center = center,
            style = Stroke(width = 1.8.dp.toPx()),
        )

        // Orbiting encrypted nodes
        listOf(0f, 120f, 240f).forEach { offsetDeg ->
            val rad = Math.toRadians((deg + offsetDeg).toDouble())
            val nx = center.x + (cos(rad) * orbitR).toFloat()
            val ny = center.y + (sin(rad) * orbitR).toFloat()
            drawCircle(
                color = campusColors.signalTeal,
                radius = 6.dp.toPx(),
                center = Offset(nx, ny),
            )
        }

        // Lock body
        val lockW = 54.dp.toPx()
        val lockH = 44.dp.toPx()
        val shackleR = 16.dp.toPx()
        drawArc(
            color = campusColors.signalTeal,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(center.x - shackleR, center.y - lockH / 2f - shackleR),
            size = Size(shackleR * 2f, shackleR * 2f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = surfaceColor,
            topLeft = Offset(center.x - lockW / 2f, center.y - lockH / 2f + 2.dp.toPx()),
            size = Size(lockW, lockH),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )
        drawRoundRect(
            color = campusColors.signalTeal,
            topLeft = Offset(center.x - lockW / 2f, center.y - lockH / 2f + 2.dp.toPx()),
            size = Size(lockW, lockH),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(width = 2.5.dp.toPx()),
        )
        drawCircle(
            color = campusColors.signalTeal,
            radius = 5.dp.toPx(),
            center = Offset(center.x, center.y + 4.dp.toPx()),
        )
    }
}

@Composable
fun SafetyRulesScreen(
    onAccept: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.safety_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.safety_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))

            SafetyCard(
                icon = Icons.Rounded.CellTower,
                accent = campusColors.signalTeal,
                title = stringResource(R.string.safety_rule_1_title),
                body = stringResource(R.string.safety_rule_1_body),
            )
            SafetyCard(
                icon = Icons.Rounded.Groups,
                accent = campusColors.indigoAccent,
                title = stringResource(R.string.safety_rule_2_title),
                body = stringResource(R.string.safety_rule_2_body),
            )
            SafetyCard(
                icon = Icons.Rounded.Shield,
                accent = campusColors.gold,
                title = stringResource(R.string.safety_rule_3_title),
                body = stringResource(R.string.safety_rule_3_body),
            )
            SafetyCard(
                icon = Icons.Rounded.HealthAndSafety,
                accent = campusColors.alertRed,
                title = stringResource(R.string.safety_rule_4_title),
                body = stringResource(R.string.safety_rule_4_body),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        Button(
            onClick = onAccept,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(54.dp)
                .testTag("safety_accept_button"),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                text = stringResource(R.string.safety_accept_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun SafetyCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
