package com.example.ui.screens.chats

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.DeliveryStatus
import com.example.data.db.FileTransferState
import com.example.data.db.MessageEntity
import com.example.data.db.MessageKind
import com.example.data.db.PresenceState
import com.example.media.PhotoAndQrHelper
import com.example.media.RecordedVoiceNote
import com.example.media.VoiceNoteManager
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecordingState
import androidx.compose.foundation.clickable
import com.example.data.repository.ChatRepository
import com.example.notes.PdfNotesManager
import com.example.ui.components.CampusAvatar
import com.example.ui.components.DeliveryStatusTicks
import com.example.ui.components.TimeFormatter
import com.example.ui.components.VerifiedBadge
import com.example.ui.screens.groups.CreatePollDialog
import com.example.ui.screens.groups.DisappearingTimerDialog
import com.example.ui.screens.groups.PollBubbleContent
import com.example.ui.screens.groups.formatDisappearingLabel
import com.example.ui.theme.ChatWallpaper
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalCampusColors
import com.example.ui.viewmodel.CampusMeshViewModel
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversation: ConversationEntity?,
    allConversations: List<ConversationEntity>,
    messages: List<MessageEntity>,
    isPeerTyping: Boolean,
    myDisplayName: String,
    myFriendCode: String,
    wallpaper: ChatWallpaper,
    voiceNoteManager: VoiceNoteManager,
    onActiveChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSendMessage: (body: String, kind: MessageKind, replyToSender: String?, replyToPreview: String?) -> Unit,
    onSendVoiceNote: (RecordedVoiceNote, replyToSender: String?, replyToPreview: String?) -> Unit,
    onSendPhoto: (Uri, caption: String, isViewOnce: Boolean, replyToSender: String?, replyToPreview: String?) -> Unit,
    onSendDocument: (Uri) -> Unit,
    onOpenPhotosToPdf: () -> Unit,
    onOpenPdfFile: (filePath: String, title: String) -> Unit,
    onPauseTransfer: (MessageEntity) -> Unit,
    onResumeTransfer: (MessageEntity) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onSimulateReply: () -> Unit,
    onSaveDraft: (String) -> Unit,
    onSetReaction: (String, String?) -> Unit,
    onToggleStar: (String, Boolean) -> Unit,
    onEditMessage: (MessageEntity, String) -> Unit,
    onDeleteForEveryone: (MessageEntity) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onForwardMessage: (MessageEntity, ConversationEntity) -> Unit,
    onConsumeViewOnce: (String) -> Unit,
    onAcceptRequest: () -> Unit,
    onBlockPeer: () -> Unit,
    onOpenVerifySecurity: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenGroupInfo: () -> Unit = {},
    onSendPoll: (question: String, options: List<String>, allowMultiple: Boolean) -> Unit = { _, _, _ -> },
    onVotePoll: (MessageEntity, Int) -> Unit = { _, _ -> },
    onSetDisappearingTimer: (Long) -> Unit = {},
    onToggleFollowChannel: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val campusColors = LocalCampusColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val recordingState by voiceNoteManager.recordingState.collectAsStateWithLifecycle()
    val playbackState by voiceNoteManager.playbackState.collectAsStateWithLifecycle()

    DisposableEffect(conversation?.id) {
        onActiveChanged(true)
        onDispose {
            onActiveChanged(false)
            onTypingChanged(false)
            voiceNoteManager.stopPlayback()
            voiceNoteManager.cancelRecording()
        }
    }

    var draft by rememberSaveable(conversation?.id) {
        mutableStateOf(conversation?.draftText.orEmpty())
    }
    var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var actionTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var infoTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var editTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var forwardTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var viewerPhotoTarget by remember { mutableStateOf<MessageEntity?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var showAttachSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var searchInChat by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingPhotoUri = uri
        }
    }

    // Zero-permission Storage Access Framework picker for PDFs and any document
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onSendDocument(uri)
        }
    }

    // In-app camera capture via FileProvider URI
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            pendingPhotoUri = captured
        }
        pendingCameraUri = null
    }

    fun launchCameraNow() {
        val (uri, _) = PhotoAndQrHelper.createCameraCaptureUri(context)
        pendingCameraUri = uri
        cameraCaptureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraNow()
        } else {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.photo_camera_denied)) }
        }
    }

    fun requestCameraAndCapture() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraNow()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            voiceNoteManager.startRecording()
        } else {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.voice_mic_denied)) }
        }
    }

    fun requestMicAndRecord() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceNoteManager.startRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val displayedMessages = remember(messages, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) messages else messages.filter {
            it.body.contains(q, ignoreCase = true) ||
                it.attachmentFileName?.contains(q, ignoreCase = true) == true
        }
    }

    LaunchedEffect(displayedMessages.size, isPeerTyping) {
        if (displayedMessages.isNotEmpty()) {
            listState.animateScrollToItem(displayedMessages.lastIndex)
        }
    }

    val type = runCatching { ConversationType.valueOf(conversation?.type.orEmpty()) }
        .getOrDefault(ConversationType.DIRECT)
    val presence = runCatching { PresenceState.valueOf(conversation?.presenceState.orEmpty()) }
        .getOrDefault(PresenceState.OFFLINE)

    val liveStatus = when {
        isPeerTyping -> stringResource(R.string.status_typing)
        type == ConversationType.CHANNEL -> stringResource(
            R.string.status_channel,
            conversation?.memberCount ?: 0,
        )
        type == ConversationType.GROUP -> stringResource(
            R.string.status_group_members,
            conversation?.memberCount ?: 0,
            conversation?.nearbyMemberCount ?: 0,
        )
        else -> when (presence) {
            PresenceState.NEARBY_DIRECT -> stringResource(R.string.status_nearby_now)
            PresenceState.IN_MESH -> stringResource(
                R.string.status_via_hops,
                (conversation?.hopCount ?: 2).coerceAtLeast(1),
            )
            PresenceState.OFFLINE -> stringResource(
                R.string.status_last_seen,
                conversation?.lastSeenLabel ?: "recently",
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onSaveDraft(draft)
                            onBack()
                        },
                        modifier = Modifier.testTag("chat_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                title = {
                    Row(
                        modifier = if (type == ConversationType.GROUP) {
                            Modifier.clickable { onOpenGroupInfo() }
                        } else {
                            Modifier
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CampusAvatar(
                            name = conversation?.title ?: "Chat",
                            colorIndex = conversation?.avatarColorIndex ?: 0,
                            size = 38.dp,
                            conversationType = type,
                            presenceState = presence,
                            showPresenceDot = type == ConversationType.DIRECT,
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = conversation?.title ?: "",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (conversation?.isVerified == true) {
                                    VerifiedBadge()
                                }
                            }
                            Text(
                                text = liveStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isPeerTyping -> campusColors.signalTeal
                                    presence == PresenceState.NEARBY_DIRECT -> campusColors.directGreen
                                    presence == PresenceState.IN_MESH -> campusColors.signalTeal
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        searchInChat = !searchInChat
                        if (!searchInChat) searchQuery = ""
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("chat_more_menu"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            if (type == ConversationType.GROUP) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.group_info_title)) },
                                    leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onOpenGroupInfo()
                                    },
                                )
                            }
                            if (type != ConversationType.CHANNEL) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.disappearing_title)) },
                                    leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showDisappearingDialog = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.verify_security_title)) },
                                leadingIcon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onOpenVerifySecurity()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.attach_simulator_reply)) },
                                leadingIcon = { Icon(Icons.Rounded.SmartToy, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onSimulateReply()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (conversation?.isMuted == true) R.string.action_unmute else R.string.action_mute,
                                        ),
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onToggleMute()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_wallpaper)) },
                                onClick = {
                                    showMenu = false
                                    onOpenSettings()
                                },
                            )
                            if (type == ConversationType.DIRECT && conversation != null && !conversation.isDemo) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.msg_request_block)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Block,
                                            contentDescription = null,
                                            tint = campusColors.alertRed,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onBlockPeer()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (conversation?.isMessageRequest == true) {
                Box(modifier = Modifier.navigationBarsPadding()) {
                    MessageRequestActionCard(
                        peerName = conversation.title,
                        onAccept = {
                            onAcceptRequest()
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.msg_request_accepted_toast))
                            }
                        },
                        onBlock = {
                            onBlockPeer()
                        },
                        onReport = {
                            onBlockPeer()
                        },
                    )
                }
            } else if (type == ConversationType.CHANNEL && conversation?.isChannelOwner != true) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.channel_readonly_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        val isFollowing = conversation?.isFollowingChannel ?: true
                        Button(
                            onClick = onToggleFollowChannel,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(if (isFollowing) R.string.channel_following else R.string.channel_follow),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            } else {
                ChatComposerBar(
                    draft = draft,
                    replyTarget = replyTarget,
                    recordingState = recordingState,
                    onDraftChange = {
                        draft = it
                        onSaveDraft(it)
                        onTypingChanged(it.isNotBlank())
                    },
                    onClearReply = { replyTarget = null },
                    onOpenAttach = { showAttachSheet = true },
                    onOpenCamera = { requestCameraAndCapture() },
                    onStartVoiceRecord = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        requestMicAndRecord()
                    },
                    onCancelVoiceRecord = { voiceNoteManager.cancelRecording() },
                    onSendVoiceRecord = {
                        val recorded = voiceNoteManager.stopAndFinishRecording()
                        if (recorded != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSendVoiceNote(
                                recorded,
                                replyTarget?.senderName,
                                replyTarget?.attachmentFileName ?: replyTarget?.body,
                            )
                            replyTarget = null
                        }
                    },
                    onSend = {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSendMessage(
                                text,
                                MessageKind.TEXT,
                                replyTarget?.senderName,
                                replyTarget?.attachmentFileName ?: replyTarget?.body,
                            )
                            draft = ""
                            replyTarget = null
                            onTypingChanged(false)
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            ChatWallpaperBackdrop(wallpaper = wallpaper)

            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = searchInChat) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.in_chat_search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            IconButton(onClick = {
                                searchQuery = ""
                                searchInChat = false
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_search))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                conversation?.pinnedMessageText?.let { pinned ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.pinned_message_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = campusColors.signalTeal,
                                )
                                Text(
                                    text = pinned,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = campusColors.divider, thickness = 0.6.dp)
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "e2ee_notice") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                onClick = onOpenVerifySecurity,
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                border = BorderStroke(1.dp, campusColors.signalTeal.copy(alpha = 0.3f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = campusColors.signalTeal,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = when {
                                            type == ConversationType.GROUP -> stringResource(R.string.group_e2ee_badge)
                                            type == ConversationType.CHANNEL -> stringResource(R.string.channel_verified_tag)
                                            else -> stringResource(R.string.msg_info_encryption)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if ((conversation?.disappearingTimerSeconds ?: 0L) > 0L) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    onClick = { showDisappearingDialog = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = campusColors.indigoAccent.copy(alpha = 0.16f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = campusColors.indigoAccent,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.disappearing_active_chip,
                                                formatDisappearingLabel(conversation?.disappearingTimerSeconds ?: 0L),
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = campusColors.indigoAccent,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(
                        items = displayedMessages,
                        key = { it.id },
                    ) { msg ->
                        SwipeToReplyMessageBubble(
                            message = msg,
                            playbackState = playbackState,
                            showSenderName = type == ConversationType.GROUP && !msg.isOutgoing,
                            onSwipeReply = {
                                if (!msg.isDeletedForEveryone) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    replyTarget = msg
                                }
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                actionTarget = msg
                            },
                            onToggleVoicePlay = {
                                val path = msg.mediaLocalPath
                                if (!path.isNullOrBlank()) {
                                    voiceNoteManager.togglePlayPause(msg.id, path)
                                }
                            },
                            onCycleVoiceSpeed = { voiceNoteManager.cyclePlaybackSpeed() },
                            onOpenPhoto = {
                                if (!msg.mediaLocalPath.isNullOrBlank()) {
                                    viewerPhotoTarget = msg
                                }
                            },
                            onOpenDocument = {
                                val path = msg.mediaLocalPath
                                if (!path.isNullOrBlank() && File(path).exists()) {
                                    val fileName = msg.attachmentFileName ?: "document.pdf"
                                    val mime = msg.attachmentMimeType ?: "application/pdf"
                                    if (PdfNotesManager.isPdfFile(fileName, mime)) {
                                        onOpenPdfFile(path, msg.body.ifBlank { fileName })
                                    } else {
                                        PdfNotesManager.openDocumentExternally(context, path, mime)
                                    }
                                }
                            },
                            onPauseTransfer = { onPauseTransfer(msg) },
                            onResumeTransfer = { onResumeTransfer(msg) },
                            myVoterCode = myFriendCode.ifBlank { "YOU" },
                            onVotePoll = { optIdx -> onVotePoll(msg, optIdx) },
                        )
                    }

                    if (isPeerTyping) {
                        item(key = "typing_bubble") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = campusColors.receivedBubble,
                                modifier = Modifier.padding(vertical = 2.dp),
                            ) {
                                Text(
                                    text = "${conversation?.title ?: "Peer"} is ${stringResource(R.string.status_typing)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = campusColors.signalTeal,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Message Action Sheet
    actionTarget?.let { target ->
        val canEdit = CampusMeshViewModel.canEditMessage(target)
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!target.isDeletedForEveryone) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        listOf("👍", "❤️", "🔥", "😂", "✨", "🙏").forEach { emoji ->
                            Surface(
                                onClick = {
                                    onSetReaction(target.id, if (target.reactionEmoji == emoji) null else emoji)
                                    actionTarget = null
                                },
                                shape = CircleShape,
                                color = if (target.reactionEmoji == emoji) {
                                    campusColors.signalTeal.copy(alpha = 0.25f)
                                } else {
                                    campusColors.raisedSurface
                                },
                                modifier = Modifier.size(46.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = campusColors.divider)
                    SheetActionRow(
                        icon = Icons.AutoMirrored.Rounded.Reply,
                        label = stringResource(R.string.msg_action_reply),
                        onClick = {
                            replyTarget = target
                            actionTarget = null
                        },
                    )
                    if (!target.isViewOnce) {
                        SheetActionRow(
                            icon = Icons.AutoMirrored.Rounded.Forward,
                            label = stringResource(R.string.msg_action_forward),
                            onClick = {
                                forwardTarget = target
                                actionTarget = null
                            },
                        )
                    }
                    if (canEdit) {
                        SheetActionRow(
                            icon = Icons.Rounded.Edit,
                            label = stringResource(R.string.msg_action_edit),
                            onClick = {
                                editTarget = target
                                actionTarget = null
                            },
                        )
                    }
                    if (target.body.isNotBlank()) {
                        SheetActionRow(
                            icon = Icons.Rounded.ContentCopy,
                            label = stringResource(R.string.msg_action_copy),
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Campus Mesh", target.body))
                                actionTarget = null
                                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snackbar_copied)) }
                            },
                        )
                    }
                    SheetActionRow(
                        icon = if (target.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        label = stringResource(if (target.isStarred) R.string.msg_action_unstar else R.string.msg_action_star),
                        onClick = {
                            onToggleStar(target.id, target.isStarred)
                            actionTarget = null
                        },
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Info,
                        label = stringResource(R.string.msg_action_info),
                        onClick = {
                            infoTarget = target
                            actionTarget = null
                        },
                    )
                    if (target.isOutgoing) {
                        SheetActionRow(
                            icon = Icons.Rounded.DeleteForever,
                            label = stringResource(R.string.msg_action_delete_everyone),
                            tint = campusColors.alertRed,
                            onClick = {
                                onDeleteForEveryone(target)
                                actionTarget = null
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_deleted_everyone))
                                }
                            },
                        )
                    }
                }
                SheetActionRow(
                    icon = Icons.Rounded.Delete,
                    label = stringResource(R.string.msg_action_delete_me),
                    tint = campusColors.alertRed,
                    onClick = {
                        onDeleteMessage(target.id)
                        actionTarget = null
                    },
                )
            }
        }
    }

    // Edit Message Dialog (within 15-minute window)
    editTarget?.let { target ->
        var editedText by remember(target.id) { mutableStateOf(target.body) }
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text(stringResource(R.string.msg_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.msg_edit_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editedText,
                        onValueChange = { editedText = it },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_message_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditMessage(target, editedText)
                        editTarget = null
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snackbar_edited)) }
                    },
                    enabled = editedText.isNotBlank() && editedText.trim() != target.body,
                    modifier = Modifier.testTag("edit_message_save_button"),
                ) {
                    Text(stringResource(R.string.msg_edit_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // Forward Message Sheet
    forwardTarget?.let { msg ->
        ForwardMessageSheet(
            conversations = allConversations,
            onDismiss = { forwardTarget = null },
            onSelectTarget = { targetConvo ->
                onForwardMessage(msg, targetConvo)
                forwardTarget = null
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_forwarded, targetConvo.title))
                }
            },
        )
    }

    // Photo Caption + View-Once Preview Dialog
    pendingPhotoUri?.let { uri ->
        PhotoSendPreviewDialog(
            photoUri = uri,
            onDismiss = { pendingPhotoUri = null },
            onSend = { caption, isViewOnce ->
                onSendPhoto(
                    uri,
                    caption,
                    isViewOnce,
                    replyTarget?.senderName,
                    replyTarget?.attachmentFileName ?: replyTarget?.body,
                )
                pendingPhotoUri = null
                replyTarget = null
            },
        )
    }

    // Full-screen Photo Viewer (FLAG_SECURE for View-Once)
    viewerPhotoTarget?.let { msg ->
        val path = msg.mediaLocalPath
        if (!path.isNullOrBlank()) {
            FullScreenPhotoViewerDialog(
                filePath = path,
                caption = msg.body,
                isViewOnce = msg.isViewOnce,
                onClose = {
                    if (msg.isViewOnce) {
                        onConsumeViewOnce(msg.id)
                    }
                    viewerPhotoTarget = null
                },
            )
        }
    }

    // Message Info Dialog
    infoTarget?.let { msg ->
        val statusEnum = runCatching { DeliveryStatus.valueOf(msg.deliveryStatus) }
            .getOrDefault(DeliveryStatus.QUEUED)
        val statusText = when (statusEnum) {
            DeliveryStatus.QUEUED -> stringResource(R.string.delivery_queued)
            DeliveryStatus.SENT_MESH -> stringResource(R.string.delivery_sent_mesh)
            DeliveryStatus.DELIVERED -> stringResource(R.string.delivery_delivered)
            DeliveryStatus.READ -> stringResource(R.string.delivery_read)
        }
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text(stringResource(R.string.msg_info_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow(stringResource(R.string.msg_info_status), statusText)
                    InfoRow(stringResource(R.string.msg_info_path), msg.hopPath)
                    InfoRow(stringResource(R.string.msg_info_sent_at), TimeFormatter.formatMessageTime(msg.timestampMillis))
                    Text(
                        text = stringResource(R.string.msg_info_encryption),
                        style = MaterialTheme.typography.labelSmall,
                        color = campusColors.signalTeal,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { infoTarget = null }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    // Attach Sheet (Photo Picker, Camera, Voice Note, Contact Card, Simulator Reply)
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetActionRow(
                    icon = Icons.Rounded.UploadFile,
                    label = stringResource(R.string.attach_document_file),
                    tint = campusColors.coral,
                    onClick = {
                        showAttachSheet = false
                        documentPickerLauncher.launch(arrayOf("application/pdf", "*/*"))
                    },
                )
                SheetActionRow(
                    icon = Icons.Rounded.PictureAsPdf,
                    label = stringResource(R.string.attach_photos_to_pdf),
                    tint = campusColors.indigoAccent,
                    onClick = {
                        showAttachSheet = false
                        onOpenPhotosToPdf()
                    },
                )
                SheetActionRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = stringResource(R.string.attach_photo_gallery),
                    tint = campusColors.signalTeal,
                    onClick = {
                        showAttachSheet = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                )
                SheetActionRow(
                    icon = Icons.Rounded.PhotoCamera,
                    label = stringResource(R.string.attach_photo_camera),
                    tint = campusColors.indigoAccent,
                    onClick = {
                        showAttachSheet = false
                        requestCameraAndCapture()
                    },
                )
                SheetActionRow(
                    icon = Icons.Rounded.Mic,
                    label = stringResource(R.string.attach_voice_note),
                    tint = campusColors.coral,
                    onClick = {
                        showAttachSheet = false
                        requestMicAndRecord()
                    },
                )
                SheetActionRow(
                    icon = Icons.Rounded.Badge,
                    label = stringResource(R.string.attach_contact_card),
                    tint = campusColors.gold,
                    onClick = {
                        showAttachSheet = false
                        onSendMessage(
                            "Contact Card • $myDisplayName ($myFriendCode)",
                            MessageKind.CONTACT_CARD,
                            null,
                            null,
                        )
                    },
                )
                if (type == ConversationType.GROUP) {
                    SheetActionRow(
                        icon = Icons.Rounded.Poll,
                        label = stringResource(R.string.attach_create_poll),
                        tint = campusColors.signalTeal,
                        onClick = {
                            showAttachSheet = false
                            showCreatePollDialog = true
                        },
                    )
                }
                SheetActionRow(
                    icon = Icons.Rounded.SmartToy,
                    label = stringResource(R.string.attach_simulator_reply),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = {
                        showAttachSheet = false
                        onSimulateReply()
                    },
                )
            }
        }
    }

    if (showCreatePollDialog) {
        CreatePollDialog(
            onDismiss = { showCreatePollDialog = false },
            onCreatePoll = { q, opts, multi ->
                showCreatePollDialog = false
                onSendPoll(q, opts, multi)
            },
        )
    }

    if (showDisappearingDialog && conversation != null) {
        DisappearingTimerDialog(
            currentSeconds = conversation.disappearingTimerSeconds,
            onSelect = { secs ->
                showDisappearingDialog = false
                onSetDisappearingTimer(secs)
            },
            onDismiss = { showDisappearingDialog = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeToReplyMessageBubble(
    message: MessageEntity,
    playbackState: VoicePlaybackState,
    showSenderName: Boolean,
    onSwipeReply: () -> Unit,
    onLongPress: () -> Unit,
    onToggleVoicePlay: () -> Unit,
    onCycleVoiceSpeed: () -> Unit,
    onOpenPhoto: () -> Unit,
    onOpenDocument: () -> Unit,
    onPauseTransfer: () -> Unit,
    onResumeTransfer: () -> Unit,
    myVoterCode: String = "YOU",
    onVotePoll: (Int) -> Unit = {},
) {
    val campusColors = LocalCampusColors.current
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val delivery = runCatching { DeliveryStatus.valueOf(message.deliveryStatus) }
        .getOrDefault(DeliveryStatus.QUEUED)
    val kind = runCatching { MessageKind.valueOf(message.kind) }
        .getOrDefault(MessageKind.TEXT)

    val bubbleShape = if (message.isOutgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }

    val bubbleBg = if (message.isOutgoing) campusColors.sentBubble else campusColors.receivedBubble
    val bubbleText = if (message.isOutgoing) campusColors.onSentBubble else campusColors.onReceivedBubble

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragOffset + dragAmount).coerceIn(0f, 110f)
                        dragOffset = next
                    },
                    onDragEnd = {
                        if (dragOffset > 64f) onSwipeReply()
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                )
            }
            .offset { IntOffset(dragOffset.roundToInt(), 0) },
        horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            border = if (!message.isOutgoing && !campusColors.isDark) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            } else null,
            modifier = Modifier
                .widthIn(min = 110.dp, max = 308.dp)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress,
                )
                .testTag("message_bubble_${message.id}"),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (showSenderName) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = campusColors.signalTeal,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (message.isForwarded && !message.isDeletedForEveryone) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Forward,
                            contentDescription = null,
                            tint = bubbleText.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.msg_forwarded_tag),
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = bubbleText.copy(alpha = 0.65f),
                        )
                    }
                }

                if (!message.replyToPreview.isNullOrBlank() && !message.isDeletedForEveryone) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = if (campusColors.isDark) 0.24f else 0.08f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(campusColors.signalTeal),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.replyToSender.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = campusColors.signalTeal,
                                )
                                Text(
                                    text = message.replyToPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bubbleText.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                when {
                    message.isDeletedForEveryone -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = bubbleText.copy(alpha = 0.55f),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.msg_deleted_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = bubbleText.copy(alpha = 0.65f),
                            )
                        }
                    }

                    kind == MessageKind.VOICE_NOTE -> {
                        VoiceNoteBubbleContent(
                            message = message,
                            playbackState = playbackState,
                            bubbleTextColor = bubbleText,
                            onTogglePlay = onToggleVoicePlay,
                            onCycleSpeed = onCycleVoiceSpeed,
                        )
                    }

                    kind == MessageKind.POLL -> {
                        val parsedPoll = remember(message.pollJson) { ChatRepository.parsePollJson(message.pollJson) }
                        if (parsedPoll != null) {
                            PollBubbleContent(
                                poll = parsedPoll,
                                myVoterCode = myVoterCode,
                                textColor = bubbleText,
                                onVote = onVotePoll,
                            )
                        } else {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = bubbleText,
                            )
                        }
                    }

                    kind == MessageKind.PHOTO -> {
                        PhotoBubbleContent(
                            message = message,
                            bubbleTextColor = bubbleText,
                            onOpenPhoto = onOpenPhoto,
                        )
                    }

                    (kind == MessageKind.PDF_NOTE || kind == MessageKind.DOCUMENT) &&
                        !message.attachmentFileName.isNullOrBlank() -> {
                        val transferState = runCatching {
                            FileTransferState.valueOf(message.attachmentTransferState)
                        }.getOrDefault(FileTransferState.COMPLETED)
                        val isPdf = kind == MessageKind.PDF_NOTE ||
                            PdfNotesManager.isPdfFile(message.attachmentFileName, message.attachmentMimeType)
                        val thumbFile = message.attachmentThumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                        val canOpen = !message.mediaLocalPath.isNullOrBlank() && File(message.mediaLocalPath).exists()

                        Surface(
                            onClick = { if (canOpen) onOpenDocument() },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = if (campusColors.isDark) 0.26f else 0.06f),
                            border = BorderStroke(
                                1.dp,
                                (if (isPdf) campusColors.coral else campusColors.indigoAccent).copy(alpha = 0.45f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 44.dp, height = 54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (thumbFile != null) Color.White else campusColors.coral.copy(alpha = 0.18f),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (thumbFile != null) {
                                            AsyncImage(
                                                model = thumbFile,
                                                contentDescription = message.attachmentFileName,
                                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                                contentDescription = null,
                                                tint = if (isPdf) campusColors.coral else campusColors.indigoAccent,
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.attachmentFileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = bubbleText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val pagesPart = if (isPdf && message.attachmentPageCount != null) {
                                            "${message.attachmentPageCount} pages • "
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "$pagesPart${message.attachmentSizeLabel.orEmpty()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = bubbleText.copy(alpha = 0.78f),
                                        )
                                        message.attachmentStatusLabel?.let { st ->
                                            Text(
                                                text = st,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (transferState == FileTransferState.FAILED) {
                                                    campusColors.coral
                                                } else {
                                                    campusColors.signalTeal
                                                },
                                                maxLines = 2,
                                            )
                                        }
                                    }

                                    when (transferState) {
                                        FileTransferState.TRANSFERRING -> {
                                            IconButton(onClick = onPauseTransfer, modifier = Modifier.size(36.dp)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Pause,
                                                    contentDescription = stringResource(R.string.transfer_pause),
                                                    tint = bubbleText,
                                                )
                                            }
                                        }
                                        FileTransferState.PAUSED, FileTransferState.WAITING_NEARBY -> {
                                            IconButton(onClick = onResumeTransfer, modifier = Modifier.size(36.dp)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = stringResource(R.string.transfer_resume),
                                                    tint = campusColors.signalTeal,
                                                )
                                            }
                                        }
                                        FileTransferState.FAILED -> {
                                            IconButton(onClick = onResumeTransfer, modifier = Modifier.size(36.dp)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = stringResource(R.string.transfer_retry),
                                                    tint = campusColors.coral,
                                                )
                                            }
                                        }
                                        else -> Unit
                                    }
                                }

                                if (transferState == FileTransferState.TRANSFERRING || transferState == FileTransferState.PAUSED) {
                                    LinearProgressIndicator(
                                        progress = { message.attachmentTransferProgress.coerceIn(0f, 1f) },
                                        color = if (transferState == FileTransferState.PAUSED) campusColors.gold else campusColors.signalTeal,
                                        trackColor = bubbleText.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                    )
                                }
                            }
                        }
                        if (message.body.isNotBlank() && message.body != message.attachmentFileName) {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = bubbleText,
                            )
                        }
                    }

                    kind == MessageKind.CONTACT_CARD -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Badge,
                                contentDescription = null,
                                tint = campusColors.signalTeal,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = bubbleText,
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = message.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = bubbleText,
                        )
                    }
                }

                // Timestamp, Edited tag, star & delivery ticks footer
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (message.isEdited && !message.isDeletedForEveryone) {
                        Text(
                            text = stringResource(R.string.msg_edited_tag),
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = bubbleText.copy(alpha = 0.68f),
                        )
                    }
                    if (message.isStarred && !message.isDeletedForEveryone) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = campusColors.gold,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = TimeFormatter.formatMessageTime(message.timestampMillis),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = bubbleText.copy(alpha = 0.72f),
                    )
                    if (message.isOutgoing && !message.isDeletedForEveryone) {
                        DeliveryStatusTicks(
                            status = delivery,
                            onSentBubble = true,
                        )
                    }
                }
            }
        }

        if (!message.isDeletedForEveryone) {
            message.reactionEmoji?.let { emoji ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .offset(y = (-6).dp)
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = emoji,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    draft: String,
    replyTarget: MessageEntity?,
    recordingState: VoiceRecordingState,
    onDraftChange: (String) -> Unit,
    onClearReply: () -> Unit,
    onOpenAttach: () -> Unit,
    onOpenCamera: () -> Unit,
    onStartVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    onSend: () -> Unit,
) {
    val campusColors = LocalCampusColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = replyTarget != null) {
                replyTarget?.let { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(campusColors.raisedSurface)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(campusColors.signalTeal),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.composer_replying_to, target.senderName),
                                style = MaterialTheme.typography.labelSmall,
                                color = campusColors.signalTeal,
                            )
                            Text(
                                text = target.attachmentFileName ?: target.body,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onClearReply) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    }
                }
            }

            if (recordingState.isRecording) {
                VoiceRecordingBar(
                    state = recordingState,
                    onCancel = onCancelVoiceRecord,
                    onSend = onSendVoiceRecord,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = onOpenAttach,
                        modifier = Modifier.testTag("chat_attach_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = stringResource(R.string.cd_attach),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        placeholder = { Text(stringResource(R.string.composer_placeholder)) },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        trailingIcon = {
                            if (draft.isBlank()) {
                                IconButton(
                                    onClick = onOpenCamera,
                                    modifier = Modifier.testTag("chat_camera_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = stringResource(R.string.cd_open_camera),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = campusColors.raisedSurface,
                            unfocusedContainerColor = campusColors.raisedSurface,
                            focusedBorderColor = campusColors.signalTeal,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                    )

                    if (draft.isNotBlank()) {
                        Surface(
                            onClick = onSend,
                            shape = CircleShape,
                            color = campusColors.signalTeal,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_send_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    tint = Color(0xFF04261F),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = onStartVoiceRecord,
                            shape = CircleShape,
                            color = campusColors.signalTeal,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_mic_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.cd_record_voice),
                                    tint = Color(0xFF04261F),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatWallpaperBackdrop(wallpaper: ChatWallpaper) {
    if (wallpaper == ChatWallpaper.MINIMAL) return
    val dotColor = LocalCampusColors.current.wallpaperDot
    Canvas(modifier = Modifier.fillMaxSize()) {
        val spacing = 36.dp.toPx()
        var y = spacing * 0.5f
        var row = 0
        while (y < size.height) {
            var x = spacing * 0.5f
            while (x < size.width) {
                drawCircle(
                    color = dotColor,
                    radius = if (wallpaper == ChatWallpaper.CONSTELLATION && (row % 3 == 0)) 2.2.dp.toPx() else 1.4.dp.toPx(),
                    center = Offset(x, y),
                )
                if (wallpaper == ChatWallpaper.CONSTELLATION && (row % 2 == 0) && x + spacing < size.width) {
                    drawLine(
                        color = dotColor.copy(alpha = 0.25f),
                        start = Offset(x, y),
                        end = Offset(x + spacing, y + spacing),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                x += spacing
            }
            y += spacing
            row++
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = tint,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = JetBrainsMonoFontFamily,
        )
    }
}
