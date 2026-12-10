package com.example.ui.screens.updates

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.SosAlertEntity
import com.example.data.db.StatusUpdateEntity
import com.example.ui.components.CampusAvatar
import com.example.ui.components.TimeFormatter
import com.example.ui.components.VerifiedBadge
import com.example.ui.screens.groups.QrCodeCard
import com.example.ui.screens.groups.SosComposerDialog
import com.example.ui.theme.AvatarGradients
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import java.io.File

private val StatusBgGradients = listOf(
    listOf(Color(0xFF0A4D52), Color(0xFF0E7C7B)),
    listOf(Color(0xFF312E81), Color(0xFF4F46E5)),
    listOf(Color(0xFF7C2D12), Color(0xFFD97706)),
    listOf(Color(0xFF881337), Color(0xFFE11D48)),
    listOf(Color(0xFF14532D), Color(0xFF059669)),
    listOf(Color(0xFF1E293B), Color(0xFF334155)),
)

@Composable
fun UpdatesTab(
    conversations: List<ConversationEntity>,
    statusUpdates: List<StatusUpdateEntity>,
    sosAlerts: List<SosAlertEntity>,
    isSimulatorOrDemo: Boolean,
    buildChannelInviteUri: (ConversationEntity) -> String,
    onOpenConversation: (String) -> Unit,
    onCreateChannel: (title: String, desc: String, colorIdx: Int) -> Unit,
    onToggleFollowChannel: (channelId: String, currentlyFollowing: Boolean) -> Unit,
    onScanChannelQr: () -> Unit,
    onPostStatus: (text: String, bgColorIdx: Int, photoUri: Uri?) -> Unit,
    onMarkStatusViewed: (String) -> Unit,
    onReplyToStatus: (friendCode: String) -> Unit,
    onSendSos: (category: String, message: String, manualLocation: String) -> Unit,
    onAcknowledgeSos: (String) -> Unit,
    onSimulateIncomingSos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val campusColors = LocalCampusColors.current
    val channels = remember(conversations) {
        conversations.filter { it.type == ConversationType.CHANNEL.name && !it.isBlocked }
    }
    val activeStatuses = remember(statusUpdates) {
        val now = System.currentTimeMillis()
        statusUpdates.filter { it.expiresAtMillis > now }
    }

    var showStatusComposer by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdateEntity?>(null) }
    var showCreateChannel by remember { mutableStateOf(false) }
    var shareQrChannel by remember { mutableStateOf<ConversationEntity?>(null) }
    var showSosComposer by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Campus Emergency SOS Card & Active Alerts
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = campusColors.coral.copy(alpha = 0.12f),
                border = BorderStroke(1.2.dp, campusColors.coral.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = campusColors.coral.copy(alpha = 0.22f),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = campusColors.coral,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sos_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = campusColors.coral,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Priority-100 multi-hop campus alert • Manual location only",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showSosComposer = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = campusColors.coral,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_sos_composer_button"),
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sos_button_label))
                        }
                        if (isSimulatorOrDemo) {
                            OutlinedButton(
                                onClick = onSimulateIncomingSos,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, campusColors.coral.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sim_incoming_sos_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Science,
                                    contentDescription = stringResource(R.string.sos_sim_button),
                                    tint = campusColors.coral,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (sosAlerts.isNotEmpty()) {
            items(sosAlerts.take(4), key = { it.id }) { alert ->
                SosAlertCard(
                    alert = alert,
                    onAcknowledge = { onAcknowledgeSos(alert.id) },
                    onReply = {
                        if (alert.friendCode.isNotBlank()) onReplyToStatus(alert.friendCode)
                    },
                )
            }
        }

        // 2. 24-Hour Status Updates Strip
        item {
            Text(
                text = stringResource(R.string.updates_status_header),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "add_my_status") {
                    Surface(
                        onClick = { showStatusComposer = true },
                        shape = RoundedCornerShape(18.dp),
                        color = campusColors.raisedSurface,
                        border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .width(126.dp)
                            .height(152.dp)
                            .testTag("post_status_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = campusColors.signalTeal,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.status_my_status),
                                        tint = Color(0xFF04261F),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.status_my_status),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.status_add_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                    }
                }

                items(activeStatuses, key = { it.id }) { status ->
                    StatusPreviewCard(
                        status = status,
                        onClick = {
                            onMarkStatusViewed(status.id)
                            viewingStatus = status
                        },
                    )
                }
            }
        }

        // 3. Verified Campus Channels
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.updates_channels_header),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onScanChannelQr,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("scan_channel_qr_button"),
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.scan_qr_button), style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = { showCreateChannel = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("create_channel_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.channel_create_button), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (channels.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = campusColors.raisedSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("No campus channels yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Create a verified Ed25519 broadcast channel for your club, department, or exam notices — or scan a channel QR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(channels, key = { it.id }) { channel ->
                Surface(
                    onClick = { onOpenConversation(channel.id) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("channel_card_${channel.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CampusAvatar(
                            name = channel.title,
                            colorIndex = channel.avatarColorIndex,
                            size = 48.dp,
                            conversationType = ConversationType.CHANNEL,
                            showPresenceDot = false,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = channel.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                VerifiedBadge()
                            }
                            Text(
                                text = channel.lastMessagePreview.ifBlank { channel.subtitle },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (channel.isChannelOwner) "Your channel • Ed25519 signed" else stringResource(R.string.channel_verified_tag),
                                style = MaterialTheme.typography.labelSmall,
                                color = campusColors.signalTeal,
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconButton(
                                onClick = { shareQrChannel = channel },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = stringResource(R.string.channel_share_qr),
                                    tint = campusColors.signalTeal,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (!channel.isChannelOwner) {
                                Surface(
                                    onClick = { onToggleFollowChannel(channel.id, channel.isFollowingChannel) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (channel.isFollowingChannel) {
                                        campusColors.signalTeal.copy(alpha = 0.16f)
                                    } else {
                                        campusColors.signalTeal
                                    },
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (channel.isFollowingChannel) R.string.channel_following else R.string.channel_follow,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (channel.isFollowingChannel) campusColors.signalTeal else Color(0xFF04261F),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(64.dp)) }
    }

    if (showStatusComposer) {
        StatusComposerDialog(
            onDismiss = { showStatusComposer = false },
            onPost = { text, colorIdx, photoUri ->
                showStatusComposer = false
                onPostStatus(text, colorIdx, photoUri)
            },
        )
    }

    viewingStatus?.let { st ->
        StatusViewerDialog(
            status = st,
            onDismiss = { viewingStatus = null },
            onReply = {
                viewingStatus = null
                if (!st.isMine && st.friendCode.isNotBlank()) {
                    onReplyToStatus(st.friendCode)
                }
            },
        )
    }

    if (showCreateChannel) {
        CreateChannelDialog(
            onDismiss = { showCreateChannel = false },
            onCreate = { title, desc, colorIdx ->
                showCreateChannel = false
                onCreateChannel(title, desc, colorIdx)
            },
        )
    }

    shareQrChannel?.let { ch ->
        AlertDialog(
            onDismissRequest = { shareQrChannel = null },
            title = { Text(ch.title) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Scan this QR in Campus Mesh to follow this Ed25519 verified channel offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    QrCodeCard(
                        content = buildChannelInviteUri(ch),
                        size = 210.dp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { shareQrChannel = null }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    if (showSosComposer) {
        SosComposerDialog(
            onDismiss = { showSosComposer = false },
            onSend = { category, msg, location ->
                showSosComposer = false
                onSendSos(category, msg, location)
            },
        )
    }
}

@Composable
private fun StatusPreviewCard(
    status: StatusUpdateEntity,
    onClick: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val gradient = StatusBgGradients[status.bgColorIndex.coerceIn(0, StatusBgGradients.lastIndex)]
    val ringColor = if (!status.isViewed && !status.isMine) campusColors.signalTeal else MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .width(126.dp)
            .height(152.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(2.dp, ringColor, RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(gradient))
            .clickable(onClick = onClick)
            .testTag("status_card_${status.id}"),
    ) {
        if (!status.mediaLocalPath.isNullOrBlank() && File(status.mediaLocalPath).exists()) {
            AsyncImage(
                model = File(status.mediaLocalPath),
                contentDescription = status.senderName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f)),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (status.isMine) "You" else status.senderName,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = status.text,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = TimeFormatter.formatListTime(status.createdAtMillis),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = Color.White.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun SosAlertCard(
    alert: SosAlertEntity,
    onAcknowledge: () -> Unit,
    onReply: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (!alert.isAcknowledged) {
            campusColors.coral.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (!alert.isAcknowledged) 1.5.dp else 1.dp,
            color = campusColors.coral.copy(alpha = if (!alert.isAcknowledged) 0.7f else 0.3f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sos_alert_card_${alert.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = campusColors.coral,
                ) {
                    Text(
                        text = "SOS • ${alert.category.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = if (alert.isMine) "Sent by you" else "${alert.senderName} • ${alert.hopCount} hop(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = TimeFormatter.formatListTime(alert.createdAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = alert.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (alert.manualLocation.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = campusColors.coral,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = alert.manualLocation,
                        style = MaterialTheme.typography.labelMedium,
                        color = campusColors.coral,
                    )
                }
            }
            if (!alert.isMine) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!alert.isAcknowledged) {
                        Button(
                            onClick = onAcknowledge,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = campusColors.coral,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("ack_sos_${alert.id}"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.sos_acknowledge))
                        }
                    }
                    OutlinedButton(
                        onClick = onReply,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.status_reply_dm))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusComposerDialog(
    onDismiss: () -> Unit,
    onPost: (text: String, bgColorIdx: Int, photoUri: Uri?) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var bgIdx by rememberSaveable { mutableIntStateOf(0) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) photoUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.status_composer_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(StatusBgGradients[bgIdx])),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photoUri != null) {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                        )
                    }
                    Text(
                        text = text.ifBlank { "Your 24h campus status…" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBgGradients.forEachIndexed { idx, colors ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(colors.last())
                                .border(
                                    width = if (idx == bgIdx) 2.5.dp else 1.dp,
                                    color = if (idx == bgIdx) Color.White else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { bgIdx = idx },
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.status_add_photo), style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 220) text = it },
                    placeholder = { Text(stringResource(R.string.status_composer_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_composer_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onPost(text, bgIdx, photoUri) },
                enabled = text.isNotBlank() || photoUri != null,
                modifier = Modifier.testTag("status_composer_post_button"),
            ) {
                Text(stringResource(R.string.status_post_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun StatusViewerDialog(
    status: StatusUpdateEntity,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
) {
    val gradient = StatusBgGradients[status.bgColorIndex.coerceIn(0, StatusBgGradients.lastIndex)]
    val hoursLeft = ((status.expiresAtMillis - System.currentTimeMillis()) / (60L * 60L * 1000L))
        .coerceIn(1L, 24L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(gradient)),
        ) {
            if (!status.mediaLocalPath.isNullOrBlank() && File(status.mediaLocalPath).exists()) {
                AsyncImage(
                    model = File(status.mediaLocalPath),
                    contentDescription = status.senderName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = if (status.isMine) "My 24h status" else status.senderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Expires in ~${hoursLeft}h • ${if (status.hopCount == 0) "Local" else "${status.hopCount} hop(s)"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = Color.White,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = status.text,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp),
                    )
                }

                if (!status.isMine) {
                    Button(
                        onClick = onReply,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.status_reply_dm))
                    }
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun CreateChannelDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String, colorIdx: Int) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var colorIdx by rememberSaveable { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Campaign, contentDescription = null) },
        title = { Text(stringResource(R.string.channel_create_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.channel_create_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 40) title = it },
                    label = { Text(stringResource(R.string.channel_name_label)) },
                    placeholder = { Text(stringResource(R.string.channel_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_channel_name_input"),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { if (it.length <= 100) desc = it },
                    label = { Text(stringResource(R.string.channel_desc_label)) },
                    placeholder = { Text(stringResource(R.string.channel_desc_hint)) },
                    maxLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AvatarGradients.take(6).forEachIndexed { idx, pair ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                .border(
                                    width = if (idx == colorIdx) 2.5.dp else 0.dp,
                                    color = if (idx == colorIdx) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { colorIdx = idx },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, desc, colorIdx) },
                enabled = title.trim().length >= 2,
                modifier = Modifier.testTag("create_channel_confirm_button"),
            ) {
                Text(stringResource(R.string.channel_create_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
