package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ConversationType
import com.example.data.db.DeliveryStatus
import com.example.data.db.PresenceState
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SignalTeal
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Five-node connected "C" emblem representing Campus Mesh.
 */
@Composable
fun CampusMeshLogoMark(
    modifier: Modifier = Modifier,
    nodeColor: Color = SignalTeal,
    glowEnabled: Boolean = true,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val nodes = listOf(
            Offset(w * 0.74f, h * 0.24f),
            Offset(w * 0.42f, h * 0.22f),
            Offset(w * 0.22f, h * 0.50f),
            Offset(w * 0.42f, h * 0.78f),
            Offset(w * 0.74f, h * 0.76f),
        )

        // Thin mesh links forming the C
        for (i in 0 until nodes.lastIndex) {
            drawLine(
                color = nodeColor.copy(alpha = 0.8f),
                start = nodes[i],
                end = nodes[i + 1],
                strokeWidth = w * 0.045f,
                cap = StrokeCap.Round,
            )
        }
        // Subtle chord links for network depth
        drawLine(
            color = nodeColor.copy(alpha = 0.28f),
            start = nodes[0],
            end = nodes[2],
            strokeWidth = w * 0.02f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = nodeColor.copy(alpha = 0.28f),
            start = nodes[2],
            end = nodes[4],
            strokeWidth = w * 0.02f,
            cap = StrokeCap.Round,
        )

        // Glowing circular nodes
        val nodeRadius = w * 0.088f
        nodes.forEach { center ->
            if (glowEnabled) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(nodeColor.copy(alpha = 0.42f), Color.Transparent),
                        center = center,
                        radius = nodeRadius * 2.4f,
                    ),
                    radius = nodeRadius * 2.4f,
                    center = center,
                )
            }
            drawCircle(
                color = nodeColor,
                radius = nodeRadius,
                center = center,
            )
        }
    }
}

@Composable
fun CampusAvatar(
    name: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    photoPath: String? = null,
    conversationType: ConversationType = ConversationType.DIRECT,
    presenceState: PresenceState = PresenceState.OFFLINE,
    showPresenceDot: Boolean = false,
) {
    val campusColors = LocalCampusColors.current
    val pair = AvatarGradients[colorIndex.coerceIn(0, AvatarGradients.lastIndex)]
    val initials = name
        .trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "CM" }
    val avatarCd = stringResource(R.string.cd_avatar, name)

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = avatarCd },
        contentAlignment = Alignment.Center,
    ) {
        val hasPhoto = !photoPath.isNullOrBlank() && File(photoPath).exists()
        if (hasPhoto) {
            AsyncImage(
                model = File(photoPath!!),
                contentDescription = avatarCd,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(
                        width = if (presenceState == PresenceState.NEARBY_DIRECT) 2.dp else 1.dp,
                        color = if (presenceState == PresenceState.NEARBY_DIRECT) {
                            campusColors.directGreen
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        },
                        shape = CircleShape,
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(pair.first, pair.second))),
                contentAlignment = Alignment.Center,
            ) {
                when (conversationType) {
                    ConversationType.GROUP -> Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.5f),
                    )
                    ConversationType.CHANNEL -> Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.5f),
                    )
                    ConversationType.DIRECT -> Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (showPresenceDot && presenceState != PresenceState.OFFLINE) {
            val dotColor = if (presenceState == PresenceState.NEARBY_DIRECT) {
                campusColors.directGreen
            } else {
                campusColors.signalTeal
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
fun DeliveryStatusTicks(
    status: DeliveryStatus,
    modifier: Modifier = Modifier,
    onSentBubble: Boolean = false,
) {
    val campusColors = LocalCampusColors.current
    val neutralTint = if (onSentBubble) {
        campusColors.onSentBubble.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val readTint = campusColors.signalTeal

    val (icon, tint, label) = when (status) {
        DeliveryStatus.QUEUED -> Triple(
            Icons.Rounded.Schedule,
            neutralTint,
            stringResource(R.string.delivery_queued),
        )
        DeliveryStatus.SENT_MESH -> Triple(
            Icons.Rounded.Check,
            neutralTint,
            stringResource(R.string.delivery_sent_mesh),
        )
        DeliveryStatus.DELIVERED -> Triple(
            Icons.Rounded.DoneAll,
            neutralTint,
            stringResource(R.string.delivery_delivered),
        )
        DeliveryStatus.READ -> Triple(
            Icons.Rounded.DoneAll,
            readTint,
            stringResource(R.string.delivery_read),
        )
    }

    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = modifier.size(16.dp),
    )
}

@Composable
fun MeshStatusPill(
    directNearby: Int,
    reachableEstimate: Int,
    isRunning: Boolean,
    isLiveRadio: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    val reduceMotion = LocalReduceMotion.current
    val infinite = rememberInfiniteTransition(label = "mesh_pill_pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = if (reduceMotion || !isRunning) 1f else 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    val text = when {
        isLiveRadio && directNearby > 0 -> stringResource(R.string.mesh_live_pill, directNearby, reachableEstimate)
        isLiveRadio && isRunning -> stringResource(R.string.mesh_live_scanning_pill)
        isRunning -> stringResource(R.string.mesh_pill_sim, directNearby, reachableEstimate)
        else -> stringResource(R.string.mesh_pill_paused)
    }

    val dotColor = when {
        isLiveRadio && directNearby > 0 -> campusColors.directGreen.copy(alpha = pulseAlpha)
        isRunning -> campusColors.signalTeal.copy(alpha = pulseAlpha)
        else -> campusColors.gold
    }

    Surface(
        onClick = onClick,
        modifier = modifier.testTag("mesh_status_pill"),
        shape = RoundedCornerShape(999.dp),
        color = campusColors.raisedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isLiveRadio && directNearby > 0) {
                campusColors.directGreen.copy(alpha = 0.55f)
            } else if (isRunning) {
                campusColors.signalTeal.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = JetBrainsMonoFontFamily,
            )
        }
    }
}

@Composable
fun DemoModeBanner(
    onLeaveDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = campusColors.gold.copy(alpha = if (campusColors.isDark) 0.14f else 0.18f),
        border = BorderStroke(1.dp, campusColors.gold.copy(alpha = 0.42f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Science,
                contentDescription = null,
                tint = campusColors.gold,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.demo_banner_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onLeaveDemo,
                modifier = Modifier.testTag("leave_demo_button"),
            ) {
                Text(
                    text = stringResource(R.string.demo_banner_action),
                    style = MaterialTheme.typography.labelMedium,
                    color = campusColors.gold,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = null,
        tint = LocalCampusColors.current.signalTeal,
        modifier = modifier.size(16.dp),
    )
}

object TimeFormatter {
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())

    fun formatListTime(timestampMillis: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return timeFormat.format(Date(timestampMillis))

        now.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (yesterday) "Yesterday" else dayFormat.format(Date(timestampMillis))
    }

    fun formatMessageTime(timestampMillis: Long): String =
        timeFormat.format(Date(timestampMillis))
}
