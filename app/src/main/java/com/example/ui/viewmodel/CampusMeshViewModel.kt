package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.backup.BackupConversationSnapshot
import com.example.core.backup.BackupMessageSnapshot
import com.example.core.backup.BackupProfileSnapshot
import com.example.core.backup.BackupStudyNoteSnapshot
import com.example.core.backup.CampusBackupPayload
import com.example.core.backup.EncryptedBackupManager
import com.example.core.crypto.CryptoManager
import com.example.core.crypto.DeviceIdentityKeys
import com.example.core.crypto.GroupCrypto
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.DeliveryStatus
import com.example.data.db.FileTransferState
import com.example.data.db.MessageEntity
import com.example.data.db.MessageKind
import com.example.data.db.PresenceState
import com.example.data.db.SosAlertEntity
import com.example.data.db.StatusUpdateEntity
import com.example.data.db.StudyNoteEntity
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.prefs.UserProfilePrefs
import com.example.data.repository.ChatRepository
import com.example.media.PhotoAndQrHelper
import com.example.media.RecordedVoiceNote
import com.example.media.VoiceNoteManager
import com.example.mesh.ChannelPostPayload
import com.example.mesh.ConnectedPeer
import com.example.mesh.DmAction
import com.example.mesh.DmPayload
import com.example.mesh.EnvelopeType
import com.example.mesh.FileOfferPayload
import com.example.mesh.FileTransferEvent
import com.example.mesh.GroupAction
import com.example.mesh.GroupMessagePayload
import com.example.mesh.MeshConfig
import com.example.mesh.MeshConstants
import com.example.mesh.MeshEngine
import com.example.mesh.MeshEngineSnapshot
import com.example.mesh.PresencePayload
import com.example.mesh.RelayPolicy
import com.example.mesh.SosAlertPayload
import com.example.mesh.StatusUpdatePayload
import com.example.mesh.WireCodec
import com.example.notes.ImportedDocumentMeta
import com.example.notes.PdfNotesManager
import com.example.notes.PhotoPageDraft
import java.util.UUID
import com.example.mesh.android.HardwareHealthChecker
import com.example.mesh.android.HardwareHealthStatus
import com.example.mesh.android.MeshForegroundService
import com.example.notifications.ChatNotificationManager
import com.example.simulator.MeshSimulator
import com.example.simulator.SimulatorState
import com.example.simulator.VirtualNode
import com.example.ui.theme.ChatTextSize
import com.example.ui.theme.ChatWallpaper
import com.example.ui.theme.ThemeMode
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CampusMeshViewModel(
    private val container: AppContainer,
    private val cryptoManager: CryptoManager,
    private val userPrefsRepo: UserPreferencesRepository,
    private val chatRepository: ChatRepository,
    val meshSimulator: MeshSimulator,
    val meshEngine: MeshEngine,
    val voiceNoteManager: VoiceNoteManager,
) : ViewModel() {

    val userPrefs: StateFlow<UserProfilePrefs> = userPrefsRepo.userPrefsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserProfilePrefs(),
        )

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    private val _identityKeys = MutableStateFlow<DeviceIdentityKeys?>(null)
    val identityKeys: StateFlow<DeviceIdentityKeys?> = _identityKeys.asStateFlow()

    val conversations: StateFlow<List<ConversationEntity>> = chatRepository.conversations
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val pdfNotes: StateFlow<List<MessageEntity>> = chatRepository.pdfNotes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val starredMessages: StateFlow<List<MessageEntity>> = chatRepository.starredMessages
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val studyNotes: StateFlow<List<StudyNoteEntity>> = chatRepository.studyNotes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val statusUpdates: StateFlow<List<StatusUpdateEntity>> = chatRepository.statusUpdates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val sosAlerts: StateFlow<List<SosAlertEntity>> = chatRepository.sosAlerts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val simulatorState: StateFlow<SimulatorState> = meshSimulator.state
    val meshSnapshot: StateFlow<MeshEngineSnapshot> = meshEngine.snapshot

    private val _typingConversationIds = MutableStateFlow<Set<String>>(emptySet())
    val typingConversationIds: StateFlow<Set<String>> = _typingConversationIds.asStateFlow()

    private val _pendingOpenConversationId = MutableStateFlow<String?>(null)
    val pendingOpenConversationId: StateFlow<String?> = _pendingOpenConversationId.asStateFlow()

    private val _receivedBackupFilePath = MutableStateFlow<String?>(null)
    val receivedBackupFilePath: StateFlow<String?> = _receivedBackupFilePath.asStateFlow()

    private val _receivedBackupSenderName = MutableStateFlow<String?>(null)
    val receivedBackupSenderName: StateFlow<String?> = _receivedBackupSenderName.asStateFlow()

    private var activeConversationId: String? = null
    private var lastTypingSentMillis: Long = 0L
    private val typingClearJobs = ConcurrentHashMap<String, Job>()

    private val _hardwareHealth = MutableStateFlow(
        HardwareHealthStatus(
            playServicesOk = true,
            bluetoothPresent = true,
            bluetoothEnabled = false,
            wifiEnabled = true,
            nearbyPermissionsGranted = false,
            isCharging = false,
        ),
    )
    val hardwareHealth: StateFlow<HardwareHealthStatus> = _hardwareHealth.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = userPrefsRepo.userPrefsFlow.first()
            _prefsLoaded.value = true
            val keys = cryptoManager.ensureIdentityKeys()
            _identityKeys.value = keys
            if (prefs.demoModeEnabled) {
                chatRepository.ensureDemoSeeded()
                chatRepository.ensureSampleStudyNotes(container.appContext)
                chatRepository.ensureDemoPhase5Data()
            }
            chatRepository.pruneExpiredContent()
        }

        // Periodically prune expired disappearing messages and 24-hour status updates
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                chatRepository.pruneExpiredContent()
            }
        }

        // Keep MeshEngine subscribed to our encrypted groups and verified channel creators
        viewModelScope.launch {
            chatRepository.conversations.collect { list ->
                val groupIds = list
                    .filter { it.type == ConversationType.GROUP.name && !it.isBlocked }
                    .map { it.id }
                    .toSet()
                val channelCreators = list
                    .filter { it.type == ConversationType.CHANNEL.name && it.channelCreatorPubKey.isNotBlank() }
                    .associate { it.id to it.channelCreatorPubKey }
                meshEngine.syncSubscriptions(groupIds, channelCreators)
            }
        }

        // Sync DataStore mesh preferences into MeshEngine config & cached hello metadata
        viewModelScope.launch {
            userPrefsRepo.userPrefsFlow.collect { prefs ->
                container.cachedDisplayName = prefs.displayName.ifBlank { "Student" }
                container.cachedFriendCode = prefs.friendCode
                meshEngine.updateConfig(
                    MeshConfig(
                        relayPolicy = prefs.relayPolicy,
                        relayStorageCapBytes = prefs.relayStorageCapMb.toLong() * 1024L * 1024L,
                        maxActiveLinks = prefs.maxActiveLinks,
                    ),
                )
            }
        }

        // Sync live connected peers' presence and X25519 public keys into existing conversations
        viewModelScope.launch {
            meshEngine.snapshot.collect { snap ->
                snap.connectedPeers.forEach { peer ->
                    val existing = chatRepository.findConversationByPeerPubKey(peer.publicKeyBase64)
                    if (existing != null) {
                        if (peer.encryptionPublicKeyBase64.isNotBlank() &&
                            existing.peerEncPubKeyBase64 != peer.encryptionPublicKeyBase64
                        ) {
                            chatRepository.updatePeerKeys(
                                existing.id,
                                peer.publicKeyBase64,
                                peer.encryptionPublicKeyBase64,
                            )
                        }
                        chatRepository.updatePresence(
                            conversationId = existing.id,
                            presence = PresenceState.NEARBY_DIRECT,
                            hopCount = 1,
                            lastSeenLabel = "nearby now",
                        )
                    }
                }
            }
        }

        // Update Room messages when MeshEngine pushes an Outbox envelope into the real mesh (1 tick)
        viewModelScope.launch {
            meshEngine.sentIntoMeshEvents.collect { item ->
                if (item.conversationId.isNotBlank() && item.messageId.isNotBlank()) {
                    chatRepository.updateMessageDelivery(
                        conversationId = item.conversationId,
                        messageId = item.messageId,
                        status = DeliveryStatus.SENT_MESH,
                        hopPath = "Sent into mesh (BLE)",
                        hopCount = 1,
                    )
                }
            }
        }

        // Update Room messages when a signed RECEIPT floods back from the real recipient (2 ticks / read)
        viewModelScope.launch {
            meshEngine.deliveryReceipts.collect { receipt ->
                val cid = receipt.conversationId
                val mid = receipt.messageId
                if (!cid.isNullOrBlank() && !mid.isNullOrBlank()) {
                    val status = if (receipt.status == "READ") DeliveryStatus.READ else DeliveryStatus.DELIVERED
                    chatRepository.updateMessageDelivery(
                        conversationId = cid,
                        messageId = mid,
                        status = status,
                        hopPath = if (status == DeliveryStatus.READ) {
                            "Read • verified signed receipt"
                        } else {
                            "Delivered • verified signed receipt"
                        },
                        hopCount = 1,
                    )
                }
            }
        }

        // Handle real incoming E2EE DM, PRESENCE, GROUP, CHANNEL, STATUS & SOS envelopes
        viewModelScope.launch {
            meshEngine.deliveredToMe.collect { env ->
                when (env.type) {
                    EnvelopeType.DM -> handleIncomingDmEnvelope(env)
                    EnvelopeType.PRESENCE -> handleIncomingPresenceEnvelope(env)
                    EnvelopeType.GROUP -> handleIncomingGroupEnvelope(env)
                    EnvelopeType.CHANNEL -> handleIncomingChannelEnvelope(env)
                    EnvelopeType.STATUS -> handleIncomingStatusEnvelope(env)
                    EnvelopeType.SOS -> handleIncomingSosEnvelope(env)
                    else -> Unit
                }
            }
        }

        // Phase 4: Handle live Nearby FILE & multi-hop chunked relay transfer progress
        viewModelScope.launch {
            meshEngine.fileTransferEvents.collect { event ->
                handleFileTransferEvent(event)
            }
        }
    }

    private suspend fun handleFileTransferEvent(event: FileTransferEvent) {
        if (!event.isIncoming) {
            val existingMsg = chatRepository.findMessageByAttachmentFileId(event.fileId) ?: return
            val state = when {
                event.paused -> FileTransferState.PAUSED
                event.failed -> FileTransferState.FAILED
                event.progress >= 0.999f -> FileTransferState.COMPLETED
                else -> FileTransferState.TRANSFERRING
            }
            chatRepository.updateDocumentTransfer(
                messageId = existingMsg.id,
                progress = event.progress,
                state = state,
                statusLabel = event.statusText,
            )
            if (state == FileTransferState.COMPLETED) {
                chatRepository.updateMessageDelivery(
                    conversationId = existingMsg.conversationId,
                    messageId = existingMsg.id,
                    status = DeliveryStatus.DELIVERED,
                    hopPath = if (event.isDirectNearby) "Direct Wi-Fi transfer • verified" else "Relayed via mesh chunks",
                    hopCount = event.hopCount,
                )
            }
            return
        }

        // Incoming document (chunked mesh relay or direct Wi-Fi Direct FILE payload)
        if (EncryptedBackupManager.isBackupFileName(event.fileName, event.mimeType)) {
            val backupBytes = when {
                event.completedBytes != null -> event.completedBytes
                event.completedFilePath != null -> withContext(Dispatchers.IO) {
                    runCatching { File(event.completedFilePath).readBytes() }.getOrNull()
                }
                else -> null
            }
            if (backupBytes != null) {
                val saved = EncryptedBackupManager.saveTempBackupForNearby(
                    context = container.appContext,
                    fileName = "incoming_${System.currentTimeMillis()}${EncryptedBackupManager.FILE_EXTENSION}",
                    bytes = backupBytes,
                )
                _receivedBackupFilePath.value = saved.absolutePath
                _receivedBackupSenderName.value = event.senderName.ifBlank { "Nearby Phone" }
                ChatNotificationManager.showIncomingMessageNotification(
                    context = container.appContext,
                    conversationId = "backup_restore",
                    senderName = "Encrypted Backup Received",
                    messageText = "Open Settings → Backup & Restore to unlock with your passphrase.",
                )
            }
            return
        }

        val existingConvo = chatRepository.findConversationByPeerPubKey(event.senderPubKey)
        if (existingConvo?.isBlocked == true) return

        val (convoId, _) = chatRepository.addOrOpenContactByFriendCode(
            friendCode = event.friendCode.ifBlank { "MESH-${event.senderPubKey.take(4).uppercase()}" },
            displayName = event.senderName.ifBlank { "Nearby Student" },
            peerPubKeyBase64 = event.senderPubKey,
            peerEncPubKeyBase64 = event.senderEncPubKey,
            presence = if (event.hopCount == 1) PresenceState.NEARBY_DIRECT else PresenceState.IN_MESH,
            hopCount = event.hopCount,
            asMessageRequestIfNew = true,
        )

        var savedMeta: ImportedDocumentMeta? = null
        if (event.completedBytes != null) {
            savedMeta = PdfNotesManager.saveIncomingBytesAsDocument(
                context = container.appContext,
                fileId = event.fileId,
                rawFileName = event.fileName,
                mimeType = event.mimeType,
                subjectFolder = event.subjectFolder,
                bytes = event.completedBytes,
            )
        } else if (event.completedFilePath != null) {
            val rawFile = File(event.completedFilePath)
            savedMeta = PdfNotesManager.inspectSavedFile(
                context = container.appContext,
                noteId = event.fileId,
                file = rawFile,
                displayFileName = PdfNotesManager.sanitizeFileName(event.fileName),
                mimeType = event.mimeType,
                subjectFolder = event.subjectFolder,
            )
        }

        val transferState = when {
            event.paused -> FileTransferState.PAUSED
            event.failed -> FileTransferState.FAILED
            savedMeta != null || event.progress >= 0.999f -> FileTransferState.COMPLETED
            else -> FileTransferState.TRANSFERRING
        }

        val hopText = when {
            event.isDirectNearby -> "Direct Wi-Fi P2P • 1 hop"
            event.hopCount == 1 -> "Chunked mesh • 1 hop"
            else -> "Chunked mesh • ${event.hopCount} hops"
        }

        val savedMsg = chatRepository.receiveIncomingDocument(
            conversationId = convoId,
            senderName = event.senderName.ifBlank { "Nearby Student" },
            fileId = event.fileId,
            fileName = savedMeta?.fileName ?: event.fileName,
            mimeType = savedMeta?.mimeType ?: event.mimeType,
            subjectFolder = event.subjectFolder,
            sizeBytes = savedMeta?.sizeBytes ?: event.sizeBytes,
            pageCount = savedMeta?.pageCount ?: event.pageCount,
            hopPath = hopText,
            hopCount = event.hopCount,
            state = transferState,
            progress = if (savedMeta != null) 1f else event.progress,
            statusLabel = event.statusText,
            localPath = savedMeta?.localPath,
            thumbnailPath = savedMeta?.thumbnailPath,
            incrementUnread = (activeConversationId != convoId && savedMeta != null),
            explicitMessageId = event.messageId.takeIf { it.isNotBlank() },
        )

        if (savedMeta != null) {
            chatRepository.upsertStudyNote(
                StudyNoteEntity(
                    id = savedMeta.id,
                    title = savedMeta.title,
                    fileName = savedMeta.fileName,
                    subjectFolder = savedMeta.subjectFolder,
                    mimeType = savedMeta.mimeType,
                    localPath = savedMeta.localPath,
                    thumbnailPath = savedMeta.thumbnailPath,
                    pageCount = savedMeta.pageCount,
                    sizeBytes = savedMeta.sizeBytes,
                    sha256Hex = savedMeta.sha256Hex,
                    senderName = event.senderName.ifBlank { "Nearby Student" },
                    conversationId = convoId,
                    messageId = savedMsg.id,
                    createdAtMillis = System.currentTimeMillis(),
                    isDemo = false,
                ),
            )
            if (activeConversationId != convoId) {
                val convo = chatRepository.getConversation(convoId)
                if (convo != null && !convo.isMuted) {
                    ChatNotificationManager.showIncomingMessageNotification(
                        context = container.appContext,
                        conversationId = convoId,
                        senderName = convo.title,
                        messageText = "Sent file: ${savedMeta.fileName} (${PdfNotesManager.formatFileSize(savedMeta.sizeBytes)})",
                    )
                }
            }
        }
    }

    private suspend fun handleIncomingDmEnvelope(env: com.example.mesh.MeshEnvelope) {
        val dm = meshEngine.decodeIncomingDmPayload(env) ?: return
        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        val presence = if (hops == 1) PresenceState.NEARBY_DIRECT else PresenceState.IN_MESH

        val existing = chatRepository.findConversationByPeerPubKey(env.senderPubKey)
        if (existing?.isBlocked == true) return

        val (convoId, _) = chatRepository.addOrOpenContactByFriendCode(
            friendCode = dm.friendCode.ifBlank { "MESH-${env.senderPubKey.take(4).uppercase()}" },
            displayName = dm.senderName.ifBlank { "Nearby Student" },
            peerPubKeyBase64 = env.senderPubKey,
            peerEncPubKeyBase64 = dm.senderEncPubKey,
            presence = presence,
            hopCount = hops,
            asMessageRequestIfNew = true,
        )

        when (dm.action) {
            DmAction.REACTION -> {
                val targetId = dm.targetMessageId ?: return
                chatRepository.setReaction(targetId, dm.reactionEmoji)
                return
            }

            DmAction.EDIT -> {
                val targetId = dm.targetMessageId ?: return
                if (dm.text.isNotBlank()) {
                    chatRepository.editMessage(targetId, dm.text)
                }
                return
            }

            DmAction.DELETE_FOR_EVERYONE -> {
                val targetId = dm.targetMessageId ?: return
                chatRepository.markDeletedForEveryone(targetId)
                return
            }
        }

        // Standard MESSAGE (TEXT, VOICE_NOTE, PHOTO, CONTACT_CARD)
        val kind = runCatching { MessageKind.valueOf(dm.kind) }.getOrDefault(MessageKind.TEXT)
        val mediaLocalPath = when {
            kind == MessageKind.VOICE_NOTE && !dm.mediaBase64.isNullOrBlank() ->
                PhotoAndQrHelper.saveIncomingMediaBase64(container.appContext, dm.mediaBase64, "voice", "m4a")
            kind == MessageKind.PHOTO && !dm.mediaBase64.isNullOrBlank() ->
                PhotoAndQrHelper.saveIncomingMediaBase64(container.appContext, dm.mediaBase64, "media", "jpg")
            else -> null
        }

        val isActive = activeConversationId == convoId
        val senderDisplay = dm.senderName.ifBlank { "Nearby Student" }
        val hopPathLabel = if (hops == 1) {
            "$senderDisplay → You (Direct E2EE)"
        } else {
            "$senderDisplay → $hops hops → You (E2EE)"
        }

        chatRepository.receiveIncomingMessage(
            conversationId = convoId,
            senderName = senderDisplay,
            body = dm.text,
            kind = kind,
            hopPath = hopPathLabel,
            hopCount = hops,
            incrementUnread = !isActive,
            explicitMessageId = dm.messageId.takeIf { it.isNotBlank() },
            envelopeId = env.id,
            replyToSender = dm.replyToSender,
            replyToPreview = dm.replyToPreview,
            isForwarded = dm.isForwarded,
            mediaLocalPath = mediaLocalPath,
            mediaDurationMs = dm.mediaDurationMs,
            isViewOnce = dm.isViewOnce,
        )
        clearTypingIndicator(convoId)

        if (isActive && userPrefs.value.sendReadReceipts) {
            meshEngine.sendReadReceipt(env.id, env.senderPubKey)
        } else if (!isActive) {
            val convo = chatRepository.getConversation(convoId)
            if (convo?.isMuted != true) {
                val notifBody = when (kind) {
                    MessageKind.VOICE_NOTE -> "Voice note (${ChatRepository.formatShortDuration(dm.mediaDurationMs)})"
                    MessageKind.PHOTO -> if (dm.isViewOnce) "Photo (View once)" else dm.text.ifBlank { "Photo" }
                    else -> dm.text
                }
                ChatNotificationManager.showIncomingMessageNotification(
                    context = container.appContext,
                    conversationId = convoId,
                    senderName = senderDisplay,
                    messageText = notifBody,
                )
            }
        }
    }

    private suspend fun handleIncomingPresenceEnvelope(env: com.example.mesh.MeshEnvelope) {
        val payload = runCatching {
            WireCodec.json.decodeFromString<PresencePayload>(env.payload)
        }.getOrNull() ?: return
        val existing = chatRepository.findConversationByPeerPubKey(env.senderPubKey) ?: return
        if (existing.isBlocked) return

        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        chatRepository.updatePresence(
            conversationId = existing.id,
            presence = if (hops == 1) PresenceState.NEARBY_DIRECT else PresenceState.IN_MESH,
            hopCount = hops,
            lastSeenLabel = if (hops == 1) "nearby now" else "via $hops hops",
        )
        if (payload.senderEncPubKey.isNotBlank() && existing.peerEncPubKeyBase64 != payload.senderEncPubKey) {
            chatRepository.updatePeerKeys(existing.id, env.senderPubKey, payload.senderEncPubKey)
        }
        if (payload.isTyping) {
            markPeerTyping(existing.id)
        } else {
            clearTypingIndicator(existing.id)
        }
    }

    private suspend fun handleIncomingGroupEnvelope(env: com.example.mesh.MeshEnvelope) {
        val group = chatRepository.getConversation(env.recipientId) ?: return
        if (group.type != ConversationType.GROUP.name || group.isBlocked) return
        val payload = meshEngine.decodeIncomingGroupPayload(env, group.groupKeyBase64) ?: return
        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        val senderDisplay = payload.senderName.ifBlank { "Member" }
        val hopLabel = if (hops == 1) "$senderDisplay → Group (AES-GCM Direct)" else "$senderDisplay → $hops hops → Group (AES-GCM)"

        when (payload.action) {
            GroupAction.POLL_VOTE -> {
                val targetId = payload.pollTargetMessageId ?: return
                chatRepository.applyPollVote(
                    messageId = targetId,
                    optionIndex = payload.pollOptionIndex,
                    voterCode = payload.friendCode.ifBlank { env.senderPubKey.take(8) },
                )
            }
            GroupAction.POLL_CREATE -> {
                val question = payload.pollQuestion?.takeIf { it.isNotBlank() } ?: return
                if (payload.pollOptions.size < 2) return
                val pollJson = ChatRepository.buildPollJson(
                    question = question,
                    options = payload.pollOptions,
                    allowMultiple = payload.pollAllowMultiple,
                )
                chatRepository.receiveIncomingMessage(
                    conversationId = group.id,
                    senderName = senderDisplay,
                    body = question,
                    kind = MessageKind.POLL,
                    hopPath = hopLabel,
                    hopCount = hops,
                    incrementUnread = activeConversationId != group.id,
                    explicitMessageId = payload.messageId.takeIf { it.isNotBlank() },
                    envelopeId = env.id,
                    pollJson = pollJson,
                )
                if (activeConversationId != group.id && !group.isMuted) {
                    ChatNotificationManager.showIncomingMessageNotification(
                        context = container.appContext,
                        conversationId = group.id,
                        senderName = "${group.title} • $senderDisplay",
                        messageText = "Poll: $question",
                    )
                }
            }
            GroupAction.MEMBER_JOIN -> {
                if (!payload.targetMemberCode.isNullOrBlank()) {
                    chatRepository.addGroupMember(group.id, senderDisplay, payload.targetMemberCode)
                }
            }
            else -> {
                if (payload.text.isBlank()) return
                chatRepository.receiveIncomingMessage(
                    conversationId = group.id,
                    senderName = senderDisplay,
                    body = payload.text,
                    kind = MessageKind.TEXT,
                    hopPath = hopLabel,
                    hopCount = hops,
                    incrementUnread = activeConversationId != group.id,
                    explicitMessageId = payload.messageId.takeIf { it.isNotBlank() },
                    envelopeId = env.id,
                    replyToSender = payload.replyToSender,
                    replyToPreview = payload.replyToPreview,
                )
                if (activeConversationId != group.id && !group.isMuted) {
                    ChatNotificationManager.showIncomingMessageNotification(
                        context = container.appContext,
                        conversationId = group.id,
                        senderName = "${group.title} • $senderDisplay",
                        messageText = payload.text,
                    )
                }
            }
        }
    }

    private suspend fun handleIncomingChannelEnvelope(env: com.example.mesh.MeshEnvelope) {
        val payload = runCatching {
            WireCodec.json.decodeFromString<ChannelPostPayload>(env.payload)
        }.getOrNull() ?: return
        val existing = chatRepository.getConversation(payload.channelId)
        if (existing != null) {
            if (existing.channelCreatorPubKey.isNotBlank() && existing.channelCreatorPubKey != env.senderPubKey) {
                return // Reject spoofed post from unauthorized sender
            }
            if (!existing.isFollowingChannel || existing.isBlocked) return
        }
        val channel = existing ?: chatRepository.upsertDiscoveredChannel(
            channelId = payload.channelId,
            title = payload.channelName,
            description = payload.channelDescription,
            creatorPubKey = env.senderPubKey,
            creatorName = payload.senderName,
        )
        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        chatRepository.receiveIncomingMessage(
            conversationId = channel.id,
            senderName = payload.senderName.ifBlank { channel.title },
            body = payload.text,
            kind = MessageKind.TEXT,
            hopPath = "Verified Channel • $hops hop(s)",
            hopCount = hops,
            incrementUnread = activeConversationId != channel.id,
            explicitMessageId = payload.postId.takeIf { it.isNotBlank() },
            envelopeId = env.id,
        )
        if (activeConversationId != channel.id && !channel.isMuted) {
            ChatNotificationManager.showIncomingMessageNotification(
                context = container.appContext,
                conversationId = channel.id,
                senderName = "${channel.title} (Verified)",
                messageText = payload.text,
            )
        }
    }

    private suspend fun handleIncomingStatusEnvelope(env: com.example.mesh.MeshEnvelope) {
        val payload = runCatching {
            WireCodec.json.decodeFromString<StatusUpdatePayload>(env.payload)
        }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        if (payload.expiresAtMillis <= now) return
        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        val mediaPath = if (!payload.mediaBase64.isNullOrBlank()) {
            PhotoAndQrHelper.saveIncomingMediaBase64(container.appContext, payload.mediaBase64, "status", "jpg")
        } else {
            null
        }
        chatRepository.upsertStatusUpdate(
            StatusUpdateEntity(
                id = payload.statusId.ifBlank { env.id },
                senderName = payload.senderName.ifBlank { "Student" },
                friendCode = payload.friendCode,
                senderPubKey = env.senderPubKey,
                text = payload.text,
                bgColorIndex = payload.bgColorIndex,
                mediaLocalPath = mediaPath,
                isMine = false,
                isViewed = false,
                hopCount = hops,
                createdAtMillis = payload.createdAtMillis,
                expiresAtMillis = payload.expiresAtMillis,
                isDemo = false,
            ),
        )
    }

    private suspend fun handleIncomingSosEnvelope(env: com.example.mesh.MeshEnvelope) {
        val payload = runCatching {
            WireCodec.json.decodeFromString<SosAlertPayload>(env.payload)
        }.getOrNull() ?: return
        val hops = (MeshConstants.DEFAULT_TTL - env.ttl + 1).coerceAtLeast(1)
        val alert = SosAlertEntity(
            id = payload.alertId.ifBlank { env.id },
            category = payload.category,
            message = payload.message,
            manualLocation = payload.manualLocation,
            senderName = payload.senderName.ifBlank { "Nearby Student" },
            friendCode = payload.friendCode,
            senderPubKey = env.senderPubKey,
            hopCount = hops,
            isMine = false,
            isAcknowledged = false,
            createdAtMillis = payload.createdAtMillis,
            isDemo = false,
        )
        chatRepository.upsertSosAlert(alert)
        val locPart = if (alert.manualLocation.isNotBlank()) " • ${alert.manualLocation}" else ""
        ChatNotificationManager.showIncomingMessageNotification(
            context = container.appContext,
            conversationId = "sos_updates",
            senderName = "CAMPUS SOS (${alert.category}) — ${alert.senderName}",
            messageText = "${alert.message}$locPart",
        )
    }

    private fun markPeerTyping(conversationId: String) {
        _typingConversationIds.update { it + conversationId }
        typingClearJobs[conversationId]?.cancel()
        typingClearJobs[conversationId] = viewModelScope.launch {
            delay(4_500L)
            _typingConversationIds.update { it - conversationId }
        }
    }

    private fun clearTypingIndicator(conversationId: String) {
        typingClearJobs.remove(conversationId)?.cancel()
        _typingConversationIds.update { it - conversationId }
    }

    fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
        if (!conversationId.isNullOrBlank()) {
            ChatNotificationManager.cancelForConversation(container.appContext, conversationId)
            viewModelScope.launch {
                val convo = chatRepository.getConversation(conversationId)
                chatRepository.markConversationRead(conversationId)
                if (userPrefs.value.sendReadReceipts && convo != null && !convo.isDemo && convo.peerPubKeyBase64.isNotBlank()) {
                    val envIds = chatRepository.recentIncomingEnvelopeIds(conversationId)
                    envIds.take(3).forEach { envId ->
                        meshEngine.sendReadReceipt(envId, convo.peerPubKeyBase64)
                    }
                }
            }
        }
    }

    fun requestOpenConversation(conversationId: String) {
        _pendingOpenConversationId.value = conversationId
    }

    fun consumePendingOpenConversation() {
        _pendingOpenConversationId.value = null
    }

    fun onUserTypingChanged(conversation: ConversationEntity?, isTyping: Boolean) {
        if (conversation == null || conversation.isDemo) return
        val now = System.currentTimeMillis()
        if (isTyping && now - lastTypingSentMillis < 2_500L) return
        lastTypingSentMillis = now
        val targetPubKey = conversation.peerPubKeyBase64
        if (targetPubKey.isBlank()) return
        viewModelScope.launch {
            meshEngine.sendTypingIndicator(targetPubKey, isTyping)
        }
    }

    fun refreshHardwareHealth(context: Context) {
        val status = HardwareHealthChecker.inspect(context)
        _hardwareHealth.value = status
        val prefs = userPrefs.value
        if (prefs.onboardingCompleted && prefs.liveMeshEnabled && status.allReadyForLiveMesh && !meshEngine.snapshot.value.isRunning) {
            MeshForegroundService.startSafely(context)
        }
    }

    fun setLiveMeshEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            userPrefsRepo.setLiveMeshEnabled(enabled)
            if (enabled) {
                refreshHardwareHealth(context)
                MeshForegroundService.startSafely(context)
            } else {
                meshEngine.stop()
                MeshForegroundService.stopSafely(context)
            }
        }
    }

    fun setRelayPolicy(policy: RelayPolicy) {
        viewModelScope.launch { userPrefsRepo.setRelayPolicy(policy) }
    }

    fun setRelayStorageCapMb(capMb: Int) {
        viewModelScope.launch { userPrefsRepo.setRelayStorageCapMb(capMb) }
    }

    fun setMaxActiveLinks(links: Int) {
        viewModelScope.launch { userPrefsRepo.setMaxActiveLinks(links) }
    }

    fun setResumeOnBoot(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepo.setResumeOnBoot(enabled) }
    }

    fun setSendReadReceipts(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepo.setSendReadReceipts(enabled) }
    }

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        chatRepository.observeConversation(conversationId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        chatRepository.observeMessages(conversationId)

    fun previewFriendCode(displayName: String): String {
        val keys = _identityKeys.value ?: return "MESH-4K2M"
        return cryptoManager.deriveFriendCode(displayName, keys.ed25519PublicBytes)
    }

    fun buildMyQrUri(): String {
        val keys = _identityKeys.value ?: return ""
        val prefs = userPrefs.value
        val code = prefs.friendCode.ifBlank {
            cryptoManager.deriveFriendCode(prefs.displayName, keys.ed25519PublicBytes)
        }
        return cryptoManager.buildProfileQrUri(
            displayName = prefs.displayName.ifBlank { "Student" },
            friendCode = code,
            keys = keys,
        )
    }

    fun computeSafetyBlocks(peerPubKeyBase64: String): List<String> {
        val myPub = _identityKeys.value?.ed25519PublicBase64 ?: "LOCAL_KEY_PENDING"
        return cryptoManager.computeSafetyNumberBlocks(myPub, peerPubKeyBase64)
    }

    suspend fun copyPhotoToInternalStorage(context: Context, uri: Uri): String? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val dest = File(context.filesDir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                dest.absolutePath
            }.getOrNull()
        }
    }

    fun saveProfile(
        displayName: String,
        aboutText: String,
        avatarColorIndex: Int,
        photoPath: String?,
        onSaved: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val keys = cryptoManager.ensureIdentityKeys()
            _identityKeys.value = keys
            val friendCode = cryptoManager.deriveFriendCode(displayName, keys.ed25519PublicBytes)
            userPrefsRepo.saveProfile(
                displayName = displayName,
                aboutText = aboutText,
                avatarColorIndex = avatarColorIndex,
                photoPath = photoPath,
                friendCode = friendCode,
            )
            onSaved()
        }
    }

    fun markSafetyAccepted() {
        viewModelScope.launch { userPrefsRepo.markSafetyAccepted() }
    }

    fun completeSetup(context: Context) {
        viewModelScope.launch {
            userPrefsRepo.markOnboardingCompleted()
            if (userPrefs.value.demoModeEnabled) {
                chatRepository.ensureDemoSeeded()
            }
            refreshHardwareHealth(context)
            if (userPrefs.value.liveMeshEnabled) {
                MeshForegroundService.startSafely(context)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { userPrefsRepo.setThemeMode(mode) }
    }

    fun setChatTextSize(size: ChatTextSize) {
        viewModelScope.launch { userPrefsRepo.setChatTextSize(size) }
    }

    fun setChatWallpaper(wallpaper: ChatWallpaper) {
        viewModelScope.launch { userPrefsRepo.setChatWallpaper(wallpaper) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { userPrefsRepo.setReduceMotion(enabled) }
    }

    fun leaveDemoMode() {
        viewModelScope.launch {
            userPrefsRepo.setDemoModeEnabled(false)
            chatRepository.leaveDemoMode()
        }
    }

    fun restoreDemoData() {
        viewModelScope.launch {
            userPrefsRepo.setDemoModeEnabled(true)
            chatRepository.restoreDemoData()
            chatRepository.ensureSampleStudyNotes(container.appContext)
            chatRepository.ensureDemoPhase5Data()
        }
    }

    fun deleteEverything(context: Context, onComplete: () -> Unit) {
        viewModelScope.launch {
            voiceNoteManager.stopPlayback()
            voiceNoteManager.cancelRecording()
            meshEngine.stop()
            MeshForegroundService.stopSafely(context)
            container.dedupeStore.clear()
            container.relayStore.clear()
            container.outboxStore.clear()
            container.blockedKeysStore.clear()
            chatRepository.wipeAll()
            cryptoManager.wipeAllKeys()
            userPrefs.value.photoPath?.let { path ->
                runCatching { File(path).delete() }
            }
            runCatching { File(context.filesDir, "media").deleteRecursively() }
            runCatching { File(context.filesDir, "voice").deleteRecursively() }
            userPrefsRepo.clearAll()
            val freshKeys = cryptoManager.ensureIdentityKeys()
            _identityKeys.value = freshKeys
            onComplete()
        }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch { chatRepository.markConversationRead(conversationId) }
    }

    fun setPinned(conversationId: String, pinned: Boolean) {
        viewModelScope.launch { chatRepository.setPinned(conversationId, pinned) }
    }

    fun setMuted(conversationId: String, muted: Boolean) {
        viewModelScope.launch { chatRepository.setMuted(conversationId, muted) }
    }

    fun setArchived(conversationId: String, archived: Boolean) {
        viewModelScope.launch { chatRepository.setArchived(conversationId, archived) }
    }

    fun setVerified(conversationId: String, verified: Boolean) {
        viewModelScope.launch { chatRepository.setVerified(conversationId, verified) }
    }

    fun acceptMessageRequest(conversationId: String) {
        viewModelScope.launch { chatRepository.acceptMessageRequest(conversationId) }
    }

    fun blockConversation(conversation: ConversationEntity, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            chatRepository.blockConversation(conversation.id)
            if (conversation.peerPubKeyBase64.isNotBlank()) {
                meshEngine.blockPeerKey(conversation.peerPubKeyBase64)
            }
            onDone()
        }
    }

    fun saveDraft(conversationId: String, draft: String) {
        viewModelScope.launch { chatRepository.saveDraft(conversationId, draft) }
    }

    fun sendMessage(
        conversationId: String,
        conversation: ConversationEntity?,
        body: String,
        kind: MessageKind = MessageKind.TEXT,
        replyToSender: String? = null,
        replyToPreview: String? = null,
        isForwarded: Boolean = false,
    ) {
        if (body.isBlank()) return
        if (conversation?.type == ConversationType.CHANNEL.name && !conversation.isChannelOwner) return
        viewModelScope.launch {
            val saved = chatRepository.sendMessage(
                conversationId = conversationId,
                body = body,
                kind = kind,
                replyToSender = replyToSender,
                replyToPreview = replyToPreview,
                isForwarded = isForwarded,
            )

            when (conversation?.type) {
                ConversationType.GROUP.name -> dispatchGroupMessageAndMaybeSimulate(conversation, saved)
                ConversationType.CHANNEL.name -> dispatchChannelPostAndMaybeSimulate(conversation, saved)
                else -> dispatchDmAndMaybeSimulate(
                    conversationId = conversationId,
                    conversation = conversation,
                    savedMessage = saved,
                    mediaBase64 = null,
                    mediaMime = null,
                    waveLabel = if (kind == MessageKind.CONTACT_CARD) "CARD" else "MSG",
                )
            }
        }
    }

    private suspend fun dispatchGroupMessageAndMaybeSimulate(
        conversation: ConversationEntity,
        savedMessage: MessageEntity,
    ) {
        val prefs = userPrefs.value
        val key = conversation.groupKeyBase64.ifBlank { GroupCrypto.generateGroupKeyBase64() }
        meshEngine.enqueueEncryptedGroupMessage(
            groupId = conversation.id,
            groupKeyBase64 = key,
            payload = GroupMessagePayload(
                action = GroupAction.MESSAGE,
                groupId = conversation.id,
                groupName = conversation.title,
                messageId = savedMessage.id,
                senderName = prefs.displayName.ifBlank { "Student" },
                friendCode = prefs.friendCode,
                text = savedMessage.body,
                replyToSender = savedMessage.replyToSender,
                replyToPreview = savedMessage.replyToPreview,
            ),
            conversationId = conversation.id,
            messageId = savedMessage.id,
        )
        if (meshEngine.snapshot.value.directNearbyCount == 0 &&
            (conversation.isDemo || meshSimulator.state.value.isRunning)
        ) {
            meshSimulator.triggerPacketWave(label = "GRP")
            delay(420L)
            chatRepository.updateMessageDelivery(
                conversationId = conversation.id,
                messageId = savedMessage.id,
                status = DeliveryStatus.SENT_MESH,
                hopPath = "Encrypted AES-GCM • Relaying to group…",
                hopCount = 1,
            )
            delay(720L)
            chatRepository.updateMessageDelivery(
                conversationId = conversation.id,
                messageId = savedMessage.id,
                status = DeliveryStatus.DELIVERED,
                hopPath = "Delivered to group via 2 hops (AES-GCM)",
                hopCount = 2,
            )
        }
    }

    private suspend fun dispatchChannelPostAndMaybeSimulate(
        conversation: ConversationEntity,
        savedMessage: MessageEntity,
    ) {
        val prefs = userPrefs.value
        meshEngine.enqueueChannelPost(
            channelId = conversation.id,
            payload = ChannelPostPayload(
                channelId = conversation.id,
                channelName = conversation.title,
                channelDescription = conversation.subtitle,
                postId = savedMessage.id,
                senderName = prefs.displayName.ifBlank { "Campus Admin" },
                text = savedMessage.body,
            ),
            conversationId = conversation.id,
            messageId = savedMessage.id,
        )
        if (meshEngine.snapshot.value.directNearbyCount == 0 &&
            (conversation.isDemo || meshSimulator.state.value.isRunning)
        ) {
            meshSimulator.triggerPacketWave(label = "CH")
            delay(450L)
            chatRepository.updateMessageDelivery(
                conversationId = conversation.id,
                messageId = savedMessage.id,
                status = DeliveryStatus.DELIVERED,
                hopPath = "Broadcast signed (Ed25519) across campus mesh",
                hopCount = 2,
            )
        }
    }

    fun sendVoiceNote(
        conversationId: String,
        conversation: ConversationEntity?,
        recorded: RecordedVoiceNote,
        replyToSender: String? = null,
        replyToPreview: String? = null,
    ) {
        viewModelScope.launch {
            val durationLabel = ChatRepository.formatShortDuration(recorded.durationMs)
            val saved = chatRepository.sendMessage(
                conversationId = conversationId,
                body = "Voice note ($durationLabel)",
                kind = MessageKind.VOICE_NOTE,
                replyToSender = replyToSender,
                replyToPreview = replyToPreview,
                mediaLocalPath = recorded.filePath,
                mediaDurationMs = recorded.durationMs,
            )
            val audioBase64 = PhotoAndQrHelper.readFileAsBase64(recorded.filePath)
            dispatchDmAndMaybeSimulate(
                conversationId = conversationId,
                conversation = conversation,
                savedMessage = saved,
                mediaBase64 = audioBase64,
                mediaMime = "audio/mp4",
                waveLabel = "VOICE",
            )
        }
    }

    fun sendPhotoMessage(
        context: Context,
        conversationId: String,
        conversation: ConversationEntity?,
        sourceUri: Uri,
        caption: String,
        isViewOnce: Boolean,
        replyToSender: String? = null,
        replyToPreview: String? = null,
    ) {
        viewModelScope.launch {
            val prepared = PhotoAndQrHelper.preparePhotoForMessaging(context, sourceUri) ?: return@launch
            val saved = chatRepository.sendMessage(
                conversationId = conversationId,
                body = caption.trim(),
                kind = MessageKind.PHOTO,
                replyToSender = replyToSender,
                replyToPreview = replyToPreview,
                mediaLocalPath = prepared.localPath,
                isViewOnce = isViewOnce,
            )
            dispatchDmAndMaybeSimulate(
                conversationId = conversationId,
                conversation = conversation,
                savedMessage = saved,
                mediaBase64 = prepared.base64ForMesh,
                mediaMime = "image/jpeg",
                waveLabel = if (isViewOnce) "1x" else "IMG",
            )
        }
    }

    private suspend fun dispatchDmAndMaybeSimulate(
        conversationId: String,
        conversation: ConversationEntity?,
        savedMessage: MessageEntity,
        mediaBase64: String?,
        mediaMime: String?,
        waveLabel: String,
    ) {
        val prefs = userPrefs.value
        val recipientSignKey = conversation?.peerPubKeyBase64.orEmpty().ifBlank { conversationId }
        val connectedPeer = meshEngine.snapshot.value.connectedPeers.firstOrNull {
            it.publicKeyBase64 == recipientSignKey
        }
        val recipientEncKey = conversation?.peerEncPubKeyBase64?.takeIf { it.isNotBlank() }
            ?: connectedPeer?.encryptionPublicKeyBase64?.takeIf { it.isNotBlank() }

        meshEngine.enqueueEncryptedDm(
            recipientSignPubKey = recipientSignKey,
            recipientEncPubKey = recipientEncKey,
            dmPayload = DmPayload(
                text = savedMessage.body,
                senderName = prefs.displayName.ifBlank { "Student" },
                friendCode = prefs.friendCode,
                kind = savedMessage.kind,
                conversationHint = conversationId,
                action = DmAction.MESSAGE,
                messageId = savedMessage.id,
                replyToSender = savedMessage.replyToSender,
                replyToPreview = savedMessage.replyToPreview,
                isForwarded = savedMessage.isForwarded,
                mediaBase64 = mediaBase64,
                mediaMime = mediaMime,
                mediaDurationMs = savedMessage.mediaDurationMs,
                isViewOnce = savedMessage.isViewOnce,
            ),
            conversationId = conversationId,
            messageId = savedMessage.id,
        )

        if (connectedPeer == null && (conversation?.isDemo == true || meshSimulator.state.value.isRunning)) {
            meshSimulator.triggerPacketWave(label = waveLabel)
            val targetName = conversation?.title ?: "Peer"
            val (relayPath, hops) = meshSimulator.buildSimulatedRelayPath(targetName)
            delay(450L)
            chatRepository.updateMessageDelivery(
                conversationId = conversationId,
                messageId = savedMessage.id,
                status = DeliveryStatus.SENT_MESH,
                hopPath = "Relaying into mesh (Simulator)…",
                hopCount = 1,
            )
            delay(750L)
            chatRepository.updateMessageDelivery(
                conversationId = conversationId,
                messageId = savedMessage.id,
                status = DeliveryStatus.DELIVERED,
                hopPath = relayPath,
                hopCount = hops,
            )
            delay(900L)
            chatRepository.updateMessageDelivery(
                conversationId = conversationId,
                messageId = savedMessage.id,
                status = DeliveryStatus.READ,
                hopPath = relayPath,
                hopCount = hops,
            )
        }
    }

    fun editMessage(conversation: ConversationEntity?, message: MessageEntity, newBody: String) {
        val trimmed = newBody.trim()
        if (trimmed.isEmpty() || !canEditMessage(message)) return
        viewModelScope.launch {
            chatRepository.editMessage(message.id, trimmed)
            if (conversation != null && !conversation.isDemo) {
                val prefs = userPrefs.value
                meshEngine.enqueueEncryptedDm(
                    recipientSignPubKey = conversation.peerPubKeyBase64.ifBlank { conversation.id },
                    recipientEncPubKey = conversation.peerEncPubKeyBase64.takeIf { it.isNotBlank() },
                    dmPayload = DmPayload(
                        text = trimmed,
                        senderName = prefs.displayName.ifBlank { "Student" },
                        friendCode = prefs.friendCode,
                        action = DmAction.EDIT,
                        targetMessageId = message.id,
                    ),
                    conversationId = conversation.id,
                    messageId = "edit_${message.id}",
                )
            }
        }
    }

    fun deleteMessageForEveryone(conversation: ConversationEntity?, message: MessageEntity) {
        if (!message.isOutgoing) return
        viewModelScope.launch {
            chatRepository.markDeletedForEveryone(message.id)
            if (conversation != null && !conversation.isDemo) {
                val prefs = userPrefs.value
                meshEngine.enqueueEncryptedDm(
                    recipientSignPubKey = conversation.peerPubKeyBase64.ifBlank { conversation.id },
                    recipientEncPubKey = conversation.peerEncPubKeyBase64.takeIf { it.isNotBlank() },
                    dmPayload = DmPayload(
                        text = "",
                        senderName = prefs.displayName.ifBlank { "Student" },
                        friendCode = prefs.friendCode,
                        action = DmAction.DELETE_FOR_EVERYONE,
                        targetMessageId = message.id,
                    ),
                    conversationId = conversation.id,
                    messageId = "del_${message.id}",
                )
            }
        }
    }

    fun forwardMessage(sourceMessage: MessageEntity, targetConversation: ConversationEntity) {
        val kind = runCatching { MessageKind.valueOf(sourceMessage.kind) }.getOrDefault(MessageKind.TEXT)
        viewModelScope.launch {
            val saved = chatRepository.sendMessage(
                conversationId = targetConversation.id,
                body = sourceMessage.body,
                kind = kind,
                isForwarded = true,
                mediaLocalPath = if (sourceMessage.isViewOnce) null else sourceMessage.mediaLocalPath,
                mediaDurationMs = sourceMessage.mediaDurationMs,
                isViewOnce = false,
            )
            val mediaB64 = if (!sourceMessage.isViewOnce && !sourceMessage.mediaLocalPath.isNullOrBlank()) {
                PhotoAndQrHelper.readFileAsBase64(sourceMessage.mediaLocalPath)
            } else {
                null
            }
            val mime = when (kind) {
                MessageKind.VOICE_NOTE -> "audio/mp4"
                MessageKind.PHOTO -> "image/jpeg"
                else -> null
            }
            dispatchDmAndMaybeSimulate(
                conversationId = targetConversation.id,
                conversation = targetConversation,
                savedMessage = saved,
                mediaBase64 = mediaB64,
                mediaMime = mime,
                waveLabel = "FWD",
            )
        }
    }

    fun consumeViewOncePhoto(messageId: String) {
        viewModelScope.launch {
            chatRepository.markViewOnceOpened(messageId)
        }
    }

    fun simulateIncomingReply(conversationId: String, peerName: String) {
        viewModelScope.launch {
            markPeerTyping(conversationId)
            delay(1_100L)
            clearTypingIndicator(conversationId)
            val sampleReplies = listOf(
                "Received loud and clear across the mesh! Heading to the library now.",
                "Just hopped through 2 phones in CS Block — awesome zero-data speed.",
                "Got your message! Bringing the printed lab manual in 10 mins.",
                "Mesh signal is strong near the quad today. Catch you after class!",
            )
            val reply = sampleReplies[(System.currentTimeMillis() / 1000L % sampleReplies.size).toInt()]
            val (path, hops) = meshSimulator.buildSimulatedRelayPath("You")
            val incomingPath = path.replace("You →", "$peerName →")
            meshSimulator.triggerPacketWave("IN")
            chatRepository.receiveSimulatedMessage(
                conversationId = conversationId,
                senderName = peerName,
                body = reply,
                hopPath = incomingPath,
                hopCount = hops,
                incrementUnread = activeConversationId != conversationId,
            )
        }
    }

    fun simulateIncomingMessageToTopChat() {
        val target = conversations.value.firstOrNull { !it.isArchived && !it.isMessageRequest && !it.isBlocked } ?: return
        viewModelScope.launch {
            val (path, hops) = meshSimulator.buildSimulatedRelayPath("You")
            meshSimulator.triggerPacketWave("SIM")
            val text = "Mesh ping from Simulator • relayed via $hops hop(s)!"
            chatRepository.receiveSimulatedMessage(
                conversationId = target.id,
                senderName = target.title,
                body = text,
                hopPath = path.replace("You →", "${target.title} →"),
                hopCount = hops,
                incrementUnread = activeConversationId != target.id,
            )
            if (activeConversationId != target.id && !target.isMuted) {
                ChatNotificationManager.showIncomingMessageNotification(
                    context = container.appContext,
                    conversationId = target.id,
                    senderName = target.title,
                    messageText = text,
                )
            }
        }
    }

    fun simulateIncomingMessageRequest() {
        viewModelScope.launch {
            val code = "KAVYA-7N2Q"
            val (convoId, _) = chatRepository.addOrOpenContactByFriendCode(
                friendCode = code,
                displayName = "Kavya (ECE Lab)",
                peerPubKeyBase64 = "SIM_REQ_PUBKEY_$code",
                presence = PresenceState.IN_MESH,
                hopCount = 2,
                asMessageRequestIfNew = true,
            )
            val msgText = "Hey! Got your Friend Code from the lab board — can you share today's signal notes?"
            chatRepository.receiveIncomingMessage(
                conversationId = convoId,
                senderName = "Kavya (ECE Lab)",
                body = msgText,
                kind = MessageKind.TEXT,
                hopPath = "Kavya → Relay → You (Simulator)",
                hopCount = 2,
                incrementUnread = true,
            )
            ChatNotificationManager.showIncomingMessageNotification(
                context = container.appContext,
                conversationId = convoId,
                senderName = "Kavya (ECE Lab)",
                messageText = msgText,
            )
        }
    }

    fun setReaction(conversation: ConversationEntity?, messageId: String, emoji: String?) {
        viewModelScope.launch {
            chatRepository.setReaction(messageId, emoji)
            if (conversation != null && !conversation.isDemo) {
                val prefs = userPrefs.value
                meshEngine.enqueueEncryptedDm(
                    recipientSignPubKey = conversation.peerPubKeyBase64.ifBlank { conversation.id },
                    recipientEncPubKey = conversation.peerEncPubKeyBase64.takeIf { it.isNotBlank() },
                    dmPayload = DmPayload(
                        text = "",
                        senderName = prefs.displayName.ifBlank { "Student" },
                        friendCode = prefs.friendCode,
                        action = DmAction.REACTION,
                        targetMessageId = messageId,
                        reactionEmoji = emoji,
                    ),
                    conversationId = conversation.id,
                    messageId = "rxn_${messageId}_${System.currentTimeMillis()}",
                )
            }
        }
    }

    fun toggleStar(messageId: String, currentlyStarred: Boolean) {
        viewModelScope.launch { chatRepository.setStarred(messageId, !currentlyStarred) }
    }

    fun deleteMessageForMe(messageId: String) {
        viewModelScope.launch { chatRepository.deleteMessageForMe(messageId) }
    }

    fun addOrOpenContactByFriendCode(
        rawCode: String,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val trimmed = rawCode.trim()
            val groupInvite = GroupCrypto.parseGroupInviteUri(trimmed)
            if (groupInvite != null) {
                val prefs = userPrefs.value
                val group = chatRepository.joinGroupFromInvite(
                    invite = groupInvite,
                    myName = prefs.displayName.ifBlank { "Student" },
                    myFriendCode = prefs.friendCode,
                )
                meshEngine.subscribeToGroup(group.id)
                onReady(group.id)
                return@launch
            }
            val channelInvite = GroupCrypto.parseChannelInviteUri(trimmed)
            if (channelInvite != null) {
                val chan = chatRepository.joinChannelFromInvite(channelInvite)
                meshEngine.registerChannelCreator(chan.id, chan.channelCreatorPubKey)
                onReady(chan.id)
                return@launch
            }
            val parsed = cryptoManager.parseProfileQrUri(trimmed)
            val (id, _) = if (parsed != null) {
                chatRepository.addOrOpenContactByFriendCode(
                    friendCode = parsed.friendCode,
                    displayName = parsed.displayName,
                    peerPubKeyBase64 = parsed.ed25519PublicBase64,
                    peerEncPubKeyBase64 = parsed.x25519PublicBase64,
                )
            } else {
                chatRepository.addOrOpenContactByFriendCode(friendCode = trimmed)
            }
            onReady(id)
        }
    }

    // ── Phase 5: Groups, Polls, Channels, Statuses, Disappearing Timers & SOS ─────────────────

    fun createGroup(
        title: String,
        description: String,
        avatarColorIndex: Int,
        initialMembers: List<Pair<String, String>>,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
            val group = chatRepository.createGroup(
                title = title,
                description = description,
                avatarColorIndex = avatarColorIndex,
                creatorName = prefs.displayName.ifBlank { "Student" },
                creatorFriendCode = prefs.friendCode,
                creatorPubKey = myPub,
                initialMembers = initialMembers,
            )
            meshEngine.subscribeToGroup(group.id)
            onCreated(group.id)
        }
    }

    fun buildGroupInviteUri(conversation: ConversationEntity): String {
        val prefs = userPrefs.value
        val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
        return GroupCrypto.buildGroupInviteUri(
            groupId = conversation.id,
            title = conversation.title,
            groupKeyBase64 = conversation.groupKeyBase64,
            creatorName = prefs.displayName.ifBlank { "Student" },
            creatorPubKey = conversation.peerPubKeyBase64.ifBlank { myPub },
        )
    }

    fun addGroupMember(conversationId: String, memberName: String, memberFriendCode: String) {
        viewModelScope.launch {
            chatRepository.addGroupMember(conversationId, memberName, memberFriendCode)
        }
    }

    fun removeGroupMemberAndRotateKey(conversationId: String, memberFriendCode: String) {
        viewModelScope.launch {
            chatRepository.removeGroupMemberAndRotateKey(conversationId, memberFriendCode)
        }
    }

    fun leaveGroup(conversationId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            chatRepository.leaveGroup(conversationId)
            onDone()
        }
    }

    fun sendPoll(
        conversation: ConversationEntity,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
    ) {
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanQuestion.isBlank() || cleanOptions.size < 2) return
        viewModelScope.launch {
            val pollJson = ChatRepository.buildPollJson(cleanQuestion, cleanOptions, allowMultiple)
            val saved = chatRepository.sendMessage(
                conversationId = conversation.id,
                body = cleanQuestion,
                kind = MessageKind.POLL,
                pollJson = pollJson,
            )
            if (conversation.type == ConversationType.GROUP.name) {
                val prefs = userPrefs.value
                val key = conversation.groupKeyBase64.ifBlank { GroupCrypto.generateGroupKeyBase64() }
                meshEngine.enqueueEncryptedGroupMessage(
                    groupId = conversation.id,
                    groupKeyBase64 = key,
                    payload = GroupMessagePayload(
                        action = GroupAction.POLL_CREATE,
                        groupId = conversation.id,
                        groupName = conversation.title,
                        messageId = saved.id,
                        senderName = prefs.displayName.ifBlank { "Student" },
                        friendCode = prefs.friendCode,
                        pollQuestion = cleanQuestion,
                        pollOptions = cleanOptions,
                        pollAllowMultiple = allowMultiple,
                    ),
                    conversationId = conversation.id,
                    messageId = saved.id,
                )
            }
            if (meshEngine.snapshot.value.directNearbyCount == 0 &&
                (conversation.isDemo || meshSimulator.state.value.isRunning)
            ) {
                meshSimulator.triggerPacketWave(label = "POLL")
                delay(420L)
                chatRepository.updateMessageDelivery(
                    conversationId = conversation.id,
                    messageId = saved.id,
                    status = DeliveryStatus.DELIVERED,
                    hopPath = "Poll synced via mesh",
                    hopCount = 1,
                )
            }
        }
    }

    fun voteOnPoll(
        conversation: ConversationEntity,
        message: MessageEntity,
        optionIndex: Int,
    ) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val voterCode = prefs.friendCode.ifBlank { "YOU" }
            chatRepository.applyPollVote(message.id, optionIndex, voterCode)
            if (conversation.type == ConversationType.GROUP.name && conversation.groupKeyBase64.isNotBlank()) {
                meshEngine.enqueueEncryptedGroupMessage(
                    groupId = conversation.id,
                    groupKeyBase64 = conversation.groupKeyBase64,
                    payload = GroupMessagePayload(
                        action = GroupAction.POLL_VOTE,
                        groupId = conversation.id,
                        groupName = conversation.title,
                        senderName = prefs.displayName.ifBlank { "Student" },
                        friendCode = voterCode,
                        pollTargetMessageId = message.id,
                        pollOptionIndex = optionIndex,
                    ),
                    conversationId = conversation.id,
                    messageId = "vote_${message.id}_${System.currentTimeMillis()}",
                )
            }
        }
    }

    fun setDisappearingTimer(conversationId: String, seconds: Long) {
        viewModelScope.launch {
            chatRepository.setDisappearingTimer(conversationId, seconds)
        }
    }

    fun createChannel(
        title: String,
        description: String,
        avatarColorIndex: Int,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val prefs = userPrefs.value
            val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
            val chan = chatRepository.createChannel(
                title = title,
                description = description,
                avatarColorIndex = avatarColorIndex,
                creatorPubKey = myPub,
                creatorName = prefs.displayName.ifBlank { "Campus Admin" },
            )
            meshEngine.registerChannelCreator(chan.id, myPub)
            onCreated(chan.id)
        }
    }

    fun buildChannelInviteUri(conversation: ConversationEntity): String {
        val prefs = userPrefs.value
        val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
        return GroupCrypto.buildChannelInviteUri(
            channelId = conversation.id,
            title = conversation.title,
            description = conversation.subtitle,
            creatorPubKey = conversation.channelCreatorPubKey.ifBlank { myPub },
            creatorName = prefs.displayName.ifBlank { "Campus Admin" },
        )
    }

    fun toggleFollowChannel(conversationId: String, currentlyFollowing: Boolean) {
        viewModelScope.launch {
            chatRepository.setFollowingChannel(conversationId, !currentlyFollowing)
        }
    }

    fun postStatusUpdate(
        context: Context,
        text: String,
        bgColorIndex: Int,
        photoUri: Uri? = null,
    ) {
        val cleanText = text.trim()
        if (cleanText.isBlank() && photoUri == null) return
        viewModelScope.launch {
            val prefs = userPrefs.value
            val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
            val now = System.currentTimeMillis()
            val expiresAt = now + 24L * 60L * 60L * 1000L
            val statusId = "st_${UUID.randomUUID()}"
            val prepared = photoUri?.let { PhotoAndQrHelper.preparePhotoForMessaging(context, it) }

            val entity = StatusUpdateEntity(
                id = statusId,
                senderName = prefs.displayName.ifBlank { "You" },
                friendCode = prefs.friendCode,
                senderPubKey = myPub,
                text = cleanText.ifBlank { "Photo status" },
                bgColorIndex = bgColorIndex,
                mediaLocalPath = prepared?.localPath,
                isMine = true,
                isViewed = true,
                hopCount = 0,
                createdAtMillis = now,
                expiresAtMillis = expiresAt,
                isDemo = false,
            )
            chatRepository.upsertStatusUpdate(entity)
            meshEngine.enqueueStatusUpdate(
                StatusUpdatePayload(
                    statusId = statusId,
                    senderName = entity.senderName,
                    friendCode = entity.friendCode,
                    text = entity.text,
                    bgColorIndex = bgColorIndex,
                    mediaBase64 = prepared?.base64ForMesh,
                    createdAtMillis = now,
                    expiresAtMillis = expiresAt,
                ),
            )
            if (meshSimulator.state.value.isRunning) {
                meshSimulator.triggerPacketWave(label = "24H")
            }
        }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch { chatRepository.markStatusViewed(statusId) }
    }

    fun sendSosAlert(
        category: String,
        message: String,
        manualLocation: String,
    ) {
        val cleanMsg = message.trim()
        if (cleanMsg.isBlank()) return
        viewModelScope.launch {
            val prefs = userPrefs.value
            val myPub = _identityKeys.value?.ed25519PublicBase64.orEmpty()
            val now = System.currentTimeMillis()
            val alertId = "sos_${UUID.randomUUID()}"
            val entity = SosAlertEntity(
                id = alertId,
                category = category,
                message = cleanMsg,
                manualLocation = manualLocation.trim(),
                senderName = prefs.displayName.ifBlank { "Student" },
                friendCode = prefs.friendCode,
                senderPubKey = myPub,
                hopCount = 0,
                isMine = true,
                isAcknowledged = true,
                createdAtMillis = now,
                isDemo = false,
            )
            chatRepository.upsertSosAlert(entity)
            meshEngine.enqueueSosAlert(
                SosAlertPayload(
                    alertId = alertId,
                    category = category,
                    message = cleanMsg,
                    manualLocation = manualLocation.trim(),
                    senderName = entity.senderName,
                    friendCode = entity.friendCode,
                    createdAtMillis = now,
                ),
            )
            if (meshSimulator.state.value.isRunning) {
                meshSimulator.triggerPacketWave(label = "SOS")
            }
        }
    }

    fun acknowledgeSosAlert(alertId: String) {
        viewModelScope.launch { chatRepository.acknowledgeSosAlert(alertId) }
    }

    fun simulateIncomingSos() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val alert = SosAlertEntity(
                id = "sim_sos_$now",
                category = "Medical",
                message = "Student fainted near Sports Complex West Gate — need first-aid kit or campus medic urgently!",
                manualLocation = "Sports Complex West Gate (Typed manually)",
                senderName = "Rohan V.",
                friendCode = "ROHAN-8L4W",
                senderPubKey = "SIM_SOS_KEY_ROHAN",
                hopCount = 2,
                isMine = false,
                isAcknowledged = false,
                createdAtMillis = now,
                isDemo = false,
            )
            chatRepository.upsertSosAlert(alert)
            meshSimulator.triggerPacketWave(label = "SOS")
            ChatNotificationManager.showIncomingMessageNotification(
                context = container.appContext,
                conversationId = "sos_updates",
                senderName = "CAMPUS SOS (Medical) — Rohan V.",
                messageText = "${alert.message} • ${alert.manualLocation}",
            )
        }
    }

    fun openChatWithLivePeer(
        peer: ConnectedPeer,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val (id, _) = chatRepository.addOrOpenContactByFriendCode(
                friendCode = peer.friendCode,
                displayName = peer.displayName,
                peerPubKeyBase64 = peer.publicKeyBase64,
                peerEncPubKeyBase64 = peer.encryptionPublicKeyBase64,
                presence = PresenceState.NEARBY_DIRECT,
                hopCount = 1,
            )
            onReady(id)
        }
    }

    fun openChatWithSimulatedNode(
        node: VirtualNode,
        onReady: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val presence = when (node.hopCount) {
                1 -> PresenceState.NEARBY_DIRECT
                in 2..5 -> PresenceState.IN_MESH
                else -> PresenceState.OFFLINE
            }
            val (id, _) = chatRepository.addOrOpenContactByFriendCode(
                friendCode = node.friendCode,
                displayName = node.name,
                presence = presence,
                hopCount = node.hopCount.coerceAtLeast(1),
            )
            onReady(id)
        }
    }

    // ── Phase 4: PDF Notes Library, Photos → PDF & File Transfers ─────────────────────────────

    fun importDocumentToLibrary(
        context: Context,
        uri: Uri,
        subjectFolder: String,
        onDone: (StudyNoteEntity?) -> Unit = {},
    ) {
        viewModelScope.launch {
            val meta = PdfNotesManager.importDocumentFromUri(context, uri, subjectFolder)
            if (meta == null) {
                onDone(null)
                return@launch
            }
            val entity = StudyNoteEntity(
                id = meta.id,
                title = meta.title,
                fileName = meta.fileName,
                subjectFolder = meta.subjectFolder,
                mimeType = meta.mimeType,
                localPath = meta.localPath,
                thumbnailPath = meta.thumbnailPath,
                pageCount = meta.pageCount,
                sizeBytes = meta.sizeBytes,
                sha256Hex = meta.sha256Hex,
                senderName = "You",
                createdAtMillis = System.currentTimeMillis(),
                isDemo = false,
            )
            chatRepository.upsertStudyNote(entity)
            onDone(entity)
        }
    }

    fun createPdfFromPhotos(
        context: Context,
        pages: List<PhotoPageDraft>,
        title: String,
        subjectFolder: String,
        enhanceWhiteboard: Boolean,
        sendToConversation: ConversationEntity? = null,
        onDone: (StudyNoteEntity?) -> Unit = {},
    ) {
        viewModelScope.launch {
            val meta = PdfNotesManager.createPdfFromPhotos(
                context = context,
                pages = pages,
                title = title,
                subjectFolder = subjectFolder,
                enhanceWhiteboard = enhanceWhiteboard,
            )
            if (meta == null) {
                onDone(null)
                return@launch
            }
            val entity = StudyNoteEntity(
                id = meta.id,
                title = meta.title,
                fileName = meta.fileName,
                subjectFolder = meta.subjectFolder,
                mimeType = meta.mimeType,
                localPath = meta.localPath,
                thumbnailPath = meta.thumbnailPath,
                pageCount = meta.pageCount,
                sizeBytes = meta.sizeBytes,
                sha256Hex = meta.sha256Hex,
                senderName = "You (Photos → PDF)",
                conversationId = sendToConversation?.id,
                createdAtMillis = System.currentTimeMillis(),
                isDemo = false,
            )
            chatRepository.upsertStudyNote(entity)
            if (sendToConversation != null) {
                dispatchDocumentMetaToChat(sendToConversation, meta, caption = meta.title)
            }
            onDone(entity)
        }
    }

    fun sendDocumentToChat(
        context: Context,
        conversation: ConversationEntity,
        uri: Uri,
        subjectFolder: String = "General",
        caption: String = "",
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val meta = PdfNotesManager.importDocumentFromUri(context, uri, subjectFolder)
            if (meta == null) {
                onDone(false)
                return@launch
            }
            chatRepository.upsertStudyNote(
                StudyNoteEntity(
                    id = meta.id,
                    title = meta.title,
                    fileName = meta.fileName,
                    subjectFolder = meta.subjectFolder,
                    mimeType = meta.mimeType,
                    localPath = meta.localPath,
                    thumbnailPath = meta.thumbnailPath,
                    pageCount = meta.pageCount,
                    sizeBytes = meta.sizeBytes,
                    sha256Hex = meta.sha256Hex,
                    senderName = "You",
                    conversationId = conversation.id,
                    createdAtMillis = System.currentTimeMillis(),
                    isDemo = false,
                ),
            )
            dispatchDocumentMetaToChat(conversation, meta, caption)
            onDone(true)
        }
    }

    fun sendExistingNoteToChat(
        note: StudyNoteEntity,
        conversation: ConversationEntity,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val meta = ImportedDocumentMeta(
                id = "${note.id}_tx_${System.currentTimeMillis() % 10000}",
                title = note.title,
                fileName = note.fileName,
                mimeType = note.mimeType,
                subjectFolder = note.subjectFolder,
                localPath = note.localPath,
                thumbnailPath = note.thumbnailPath,
                sizeBytes = note.sizeBytes,
                pageCount = note.pageCount,
                sha256Hex = note.sha256Hex,
            )
            dispatchDocumentMetaToChat(conversation, meta, caption = note.title)
            onDone()
        }
    }

    private suspend fun dispatchDocumentMetaToChat(
        conversation: ConversationEntity,
        meta: ImportedDocumentMeta,
        caption: String,
    ) {
        val prefs = userPrefs.value
        val recipientSignKey = conversation.peerPubKeyBase64.ifBlank { conversation.id }
        val connectedPeer = meshEngine.snapshot.value.connectedPeers.firstOrNull {
            it.publicKeyBase64 == recipientSignKey
        }
        val recipientEncKey = conversation.peerEncPubKeyBase64.takeIf { it.isNotBlank() }
            ?: connectedPeer?.encryptionPublicKeyBase64?.takeIf { it.isNotBlank() }

        val isLargeFile = meta.sizeBytes > MeshConstants.MAX_CHUNK_RELAY_BYTES
        val initialState = when {
            connectedPeer != null -> FileTransferState.TRANSFERRING
            isLargeFile && !conversation.isDemo && !meshSimulator.state.value.isRunning -> FileTransferState.WAITING_NEARBY
            else -> FileTransferState.QUEUED
        }
        val initialStatus = when {
            connectedPeer != null -> "Starting Wi-Fi Direct transfer…"
            isLargeFile -> "Big file (>2 MB) — moves via Wi-Fi Direct when nearby"
            else -> "Queued for encrypted chunked mesh relay"
        }

        val savedMsg = chatRepository.sendDocumentMessage(
            conversationId = conversation.id,
            meta = meta,
            caption = caption,
            initialState = initialState,
            initialStatusLabel = initialStatus,
        )

        val file = File(meta.localPath)
        if (!file.exists()) return

        // 1. Direct connected peer -> send over Nearby FILE payload (Wi-Fi Direct upgrade)
        if (connectedPeer != null) {
            val started = meshEngine.sendDirectFileToPeer(
                recipientSignPubKey = recipientSignKey,
                file = file,
                fileId = meta.id,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                subjectFolder = meta.subjectFolder,
                pageCount = meta.pageCount,
                fileSha256Hex = meta.sha256Hex,
                messageId = savedMsg.id,
            )
            if (started) return
        }

        // 2. Small file (<= 2 MB) -> multi-hop encrypted chunked relay
        if (!isLargeFile) {
            val fileBytes = withContext(Dispatchers.IO) { file.readBytes() }
            val offer = FileOfferPayload(
                fileId = meta.id,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                subjectFolder = meta.subjectFolder,
                sizeBytes = meta.sizeBytes,
                pageCount = meta.pageCount,
                totalChunks = ((fileBytes.size + MeshConstants.CHUNK_SIZE_BYTES - 1) / MeshConstants.CHUNK_SIZE_BYTES).coerceAtLeast(1),
                fileSha256Hex = meta.sha256Hex,
                senderName = prefs.displayName.ifBlank { "Student" },
                friendCode = prefs.friendCode,
                messageId = savedMsg.id,
                conversationHint = conversation.id,
            )
            val completedEnqueue = meshEngine.sendChunkedFileRelay(
                recipientSignPubKey = recipientSignKey,
                recipientEncPubKey = recipientEncKey,
                offer = offer,
                fileBytes = fileBytes,
                conversationId = conversation.id,
                messageId = savedMsg.id,
                onChunkProgress = { sent, total ->
                    val frac = sent.toFloat() / total.coerceAtLeast(1).toFloat()
                    chatRepository.updateDocumentTransfer(
                        messageId = savedMsg.id,
                        progress = frac,
                        state = FileTransferState.TRANSFERRING,
                        statusLabel = "Packing chunks ($sent/$total)…",
                    )
                },
            )
            if (!completedEnqueue) {
                chatRepository.updateDocumentTransfer(
                    messageId = savedMsg.id,
                    progress = 0.5f,
                    state = FileTransferState.PAUSED,
                    statusLabel = "Paused — tap resume",
                )
                return
            }
        }

        // 3. Simulator / Demo visual transfer feedback when no live peer is connected
        if (connectedPeer == null && (conversation.isDemo || meshSimulator.state.value.isRunning)) {
            meshSimulator.triggerPacketWave(label = "PDF")
            val (relayPath, hops) = meshSimulator.buildSimulatedRelayPath(conversation.title)
            val steps = listOf(0.25f to "Relaying chunks (25%)", 0.6f to "Relaying chunks (60%)", 0.9f to "Verifying SHA-256 (90%)")
            for ((pct, label) in steps) {
                delay(420L)
                val latest = chatRepository.getMessage(savedMsg.id)
                if (latest?.attachmentTransferState == FileTransferState.PAUSED.name) return
                chatRepository.updateDocumentTransfer(savedMsg.id, pct, FileTransferState.TRANSFERRING, label)
            }
            delay(450L)
            chatRepository.updateDocumentTransfer(
                messageId = savedMsg.id,
                progress = 1f,
                state = FileTransferState.COMPLETED,
                statusLabel = "Verified SHA-256 • $relayPath",
            )
            chatRepository.updateMessageDelivery(
                conversationId = conversation.id,
                messageId = savedMsg.id,
                status = DeliveryStatus.DELIVERED,
                hopPath = relayPath,
                hopCount = hops,
            )
        } else if (!isLargeFile && connectedPeer == null) {
            chatRepository.updateDocumentTransfer(
                messageId = savedMsg.id,
                progress = 1f,
                state = FileTransferState.QUEUED,
                statusLabel = "Encrypted chunks queued — relays on next peer",
            )
        }
    }

    fun pauseDocumentTransfer(message: MessageEntity) {
        val fileId = message.attachmentFileId ?: return
        meshEngine.pauseFileTransfer(fileId)
        viewModelScope.launch {
            chatRepository.updateDocumentTransfer(
                messageId = message.id,
                progress = message.attachmentTransferProgress,
                state = FileTransferState.PAUSED,
                statusLabel = "Paused — tap resume",
            )
        }
    }

    fun resumeDocumentTransfer(conversation: ConversationEntity?, message: MessageEntity) {
        val fileId = message.attachmentFileId ?: return
        val localPath = message.mediaLocalPath ?: return
        meshEngine.resumeFileTransfer(fileId)
        viewModelScope.launch {
            val file = File(localPath)
            if (!file.exists() || conversation == null) return@launch
            chatRepository.updateDocumentTransfer(
                messageId = message.id,
                progress = 0.1f,
                state = FileTransferState.TRANSFERRING,
                statusLabel = "Resuming transfer…",
            )
            val meta = PdfNotesManager.inspectSavedFile(
                context = container.appContext,
                noteId = fileId,
                file = file,
                displayFileName = message.attachmentFileName ?: file.name,
                mimeType = message.attachmentMimeType ?: "application/pdf",
                subjectFolder = message.attachmentSubject ?: "General",
            ) ?: return@launch
            val recipientSignKey = conversation.peerPubKeyBase64.ifBlank { conversation.id }
            val connectedPeer = meshEngine.snapshot.value.connectedPeers.firstOrNull {
                it.publicKeyBase64 == recipientSignKey
            }
            if (connectedPeer != null) {
                meshEngine.sendDirectFileToPeer(
                    recipientSignPubKey = recipientSignKey,
                    file = file,
                    fileId = meta.id,
                    fileName = meta.fileName,
                    mimeType = meta.mimeType,
                    subjectFolder = meta.subjectFolder,
                    pageCount = meta.pageCount,
                    fileSha256Hex = meta.sha256Hex,
                    messageId = message.id,
                )
            } else if (conversation.isDemo || meshSimulator.state.value.isRunning) {
                delay(500L)
                chatRepository.updateDocumentTransfer(
                    messageId = message.id,
                    progress = 0.65f,
                    state = FileTransferState.TRANSFERRING,
                    statusLabel = "Resumed chunk relay (65%)",
                )
                delay(550L)
                chatRepository.updateDocumentTransfer(
                    messageId = message.id,
                    progress = 1f,
                    state = FileTransferState.COMPLETED,
                    statusLabel = "Verified SHA-256 • Delivered",
                )
                chatRepository.updateMessageDelivery(
                    conversationId = conversation.id,
                    messageId = message.id,
                    status = DeliveryStatus.DELIVERED,
                    hopPath = "Resumed over mesh",
                    hopCount = 2,
                )
            } else {
                chatRepository.updateDocumentTransfer(
                    messageId = message.id,
                    progress = 1f,
                    state = FileTransferState.QUEUED,
                    statusLabel = "Queued — will send when peer is nearby",
                )
            }
        }
    }

    fun updateNoteSubject(noteId: String, subject: String) {
        viewModelScope.launch { chatRepository.updateNoteSubject(noteId, subject) }
    }

    fun toggleNoteStarred(noteId: String, currentlyStarred: Boolean) {
        viewModelScope.launch { chatRepository.toggleNoteStarred(noteId, !currentlyStarred) }
    }

    fun toggleNotePageBookmark(noteId: String, pageIndex: Int) {
        viewModelScope.launch { chatRepository.toggleNotePageBookmark(noteId, pageIndex) }
    }

    fun deleteStudyNote(noteId: String) {
        viewModelScope.launch { chatRepository.deleteStudyNote(noteId) }
    }

    fun simulateIncomingPdfNote(context: Context, onDone: (StudyNoteEntity?) -> Unit = {}) {
        viewModelScope.launch {
            val id = "sim_pdf_${System.currentTimeMillis()}"
            val meta = PdfNotesManager.generateSampleLecturePdf(
                context = context,
                noteId = id,
                title = "DBMS Normalization & B+ Trees Cheatsheet",
                fileName = "DBMS_Normalization_BPlusTrees.pdf",
                subjectFolder = "DBMS",
                accentColorInt = android.graphics.Color.rgb(217, 119, 6),
                pages = listOf(
                    "1. Normal Forms (1NF to BCNF)" to listOf(
                        "1NF: Atomic attribute values; no repeating groups.",
                        "2NF: No partial dependency of non-prime attributes on any candidate key.",
                        "3NF & BCNF: Eliminate transitive dependencies; in BCNF every determinant is a superkey.",
                    ),
                    "2. B+ Tree Indexing & Transactions" to listOf(
                        "All data pointers live in linked leaf nodes — making range queries fast in O(log n + k).",
                        "ACID: Atomicity, Consistency, Isolation, Durability. Strict 2PL avoids cascading aborts.",
                        "Received in Simulator via 2-hop chunked mesh relay with SHA-256 verification.",
                    ),
                ),
            )
            if (meta == null) {
                onDone(null)
                return@launch
            }
            val entity = StudyNoteEntity(
                id = meta.id,
                title = meta.title,
                fileName = meta.fileName,
                subjectFolder = meta.subjectFolder,
                mimeType = meta.mimeType,
                localPath = meta.localPath,
                thumbnailPath = meta.thumbnailPath,
                pageCount = meta.pageCount,
                sizeBytes = meta.sizeBytes,
                sha256Hex = meta.sha256Hex,
                senderName = "Meera K. (2 hops)",
                createdAtMillis = System.currentTimeMillis(),
                isDemo = false,
            )
            chatRepository.upsertStudyNote(entity)
            meshSimulator.triggerPacketWave(label = "PDF")
            onDone(entity)
        }
    }

    // ── Phase 6: Passphrase-Encrypted Backup, Restore (File & Nearby) & Storage Maintenance ──

    fun suggestedBackupFileName(): String =
        EncryptedBackupManager.suggestedBackupFileName(userPrefs.value.friendCode)

    fun dismissReceivedBackup() {
        _receivedBackupFilePath.value?.let { path -> runCatching { File(path).delete() } }
        _receivedBackupFilePath.value = null
        _receivedBackupSenderName.value = null
    }

    private suspend fun buildEncryptedBackupBytes(passphrase: String): ByteArray? {
        val keysets = cryptoManager.exportIdentityKeysetsBase64() ?: return null
        val prefs = userPrefs.value
        val convos = chatRepository.getNonDemoConversations()
        val msgs = chatRepository.getNonDemoMessages()
        val notes = chatRepository.getNonDemoStudyNotes()
        val blocked = chatRepository.getBlockedKeys()

        val noteSnapshots = withContext(Dispatchers.IO) {
            notes.map { note ->
                val inlineB64 = runCatching {
                    val f = File(note.localPath)
                    if (f.exists() && f.length() in 1..EncryptedBackupManager.MAX_INLINE_NOTE_BYTES) {
                        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(f.readBytes())
                    } else {
                        null
                    }
                }.getOrNull()
                BackupStudyNoteSnapshot(
                    id = note.id,
                    title = note.title,
                    fileName = note.fileName,
                    subjectFolder = note.subjectFolder,
                    mimeType = note.mimeType,
                    pageCount = note.pageCount,
                    sizeBytes = note.sizeBytes,
                    sha256Hex = note.sha256Hex,
                    senderName = note.senderName,
                    conversationId = note.conversationId,
                    bookmarkedPagesCsv = note.bookmarkedPagesCsv,
                    isStarred = note.isStarred,
                    createdAtMillis = note.createdAtMillis,
                    fileBytesBase64 = inlineB64,
                )
            }
        }

        val payload = CampusBackupPayload(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            ed25519KeysetBase64 = keysets.first,
            x25519KeysetBase64 = keysets.second,
            profile = BackupProfileSnapshot(
                displayName = prefs.displayName.ifBlank { "Student" },
                aboutText = prefs.aboutText,
                avatarColorIndex = prefs.avatarColorIndex,
                friendCode = prefs.friendCode,
                themeMode = prefs.themeMode.name,
                chatTextSize = prefs.chatTextSize.name,
                chatWallpaper = prefs.chatWallpaper.name,
                sendReadReceipts = prefs.sendReadReceipts,
            ),
            conversations = convos.map { c ->
                BackupConversationSnapshot(
                    id = c.id,
                    title = c.title,
                    subtitle = c.subtitle,
                    friendCode = c.friendCode,
                    peerPubKeyBase64 = c.peerPubKeyBase64,
                    peerEncPubKeyBase64 = c.peerEncPubKeyBase64,
                    type = c.type,
                    avatarColorIndex = c.avatarColorIndex,
                    lastMessagePreview = c.lastMessagePreview,
                    lastMessageTimeMillis = c.lastMessageTimeMillis,
                    isPinned = c.isPinned,
                    isMuted = c.isMuted,
                    isArchived = c.isArchived,
                    isVerified = c.isVerified,
                    isMessageRequest = c.isMessageRequest,
                    isBlocked = c.isBlocked,
                    groupKeyBase64 = c.groupKeyBase64,
                    groupMembersCsv = c.groupMembersCsv,
                    channelCreatorPubKey = c.channelCreatorPubKey,
                    isChannelOwner = c.isChannelOwner,
                    isFollowingChannel = c.isFollowingChannel,
                    disappearingTimerSeconds = c.disappearingTimerSeconds,
                )
            },
            messages = msgs.map { m ->
                BackupMessageSnapshot(
                    id = m.id,
                    conversationId = m.conversationId,
                    senderName = m.senderName,
                    isOutgoing = m.isOutgoing,
                    kind = m.kind,
                    body = m.body,
                    timestampMillis = m.timestampMillis,
                    deliveryStatus = m.deliveryStatus,
                    hopPath = m.hopPath,
                    hopCount = m.hopCount,
                    replyToSender = m.replyToSender,
                    replyToPreview = m.replyToPreview,
                    reactionEmoji = m.reactionEmoji,
                    isStarred = m.isStarred,
                    isForwarded = m.isForwarded,
                    isEdited = m.isEdited,
                    isDeletedForEveryone = m.isDeletedForEveryone,
                    attachmentFileName = m.attachmentFileName,
                    attachmentPageCount = m.attachmentPageCount,
                    attachmentSizeLabel = m.attachmentSizeLabel,
                    attachmentMimeType = m.attachmentMimeType,
                    attachmentSubject = m.attachmentSubject,
                    pollJson = m.pollJson,
                    expiresAtMillis = m.expiresAtMillis,
                )
            },
            studyNotes = noteSnapshots,
            blockedKeys = blocked,
        )

        return withContext(Dispatchers.Default) {
            runCatching { EncryptedBackupManager.encryptBackup(payload, passphrase) }.getOrNull()
        }
    }

    fun exportBackupToUri(
        context: Context,
        uri: Uri,
        passphrase: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        viewModelScope.launch {
            val bytes = buildEncryptedBackupBytes(passphrase)
            if (bytes == null) {
                onResult(false, "Could not encrypt backup. Check passphrase length (min 8 chars).")
                return@launch
            }
            val ok = EncryptedBackupManager.writeBackupToUri(context, uri, bytes)
            if (ok) {
                val kb = (bytes.size / 1024).coerceAtLeast(1)
                onResult(true, "Encrypted backup saved ($kb KB • AES-256-GCM)")
            } else {
                onResult(false, "Failed to write backup file to selected location.")
            }
        }
    }

    fun sendBackupToNearbyPeer(
        context: Context,
        peer: ConnectedPeer,
        passphrase: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        viewModelScope.launch {
            val bytes = buildEncryptedBackupBytes(passphrase)
            if (bytes == null) {
                onResult(false, "Could not encrypt backup. Check passphrase length.")
                return@launch
            }
            val fileName = suggestedBackupFileName()
            val tempFile = EncryptedBackupManager.saveTempBackupForNearby(context, fileName, bytes)
            val shaHex = EncryptedBackupManager.sha256Hex(bytes)
            val started = meshEngine.sendDirectFileToPeer(
                recipientSignPubKey = peer.publicKeyBase64,
                file = tempFile,
                fileId = "bak_${System.currentTimeMillis()}",
                fileName = fileName,
                mimeType = EncryptedBackupManager.MIME_TYPE,
                subjectFolder = "Backup",
                pageCount = 1,
                fileSha256Hex = shaHex,
                messageId = "bak_msg_${System.currentTimeMillis()}",
            )
            if (started) {
                onResult(true, "Sending encrypted backup directly to ${peer.displayName}…")
            } else {
                onResult(false, "Peer ${peer.displayName} is no longer directly connected.")
            }
        }
    }

    fun restoreBackupFromUri(
        context: Context,
        uri: Uri,
        passphrase: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        viewModelScope.launch {
            val bytes = EncryptedBackupManager.readBackupFromUri(context, uri)
            if (bytes == null) {
                onResult(false, "Could not read selected backup file.")
                return@launch
            }
            restoreBackupBytesInternal(context, bytes, passphrase, onResult)
        }
    }

    fun restoreReceivedNearbyBackup(
        context: Context,
        passphrase: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        val path = _receivedBackupFilePath.value
        if (path.isNullOrBlank()) {
            onResult(false, "No Nearby backup file waiting.")
            return
        }
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { File(path).readBytes() }.getOrNull()
            }
            if (bytes == null) {
                onResult(false, "Received backup file is no longer available.")
                return@launch
            }
            restoreBackupBytesInternal(context, bytes, passphrase) { ok, msg ->
                if (ok) dismissReceivedBackup()
                onResult(ok, msg)
            }
        }
    }

    private suspend fun restoreBackupBytesInternal(
        context: Context,
        bytes: ByteArray,
        passphrase: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        val payload = withContext(Dispatchers.Default) {
            EncryptedBackupManager.decryptBackup(bytes, passphrase)
        }
        if (payload == null) {
            onResult(false, "Wrong passphrase or corrupted backup file.")
            return
        }

        val restoredKeys = cryptoManager.importIdentityKeysetsBase64(
            ed25519Base64 = payload.ed25519KeysetBase64,
            x25519Base64 = payload.x25519KeysetBase64,
        )
        if (restoredKeys == null) {
            onResult(false, "Backup keys could not be verified.")
            return
        }
        _identityKeys.value = restoredKeys

        val friendCode = payload.profile.friendCode.ifBlank {
            cryptoManager.deriveFriendCode(payload.profile.displayName, restoredKeys.ed25519PublicBytes)
        }
        userPrefsRepo.saveProfile(
            displayName = payload.profile.displayName,
            aboutText = payload.profile.aboutText,
            avatarColorIndex = payload.profile.avatarColorIndex,
            photoPath = userPrefs.value.photoPath,
            friendCode = friendCode,
        )
        runCatching { ThemeMode.valueOf(payload.profile.themeMode) }.getOrNull()?.let { userPrefsRepo.setThemeMode(it) }
        runCatching { ChatTextSize.valueOf(payload.profile.chatTextSize) }.getOrNull()?.let { userPrefsRepo.setChatTextSize(it) }
        runCatching { ChatWallpaper.valueOf(payload.profile.chatWallpaper) }.getOrNull()?.let { userPrefsRepo.setChatWallpaper(it) }
        userPrefsRepo.setSendReadReceipts(payload.profile.sendReadReceipts)

        val restoredNotes = withContext(Dispatchers.IO) {
            payload.studyNotes.mapNotNull { snap ->
                val rawBytes = snap.fileBytesBase64?.let {
                    runCatching { java.util.Base64.getUrlDecoder().decode(it) }.getOrNull()
                }
                val savedMeta = if (rawBytes != null) {
                    PdfNotesManager.saveIncomingBytesAsDocument(
                        context = context,
                        fileId = snap.id,
                        rawFileName = snap.fileName,
                        mimeType = snap.mimeType,
                        subjectFolder = snap.subjectFolder,
                        bytes = rawBytes,
                    )
                } else {
                    null
                }
                StudyNoteEntity(
                    id = snap.id,
                    title = snap.title,
                    fileName = snap.fileName,
                    subjectFolder = snap.subjectFolder,
                    mimeType = snap.mimeType,
                    localPath = savedMeta?.localPath ?: "",
                    thumbnailPath = savedMeta?.thumbnailPath,
                    pageCount = savedMeta?.pageCount ?: snap.pageCount,
                    sizeBytes = savedMeta?.sizeBytes ?: snap.sizeBytes,
                    sha256Hex = savedMeta?.sha256Hex ?: snap.sha256Hex,
                    senderName = snap.senderName,
                    conversationId = snap.conversationId,
                    bookmarkedPagesCsv = snap.bookmarkedPagesCsv,
                    isStarred = snap.isStarred,
                    createdAtMillis = snap.createdAtMillis,
                    isDemo = false,
                )
            }
        }

        val convoEntities = payload.conversations.map { c ->
            ConversationEntity(
                id = c.id,
                title = c.title,
                subtitle = c.subtitle,
                friendCode = c.friendCode,
                peerPubKeyBase64 = c.peerPubKeyBase64,
                peerEncPubKeyBase64 = c.peerEncPubKeyBase64,
                type = c.type,
                avatarColorIndex = c.avatarColorIndex,
                presenceState = PresenceState.OFFLINE.name,
                hopCount = 0,
                lastSeenLabel = "restored",
                lastMessagePreview = c.lastMessagePreview,
                lastMessageTimeMillis = c.lastMessageTimeMillis,
                isPinned = c.isPinned,
                isMuted = c.isMuted,
                isArchived = c.isArchived,
                isVerified = c.isVerified,
                isMessageRequest = c.isMessageRequest,
                isBlocked = c.isBlocked,
                groupKeyBase64 = c.groupKeyBase64,
                groupMembersCsv = c.groupMembersCsv,
                channelCreatorPubKey = c.channelCreatorPubKey,
                isChannelOwner = c.isChannelOwner,
                isFollowingChannel = c.isFollowingChannel,
                disappearingTimerSeconds = c.disappearingTimerSeconds,
                isDemo = false,
            )
        }

        val msgEntities = payload.messages.map { m ->
            MessageEntity(
                id = m.id,
                conversationId = m.conversationId,
                senderName = m.senderName,
                isOutgoing = m.isOutgoing,
                kind = m.kind,
                body = m.body,
                timestampMillis = m.timestampMillis,
                deliveryStatus = m.deliveryStatus,
                hopPath = m.hopPath,
                hopCount = m.hopCount,
                replyToSender = m.replyToSender,
                replyToPreview = m.replyToPreview,
                reactionEmoji = m.reactionEmoji,
                isStarred = m.isStarred,
                isForwarded = m.isForwarded,
                isEdited = m.isEdited,
                isDeletedForEveryone = m.isDeletedForEveryone,
                attachmentFileName = m.attachmentFileName,
                attachmentPageCount = m.attachmentPageCount,
                attachmentSizeLabel = m.attachmentSizeLabel,
                attachmentMimeType = m.attachmentMimeType,
                attachmentSubject = m.attachmentSubject,
                pollJson = m.pollJson,
                expiresAtMillis = m.expiresAtMillis,
                isDemo = false,
            )
        }

        chatRepository.restoreFromBackup(
            conversations = convoEntities,
            messages = msgEntities,
            studyNotes = restoredNotes,
            blockedKeys = payload.blockedKeys,
        )

        onResult(
            true,
            "Restored identity $friendCode, ${convoEntities.size} chat(s), ${msgEntities.size} message(s), and ${restoredNotes.size} note(s).",
        )
    }

    fun compactRelayAndPruneExpired(onDone: (String) -> Unit) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            chatRepository.pruneExpiredContent(now)
            val capBytes = userPrefs.value.relayStorageCapMb.toLong() * 1024L * 1024L
            container.relayStore.pruneExpiredAndCap(now, capBytes)
            val snap = meshEngine.snapshot.value
            onDone("Pruned expired data • Relay store: ${snap.relayStoreCount} item(s)")
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceNoteManager.stopPlayback()
        voiceNoteManager.cancelRecording()
    }

    companion object {
        const val EDIT_WINDOW_MS = 15L * 60L * 1000L

        fun canEditMessage(message: MessageEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
            return message.isOutgoing &&
                !message.isDeletedForEveryone &&
                message.kind == MessageKind.TEXT.name &&
                (nowMillis - message.timestampMillis) <= EDIT_WINDOW_MS
        }

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CampusMeshViewModel(
                        container = container,
                        cryptoManager = container.cryptoManager,
                        userPrefsRepo = container.userPrefs,
                        chatRepository = container.chatRepository,
                        meshSimulator = container.meshSimulator,
                        meshEngine = container.meshEngine,
                        voiceNoteManager = container.voiceNoteManager,
                    ) as T
                }
            }
    }
}
