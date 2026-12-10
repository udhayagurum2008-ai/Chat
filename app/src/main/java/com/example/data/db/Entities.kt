package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ConversationType {
    DIRECT,
    GROUP,
    CHANNEL,
}

enum class PresenceState {
    NEARBY_DIRECT,
    IN_MESH,
    OFFLINE,
}

enum class DeliveryStatus {
    QUEUED,
    SENT_MESH,
    DELIVERED,
    READ,
}

enum class MessageKind {
    TEXT,
    PDF_NOTE,
    DOCUMENT,
    CONTACT_CARD,
    VOICE_NOTE,
    PHOTO,
    POLL,
}

enum class FileTransferState {
    QUEUED,
    TRANSFERRING,
    PAUSED,
    COMPLETED,
    FAILED,
    WAITING_NEARBY,
}

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val friendCode: String,
    val peerPubKeyBase64: String,
    val peerEncPubKeyBase64: String = "",
    val type: String = ConversationType.DIRECT.name,
    val avatarColorIndex: Int = 0,
    val presenceState: String = PresenceState.OFFLINE.name,
    val hopCount: Int = 0,
    val lastSeenLabel: String = "10 min ago",
    val memberCount: Int = 2,
    val nearbyMemberCount: Int = 1,
    val lastMessagePreview: String = "",
    val lastMessageTimeMillis: Long = System.currentTimeMillis(),
    val lastMessageOutgoing: Boolean = false,
    val lastMessageDeliveryStatus: String = DeliveryStatus.READ.name,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val isVerified: Boolean = false,
    val isMessageRequest: Boolean = false,
    val isBlocked: Boolean = false,
    val hasNotes: Boolean = false,
    val pinnedMessageText: String? = null,
    val draftText: String = "",
    val groupKeyBase64: String = "",
    val groupMembersCsv: String = "",
    val channelCreatorPubKey: String = "",
    val isChannelOwner: Boolean = false,
    val isFollowingChannel: Boolean = true,
    val disappearingTimerSeconds: Long = 0L,
    val isDemo: Boolean = false,
)

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId", "timestampMillis"])],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderName: String,
    val isOutgoing: Boolean,
    val kind: String = MessageKind.TEXT.name,
    val body: String,
    val timestampMillis: Long,
    val deliveryStatus: String = DeliveryStatus.QUEUED.name,
    val hopPath: String = "Direct",
    val hopCount: Int = 1,
    val replyToSender: String? = null,
    val replyToPreview: String? = null,
    val reactionEmoji: String? = null,
    val isStarred: Boolean = false,
    val isForwarded: Boolean = false,
    val isEdited: Boolean = false,
    val isDeletedForEveryone: Boolean = false,
    val envelopeId: String? = null,
    val mediaLocalPath: String? = null,
    val mediaDurationMs: Long = 0L,
    val isViewOnce: Boolean = false,
    val viewOnceOpened: Boolean = false,
    val attachmentFileName: String? = null,
    val attachmentPageCount: Int? = null,
    val attachmentSizeLabel: String? = null,
    val attachmentStatusLabel: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentFileId: String? = null,
    val attachmentSubject: String? = null,
    val attachmentTransferProgress: Float = 1f,
    val attachmentTransferState: String = FileTransferState.COMPLETED.name,
    val attachmentThumbnailPath: String? = null,
    val pollJson: String? = null,
    val expiresAtMillis: Long = 0L,
    val isDemo: Boolean = false,
)

@Entity(
    tableName = "mesh_dedupe",
    indices = [Index(value = ["seenAtMillis"])],
)
data class DedupeEntity(
    @PrimaryKey val envelopeId: String,
    val seenAtMillis: Long,
)

@Entity(
    tableName = "mesh_relay_store",
    indices = [Index(value = ["expiresAt"]), Index(value = ["priority", "storedAtMillis"])],
)
data class RelayEnvelopeEntity(
    @PrimaryKey val envelopeId: String,
    val envelopeJson: String,
    val priority: Int,
    val expiresAt: Long,
    val byteSize: Int,
    val storedAtMillis: Long,
)

@Entity(
    tableName = "mesh_outbox",
    indices = [Index(value = ["expiresAt"])],
)
data class OutboxEnvelopeEntity(
    @PrimaryKey val envelopeId: String,
    val envelopeJson: String,
    val conversationId: String,
    val messageId: String,
    val expiresAt: Long,
    val sentIntoMesh: Boolean = false,
)

@Entity(tableName = "mesh_blocked_keys")
data class BlockedKeyEntity(
    @PrimaryKey val publicKeyBase64: String,
    val blockedAtMillis: Long,
)

@Entity(
    tableName = "study_notes",
    indices = [Index(value = ["subjectFolder"]), Index(value = ["createdAtMillis"])],
)
data class StudyNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val fileName: String,
    val subjectFolder: String = "General",
    val mimeType: String = "application/pdf",
    val localPath: String,
    val thumbnailPath: String? = null,
    val pageCount: Int = 1,
    val sizeBytes: Long = 0L,
    val sha256Hex: String = "",
    val senderName: String = "You",
    val conversationId: String? = null,
    val messageId: String? = null,
    val bookmarkedPagesCsv: String = "",
    val isStarred: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isDemo: Boolean = false,
)

@Entity(
    tableName = "status_updates",
    indices = [Index(value = ["expiresAtMillis"])],
)
data class StatusUpdateEntity(
    @PrimaryKey val id: String,
    val senderName: String,
    val friendCode: String,
    val senderPubKey: String,
    val text: String,
    val bgColorIndex: Int = 0,
    val mediaLocalPath: String? = null,
    val isMine: Boolean = false,
    val isViewed: Boolean = false,
    val hopCount: Int = 1,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 24L * 60L * 60L * 1000L,
    val isDemo: Boolean = false,
)

@Entity(
    tableName = "sos_alerts",
    indices = [Index(value = ["createdAtMillis"])],
)
data class SosAlertEntity(
    @PrimaryKey val id: String,
    val category: String,
    val message: String,
    val manualLocation: String = "",
    val senderName: String,
    val friendCode: String,
    val senderPubKey: String,
    val hopCount: Int = 1,
    val isMine: Boolean = false,
    val isAcknowledged: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isDemo: Boolean = false,
)
