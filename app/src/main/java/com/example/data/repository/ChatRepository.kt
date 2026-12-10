package com.example.data.repository

import android.content.Context
import android.graphics.Color as AndroidColor
import com.example.core.crypto.GroupCrypto
import com.example.core.crypto.ParsedChannelInvite
import com.example.core.crypto.ParsedGroupInvite
import com.example.data.db.CampusMeshDatabase
import com.example.data.db.ConversationEntity
import com.example.data.db.ConversationType
import com.example.data.db.DeliveryStatus
import com.example.data.db.DemoDataSeeder
import com.example.data.db.FileTransferState
import com.example.data.db.MessageEntity
import com.example.data.db.MessageKind
import com.example.data.db.PresenceState
import com.example.data.db.SosAlertEntity
import com.example.data.db.StatusUpdateEntity
import com.example.data.db.StudyNoteEntity
import com.example.mesh.PollOptionItem
import com.example.mesh.PollStateJson
import com.example.mesh.WireCodec
import com.example.notes.ImportedDocumentMeta
import com.example.notes.PdfNotesManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val db: CampusMeshDatabase,
) {
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()
    private val studyNoteDao = db.studyNoteDao()
    private val statusUpdateDao = db.statusUpdateDao()
    private val sosAlertDao = db.sosAlertDao()

    val conversations: Flow<List<ConversationEntity>> = conversationDao.observeAll()
    val pdfNotes: Flow<List<MessageEntity>> = messageDao.observePdfNotes()
    val starredMessages: Flow<List<MessageEntity>> = messageDao.observeStarred()
    val studyNotes: Flow<List<StudyNoteEntity>> = studyNoteDao.observeAll()
    val statusUpdates: Flow<List<StatusUpdateEntity>> = statusUpdateDao.observeAll()
    val sosAlerts: Flow<List<SosAlertEntity>> = sosAlertDao.observeAll()

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        conversationDao.observeById(conversationId)

    suspend fun getConversation(conversationId: String): ConversationEntity? =
        conversationDao.getById(conversationId)

    suspend fun findConversationByPeerPubKey(pubKey: String): ConversationEntity? =
        conversationDao.findByPeerPubKey(pubKey)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        messageDao.observeForConversation(conversationId)

    suspend fun getMessage(messageId: String): MessageEntity? =
        messageDao.getById(messageId)

    suspend fun recentIncomingEnvelopeIds(conversationId: String): List<String> =
        messageDao.recentIncomingEnvelopeIds(conversationId)

    suspend fun ensureDemoSeeded() {
        DemoDataSeeder.seedIfEmpty(db)
    }

    suspend fun restoreDemoData() {
        DemoDataSeeder.insertDemoData(db)
    }

    suspend fun leaveDemoMode() {
        messageDao.deleteDemoMessages()
        conversationDao.deleteDemoConversations()
        studyNoteDao.deleteDemoNotes()
        statusUpdateDao.deleteDemo()
        sosAlertDao.deleteDemo()
    }

    suspend fun wipeAll() {
        messageDao.deleteAll()
        conversationDao.deleteAll()
        studyNoteDao.deleteAll()
        statusUpdateDao.deleteAll()
        sosAlertDao.deleteAll()
    }

    suspend fun ensureDemoPhase5Data() {
        val now = System.currentTimeMillis()
        // Ensure demo group has an AES-256-GCM group key and member list
        val demoGroup = conversationDao.getById("demo_group_cs")
        if (demoGroup != null && demoGroup.groupKeyBase64.isBlank()) {
            conversationDao.updateGroupKey(demoGroup.id, GroupCrypto.generateGroupKeyBase64())
            if (demoGroup.groupMembersCsv.isBlank()) {
                conversationDao.updateGroupMembers(
                    demoGroup.id,
                    "You|ADMIN,Priya S.|PRIYA-9F3K,Aarav M.|AARAV-2P8D,Meera K.|MEERA-6T1R,Rohan V.|ROHAN-8L4W",
                    5,
                )
            }
        }
        // Seed 3 demo 24h campus status updates if none exist
        if (statusUpdateDao.countAll() == 0) {
            val dayMs = 24L * 60L * 60L * 1000L
            statusUpdateDao.upsert(
                StatusUpdateEntity(
                    id = "demo_status_priya",
                    senderName = "Priya S.",
                    friendCode = "PRIYA-9F3K",
                    senderPubKey = "DEMO_KEY_PRIYA",
                    text = "Study session for CS-301 Graphs at Central Library 2nd floor till 7 PM — bring your notes!",
                    bgColorIndex = 0,
                    isMine = false,
                    isViewed = false,
                    hopCount = 1,
                    createdAtMillis = now - 28 * 60_000L,
                    expiresAtMillis = now + dayMs - 28 * 60_000L,
                    isDemo = true,
                ),
            )
            statusUpdateDao.upsert(
                StatusUpdateEntity(
                    id = "demo_status_aarav",
                    senderName = "Aarav M.",
                    friendCode = "AARAV-2P8D",
                    senderPubKey = "DEMO_KEY_AARAV",
                    text = "Robotics Club soldering lab is open in Block C Room 104. Extra Arduino boards available.",
                    bgColorIndex = 2,
                    isMine = false,
                    isViewed = false,
                    hopCount = 2,
                    createdAtMillis = now - 95 * 60_000L,
                    expiresAtMillis = now + dayMs - 95 * 60_000L,
                    isDemo = true,
                ),
            )
            statusUpdateDao.upsert(
                StatusUpdateEntity(
                    id = "demo_status_meera",
                    senderName = "Meera K.",
                    friendCode = "MEERA-6T1R",
                    senderPubKey = "DEMO_KEY_MEERA",
                    text = "Canteen just stocked fresh samosas & masala chai after the rain!",
                    bgColorIndex = 5,
                    isMine = false,
                    isViewed = false,
                    hopCount = 2,
                    createdAtMillis = now - 160 * 60_000L,
                    expiresAtMillis = now + dayMs - 160 * 60_000L,
                    isDemo = true,
                ),
            )
        }
    }

    suspend fun ensureSampleStudyNotes(context: Context) {
        val dsaId = "sample_pdf_dsa"
        if (studyNoteDao.getById(dsaId) == null) {
            val dsaMeta = PdfNotesManager.generateSampleLecturePdf(
                context = context,
                noteId = dsaId,
                title = "CS-301 Graph Algorithms & Dijkstra",
                fileName = "CS301_Graphs_Dijkstra_Notes.pdf",
                subjectFolder = "DSA",
                accentColorInt = AndroidColor.rgb(0, 138, 132),
                pages = listOf(
                    "1. Graph Representations & Traversal" to listOf(
                        "Adjacency List uses O(V + E) space and is ideal for sparse campus/mesh graphs.",
                        "BFS explores level-by-level using a queue and finds shortest unweighted hop count.",
                        "DFS explores depth-first and powers topological sort, cycle detection, and Tarjan SCC.",
                    ),
                    "2. Dijkstra's Shortest Path" to listOf(
                        "Requires non-negative edge weights; uses a min-heap priority queue in O((V + E) log V).",
                        "Initialize dist[src] = 0 and all others to infinity; relax outgoing edges from popped vertex.",
                        "Negative edges require Bellman-Ford in O(V * E), which also detects negative cycles.",
                    ),
                    "3. Minimum Spanning Trees (MST)" to listOf(
                        "Kruskal sorts edges ascending and joins components using Union-Find with path compression.",
                        "Prim grows a single tree from any starting node using a priority queue of crossing edges.",
                        "Exam tip: Remember the Cut Property — the lightest edge crossing any cut belongs to an MST.",
                    ),
                ),
            )
            if (dsaMeta != null) {
                studyNoteDao.upsert(
                    StudyNoteEntity(
                        id = dsaMeta.id,
                        title = dsaMeta.title,
                        fileName = dsaMeta.fileName,
                        subjectFolder = dsaMeta.subjectFolder,
                        mimeType = dsaMeta.mimeType,
                        localPath = dsaMeta.localPath,
                        thumbnailPath = dsaMeta.thumbnailPath,
                        pageCount = dsaMeta.pageCount,
                        sizeBytes = dsaMeta.sizeBytes,
                        sha256Hex = dsaMeta.sha256Hex,
                        senderName = "Priya S.",
                        conversationId = "demo_priya",
                        isStarred = true,
                        createdAtMillis = System.currentTimeMillis() - 35 * 60_000L,
                        isDemo = true,
                    ),
                )
            }
        }

        val osId = "sample_pdf_os"
        if (studyNoteDao.getById(osId) == null) {
            val osMeta = PdfNotesManager.generateSampleLecturePdf(
                context = context,
                noteId = osId,
                title = "CS-304 Operating Systems — Deadlocks & Paging",
                fileName = "CS304_OS_Deadlocks_Paging.pdf",
                subjectFolder = "OS",
                accentColorInt = AndroidColor.rgb(79, 70, 229),
                pages = listOf(
                    "1. Four Coffman Conditions for Deadlock" to listOf(
                        "Mutual Exclusion: At least one resource is held in non-shareable mode.",
                        "Hold and Wait: A process holding at least one resource waits for additional resources.",
                        "No Preemption & Circular Wait: Breaking any single condition prevents deadlocks.",
                    ),
                    "2. Virtual Memory & Demand Paging" to listOf(
                        "Effective Access Time (EAT) = (1 - p) * ma + p * page_fault_time.",
                        "LRU approximates OPT using recency; Clock (Second-Chance) uses a single reference bit.",
                        "Thrashing happens when working sets exceed available frames — fix with working-set model.",
                    ),
                ),
            )
            if (osMeta != null) {
                studyNoteDao.upsert(
                    StudyNoteEntity(
                        id = osMeta.id,
                        title = osMeta.title,
                        fileName = osMeta.fileName,
                        subjectFolder = osMeta.subjectFolder,
                        mimeType = osMeta.mimeType,
                        localPath = osMeta.localPath,
                        thumbnailPath = osMeta.thumbnailPath,
                        pageCount = osMeta.pageCount,
                        sizeBytes = osMeta.sizeBytes,
                        sha256Hex = osMeta.sha256Hex,
                        senderName = "Aarav M.",
                        conversationId = "demo_group_cs",
                        isStarred = false,
                        createdAtMillis = System.currentTimeMillis() - 95 * 60_000L,
                        isDemo = true,
                    ),
                )
            }
        }
    }

    suspend fun upsertStudyNote(note: StudyNoteEntity) {
        studyNoteDao.upsert(note)
    }

    suspend fun getStudyNote(noteId: String): StudyNoteEntity? = studyNoteDao.getById(noteId)

    suspend fun getStudyNoteByPath(localPath: String): StudyNoteEntity? = studyNoteDao.getByPath(localPath)

    suspend fun updateNoteSubject(noteId: String, subject: String) {
        studyNoteDao.updateSubject(noteId, subject.trim().ifBlank { "General" })
    }

    suspend fun toggleNoteStarred(noteId: String, starred: Boolean) {
        studyNoteDao.setStarred(noteId, starred)
    }

    suspend fun toggleNotePageBookmark(noteId: String, pageIndex: Int): Set<Int> {
        val existing = studyNoteDao.getById(noteId) ?: return emptySet()
        val current = existing.bookmarkedPagesCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toMutableSet()
        if (!current.add(pageIndex)) {
            current.remove(pageIndex)
        }
        val sortedCsv = current.sorted().joinToString(",")
        studyNoteDao.updateBookmarks(noteId, sortedCsv)
        return current
    }

    suspend fun deleteStudyNote(noteId: String) {
        val existing = studyNoteDao.getById(noteId)
        existing?.localPath?.let { runCatching { File(it).delete() } }
        existing?.thumbnailPath?.let { runCatching { File(it).delete() } }
        studyNoteDao.deleteById(noteId)
    }

    suspend fun findMessageByAttachmentFileId(fileId: String): MessageEntity? =
        messageDao.findByAttachmentFileId(fileId)

    suspend fun sendDocumentMessage(
        conversationId: String,
        meta: ImportedDocumentMeta,
        caption: String = "",
        initialState: FileTransferState = FileTransferState.QUEUED,
        initialStatusLabel: String = "Queued — waiting for mesh",
        replyToSender: String? = null,
        replyToPreview: String? = null,
    ): MessageEntity {
        val now = System.currentTimeMillis()
        val isPdf = PdfNotesManager.isPdfFile(meta.fileName, meta.mimeType)
        val kind = if (isPdf) MessageKind.PDF_NOTE else MessageKind.DOCUMENT
        val sizeLabel = PdfNotesManager.formatFileSize(meta.sizeBytes)
        val msg = MessageEntity(
            id = "doc_${UUID.randomUUID()}",
            conversationId = conversationId,
            senderName = "You",
            isOutgoing = true,
            kind = kind.name,
            body = caption.trim().ifBlank { meta.title },
            timestampMillis = now,
            deliveryStatus = DeliveryStatus.QUEUED.name,
            hopPath = initialStatusLabel,
            hopCount = 0,
            replyToSender = replyToSender,
            replyToPreview = replyToPreview,
            mediaLocalPath = meta.localPath,
            attachmentFileName = meta.fileName,
            attachmentPageCount = if (isPdf) meta.pageCount else null,
            attachmentSizeLabel = sizeLabel,
            attachmentStatusLabel = initialStatusLabel,
            attachmentMimeType = meta.mimeType,
            attachmentFileId = meta.id,
            attachmentSubject = meta.subjectFolder,
            attachmentTransferProgress = if (initialState == FileTransferState.COMPLETED) 1f else 0f,
            attachmentTransferState = initialState.name,
            attachmentThumbnailPath = meta.thumbnailPath,
            isDemo = false,
        )
        messageDao.insert(msg)
        val preview = if (isPdf) "PDF • ${meta.fileName}" else "File • ${meta.fileName}"
        conversationDao.updateLastMessage(
            id = conversationId,
            preview = preview,
            timeMillis = now,
            outgoing = true,
            status = DeliveryStatus.QUEUED.name,
            unreadIncrement = 0,
        )
        return msg
    }

    suspend fun receiveIncomingDocument(
        conversationId: String,
        senderName: String,
        fileId: String,
        fileName: String,
        mimeType: String,
        subjectFolder: String,
        sizeBytes: Long,
        pageCount: Int?,
        hopPath: String,
        hopCount: Int,
        state: FileTransferState,
        progress: Float,
        statusLabel: String,
        localPath: String? = null,
        thumbnailPath: String? = null,
        incrementUnread: Boolean = true,
        explicitMessageId: String? = null,
    ): MessageEntity {
        val existing = messageDao.findByAttachmentFileId(fileId)
        if (existing != null) {
            messageDao.updateAttachmentTransfer(
                id = existing.id,
                progress = progress,
                state = state.name,
                statusLabel = statusLabel,
                localPath = localPath,
                thumbPath = thumbnailPath,
                pageCount = pageCount,
            )
            return messageDao.getById(existing.id) ?: existing
        }
        val now = System.currentTimeMillis()
        val isPdf = PdfNotesManager.isPdfFile(fileName, mimeType)
        val kind = if (isPdf) MessageKind.PDF_NOTE else MessageKind.DOCUMENT
        val msg = MessageEntity(
            id = explicitMessageId?.takeIf { it.isNotBlank() } ?: "indoc_${UUID.randomUUID()}",
            conversationId = conversationId,
            senderName = senderName,
            isOutgoing = false,
            kind = kind.name,
            body = fileName.substringBeforeLast('.').replace('_', ' '),
            timestampMillis = now,
            deliveryStatus = DeliveryStatus.READ.name,
            hopPath = hopPath,
            hopCount = hopCount,
            mediaLocalPath = localPath,
            attachmentFileName = fileName,
            attachmentPageCount = if (isPdf) pageCount else null,
            attachmentSizeLabel = PdfNotesManager.formatFileSize(sizeBytes),
            attachmentStatusLabel = statusLabel,
            attachmentMimeType = mimeType,
            attachmentFileId = fileId,
            attachmentSubject = subjectFolder,
            attachmentTransferProgress = progress,
            attachmentTransferState = state.name,
            attachmentThumbnailPath = thumbnailPath,
            isDemo = false,
        )
        messageDao.insert(msg)
        val preview = if (isPdf) "PDF • $fileName" else "File • $fileName"
        conversationDao.updateLastMessage(
            id = conversationId,
            preview = preview,
            timeMillis = now,
            outgoing = false,
            status = DeliveryStatus.READ.name,
            unreadIncrement = if (incrementUnread) 1 else 0,
        )
        return msg
    }

    suspend fun updateDocumentTransfer(
        messageId: String,
        progress: Float,
        state: FileTransferState,
        statusLabel: String,
        localPath: String? = null,
        thumbnailPath: String? = null,
        pageCount: Int? = null,
    ) {
        messageDao.updateAttachmentTransfer(
            id = messageId,
            progress = progress.coerceIn(0f, 1f),
            state = state.name,
            statusLabel = statusLabel,
            localPath = localPath,
            thumbPath = thumbnailPath,
            pageCount = pageCount,
        )
    }

    suspend fun markConversationRead(conversationId: String) {
        conversationDao.clearUnread(conversationId)
    }

    suspend fun setPinned(conversationId: String, pinned: Boolean) {
        conversationDao.setPinned(conversationId, pinned)
    }

    suspend fun setMuted(conversationId: String, muted: Boolean) {
        conversationDao.setMuted(conversationId, muted)
    }

    suspend fun setArchived(conversationId: String, archived: Boolean) {
        conversationDao.setArchived(conversationId, archived)
    }

    suspend fun setVerified(conversationId: String, verified: Boolean) {
        conversationDao.setVerified(conversationId, verified)
    }

    suspend fun acceptMessageRequest(conversationId: String) {
        conversationDao.acceptMessageRequest(conversationId)
    }

    suspend fun blockConversation(conversationId: String) {
        conversationDao.setBlocked(conversationId, true)
    }

    suspend fun updatePeerKeys(conversationId: String, signPubKey: String, encPubKey: String) {
        conversationDao.updatePeerKeys(conversationId, signPubKey, encPubKey)
    }

    suspend fun updatePresence(
        conversationId: String,
        presence: PresenceState,
        hopCount: Int,
        lastSeenLabel: String,
    ) {
        conversationDao.updatePresence(conversationId, presence.name, hopCount, lastSeenLabel)
    }

    suspend fun saveDraft(conversationId: String, draft: String) {
        conversationDao.updateDraft(conversationId, draft)
    }

    suspend fun sendMessage(
        conversationId: String,
        body: String,
        kind: MessageKind = MessageKind.TEXT,
        replyToSender: String? = null,
        replyToPreview: String? = null,
        isForwarded: Boolean = false,
        mediaLocalPath: String? = null,
        mediaDurationMs: Long = 0L,
        isViewOnce: Boolean = false,
        explicitMessageId: String? = null,
        pollJson: String? = null,
    ): MessageEntity {
        val now = System.currentTimeMillis()
        val convo = conversationDao.getById(conversationId)
        val expiresAt = if (convo != null && convo.disappearingTimerSeconds > 0L) {
            now + convo.disappearingTimerSeconds * 1000L
        } else {
            0L
        }
        val msg = MessageEntity(
            id = explicitMessageId ?: "msg_${UUID.randomUUID()}",
            conversationId = conversationId,
            senderName = "You",
            isOutgoing = true,
            kind = kind.name,
            body = body.trim(),
            timestampMillis = now,
            deliveryStatus = DeliveryStatus.QUEUED.name,
            hopPath = "Outbox — waiting for nearby relay",
            hopCount = 0,
            replyToSender = replyToSender,
            replyToPreview = replyToPreview,
            isForwarded = isForwarded,
            mediaLocalPath = mediaLocalPath,
            mediaDurationMs = mediaDurationMs,
            isViewOnce = isViewOnce,
            pollJson = pollJson,
            expiresAtMillis = expiresAt,
            isDemo = false,
        )
        messageDao.insert(msg)
        val preview = when (kind) {
            MessageKind.VOICE_NOTE -> "Voice note (${formatShortDuration(mediaDurationMs)})"
            MessageKind.PHOTO -> if (isViewOnce) "Photo (View once)" else msg.body.ifBlank { "Photo" }
            MessageKind.POLL -> "Poll • ${msg.body}"
            else -> msg.body
        }
        conversationDao.updateLastMessage(
            id = conversationId,
            preview = preview,
            timeMillis = now,
            outgoing = true,
            status = DeliveryStatus.QUEUED.name,
            unreadIncrement = 0,
        )
        conversationDao.updateDraft(conversationId, "")
        return msg
    }

    suspend fun updateMessageDelivery(
        conversationId: String,
        messageId: String,
        status: DeliveryStatus,
        hopPath: String,
        hopCount: Int,
    ) {
        messageDao.updateDelivery(messageId, status.name, hopPath, hopCount)
        conversationDao.updateLastOutgoingDeliveryStatus(conversationId, status.name)
    }

    suspend fun receiveIncomingMessage(
        conversationId: String,
        senderName: String,
        body: String,
        kind: MessageKind = MessageKind.TEXT,
        hopPath: String,
        hopCount: Int,
        incrementUnread: Boolean = false,
        explicitMessageId: String? = null,
        envelopeId: String? = null,
        replyToSender: String? = null,
        replyToPreview: String? = null,
        isForwarded: Boolean = false,
        mediaLocalPath: String? = null,
        mediaDurationMs: Long = 0L,
        isViewOnce: Boolean = false,
        pollJson: String? = null,
    ): MessageEntity {
        val now = System.currentTimeMillis()
        val convo = conversationDao.getById(conversationId)
        val expiresAt = if (convo != null && convo.disappearingTimerSeconds > 0L) {
            now + convo.disappearingTimerSeconds * 1000L
        } else {
            0L
        }
        val msg = MessageEntity(
            id = explicitMessageId?.takeIf { it.isNotBlank() } ?: "in_${UUID.randomUUID()}",
            conversationId = conversationId,
            senderName = senderName,
            isOutgoing = false,
            kind = kind.name,
            body = body,
            timestampMillis = now,
            deliveryStatus = DeliveryStatus.READ.name,
            hopPath = hopPath,
            hopCount = hopCount,
            replyToSender = replyToSender,
            replyToPreview = replyToPreview,
            isForwarded = isForwarded,
            envelopeId = envelopeId,
            mediaLocalPath = mediaLocalPath,
            mediaDurationMs = mediaDurationMs,
            isViewOnce = isViewOnce,
            pollJson = pollJson,
            expiresAtMillis = expiresAt,
            isDemo = false,
        )
        messageDao.insert(msg)
        val preview = when (kind) {
            MessageKind.VOICE_NOTE -> "Voice note (${formatShortDuration(mediaDurationMs)})"
            MessageKind.PHOTO -> if (isViewOnce) "Photo (View once)" else body.ifBlank { "Photo" }
            MessageKind.POLL -> "Poll • $body"
            else -> body
        }
        conversationDao.updateLastMessage(
            id = conversationId,
            preview = preview,
            timeMillis = now,
            outgoing = false,
            status = DeliveryStatus.READ.name,
            unreadIncrement = if (incrementUnread) 1 else 0,
        )
        return msg
    }

    suspend fun receiveSimulatedMessage(
        conversationId: String,
        senderName: String,
        body: String,
        hopPath: String,
        hopCount: Int,
        incrementUnread: Boolean = false,
    ) {
        receiveIncomingMessage(
            conversationId = conversationId,
            senderName = senderName,
            body = body,
            kind = MessageKind.TEXT,
            hopPath = hopPath,
            hopCount = hopCount,
            incrementUnread = incrementUnread,
        )
    }

    suspend fun setReaction(messageId: String, emoji: String?) {
        messageDao.setReaction(messageId, emoji)
    }

    suspend fun setStarred(messageId: String, starred: Boolean) {
        messageDao.setStarred(messageId, starred)
    }

    suspend fun editMessage(messageId: String, newBody: String) {
        messageDao.editMessage(messageId, newBody.trim())
    }

    suspend fun markDeletedForEveryone(messageId: String, placeholder: String = "This message was deleted") {
        val existing = messageDao.getById(messageId)
        existing?.mediaLocalPath?.let { path -> runCatching { File(path).delete() } }
        messageDao.markDeletedForEveryone(messageId, placeholder)
    }

    suspend fun markViewOnceOpened(messageId: String) {
        val existing = messageDao.getById(messageId)
        existing?.mediaLocalPath?.let { path -> runCatching { File(path).delete() } }
        messageDao.markViewOnceOpened(messageId)
    }

    suspend fun deleteMessageForMe(messageId: String) {
        val existing = messageDao.getById(messageId)
        existing?.mediaLocalPath?.let { path -> runCatching { File(path).delete() } }
        messageDao.deleteById(messageId)
    }

    suspend fun addOrOpenContactByFriendCode(
        friendCode: String,
        displayName: String? = null,
        peerPubKeyBase64: String? = null,
        peerEncPubKeyBase64: String? = null,
        presence: PresenceState = PresenceState.IN_MESH,
        hopCount: Int = 1,
        asMessageRequestIfNew: Boolean = false,
    ): Pair<String, Boolean> {
        val normalized = friendCode.trim().uppercase()
        val existingByKey = if (!peerPubKeyBase64.isNullOrBlank()) {
            conversationDao.findByPeerPubKey(peerPubKeyBase64)
        } else {
            null
        }
        val existing = existingByKey ?: conversationDao.findByFriendCode(normalized)
        if (existing != null) {
            val newPub = peerPubKeyBase64?.takeIf { it.isNotBlank() } ?: existing.peerPubKeyBase64
            val newEnc = peerEncPubKeyBase64?.takeIf { it.isNotBlank() } ?: existing.peerEncPubKeyBase64
            if (newPub != existing.peerPubKeyBase64 || newEnc != existing.peerEncPubKeyBase64) {
                conversationDao.updatePeerKeys(existing.id, newPub, newEnc)
            }
            if (!asMessageRequestIfNew && existing.isMessageRequest) {
                conversationDao.acceptMessageRequest(existing.id)
            }
            return existing.id to false
        }

        val derivedName = displayName?.takeIf { it.isNotBlank() }
            ?: normalized.substringBefore("-").lowercase().replaceFirstChar { it.uppercase() }
        val newId = "peer_${normalized.lowercase().replace("-", "_")}"
        val colorIdx = Math.abs(normalized.hashCode()) % 8
        val convo = ConversationEntity(
            id = newId,
            title = derivedName,
            subtitle = "Friend Code $normalized",
            friendCode = normalized,
            peerPubKeyBase64 = peerPubKeyBase64 ?: "PEER_PUBKEY_$normalized",
            peerEncPubKeyBase64 = peerEncPubKeyBase64.orEmpty(),
            type = ConversationType.DIRECT.name,
            avatarColorIndex = colorIdx,
            presenceState = presence.name,
            hopCount = hopCount,
            lastSeenLabel = "just now",
            lastMessagePreview = if (asMessageRequestIfNew) {
                "New message request"
            } else {
                "End-to-end encrypted • Say hello!"
            },
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = false,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            unreadCount = 0,
            isMessageRequest = asMessageRequestIfNew,
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return newId to true
    }

    // ── Phase 5: Groups (AES-256-GCM), Polls, Channels, Status Updates, SOS & Disappearing Timers ──

    suspend fun createGroup(
        title: String,
        description: String,
        avatarColorIndex: Int,
        creatorName: String,
        creatorFriendCode: String,
        creatorPubKey: String,
        initialMembers: List<Pair<String, String>>,
    ): ConversationEntity {
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val keyBase64 = GroupCrypto.generateGroupKeyBase64()
        val cleanMembers = buildList {
            add("${creatorName.ifBlank { "You" }}|${creatorFriendCode.ifBlank { "ADMIN" }}")
            initialMembers.forEach { (name, code) ->
                val cleanName = name.replace(",", " ").replace("|", " ").trim()
                val cleanCode = code.trim().uppercase()
                if (cleanCode.isNotBlank() && cleanCode != creatorFriendCode.uppercase()) {
                    add("$cleanName|$cleanCode")
                }
            }
        }.distinct()
        val convo = ConversationEntity(
            id = groupId,
            title = title.trim().ifBlank { "Study Group" },
            subtitle = description.trim().ifBlank { "AES-256-GCM encrypted group" },
            friendCode = groupId.uppercase(),
            peerPubKeyBase64 = creatorPubKey,
            type = ConversationType.GROUP.name,
            avatarColorIndex = avatarColorIndex,
            presenceState = PresenceState.IN_MESH.name,
            hopCount = 1,
            lastSeenLabel = "encrypted group",
            memberCount = cleanMembers.size,
            nearbyMemberCount = 1,
            lastMessagePreview = "Encrypted group created • Share QR to invite",
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = true,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            isVerified = true,
            groupKeyBase64 = keyBase64,
            groupMembersCsv = cleanMembers.joinToString(","),
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return convo
    }

    suspend fun joinGroupFromInvite(
        invite: ParsedGroupInvite,
        myName: String,
        myFriendCode: String,
    ): ConversationEntity {
        val existing = conversationDao.getById(invite.groupId)
        if (existing != null) {
            if (invite.groupKeyBase64.isNotBlank() && existing.groupKeyBase64 != invite.groupKeyBase64) {
                conversationDao.updateGroupKey(existing.id, invite.groupKeyBase64)
            }
            return conversationDao.getById(existing.id) ?: existing
        }
        val members = listOf(
            "${invite.creatorName.replace(",", " ").replace("|", " ")}|ADMIN",
            "${myName.ifBlank { "You" }.replace(",", " ").replace("|", " ")}|${myFriendCode.ifBlank { "ME" }}",
        )
        val convo = ConversationEntity(
            id = invite.groupId,
            title = invite.title,
            subtitle = "AES-256-GCM group • Invited by ${invite.creatorName}",
            friendCode = invite.groupId.uppercase(),
            peerPubKeyBase64 = invite.creatorPubKey,
            type = ConversationType.GROUP.name,
            avatarColorIndex = Math.abs(invite.groupId.hashCode()) % 8,
            presenceState = PresenceState.IN_MESH.name,
            hopCount = 1,
            lastSeenLabel = "joined via QR",
            memberCount = members.size,
            nearbyMemberCount = 1,
            lastMessagePreview = "Joined encrypted group",
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = false,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            isVerified = true,
            groupKeyBase64 = invite.groupKeyBase64,
            groupMembersCsv = members.joinToString(","),
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return convo
    }

    suspend fun addGroupMember(conversationId: String, memberName: String, memberFriendCode: String) {
        val existing = conversationDao.getById(conversationId) ?: return
        val current = parseGroupMembers(existing.groupMembersCsv).toMutableList()
        val code = memberFriendCode.trim().uppercase()
        if (current.none { it.second.equals(code, ignoreCase = true) }) {
            current.add(memberName.replace(",", " ").replace("|", " ").trim() to code)
            val csv = current.joinToString(",") { "${it.first}|${it.second}" }
            conversationDao.updateGroupMembers(conversationId, csv, current.size)
        }
    }

    suspend fun removeGroupMemberAndRotateKey(conversationId: String, memberFriendCode: String): String? {
        val existing = conversationDao.getById(conversationId) ?: return null
        val filtered = parseGroupMembers(existing.groupMembersCsv)
            .filterNot { it.second.equals(memberFriendCode, ignoreCase = true) }
        val newKey = GroupCrypto.generateGroupKeyBase64()
        val csv = filtered.joinToString(",") { "${it.first}|${it.second}" }
        conversationDao.updateGroupMembers(conversationId, csv, filtered.size.coerceAtLeast(1))
        conversationDao.updateGroupKey(conversationId, newKey)
        return newKey
    }

    suspend fun leaveGroup(conversationId: String) {
        messageDao.deleteForConversation(conversationId)
        conversationDao.deleteById(conversationId)
    }

    suspend fun applyPollVote(messageId: String, optionIndex: Int, voterCode: String): PollStateJson? {
        val msg = messageDao.getById(messageId) ?: return null
        val current = runCatching {
            msg.pollJson?.let { WireCodec.json.decodeFromString<PollStateJson>(it) }
        }.getOrNull() ?: return null
        if (optionIndex !in current.options.indices) return null

        val updatedOptions = current.options.mapIndexed { idx, opt ->
            val voters = opt.voterCodes.toMutableList()
            if (idx == optionIndex) {
                if (voters.contains(voterCode)) voters.remove(voterCode) else voters.add(voterCode)
            } else if (!current.allowMultiple) {
                voters.remove(voterCode)
            }
            opt.copy(voterCodes = voters.distinct())
        }
        val nextState = current.copy(options = updatedOptions)
        val encoded = WireCodec.json.encodeToString(PollStateJson.serializer(), nextState)
        messageDao.updatePollJson(messageId, encoded)
        return nextState
    }

    suspend fun createChannel(
        title: String,
        description: String,
        avatarColorIndex: Int,
        creatorPubKey: String,
        creatorName: String,
    ): ConversationEntity {
        val channelId = "chan_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val convo = ConversationEntity(
            id = channelId,
            title = title.trim().ifBlank { "Campus Channel" },
            subtitle = description.trim().ifBlank { "Verified broadcast channel by $creatorName" },
            friendCode = channelId.uppercase(),
            peerPubKeyBase64 = creatorPubKey,
            type = ConversationType.CHANNEL.name,
            avatarColorIndex = avatarColorIndex,
            presenceState = PresenceState.IN_MESH.name,
            hopCount = 1,
            lastSeenLabel = "verified channel",
            memberCount = 1,
            nearbyMemberCount = 1,
            lastMessagePreview = "Verified channel created • Ed25519 signed",
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = true,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            isVerified = true,
            channelCreatorPubKey = creatorPubKey,
            isChannelOwner = true,
            isFollowingChannel = true,
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return convo
    }

    suspend fun joinChannelFromInvite(invite: ParsedChannelInvite): ConversationEntity {
        val existing = conversationDao.getById(invite.channelId)
        if (existing != null) {
            conversationDao.setFollowingChannel(existing.id, true)
            return conversationDao.getById(existing.id) ?: existing
        }
        val convo = ConversationEntity(
            id = invite.channelId,
            title = invite.title,
            subtitle = invite.description.ifBlank { "Verified channel by ${invite.creatorName}" },
            friendCode = invite.channelId.uppercase(),
            peerPubKeyBase64 = invite.creatorPubKey,
            type = ConversationType.CHANNEL.name,
            avatarColorIndex = Math.abs(invite.channelId.hashCode()) % 8,
            presenceState = PresenceState.IN_MESH.name,
            hopCount = 1,
            lastSeenLabel = "verified broadcast",
            memberCount = 1,
            nearbyMemberCount = 1,
            lastMessagePreview = "Following verified channel",
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = false,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            isVerified = true,
            channelCreatorPubKey = invite.creatorPubKey,
            isChannelOwner = false,
            isFollowingChannel = true,
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return convo
    }

    suspend fun upsertDiscoveredChannel(
        channelId: String,
        title: String,
        description: String,
        creatorPubKey: String,
        creatorName: String,
    ): ConversationEntity {
        val existing = conversationDao.getById(channelId)
        if (existing != null) return existing
        val convo = ConversationEntity(
            id = channelId,
            title = title.ifBlank { "Campus Channel" },
            subtitle = description.ifBlank { "Verified by $creatorName" },
            friendCode = channelId.uppercase(),
            peerPubKeyBase64 = creatorPubKey,
            type = ConversationType.CHANNEL.name,
            avatarColorIndex = Math.abs(channelId.hashCode()) % 8,
            presenceState = PresenceState.IN_MESH.name,
            hopCount = 1,
            lastSeenLabel = "discovered via mesh",
            memberCount = 1,
            nearbyMemberCount = 1,
            lastMessagePreview = "New verified broadcast",
            lastMessageTimeMillis = System.currentTimeMillis(),
            lastMessageOutgoing = false,
            lastMessageDeliveryStatus = DeliveryStatus.READ.name,
            isVerified = true,
            channelCreatorPubKey = creatorPubKey,
            isChannelOwner = false,
            isFollowingChannel = true,
            isDemo = false,
        )
        conversationDao.upsert(convo)
        return convo
    }

    suspend fun setFollowingChannel(conversationId: String, following: Boolean) {
        conversationDao.setFollowingChannel(conversationId, following)
    }

    suspend fun setDisappearingTimer(conversationId: String, seconds: Long) {
        conversationDao.setDisappearingTimer(conversationId, seconds.coerceAtLeast(0L))
    }

    suspend fun pruneExpiredContent(nowMillis: Long = System.currentTimeMillis()) {
        messageDao.pruneExpiredMessages(nowMillis)
        statusUpdateDao.pruneExpired(nowMillis)
    }

    suspend fun upsertStatusUpdate(status: StatusUpdateEntity) {
        statusUpdateDao.upsert(status)
    }

    suspend fun markStatusViewed(statusId: String) {
        statusUpdateDao.markViewed(statusId)
    }

    suspend fun upsertSosAlert(alert: SosAlertEntity) {
        sosAlertDao.upsert(alert)
    }

    suspend fun acknowledgeSosAlert(alertId: String) {
        sosAlertDao.acknowledge(alertId)
    }

    // ── Phase 6: Backup Snapshot Export & Restore ──

    suspend fun getNonDemoConversations(): List<ConversationEntity> = conversationDao.getAllNonDemo()

    suspend fun getNonDemoMessages(): List<MessageEntity> = messageDao.getAllNonDemo()

    suspend fun getNonDemoStudyNotes(): List<StudyNoteEntity> = studyNoteDao.getAllNonDemo()

    suspend fun getBlockedKeys(): List<String> = db.meshStorageDao().getAllBlockedKeys()

    suspend fun restoreFromBackup(
        conversations: List<ConversationEntity>,
        messages: List<MessageEntity>,
        studyNotes: List<StudyNoteEntity>,
        blockedKeys: List<String>,
    ) {
        if (conversations.isNotEmpty()) {
            conversationDao.upsertAll(conversations)
        }
        if (messages.isNotEmpty()) {
            messageDao.insertAll(messages)
        }
        studyNotes.forEach { note ->
            studyNoteDao.upsert(note)
        }
        val now = System.currentTimeMillis()
        blockedKeys.forEach { key ->
            if (key.isNotBlank()) {
                db.meshStorageDao().blockKey(com.example.data.db.BlockedKeyEntity(key, now))
            }
        }
    }

    companion object {
        fun formatShortDuration(durationMs: Long): String {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(1L)
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return "%d:%02d".format(mins, secs)
        }

        fun parseGroupMembers(csv: String): List<Pair<String, String>> {
            if (csv.isBlank()) return emptyList()
            return csv.split(",")
                .mapNotNull { token ->
                    val trimmed = token.trim()
                    if (trimmed.isBlank()) return@mapNotNull null
                    val parts = trimmed.split("|")
                    val name = parts.getOrNull(0)?.trim().orEmpty()
                    val code = parts.getOrNull(1)?.trim().orEmpty()
                    if (name.isBlank()) null else name to code
                }
        }

        fun buildPollJson(question: String, options: List<String>, allowMultiple: Boolean): String {
            val state = PollStateJson(
                question = question.trim(),
                allowMultiple = allowMultiple,
                options = options.map { PollOptionItem(text = it.trim()) },
            )
            return WireCodec.json.encodeToString(PollStateJson.serializer(), state)
        }

        fun parsePollJson(raw: String?): PollStateJson? {
            if (raw.isNullOrBlank()) return null
            return runCatching { WireCodec.json.decodeFromString<PollStateJson>(raw) }.getOrNull()
        }
    }
}
