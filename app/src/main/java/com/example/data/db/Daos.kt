package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {

    @Query(
        "SELECT * FROM conversations ORDER BY isPinned DESC, lastMessageTimeMillis DESC",
    )
    fun observeAll(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    fun observeById(conversationId: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getById(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE isDemo = 0 ORDER BY lastMessageTimeMillis DESC")
    suspend fun getAllNonDemo(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE UPPER(friendCode) = UPPER(:friendCode) LIMIT 1")
    suspend fun findByFriendCode(friendCode: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE peerPubKeyBase64 = :pubKey LIMIT 1")
    suspend fun findByPeerPubKey(pubKey: String): ConversationEntity?

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(conversations: List<ConversationEntity>)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE conversations SET isMuted = :muted WHERE id = :id")
    suspend fun setMuted(id: String, muted: Boolean)

    @Query("UPDATE conversations SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("UPDATE conversations SET isVerified = :verified WHERE id = :id")
    suspend fun setVerified(id: String, verified: Boolean)

    @Query("UPDATE conversations SET isMessageRequest = 0 WHERE id = :id")
    suspend fun acceptMessageRequest(id: String)

    @Query("UPDATE conversations SET isBlocked = :blocked, isMessageRequest = 0 WHERE id = :id")
    suspend fun setBlocked(id: String, blocked: Boolean)

    @Query(
        "UPDATE conversations SET peerPubKeyBase64 = :pubKey, " +
            "peerEncPubKeyBase64 = CASE WHEN :encPubKey != '' THEN :encPubKey ELSE peerEncPubKeyBase64 END " +
            "WHERE id = :id",
    )
    suspend fun updatePeerKeys(id: String, pubKey: String, encPubKey: String)

    @Query(
        "UPDATE conversations SET presenceState = :presence, hopCount = :hopCount, lastSeenLabel = :lastSeenLabel " +
            "WHERE id = :id",
    )
    suspend fun updatePresence(id: String, presence: String, hopCount: Int, lastSeenLabel: String)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :id")
    suspend fun clearUnread(id: String)

    @Query("UPDATE conversations SET draftText = :draft WHERE id = :id")
    suspend fun updateDraft(id: String, draft: String)

    @Query(
        "UPDATE conversations SET lastMessagePreview = :preview, lastMessageTimeMillis = :timeMillis, " +
            "lastMessageOutgoing = :outgoing, lastMessageDeliveryStatus = :status, " +
            "unreadCount = unreadCount + :unreadIncrement WHERE id = :id",
    )
    suspend fun updateLastMessage(
        id: String,
        preview: String,
        timeMillis: Long,
        outgoing: Boolean,
        status: String,
        unreadIncrement: Int,
    )

    @Query("UPDATE conversations SET lastMessageDeliveryStatus = :status WHERE id = :id AND lastMessageOutgoing = 1")
    suspend fun updateLastOutgoingDeliveryStatus(id: String, status: String)

    @Query("UPDATE conversations SET groupKeyBase64 = :key WHERE id = :id")
    suspend fun updateGroupKey(id: String, key: String)

    @Query("UPDATE conversations SET groupMembersCsv = :membersCsv, memberCount = :memberCount WHERE id = :id")
    suspend fun updateGroupMembers(id: String, membersCsv: String, memberCount: Int)

    @Query("UPDATE conversations SET isFollowingChannel = :following WHERE id = :id")
    suspend fun setFollowingChannel(id: String, following: Boolean)

    @Query("UPDATE conversations SET disappearingTimerSeconds = :seconds WHERE id = :id")
    suspend fun setDisappearingTimer(id: String, seconds: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM conversations WHERE isDemo = 1")
    suspend fun deleteDemoConversations()

    @Query("DELETE FROM conversations")
    suspend fun deleteAll()
}

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestampMillis ASC")
    fun observeForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE kind = 'PDF_NOTE' ORDER BY timestampMillis DESC")
    fun observePdfNotes(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE isStarred = 1 AND isDeletedForEveryone = 0 ORDER BY timestampMillis DESC")
    fun observeStarred(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE isDemo = 0 ORDER BY timestampMillis ASC")
    suspend fun getAllNonDemo(): List<MessageEntity>

    @Query(
        "SELECT envelopeId FROM messages WHERE conversationId = :conversationId " +
            "AND isOutgoing = 0 AND envelopeId IS NOT NULL ORDER BY timestampMillis DESC LIMIT 10",
    )
    suspend fun recentIncomingEnvelopeIds(conversationId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<MessageEntity>)

    @Query("UPDATE messages SET deliveryStatus = :status, hopPath = :hopPath, hopCount = :hopCount WHERE id = :id")
    suspend fun updateDelivery(id: String, status: String, hopPath: String, hopCount: Int)

    @Query("UPDATE messages SET reactionEmoji = :emoji WHERE id = :id")
    suspend fun setReaction(id: String, emoji: String?)

    @Query("UPDATE messages SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)

    @Query("UPDATE messages SET body = :newBody, isEdited = 1 WHERE id = :id")
    suspend fun editMessage(id: String, newBody: String)

    @Query(
        "UPDATE messages SET body = :placeholder, isDeletedForEveryone = 1, " +
            "mediaLocalPath = NULL, attachmentFileName = NULL, reactionEmoji = NULL, isStarred = 0 WHERE id = :id",
    )
    suspend fun markDeletedForEveryone(id: String, placeholder: String)

    @Query("UPDATE messages SET viewOnceOpened = 1, mediaLocalPath = NULL WHERE id = :id")
    suspend fun markViewOnceOpened(id: String)

    @Query("SELECT * FROM messages WHERE attachmentFileId = :fileId LIMIT 1")
    suspend fun findByAttachmentFileId(fileId: String): MessageEntity?

    @Query(
        "UPDATE messages SET attachmentTransferProgress = :progress, " +
            "attachmentTransferState = :state, attachmentStatusLabel = :statusLabel, " +
            "mediaLocalPath = COALESCE(:localPath, mediaLocalPath), " +
            "attachmentThumbnailPath = COALESCE(:thumbPath, attachmentThumbnailPath), " +
            "attachmentPageCount = COALESCE(:pageCount, attachmentPageCount) " +
            "WHERE id = :id",
    )
    suspend fun updateAttachmentTransfer(
        id: String,
        progress: Float,
        state: String,
        statusLabel: String,
        localPath: String? = null,
        thumbPath: String? = null,
        pageCount: Int? = null,
    )

    @Query("UPDATE messages SET pollJson = :pollJson WHERE id = :id")
    suspend fun updatePollJson(id: String, pollJson: String)

    @Query("DELETE FROM messages WHERE expiresAtMillis > 0 AND expiresAtMillis <= :nowMillis")
    suspend fun pruneExpiredMessages(nowMillis: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteForConversation(conversationId: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM messages WHERE isDemo = 1")
    suspend fun deleteDemoMessages()

    @Query("DELETE FROM messages")
    suspend fun deleteAll()
}

@Dao
interface MeshStorageDao {
    // Dedupe (capped at 10,000 IDs)
    @Query("SELECT EXISTS(SELECT 1 FROM mesh_dedupe WHERE envelopeId = :id)")
    suspend fun dedupeContains(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun dedupeInsert(entity: DedupeEntity)

    @Query("SELECT COUNT(*) FROM mesh_dedupe")
    suspend fun dedupeCount(): Int

    @Query(
        "DELETE FROM mesh_dedupe WHERE envelopeId IN " +
            "(SELECT envelopeId FROM mesh_dedupe ORDER BY seenAtMillis ASC LIMIT :limit)",
    )
    suspend fun dedupeTrimOldest(limit: Int)

    @Query("DELETE FROM mesh_dedupe")
    suspend fun dedupeClear()

    // Relay Store
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun relayPut(entity: RelayEnvelopeEntity)

    @Query("SELECT * FROM mesh_relay_store WHERE envelopeId = :id LIMIT 1")
    suspend fun relayGet(id: String): RelayEnvelopeEntity?

    @Query("SELECT * FROM mesh_relay_store WHERE expiresAt > :nowMillis ORDER BY priority DESC, storedAtMillis ASC")
    suspend fun relayGetAllValid(nowMillis: Long): List<RelayEnvelopeEntity>

    @Query("DELETE FROM mesh_relay_store WHERE envelopeId = :id")
    suspend fun relayRemove(id: String)

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM mesh_relay_store")
    suspend fun relayTotalBytes(): Long

    @Query("SELECT COUNT(*) FROM mesh_relay_store")
    suspend fun relayCount(): Int

    @Query("DELETE FROM mesh_relay_store WHERE expiresAt <= :nowMillis")
    suspend fun relayDeleteExpired(nowMillis: Long)

    @Query("SELECT * FROM mesh_relay_store ORDER BY priority ASC, storedAtMillis ASC LIMIT :limit")
    suspend fun relayLowestPriorityOldest(limit: Int): List<RelayEnvelopeEntity>

    @Query("DELETE FROM mesh_relay_store")
    suspend fun relayClear()

    // Outbox
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun outboxUpsert(entity: OutboxEnvelopeEntity)

    @Query("SELECT * FROM mesh_outbox WHERE expiresAt > :nowMillis")
    suspend fun outboxGetPending(nowMillis: Long): List<OutboxEnvelopeEntity>

    @Query("SELECT * FROM mesh_outbox WHERE envelopeId = :id LIMIT 1")
    suspend fun outboxGetById(id: String): OutboxEnvelopeEntity?

    @Query("UPDATE mesh_outbox SET sentIntoMesh = 1 WHERE envelopeId = :id")
    suspend fun outboxMarkSent(id: String)

    @Query("DELETE FROM mesh_outbox WHERE envelopeId = :id")
    suspend fun outboxRemove(id: String)

    @Query("SELECT COUNT(*) FROM mesh_outbox")
    suspend fun outboxCount(): Int

    @Query("DELETE FROM mesh_outbox")
    suspend fun outboxClear()

    // Blocked Keys
    @Query("SELECT EXISTS(SELECT 1 FROM mesh_blocked_keys WHERE publicKeyBase64 = :pubKey)")
    suspend fun isKeyBlocked(pubKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun blockKey(entity: BlockedKeyEntity)

    @Query("DELETE FROM mesh_blocked_keys WHERE publicKeyBase64 = :pubKey")
    suspend fun unblockKey(pubKey: String)

    @Query("SELECT publicKeyBase64 FROM mesh_blocked_keys")
    suspend fun getAllBlockedKeys(): List<String>

    @Query("DELETE FROM mesh_blocked_keys")
    suspend fun clearBlockedKeys()
}

@Dao
interface StudyNoteDao {
    @Query("SELECT * FROM study_notes ORDER BY isStarred DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<StudyNoteEntity>>

    @Query("SELECT * FROM study_notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudyNoteEntity?

    @Query("SELECT * FROM study_notes WHERE isDemo = 0 ORDER BY createdAtMillis DESC")
    suspend fun getAllNonDemo(): List<StudyNoteEntity>

    @Query("SELECT * FROM study_notes WHERE localPath = :path LIMIT 1")
    suspend fun getByPath(path: String): StudyNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: StudyNoteEntity)

    @Query("UPDATE study_notes SET subjectFolder = :subject WHERE id = :id")
    suspend fun updateSubject(id: String, subject: String)

    @Query("UPDATE study_notes SET bookmarkedPagesCsv = :csv WHERE id = :id")
    suspend fun updateBookmarks(id: String, csv: String)

    @Query("UPDATE study_notes SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)

    @Query("DELETE FROM study_notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_notes WHERE isDemo = 1")
    suspend fun deleteDemoNotes()

    @Query("DELETE FROM study_notes")
    suspend fun deleteAll()
}

@Dao
interface StatusUpdateDao {
    @Query("SELECT * FROM status_updates WHERE expiresAtMillis > :nowMillis ORDER BY isMine DESC, createdAtMillis DESC")
    fun observeActive(nowMillis: Long): Flow<List<StatusUpdateEntity>>

    @Query("SELECT * FROM status_updates ORDER BY isMine DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<StatusUpdateEntity>>

    @Query("SELECT COUNT(*) FROM status_updates")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(status: StatusUpdateEntity)

    @Query("UPDATE status_updates SET isViewed = 1 WHERE id = :id")
    suspend fun markViewed(id: String)

    @Query("DELETE FROM status_updates WHERE expiresAtMillis <= :nowMillis")
    suspend fun pruneExpired(nowMillis: Long)

    @Query("DELETE FROM status_updates WHERE isDemo = 1")
    suspend fun deleteDemo()

    @Query("DELETE FROM status_updates")
    suspend fun deleteAll()
}

@Dao
interface SosAlertDao {
    @Query("SELECT * FROM sos_alerts ORDER BY isAcknowledged ASC, createdAtMillis DESC")
    fun observeAll(): Flow<List<SosAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alert: SosAlertEntity)

    @Query("UPDATE sos_alerts SET isAcknowledged = 1 WHERE id = :id")
    suspend fun acknowledge(id: String)

    @Query("DELETE FROM sos_alerts WHERE isDemo = 1")
    suspend fun deleteDemo()

    @Query("DELETE FROM sos_alerts")
    suspend fun deleteAll()
}
