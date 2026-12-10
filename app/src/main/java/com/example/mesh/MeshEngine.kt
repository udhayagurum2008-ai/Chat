package com.example.mesh

import com.example.core.crypto.GroupCrypto
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ConnectedPeer(
    val endpointId: String,
    val shortDeviceId: String,
    val displayName: String,
    val friendCode: String,
    val publicKeyBase64: String,
    val encryptionPublicKeyBase64: String = "",
    val capabilities: String,
    val estimatedReachable: Int,
    val connectedAtMillis: Long,
    val handshakeVerified: Boolean,
)

data class MeshConfig(
    val relayPolicy: RelayPolicy = RelayPolicy.ONLY_WHILE_CHARGING,
    val relayStorageCapBytes: Long = 200L * 1024L * 1024L,
    val maxActiveLinks: Int = 4,
    val syncByteBudget: Int = MeshConstants.DEFAULT_SYNC_BYTE_BUDGET,
)

data class MeshEngineSnapshot(
    val isRunning: Boolean = false,
    val connectedPeers: List<ConnectedPeer> = emptyList(),
    val directNearbyCount: Int = 0,
    val reachableEstimate: Int = 0,
    val outboxCount: Int = 0,
    val relayStoreCount: Int = 0,
    val relayBytesUsed: Long = 0L,
    val dedupeCount: Int = 0,
    val packetsRelayed: Long = 0L,
    val packetsDropped: Long = 0L,
    val lastError: String? = null,
)

data class DeliveryReceiptEvent(
    val originalEnvelopeId: String,
    val conversationId: String?,
    val messageId: String?,
    val status: String,
)

data class EnvelopeDropEvent(
    val envelopeId: String,
    val reason: DropReason,
)

data class FileTransferEvent(
    val fileId: String,
    val fileName: String,
    val mimeType: String,
    val subjectFolder: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val senderName: String,
    val friendCode: String,
    val senderPubKey: String,
    val senderEncPubKey: String,
    val messageId: String,
    val isIncoming: Boolean,
    val isDirectNearby: Boolean,
    val progress: Float,
    val statusText: String,
    val completedBytes: ByteArray? = null,
    val completedFilePath: String? = null,
    val failed: Boolean = false,
    val paused: Boolean = false,
    val hopCount: Int = 1,
)

enum class DropReason {
    OVERSIZED,
    UNSIGNED_OR_INVALID_SIGNATURE,
    BLOCKED_SENDER,
    EXPIRED,
    FUTURE_TIMESTAMP_SKEW,
    RATE_LIMITED,
    DUPLICATE,
    TTL_EXHAUSTED,
    BAD_PROTOCOL_VERSION,
}

class MeshEngine(
    private val transport: MeshTransport,
    private val crypto: MeshSignerVerifier,
    private val dedupeStore: DedupeStore,
    private val relayStore: RelayStore,
    private val outboxStore: OutboxStore,
    private val blockedKeysStore: BlockedKeysStore,
    private val displayNameProvider: () -> String,
    private val friendCodeProvider: () -> String,
    private val isChargingProvider: () -> Boolean = { true },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val stateMutex = Mutex()
    private var config = MeshConfig()
    private var transportJob: Job? = null
    private var rotationJob: Job? = null

    private val peers = ConcurrentHashMap<String, ConnectedPeer>()
    private val peerKnownIds = ConcurrentHashMap<String, MutableSet<String>>()
    private val senderRateBuckets = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val senderChunkRateBuckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    // Phase 4: Chunked relay + direct Nearby FILE transfer tracking
    private val incomingOffers = ConcurrentHashMap<String, Pair<FileOfferPayload, Pair<String, Int>>>()
    private val incomingReassemblers = ConcurrentHashMap<String, ChunkReassembler>()
    private val pendingOrphanChunks = ConcurrentHashMap<String, MutableList<Pair<FileChunk, Int>>>()
    private val incomingDirectMeta = ConcurrentHashMap<Long, WireFrame.FileTransferMeta>()
    private val outgoingDirectMeta = ConcurrentHashMap<Long, WireFrame.FileTransferMeta>()
    private val pausedFileIds = ConcurrentHashMap.newKeySet<String>()
    private val activeNearbyPayloadByFileId = ConcurrentHashMap<String, Long>()

    // Phase 5: Group & verified channel subscription registries
    private val subscribedGroupIds = ConcurrentHashMap.newKeySet<String>()
    private val subscribedChannelCreators = ConcurrentHashMap<String, String>()

    private val _snapshot = MutableStateFlow(MeshEngineSnapshot())
    val snapshot: StateFlow<MeshEngineSnapshot> = _snapshot.asStateFlow()

    private val _deliveredToMe = MutableSharedFlow<MeshEnvelope>(extraBufferCapacity = 64)
    val deliveredToMe: SharedFlow<MeshEnvelope> = _deliveredToMe.asSharedFlow()

    private val _deliveryReceipts = MutableSharedFlow<DeliveryReceiptEvent>(extraBufferCapacity = 64)
    val deliveryReceipts: SharedFlow<DeliveryReceiptEvent> = _deliveryReceipts.asSharedFlow()

    private val _sentIntoMeshEvents = MutableSharedFlow<OutboxItem>(extraBufferCapacity = 64)
    val sentIntoMeshEvents: SharedFlow<OutboxItem> = _sentIntoMeshEvents.asSharedFlow()

    private val _droppedEvents = MutableSharedFlow<EnvelopeDropEvent>(extraBufferCapacity = 64)
    val droppedEvents: SharedFlow<EnvelopeDropEvent> = _droppedEvents.asSharedFlow()

    private val _fileTransferEvents = MutableSharedFlow<FileTransferEvent>(extraBufferCapacity = 128)
    val fileTransferEvents: SharedFlow<FileTransferEvent> = _fileTransferEvents.asSharedFlow()

    fun updateConfig(newConfig: MeshConfig) {
        val clampedLinks = newConfig.maxActiveLinks.coerceIn(3, 5)
        config = newConfig.copy(maxActiveLinks = clampedLinks)
        if (_snapshot.value.isRunning) {
            transport.updateMaxLinks(clampedLinks)
        }
        scope.launch {
            relayStore.pruneExpiredAndCap(clock(), config.relayStorageCapBytes)
            refreshSnapshot()
        }
    }

    suspend fun start() {
        if (_snapshot.value.isRunning) return
        val shortId = crypto.getShortDeviceId()
        val endpointName = EndpointDescriptor(
            shortDeviceId = shortId,
            protocolVersion = MeshConstants.PROTOCOL_VERSION,
            capabilities = "BLE",
        ).encode()

        transportJob?.cancel()
        transportJob = scope.launch {
            transport.events.collect { event -> handleTransportEvent(event) }
        }

        rotationJob?.cancel()
        rotationJob = scope.launch {
            while (isActive) {
                delay(45_000L)
                if (_snapshot.value.isRunning) {
                    relayStore.pruneExpiredAndCap(clock(), config.relayStorageCapBytes)
                    transport.rotateNeighbors()
                    refreshSnapshot()
                }
            }
        }

        transport.start(endpointName, config.maxActiveLinks)
        _snapshot.update { it.copy(isRunning = true, lastError = null) }
        refreshSnapshot()
    }

    fun stop() {
        transportJob?.cancel()
        rotationJob?.cancel()
        transport.stop()
        peers.clear()
        peerKnownIds.clear()
        _snapshot.update {
            it.copy(
                isRunning = false,
                connectedPeers = emptyList(),
                directNearbyCount = 0,
                reachableEstimate = 0,
            )
        }
    }

    /**
     * Signs and enqueues a new outgoing envelope into the Outbox, then attempts immediate
     * push to connected verified neighbors.
     */
    suspend fun enqueueOutgoing(
        type: EnvelopeType,
        recipientId: String,
        payload: String,
        conversationId: String = "",
        messageId: String = "",
        ttl: Int = MeshConstants.DEFAULT_TTL,
        priority: Int = type.defaultPriority,
        lifetimeMs: Long = MeshConstants.DEFAULT_ENVELOPE_LIFETIME_MS,
        explicitId: String? = null,
    ): MeshEnvelope {
        val now = clock()
        val pubKey = crypto.getPublicKeyBase64()
        val unsigned = MeshEnvelope(
            id = explicitId ?: UUID.randomUUID().toString(),
            type = type,
            senderPubKey = pubKey,
            recipientId = recipientId,
            createdAt = now,
            expiresAt = now + lifetimeMs,
            ttl = ttl,
            priority = priority,
            payload = payload,
        )
        val signature = crypto.signBase64(unsigned.canonicalSignableBytes())
        val signed = unsigned.copy(signature = signature)

        dedupeStore.record(signed.id, now)
        val item = OutboxItem(
            envelope = signed,
            conversationId = conversationId,
            messageId = messageId,
            sentIntoMesh = false,
        )
        outboxStore.enqueue(item)
        pushEnvelopeToEligiblePeers(signed, excludeEndpointId = null, outboxItem = item)
        refreshSnapshot()
        return signed
    }

    /**
     * Encrypts [dmPayload] using recipient's X25519/HPKE key when available so relay phones cannot read it,
     * then signs and enqueues into the Outbox.
     */
    suspend fun enqueueEncryptedDm(
        recipientSignPubKey: String,
        recipientEncPubKey: String?,
        dmPayload: DmPayload,
        conversationId: String,
        messageId: String,
    ): MeshEnvelope {
        val myEncKey = crypto.getEncryptionPublicKeyBase64()
        val payloadWithKey = if (dmPayload.senderEncPubKey.isBlank() && myEncKey.isNotBlank()) {
            dmPayload.copy(senderEncPubKey = myEncKey)
        } else {
            dmPayload
        }
        val clearJson = WireCodec.json.encodeToString(DmPayload.serializer(), payloadWithKey)
        val wirePayload = if (!recipientEncPubKey.isNullOrBlank()) {
            val encrypted = crypto.encryptForPeerBase64(
                recipientEncPubKeyBase64 = recipientEncPubKey,
                plaintext = clearJson.toByteArray(Charsets.UTF_8),
                contextInfo = "CMESH_DM|$recipientSignPubKey".toByteArray(Charsets.UTF_8),
            )
            if (encrypted != null) "${MeshConstants.HPKE_PAYLOAD_PREFIX}$encrypted" else clearJson
        } else {
            clearJson
        }
        return enqueueOutgoing(
            type = EnvelopeType.DM,
            recipientId = recipientSignPubKey,
            payload = wirePayload,
            conversationId = conversationId,
            messageId = messageId,
        )
    }

    /**
     * Decrypts an incoming DM envelope payload (HPKE-encrypted or legacy plaintext fallback for tests).
     * Returns null if ciphertext cannot be decrypted by this device's private X25519 key.
     */
    suspend fun decodeIncomingDmPayload(envelope: MeshEnvelope): DmPayload? {
        val raw = envelope.payload
        val jsonText = if (raw.startsWith(MeshConstants.HPKE_PAYLOAD_PREFIX)) {
            val b64 = raw.removePrefix(MeshConstants.HPKE_PAYLOAD_PREFIX)
            val contextInfo = "CMESH_DM|${envelope.recipientId}".toByteArray(Charsets.UTF_8)
            val plainBytes = crypto.decryptFromPeerBase64(b64, contextInfo) ?: return null
            plainBytes.toString(Charsets.UTF_8)
        } else {
            raw
        }
        return runCatching { WireCodec.json.decodeFromString<DmPayload>(jsonText) }.getOrNull()
    }

    // ── Phase 5: Encrypted Groups (AES-256-GCM), Verified Channels, 24h Statuses & Priority SOS ──

    fun syncSubscriptions(groupIds: Set<String>, channelCreators: Map<String, String>) {
        subscribedGroupIds.clear()
        subscribedGroupIds.addAll(groupIds)
        subscribedChannelCreators.clear()
        subscribedChannelCreators.putAll(channelCreators)
    }

    fun subscribeToGroup(groupId: String) {
        if (groupId.isNotBlank()) subscribedGroupIds.add(groupId)
    }

    fun registerChannelCreator(channelId: String, creatorPubKey: String) {
        if (channelId.isNotBlank() && creatorPubKey.isNotBlank()) {
            subscribedChannelCreators[channelId] = creatorPubKey
        }
    }

    /**
     * Encrypts [payload] with the group's shared AES-256-GCM key so relay phones cannot read it,
     * then signs and enqueues as an [EnvelopeType.GROUP] packet.
     */
    suspend fun enqueueEncryptedGroupMessage(
        groupId: String,
        groupKeyBase64: String,
        payload: GroupMessagePayload,
        conversationId: String,
        messageId: String,
    ): MeshEnvelope? {
        val clearJson = WireCodec.json.encodeToString(GroupMessagePayload.serializer(), payload)
        val wirePayload = GroupCrypto.encrypt(
            groupKeyBase64 = groupKeyBase64,
            groupId = groupId,
            plaintext = clearJson.toByteArray(Charsets.UTF_8),
        ) ?: return null
        return enqueueOutgoing(
            type = EnvelopeType.GROUP,
            recipientId = groupId,
            payload = wirePayload,
            conversationId = conversationId,
            messageId = messageId,
            priority = EnvelopeType.GROUP.defaultPriority,
        )
    }

    fun decodeIncomingGroupPayload(
        envelope: MeshEnvelope,
        groupKeyBase64: String,
    ): GroupMessagePayload? {
        if (groupKeyBase64.isBlank()) return null
        val plainBytes = GroupCrypto.decrypt(
            groupKeyBase64 = groupKeyBase64,
            groupId = envelope.recipientId,
            wirePayload = envelope.payload,
        ) ?: return null
        return runCatching {
            WireCodec.json.decodeFromString<GroupMessagePayload>(plainBytes.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    /**
     * Signs and broadcasts a public verified channel post using the creator's Ed25519 key.
     */
    suspend fun enqueueChannelPost(
        channelId: String,
        payload: ChannelPostPayload,
        conversationId: String,
        messageId: String,
    ): MeshEnvelope {
        val jsonText = WireCodec.json.encodeToString(ChannelPostPayload.serializer(), payload)
        return enqueueOutgoing(
            type = EnvelopeType.CHANNEL,
            recipientId = channelId,
            payload = jsonText,
            conversationId = conversationId,
            messageId = messageId,
            priority = EnvelopeType.CHANNEL.defaultPriority,
        )
    }

    /**
     * Broadcasts a 24-hour expiring campus Status update across the mesh.
     */
    suspend fun enqueueStatusUpdate(payload: StatusUpdatePayload): MeshEnvelope {
        val jsonText = WireCodec.json.encodeToString(StatusUpdatePayload.serializer(), payload)
        return enqueueOutgoing(
            type = EnvelopeType.STATUS,
            recipientId = "*",
            payload = jsonText,
            ttl = MeshConstants.DEFAULT_TTL,
            priority = EnvelopeType.STATUS.defaultPriority,
            lifetimeMs = MeshConstants.DEFAULT_ENVELOPE_LIFETIME_MS,
            explicitId = payload.statusId,
        )
    }

    /**
     * Broadcasts a highest-priority (100) Campus SOS alert across all connected peers.
     */
    suspend fun enqueueSosAlert(payload: SosAlertPayload): MeshEnvelope {
        val jsonText = WireCodec.json.encodeToString(SosAlertPayload.serializer(), payload)
        return enqueueOutgoing(
            type = EnvelopeType.SOS,
            recipientId = "*",
            payload = jsonText,
            ttl = MeshConstants.DEFAULT_TTL,
            priority = EnvelopeType.SOS.defaultPriority,
            lifetimeMs = 4L * 60L * 60L * 1000L,
            explicitId = payload.alertId,
        )
    }

    /**
     * Phase 4: Sends a small file (<= 2 MB) via encrypted multi-hop FILE_OFFER + FILE_CHUNK envelopes.
     * Each chunk is HPKE-encrypted for the recipient when their X25519 key is known, so intermediate
     * relay phones pass chunks along without being able to read them.
     */
    suspend fun sendChunkedFileRelay(
        recipientSignPubKey: String,
        recipientEncPubKey: String?,
        offer: FileOfferPayload,
        fileBytes: ByteArray,
        conversationId: String,
        messageId: String,
        onChunkProgress: suspend (sentChunks: Int, totalChunks: Int) -> Unit = { _, _ -> },
    ): Boolean {
        if (fileBytes.size > MeshConstants.MAX_CHUNK_RELAY_BYTES) return false
        pausedFileIds.remove(offer.fileId)

        val chunks = FileChunker.split(offer.fileId, fileBytes, MeshConstants.CHUNK_SIZE_BYTES)
        val finalOffer = offer.copy(
            totalChunks = chunks.size,
            fileSha256Hex = FileChunker.sha256Hex(fileBytes),
            senderEncPubKey = crypto.getEncryptionPublicKeyBase64(),
            transportMode = "CHUNKED_RELAY",
        )
        val offerJson = WireCodec.json.encodeToString(FileOfferPayload.serializer(), finalOffer)
        val offerWire = encryptPayloadIfPossible(recipientSignPubKey, recipientEncPubKey, "CMESH_FILE_OFFER", offerJson)
        enqueueOutgoing(
            type = EnvelopeType.FILE_OFFER,
            recipientId = recipientSignPubKey,
            payload = offerWire,
            conversationId = conversationId,
            messageId = messageId,
            priority = EnvelopeType.FILE_OFFER.defaultPriority,
        )

        for (chunk in chunks) {
            if (pausedFileIds.contains(offer.fileId)) {
                return false
            }
            val chunkJson = WireCodec.json.encodeToString(FileChunk.serializer(), chunk)
            val chunkWire = encryptPayloadIfPossible(recipientSignPubKey, recipientEncPubKey, "CMESH_FILE_CHUNK", chunkJson)
            enqueueOutgoing(
                type = EnvelopeType.FILE_CHUNK,
                recipientId = recipientSignPubKey,
                payload = chunkWire,
                conversationId = conversationId,
                messageId = messageId,
                priority = EnvelopeType.FILE_CHUNK.defaultPriority,
            )
            onChunkProgress(chunk.chunkIndex + 1, chunks.size)
        }
        return true
    }

    /**
     * Phase 4: Sends a file directly over a Nearby Connections high-bandwidth FILE payload
     * (automatically upgraded to Wi-Fi Direct when peers are in range).
     */
    suspend fun sendDirectFileToPeer(
        recipientSignPubKey: String,
        file: File,
        fileId: String,
        fileName: String,
        mimeType: String,
        subjectFolder: String,
        pageCount: Int,
        fileSha256Hex: String,
        messageId: String,
    ): Boolean {
        val peer = peers.values.firstOrNull {
            it.handshakeVerified && it.publicKeyBase64 == recipientSignPubKey
        } ?: return false

        val payloadId = transport.sendFile(peer.endpointId, file) ?: return false
        activeNearbyPayloadByFileId[fileId] = payloadId
        val meta = WireFrame.FileTransferMeta(
            nearbyPayloadId = payloadId,
            fileId = fileId,
            fileName = fileName,
            mimeType = mimeType,
            subjectFolder = subjectFolder,
            sizeBytes = file.length(),
            pageCount = pageCount,
            fileSha256Hex = fileSha256Hex,
            senderName = displayNameProvider().ifBlank { "Student" },
            friendCode = friendCodeProvider(),
            senderPubKey = crypto.getPublicKeyBase64(),
            senderEncPubKey = crypto.getEncryptionPublicKeyBase64(),
            messageId = messageId,
        )
        outgoingDirectMeta[payloadId] = meta
        transport.sendBytes(peer.endpointId, WireCodec.encodeFrame(meta))
        return true
    }

    fun pauseFileTransfer(fileId: String) {
        pausedFileIds.add(fileId)
        activeNearbyPayloadByFileId.remove(fileId)?.let { payloadId ->
            transport.cancelPayload(payloadId)
        }
    }

    fun resumeFileTransfer(fileId: String) {
        pausedFileIds.remove(fileId)
    }

    fun isPeerDirectlyConnected(peerSignPubKey: String): Boolean =
        peers.values.any { it.handshakeVerified && it.publicKeyBase64 == peerSignPubKey }

    private suspend fun encryptPayloadIfPossible(
        recipientSignPubKey: String,
        recipientEncPubKey: String?,
        domain: String,
        clearJson: String,
    ): String {
        if (recipientEncPubKey.isNullOrBlank()) return clearJson
        val encrypted = crypto.encryptForPeerBase64(
            recipientEncPubKeyBase64 = recipientEncPubKey,
            plaintext = clearJson.toByteArray(Charsets.UTF_8),
            contextInfo = "$domain|$recipientSignPubKey".toByteArray(Charsets.UTF_8),
        )
        return if (encrypted != null) "${MeshConstants.HPKE_PAYLOAD_PREFIX}$encrypted" else clearJson
    }

    private suspend fun decryptPayloadIfNeeded(
        envelope: MeshEnvelope,
        domain: String,
    ): String? {
        val raw = envelope.payload
        return if (raw.startsWith(MeshConstants.HPKE_PAYLOAD_PREFIX)) {
            val b64 = raw.removePrefix(MeshConstants.HPKE_PAYLOAD_PREFIX)
            val contextInfo = "$domain|${envelope.recipientId}".toByteArray(Charsets.UTF_8)
            crypto.decryptFromPeerBase64(b64, contextInfo)?.toString(Charsets.UTF_8)
        } else {
            raw
        }
    }

    suspend fun sendReadReceipt(originalEnvelopeId: String, senderPubKey: String) {
        if (originalEnvelopeId.isBlank() || senderPubKey.isBlank()) return
        val myPub = crypto.getPublicKeyBase64()
        val payloadJson = WireCodec.json.encodeToString(
            ReceiptPayload.serializer(),
            ReceiptPayload(
                originalEnvelopeId = originalEnvelopeId,
                recipientPubKey = myPub,
                deliveredAt = clock(),
                status = "READ",
            ),
        )
        enqueueOutgoing(
            type = EnvelopeType.RECEIPT,
            recipientId = senderPubKey,
            payload = payloadJson,
            ttl = MeshConstants.DEFAULT_TTL,
            priority = EnvelopeType.RECEIPT.defaultPriority,
        )
    }

    suspend fun sendTypingIndicator(recipientPubKey: String, isTyping: Boolean) {
        if (recipientPubKey.isBlank()) return
        val payloadJson = WireCodec.json.encodeToString(
            PresencePayload.serializer(),
            PresencePayload(
                displayName = displayNameProvider().ifBlank { "Student" },
                friendCode = friendCodeProvider(),
                isTyping = isTyping,
                senderEncPubKey = crypto.getEncryptionPublicKeyBase64(),
            ),
        )
        enqueueOutgoing(
            type = EnvelopeType.PRESENCE,
            recipientId = recipientPubKey,
            payload = payloadJson,
            ttl = 3,
            priority = EnvelopeType.PRESENCE.defaultPriority,
            lifetimeMs = 15_000L,
        )
    }

    suspend fun blockPeerKey(publicKeyBase64: String) {
        if (publicKeyBase64.isBlank()) return
        blockedKeysStore.block(publicKeyBase64)
        peers.entries
            .filter { it.value.publicKeyBase64 == publicKeyBase64 }
            .forEach { (epId, _) ->
                peers.remove(epId)
                peerKnownIds.remove(epId)
                transport.disconnect(epId)
            }
        refreshSnapshot()
    }

    /**
     * Directly injects an envelope as if received from [fromEndpointId]. Exposed for deterministic tests.
     */
    suspend fun processIncomingEnvelope(
        envelope: MeshEnvelope,
        fromEndpointId: String,
    ): Boolean = stateMutex.withLock {
        val now = clock()
        val bytes = WireCodec.encodeEnvelope(envelope).toByteArray(Charsets.UTF_8)

        // 1. Size cap
        if (bytes.size > MeshConstants.MAX_ENVELOPE_BYTES) {
            recordDrop(envelope.id, DropReason.OVERSIZED)
            return@withLock false
        }

        // 2. Blocked sender check
        if (blockedKeysStore.isBlocked(envelope.senderPubKey)) {
            recordDrop(envelope.id, DropReason.BLOCKED_SENDER)
            return@withLock false
        }

        // 3. Signature verification (must happen BEFORE storing or relaying)
        if (envelope.signature.isBlank() ||
            !crypto.verifyBase64(
                envelope.senderPubKey,
                envelope.signature,
                envelope.canonicalSignableBytes(),
            )
        ) {
            recordDrop(envelope.id, DropReason.UNSIGNED_OR_INVALID_SIGNATURE)
            return@withLock false
        }

        // 4. Expiry & future timestamp skew (> 5 minutes)
        if (envelope.expiresAt <= now) {
            recordDrop(envelope.id, DropReason.EXPIRED)
            return@withLock false
        }
        if (envelope.createdAt > now + MeshConstants.MAX_FUTURE_SKEW_MS) {
            recordDrop(envelope.id, DropReason.FUTURE_TIMESTAMP_SKEW)
            return@withLock false
        }

        // 5. Dedupe check (persisted 10,000 IDs)
        peerKnownIds.computeIfAbsent(fromEndpointId) { ConcurrentHashMap.newKeySet() }
            .add(envelope.id)
        if (dedupeStore.contains(envelope.id)) {
            recordDrop(envelope.id, DropReason.DUPLICATE)
            return@withLock false
        }

        // 6. Per-sender rate limit (10 items/min for messages, dedicated burst for chunked files)
        if (!allowSenderRate(envelope.senderPubKey, envelope.type, now)) {
            recordDrop(envelope.id, DropReason.RATE_LIMITED)
            return@withLock false
        }

        // Accept and record in dedupe
        dedupeStore.record(envelope.id, now)

        val myPubKey = crypto.getPublicKeyBase64()

        // 7. Handle signed RECEIPT: notify local outbox + drop relayed copies to save storage!
        if (envelope.type == EnvelopeType.RECEIPT) {
            val receipt = runCatching {
                WireCodec.json.decodeFromString<ReceiptPayload>(envelope.payload)
            }.getOrNull()
            if (receipt != null) {
                // Relays immediately drop their stored copy once a verified receipt arrives
                relayStore.remove(receipt.originalEnvelopeId)
                val outboxMatch = outboxStore.getByEnvelopeId(receipt.originalEnvelopeId)
                if (outboxMatch != null) {
                    outboxStore.remove(receipt.originalEnvelopeId)
                    _deliveryReceipts.tryEmit(
                        DeliveryReceiptEvent(
                            originalEnvelopeId = receipt.originalEnvelopeId,
                            conversationId = outboxMatch.conversationId,
                            messageId = outboxMatch.messageId,
                            status = receipt.status,
                        ),
                    )
                }
            }
        }

        // 7b. Reject spoofed channel posts if we know the verified creator key for this channel
        if (envelope.type == EnvelopeType.CHANNEL) {
            val expectedCreator = subscribedChannelCreators[envelope.recipientId]
            if (!expectedCreator.isNullOrBlank() && envelope.senderPubKey != expectedCreator) {
                recordDrop(envelope.id, DropReason.UNSIGNED_OR_INVALID_SIGNATURE)
                return@withLock false
            }
        }

        // 8. Deliver locally if addressed to us (or subscribed group / broadcast / channel / status / SOS)
        val addressedToMe = envelope.recipientId == myPubKey ||
            envelope.recipientId == "*" ||
            envelope.type == EnvelopeType.SOS ||
            envelope.type == EnvelopeType.STATUS ||
            envelope.type == EnvelopeType.CHANNEL ||
            (envelope.type == EnvelopeType.GROUP && envelope.recipientId in subscribedGroupIds)

        if (addressedToMe) {
            when (envelope.type) {
                EnvelopeType.FILE_OFFER -> handleIncomingFileOfferEnvelope(envelope)
                EnvelopeType.FILE_CHUNK -> handleIncomingFileChunkEnvelope(envelope)
                else -> _deliveredToMe.tryEmit(envelope)
            }
            if ((envelope.type == EnvelopeType.DM || envelope.type == EnvelopeType.FILE_OFFER) &&
                envelope.senderPubKey != myPubKey
            ) {
                emitSignedReceipt(envelope)
            }
        }

        // 9. Epidemic multi-hop relay with TTL decrement, suppression, and "Help the mesh" policy
        val shouldRelay = (!addressedToMe ||
            envelope.type == EnvelopeType.SOS ||
            envelope.type == EnvelopeType.RECEIPT ||
            envelope.type == EnvelopeType.GROUP ||
            envelope.type == EnvelopeType.CHANNEL ||
            envelope.type == EnvelopeType.STATUS)
        if (shouldRelay) {
            if (envelope.ttl <= 1) {
                recordDrop(envelope.id, DropReason.TTL_EXHAUSTED)
            } else if (canRelayForOthers()) {
                val decremented = envelope.copy(ttl = envelope.ttl - 1)
                relayStore.put(decremented, bytes.size, now)
                relayStore.pruneExpiredAndCap(now, config.relayStorageCapBytes)
                val forwarded = pushEnvelopeToEligiblePeers(decremented, excludeEndpointId = fromEndpointId, outboxItem = null)
                if (forwarded > 0) {
                    _snapshot.update { it.copy(packetsRelayed = it.packetsRelayed + forwarded) }
                }
            }
        }

        refreshSnapshot()
        return@withLock true
    }

    private suspend fun handleTransportEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.PeerDiscovered -> {
                // Handled by transport auto-connect up to maxActiveLinks
            }
            is TransportEvent.PeerConnected -> {
                peerKnownIds[event.endpointId] = ConcurrentHashMap.newKeySet()
                sendSignedHello(event.endpointId)
            }
            is TransportEvent.PeerDisconnected -> {
                peers.remove(event.endpointId)
                peerKnownIds.remove(event.endpointId)
                refreshSnapshot()
            }
            is TransportEvent.BytesReceived -> {
                val frame = WireCodec.decodeFrame(event.bytes) ?: return
                handleWireFrame(event.endpointId, frame)
            }
            is TransportEvent.FileTransferProgress -> {
                handleDirectFileProgress(event)
            }
            is TransportEvent.TransportError -> {
                _snapshot.update { it.copy(lastError = event.message) }
            }
        }
    }

    private suspend fun handleWireFrame(endpointId: String, frame: WireFrame) {
        when (frame) {
            is WireFrame.Hello -> handleHello(endpointId, frame)
            is WireFrame.InventoryDigest -> handleInventoryDigest(endpointId, frame)
            is WireFrame.RequestMissing -> handleRequestMissing(endpointId, frame)
            is WireFrame.EnvelopePacket -> {
                val peer = peers[endpointId]
                if (peer == null || !peer.handshakeVerified) return
                processIncomingEnvelope(frame.envelope, endpointId)
            }
            is WireFrame.FileTransferMeta -> {
                val peer = peers[endpointId]
                if (peer == null || !peer.handshakeVerified) return
                if (blockedKeysStore.isBlocked(frame.senderPubKey)) return
                incomingDirectMeta[frame.nearbyPayloadId] = frame
                activeNearbyPayloadByFileId[frame.fileId] = frame.nearbyPayloadId
                _fileTransferEvents.tryEmit(
                    FileTransferEvent(
                        fileId = frame.fileId,
                        fileName = frame.fileName,
                        mimeType = frame.mimeType,
                        subjectFolder = frame.subjectFolder,
                        sizeBytes = frame.sizeBytes,
                        pageCount = frame.pageCount,
                        senderName = frame.senderName,
                        friendCode = frame.friendCode,
                        senderPubKey = frame.senderPubKey,
                        senderEncPubKey = frame.senderEncPubKey,
                        messageId = frame.messageId,
                        isIncoming = true,
                        isDirectNearby = true,
                        progress = 0f,
                        statusText = "Receiving over Wi-Fi Direct…",
                        hopCount = 1,
                    ),
                )
            }
        }
    }

    private suspend fun handleIncomingFileOfferEnvelope(envelope: MeshEnvelope) {
        val clear = decryptPayloadIfNeeded(envelope, "CMESH_FILE_OFFER") ?: return
        val offer = runCatching { WireCodec.json.decodeFromString<FileOfferPayload>(clear) }.getOrNull() ?: return
        val hops = (MeshConstants.DEFAULT_TTL - envelope.ttl + 1).coerceAtLeast(1)
        incomingOffers[offer.fileId] = offer to (envelope.senderPubKey to hops)
        val reassembler = incomingReassemblers.computeIfAbsent(offer.fileId) {
            ChunkReassembler(
                fileId = offer.fileId,
                totalChunks = offer.totalChunks,
                expectedFileSha256Hex = offer.fileSha256Hex,
            )
        }
        _fileTransferEvents.tryEmit(
            FileTransferEvent(
                fileId = offer.fileId,
                fileName = offer.fileName,
                mimeType = offer.mimeType,
                subjectFolder = offer.subjectFolder,
                sizeBytes = offer.sizeBytes,
                pageCount = offer.pageCount,
                senderName = offer.senderName,
                friendCode = offer.friendCode,
                senderPubKey = envelope.senderPubKey,
                senderEncPubKey = offer.senderEncPubKey,
                messageId = offer.messageId,
                isIncoming = true,
                isDirectNearby = false,
                progress = reassembler.progressFraction(),
                statusText = "Receiving via mesh (${offer.totalChunks} chunks)…",
                hopCount = hops,
            ),
        )
        // Replay any chunks that arrived slightly before the offer
        val orphans = pendingOrphanChunks.remove(offer.fileId).orEmpty()
        for ((chunk, chunkHops) in orphans) {
            applyIncomingChunk(offer, envelope.senderPubKey, chunkHops, reassembler, chunk)
        }
    }

    private suspend fun handleIncomingFileChunkEnvelope(envelope: MeshEnvelope) {
        val clear = decryptPayloadIfNeeded(envelope, "CMESH_FILE_CHUNK") ?: return
        val chunk = runCatching { WireCodec.json.decodeFromString<FileChunk>(clear) }.getOrNull() ?: return
        val hops = (MeshConstants.DEFAULT_TTL - envelope.ttl + 1).coerceAtLeast(1)
        val offerPair = incomingOffers[chunk.fileId]
        val reassembler = incomingReassemblers[chunk.fileId]
        if (offerPair == null || reassembler == null) {
            pendingOrphanChunks.computeIfAbsent(chunk.fileId) { mutableListOf() }.add(chunk to hops)
            return
        }
        val (offer, meta) = offerPair
        applyIncomingChunk(offer, meta.first, hops, reassembler, chunk)
    }

    private fun applyIncomingChunk(
        offer: FileOfferPayload,
        senderPubKey: String,
        hops: Int,
        reassembler: ChunkReassembler,
        chunk: FileChunk,
    ) {
        if (pausedFileIds.contains(offer.fileId)) return
        when (reassembler.addChunk(chunk)) {
            ChunkAcceptResult.ACCEPTED_IN_PROGRESS -> {
                val pct = (reassembler.progressFraction() * 100f).toInt()
                _fileTransferEvents.tryEmit(
                    FileTransferEvent(
                        fileId = offer.fileId,
                        fileName = offer.fileName,
                        mimeType = offer.mimeType,
                        subjectFolder = offer.subjectFolder,
                        sizeBytes = offer.sizeBytes,
                        pageCount = offer.pageCount,
                        senderName = offer.senderName,
                        friendCode = offer.friendCode,
                        senderPubKey = senderPubKey,
                        senderEncPubKey = offer.senderEncPubKey,
                        messageId = offer.messageId,
                        isIncoming = true,
                        isDirectNearby = false,
                        progress = reassembler.progressFraction(),
                        statusText = "Receiving chunked mesh ($pct%)",
                        hopCount = hops,
                    ),
                )
            }
            ChunkAcceptResult.COMPLETED_VERIFIED -> {
                val fullBytes = reassembler.assembledBytes
                incomingReassemblers.remove(offer.fileId)
                incomingOffers.remove(offer.fileId)
                _fileTransferEvents.tryEmit(
                    FileTransferEvent(
                        fileId = offer.fileId,
                        fileName = offer.fileName,
                        mimeType = offer.mimeType,
                        subjectFolder = offer.subjectFolder,
                        sizeBytes = fullBytes?.size?.toLong() ?: offer.sizeBytes,
                        pageCount = offer.pageCount,
                        senderName = offer.senderName,
                        friendCode = offer.friendCode,
                        senderPubKey = senderPubKey,
                        senderEncPubKey = offer.senderEncPubKey,
                        messageId = offer.messageId,
                        isIncoming = true,
                        isDirectNearby = false,
                        progress = 1f,
                        statusText = "Verified SHA-256 • Saved",
                        completedBytes = fullBytes,
                        hopCount = hops,
                    ),
                )
            }
            ChunkAcceptResult.REJECTED_BAD_FILE_HASH -> {
                incomingReassemblers.remove(offer.fileId)
                _fileTransferEvents.tryEmit(
                    FileTransferEvent(
                        fileId = offer.fileId,
                        fileName = offer.fileName,
                        mimeType = offer.mimeType,
                        subjectFolder = offer.subjectFolder,
                        sizeBytes = offer.sizeBytes,
                        pageCount = offer.pageCount,
                        senderName = offer.senderName,
                        friendCode = offer.friendCode,
                        senderPubKey = senderPubKey,
                        senderEncPubKey = offer.senderEncPubKey,
                        messageId = offer.messageId,
                        isIncoming = true,
                        isDirectNearby = false,
                        progress = 0f,
                        statusText = "Checksum mismatch — tap retry",
                        failed = true,
                        hopCount = hops,
                    ),
                )
            }
            else -> Unit
        }
    }

    private fun handleDirectFileProgress(event: TransportEvent.FileTransferProgress) {
        val meta = if (event.isIncoming) {
            incomingDirectMeta[event.payloadId]
        } else {
            outgoingDirectMeta[event.payloadId]
        } ?: return

        val progress = if (event.totalBytes > 0L) {
            (event.bytesTransferred.toFloat() / event.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val pct = (progress * 100f).toInt()
        val isDone = !event.failed && !event.canceled &&
            (event.completedFilePath != null || (!event.isIncoming && progress >= 0.999f))

        if (isDone || event.failed || event.canceled) {
            if (event.isIncoming) incomingDirectMeta.remove(event.payloadId) else outgoingDirectMeta.remove(event.payloadId)
            activeNearbyPayloadByFileId.remove(meta.fileId)
        }

        // Verify SHA-256 on completed incoming direct Nearby file
        var hashValid = true
        if (event.isIncoming && event.completedFilePath != null && meta.fileSha256Hex.isNotBlank()) {
            val file = File(event.completedFilePath)
            if (file.exists()) {
                val actualHash = runCatching { FileChunker.sha256Hex(file.readBytes()) }.getOrDefault("")
                if (actualHash != meta.fileSha256Hex) {
                    hashValid = false
                    file.delete()
                }
            }
        }

        val statusText = when {
            event.canceled -> "Paused / canceled"
            event.failed || !hashValid -> if (!hashValid) "Checksum mismatch" else "Transfer failed — tap retry"
            isDone && event.isIncoming -> "Verified SHA-256 • Direct Wi-Fi"
            isDone -> "Sent directly via Wi-Fi Direct"
            event.isIncoming -> "Receiving via Wi-Fi Direct ($pct%)"
            else -> "Sending via Wi-Fi Direct ($pct%)"
        }

        _fileTransferEvents.tryEmit(
            FileTransferEvent(
                fileId = meta.fileId,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                subjectFolder = meta.subjectFolder,
                sizeBytes = meta.sizeBytes,
                pageCount = meta.pageCount,
                senderName = meta.senderName,
                friendCode = meta.friendCode,
                senderPubKey = meta.senderPubKey,
                senderEncPubKey = meta.senderEncPubKey,
                messageId = meta.messageId,
                isIncoming = event.isIncoming,
                isDirectNearby = true,
                progress = if (isDone && hashValid) 1f else progress,
                statusText = statusText,
                completedFilePath = if (hashValid) event.completedFilePath else null,
                failed = event.failed || !hashValid,
                paused = event.canceled,
                hopCount = 1,
            ),
        )
    }

    private suspend fun sendSignedHello(endpointId: String) {
        val now = clock()
        val pubKey = crypto.getPublicKeyBase64()
        val shortId = crypto.getShortDeviceId()
        val unsignedHello = WireFrame.Hello(
            protocolVersion = MeshConstants.PROTOCOL_VERSION,
            shortDeviceId = shortId,
            displayName = displayNameProvider().ifBlank { "Student" },
            friendCode = friendCodeProvider().ifBlank { "MESH-$shortId" },
            senderPubKey = pubKey,
            senderEncPubKey = crypto.getEncryptionPublicKeyBase64(),
            capabilities = "BLE",
            estimatedReachable = (peers.size + 1),
            timestampMillis = now,
            signature = "",
        )
        val sig = crypto.signBase64(unsignedHello.canonicalSignableBytes())
        val signedHello = unsignedHello.copy(signature = sig)
        transport.sendBytes(endpointId, WireCodec.encodeFrame(signedHello))
    }

    private suspend fun handleHello(endpointId: String, hello: WireFrame.Hello) {
        if (hello.protocolVersion != MeshConstants.PROTOCOL_VERSION) {
            recordDrop("hello_$endpointId", DropReason.BAD_PROTOCOL_VERSION)
            transport.disconnect(endpointId)
            return
        }
        if (blockedKeysStore.isBlocked(hello.senderPubKey)) {
            recordDrop("hello_$endpointId", DropReason.BLOCKED_SENDER)
            transport.disconnect(endpointId)
            return
        }
        val sigValid = crypto.verifyBase64(
            hello.senderPubKey,
            hello.signature,
            hello.canonicalSignableBytes(),
        )
        if (!sigValid) {
            recordDrop("hello_$endpointId", DropReason.UNSIGNED_OR_INVALID_SIGNATURE)
            transport.disconnect(endpointId)
            return
        }

        peers[endpointId] = ConnectedPeer(
            endpointId = endpointId,
            shortDeviceId = hello.shortDeviceId,
            displayName = hello.displayName,
            friendCode = hello.friendCode,
            publicKeyBase64 = hello.senderPubKey,
            encryptionPublicKeyBase64 = hello.senderEncPubKey,
            capabilities = hello.capabilities,
            estimatedReachable = hello.estimatedReachable.coerceAtLeast(1),
            connectedAtMillis = clock(),
            handshakeVerified = true,
        )
        refreshSnapshot()
        sendInventoryDigest(endpointId)
    }

    private suspend fun sendInventoryDigest(endpointId: String) {
        val now = clock()
        val outboxIds = outboxStore.getPending(now).map { it.envelope.id }
        val relayIds = if (canRelayForOthers()) {
            relayStore.getAllValid(now).map { it.id }
        } else {
            emptyList()
        }
        val combined = (outboxIds + relayIds).distinct().take(500)
        if (combined.isNotEmpty()) {
            transport.sendBytes(endpointId, WireCodec.encodeFrame(WireFrame.InventoryDigest(combined)))
        }
    }

    private suspend fun handleInventoryDigest(endpointId: String, digest: WireFrame.InventoryDigest) {
        val peer = peers[endpointId]
        if (peer == null || !peer.handshakeVerified) return

        val knownSet = peerKnownIds.computeIfAbsent(endpointId) { ConcurrentHashMap.newKeySet() }
        knownSet.addAll(digest.envelopeIds)

        val missing = mutableListOf<String>()
        for (id in digest.envelopeIds) {
            if (!dedupeStore.contains(id)) {
                missing.add(id)
            }
        }
        if (missing.isNotEmpty()) {
            transport.sendBytes(endpointId, WireCodec.encodeFrame(WireFrame.RequestMissing(missing)))
        }
    }

    private suspend fun handleRequestMissing(endpointId: String, request: WireFrame.RequestMissing) {
        val peer = peers[endpointId]
        if (peer == null || !peer.handshakeVerified) return

        val now = clock()
        val candidates = mutableListOf<Pair<MeshEnvelope, OutboxItem?>>()
        for (id in request.envelopeIds) {
            val outboxItem = outboxStore.getByEnvelopeId(id)
            if (outboxItem != null && outboxItem.envelope.expiresAt > now) {
                candidates.add(outboxItem.envelope to outboxItem)
                continue
            }
            val relayed = relayStore.get(id)
            if (relayed != null && relayed.expiresAt > now) {
                candidates.add(relayed to null)
            }
        }

        // Priority DESC, oldest first, strictly within byte budget
        val sorted = candidates.sortedWith(
            compareByDescending<Pair<MeshEnvelope, OutboxItem?>> { it.first.priority }
                .thenBy { it.first.createdAt },
        )

        var bytesSent = 0
        val knownSet = peerKnownIds.computeIfAbsent(endpointId) { ConcurrentHashMap.newKeySet() }
        for ((env, outboxItem) in sorted) {
            // Never send back to original sender
            if (env.senderPubKey == peer.publicKeyBase64) continue
            val encoded = WireCodec.encodeFrame(WireFrame.EnvelopePacket(env))
            if (bytesSent + encoded.size > config.syncByteBudget) break
            if (transport.sendBytes(endpointId, encoded)) {
                bytesSent += encoded.size
                knownSet.add(env.id)
                if (outboxItem != null && !outboxItem.sentIntoMesh) {
                    outboxStore.markSentIntoMesh(env.id)
                    _sentIntoMeshEvents.tryEmit(outboxItem.copy(sentIntoMesh = true))
                }
            }
        }
        refreshSnapshot()
    }

    private suspend fun emitSignedReceipt(original: MeshEnvelope) {
        val myPub = crypto.getPublicKeyBase64()
        val payloadJson = WireCodec.json.encodeToString(
            ReceiptPayload.serializer(),
            ReceiptPayload(
                originalEnvelopeId = original.id,
                recipientPubKey = myPub,
                deliveredAt = clock(),
                status = "DELIVERED",
            ),
        )
        enqueueOutgoing(
            type = EnvelopeType.RECEIPT,
            recipientId = original.senderPubKey,
            payload = payloadJson,
            ttl = MeshConstants.DEFAULT_TTL,
            priority = EnvelopeType.RECEIPT.defaultPriority,
        )
    }

    private suspend fun pushEnvelopeToEligiblePeers(
        envelope: MeshEnvelope,
        excludeEndpointId: String?,
        outboxItem: OutboxItem?,
    ): Int {
        val frameBytes = WireCodec.encodeFrame(WireFrame.EnvelopePacket(envelope))
        var sentCount = 0
        for ((epId, peer) in peers) {
            if (!peer.handshakeVerified) continue
            if (epId == excludeEndpointId) continue
            if (peer.publicKeyBase64 == envelope.senderPubKey) continue
            val known = peerKnownIds.computeIfAbsent(epId) { ConcurrentHashMap.newKeySet() }
            if (envelope.id in known) continue

            if (transport.sendBytes(epId, frameBytes)) {
                known.add(envelope.id)
                sentCount++
            }
        }
        if (sentCount > 0 && outboxItem != null && !outboxItem.sentIntoMesh) {
            outboxStore.markSentIntoMesh(envelope.id)
            _sentIntoMeshEvents.tryEmit(outboxItem.copy(sentIntoMesh = true))
        }
        return sentCount
    }

    private fun canRelayForOthers(): Boolean = when (config.relayPolicy) {
        RelayPolicy.OFF -> false
        RelayPolicy.ONLY_WHILE_CHARGING -> isChargingProvider()
        RelayPolicy.ALWAYS -> true
    }

    private fun allowSenderRate(senderPubKey: String, type: EnvelopeType, now: Long): Boolean {
        val isChunk = type == EnvelopeType.FILE_CHUNK
        val map = if (isChunk) senderChunkRateBuckets else senderRateBuckets
        val limit = if (isChunk) MeshConstants.FILE_CHUNK_RATE_LIMIT_PER_MIN else MeshConstants.RATE_LIMIT_MAX_PER_MIN
        val bucket = map.computeIfAbsent(senderPubKey) { ArrayDeque() }
        synchronized(bucket) {
            while (bucket.isNotEmpty() && now - bucket.first() >= MeshConstants.RATE_LIMIT_WINDOW_MS) {
                bucket.removeFirst()
            }
            if (bucket.size >= limit) {
                return false
            }
            bucket.addLast(now)
            return true
        }
    }

    private fun recordDrop(envelopeId: String, reason: DropReason) {
        _snapshot.update { it.copy(packetsDropped = it.packetsDropped + 1) }
        _droppedEvents.tryEmit(EnvelopeDropEvent(envelopeId, reason))
    }

    private suspend fun refreshSnapshot() {
        val verifiedPeers = peers.values.filter { it.handshakeVerified }.sortedBy { it.displayName }
        val direct = verifiedPeers.size
        val estimated = if (direct == 0) {
            0
        } else {
            // Conservative estimate summing direct neighbors + discounted indirect reachability
            val peerIndirect = verifiedPeers.sumOf { (it.estimatedReachable - 1).coerceAtLeast(0) }
            direct + (peerIndirect * 0.7f).toInt()
        }
        _snapshot.update {
            it.copy(
                connectedPeers = verifiedPeers,
                directNearbyCount = direct,
                reachableEstimate = estimated.coerceAtLeast(direct),
                outboxCount = outboxStore.count(),
                relayStoreCount = relayStore.count(),
                relayBytesUsed = relayStore.totalBytes(),
                dedupeCount = dedupeStore.size(),
            )
        }
    }
}
