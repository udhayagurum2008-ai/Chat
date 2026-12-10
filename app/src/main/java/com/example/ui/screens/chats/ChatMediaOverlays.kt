package com.example.ui.screens.chats

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.repository.ChatRepository
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecordingState
import com.example.ui.components.CampusAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import java.io.File

@Composable
fun VoiceNoteBubbleContent(
    message: MessageEntity,
    playbackState: VoicePlaybackState,
    bubbleTextColor: Color,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val isThisPlaying = playbackState.playingMessageId == message.id && playbackState.isPlaying
    val isThisSelected = playbackState.playingMessageId == message.id
    val totalMs = if (isThisSelected && playbackState.durationMs > 1L) {
        playbackState.durationMs
    } else {
        message.mediaDurationMs.coerceAtLeast(1_000L)
    }
    val progress = if (isThisSelected && totalMs > 0L) {
        (playbackState.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    // Deterministic decorative waveform seeded from message ID
    val bars = remember(message.id) {
        val seed = message.id.hashCode()
        List(18) { idx ->
            val v = ((seed * (idx + 3) * 31) and 0x7FFF) % 100
            0.25f + (v / 100f) * 0.75f
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Surface(
            onClick = onTogglePlay,
            shape = CircleShape,
            color = campusColors.signalTeal,
            modifier = Modifier
                .size(44.dp)
                .testTag("voice_play_button_${message.id}"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isThisPlaying) R.string.voice_pause_cd else R.string.voice_play_cd,
                    ),
                    tint = Color(0xFF04261F),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                bars.forEachIndexed { idx, frac ->
                    val filled = (idx.toFloat() / bars.size.toFloat()) <= progress
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((24f * frac).dp.coerceAtLeast(4.dp))
                            .clip(CircleShape)
                            .background(
                                if (filled) {
                                    campusColors.signalTeal
                                } else {
                                    bubbleTextColor.copy(alpha = 0.35f)
                                },
                            ),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isThisSelected && playbackState.positionMs > 0L) {
                        "${ChatRepository.formatShortDuration(playbackState.positionMs)} / ${ChatRepository.formatShortDuration(totalMs)}"
                    } else {
                        ChatRepository.formatShortDuration(totalMs)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = bubbleTextColor.copy(alpha = 0.8f),
                )

                Surface(
                    onClick = onCycleSpeed,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = if (campusColors.isDark) 0.32f else 0.10f),
                    modifier = Modifier.testTag("voice_speed_button_${message.id}"),
                ) {
                    val speedLabel = when (playbackState.speed) {
                        1.5f -> "1.5x"
                        2.0f -> "2x"
                        else -> "1x"
                    }
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = campusColors.signalTeal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PhotoBubbleContent(
    message: MessageEntity,
    bubbleTextColor: Color,
    onOpenPhoto: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    if (message.isViewOnce) {
        Surface(
            onClick = { if (!message.viewOnceOpened) onOpenPhoto() },
            enabled = !message.viewOnceOpened,
            shape = RoundedCornerShape(12.dp),
            color = Color.Black.copy(alpha = if (campusColors.isDark) 0.28f else 0.08f),
            border = BorderStroke(
                1.dp,
                if (message.viewOnceOpened) {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                } else {
                    campusColors.signalTeal.copy(alpha = 0.65f)
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("view_once_photo_${message.id}"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (message.viewOnceOpened) Icons.Rounded.VisibilityOff else Icons.Rounded.LooksOne,
                    contentDescription = null,
                    tint = if (message.viewOnceOpened) {
                        bubbleTextColor.copy(alpha = 0.5f)
                    } else {
                        campusColors.signalTeal
                    },
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(
                        if (message.viewOnceOpened) R.string.photo_view_once_opened else R.string.photo_view_once_badge,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (message.viewOnceOpened) bubbleTextColor.copy(alpha = 0.55f) else bubbleTextColor,
                )
            }
        }
        return
    }

    val file = message.mediaLocalPath?.let { File(it) }?.takeIf { it.exists() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = message.body.ifBlank { "Photo" },
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 230.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenPhoto)
                    .testTag("photo_thumb_${message.id}"),
            )
        }
        if (message.body.isNotBlank()) {
            Text(
                text = message.body,
                style = MaterialTheme.typography.bodyLarge,
                color = bubbleTextColor,
            )
        }
    }
}

@Composable
fun VoiceRecordingBar(
    state: VoiceRecordingState,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    val pulse by rememberInfiniteTransition(label = "rec_pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "rec_alpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("voice_record_cancel_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.voice_record_cancel),
                tint = campusColors.alertRed,
            )
        }

        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(campusColors.alertRed.copy(alpha = pulse)),
        )

        Text(
            text = ChatRepository.formatShortDuration(state.elapsedMs),
            style = MaterialTheme.typography.titleSmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .height(26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val bars = state.amplitudes.ifEmpty { listOf(0.2f) }
            bars.takeLast(20).forEach { amp ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((24f * amp).dp.coerceAtLeast(4.dp))
                        .clip(CircleShape)
                        .background(campusColors.signalTeal),
                )
            }
        }

        Surface(
            onClick = onSend,
            shape = CircleShape,
            color = campusColors.signalTeal,
            modifier = Modifier
                .size(48.dp)
                .testTag("voice_record_send_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.voice_record_send),
                    tint = Color(0xFF04261F),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun PhotoSendPreviewDialog(
    photoUri: Uri,
    onDismiss: () -> Unit,
    onSend: (caption: String, isViewOnce: Boolean) -> Unit,
) {
    val campusColors = LocalCampusColors.current
    var caption by remember { mutableStateOf("") }
    var viewOnce by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.photo_preview_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = photoUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    placeholder = { Text(stringResource(R.string.photo_caption_hint)) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_caption_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LooksOne,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.photo_view_once_toggle),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        Text(
                            text = stringResource(R.string.photo_view_once_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = viewOnce,
                        onCheckedChange = { viewOnce = it },
                        modifier = Modifier.testTag("photo_view_once_switch"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(caption, viewOnce) },
                modifier = Modifier.testTag("photo_confirm_send_button"),
            ) {
                Text(stringResource(R.string.voice_record_send))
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
fun FullScreenPhotoViewerDialog(
    filePath: String,
    caption: String,
    isViewOnce: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Apply FLAG_SECURE on both dialog window and host activity when viewing a view-once photo
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(isViewOnce) {
            val activityWindow = context.findActivity()?.window
            if (isViewOnce) {
                dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            onDispose {
                if (isViewOnce) {
                    dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = File(filePath),
                contentDescription = caption.ifBlank { "Photo" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
            )

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .testTag("close_photo_viewer_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = Color.White,
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isViewOnce) {
                    Text(
                        text = stringResource(R.string.photo_view_once_notice),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalCampusColors.current.signalTeal,
                    )
                }
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
fun MessageRequestActionCard(
    peerName: String,
    onAccept: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.msg_request_card_title, peerName),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.msg_request_card_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("msg_request_accept_button"),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.msg_request_accept))
                }
                OutlinedButton(
                    onClick = onBlock,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("msg_request_block_button"),
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.msg_request_block))
                }
            }
            TextButton(
                onClick = onReport,
                colors = ButtonDefaults.textButtonColors(contentColor = campusColors.alertRed),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("msg_request_report_button"),
            ) {
                Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.msg_request_report))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    conversations: List<ConversationEntity>,
    onDismiss: () -> Unit,
    onSelectTarget: (ConversationEntity) -> Unit,
) {
    val eligible = remember(conversations) {
        conversations.filter { !it.isBlocked && !it.isMessageRequest }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.forward_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(eligible, key = { it.id }) { convo ->
                    Surface(
                        onClick = { onSelectTarget(convo) },
                        shape = RoundedCornerShape(16.dp),
                        color = LocalCampusColors.current.raisedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forward_target_${convo.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CampusAvatar(
                                name = convo.title,
                                colorIndex = convo.avatarColorIndex,
                                size = 40.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = convo.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = convo.friendCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
