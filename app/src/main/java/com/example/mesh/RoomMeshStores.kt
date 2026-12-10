package com.example.mesh

import com.example.data.db.BlockedKeyEntity
import com.example.data.db.DedupeEntity
import com.example.data.db.MeshStorageDao
import com.example.data.db.OutboxEnvelopeEntity
import com.example.data.db.RelayEnvelopeEntity

class RoomDedupeStore(
    private val dao: MeshStorageDao,
    private val maxCapacity: Int = MeshConstants.DEDUPE_MAX_IDS,
) : DedupeStore {
    override suspend fun contains(id: String): Boolean = dao.dedupeContains(id)

    override suspend fun record(id: String, seenAtMillis: Long) {
        dao.dedupeInsert(DedupeEntity(id, seenAtMillis))
        val count = dao.dedupeCount()
        if (count > maxCapacity) {
            dao.dedupeTrimOldest(count - maxCapacity)
        }
    }

    override suspend fun size(): Int = dao.dedupeCount()

    override suspend fun clear() = dao.dedupeClear()
}

class RoomRelayStore(
    private val dao: MeshStorageDao,
) : RelayStore {
    override suspend fun put(envelope: MeshEnvelope, byteSize: Int, storedAtMillis: Long) {
        dao.relayPut(
            RelayEnvelopeEntity(
                envelopeId = envelope.id,
                envelopeJson = WireCodec.encodeEnvelope(envelope),
                priority = envelope.priority,
                expiresAt = envelope.expiresAt,
                byteSize = byteSize,
                storedAtMillis = storedAtMillis,
            ),
        )
    }

    override suspend fun get(id: String): MeshEnvelope? =
        dao.relayGet(id)?.let { WireCodec.decodeEnvelope(it.envelopeJson) }

    override suspend fun getAllValid(nowMillis: Long): List<MeshEnvelope> =
        dao.relayGetAllValid(nowMillis).mapNotNull { WireCodec.decodeEnvelope(it.envelopeJson) }

    override suspend fun remove(id: String) = dao.relayRemove(id)

    override suspend fun totalBytes(): Long = dao.relayTotalBytes()

    override suspend fun count(): Int = dao.relayCount()

    override suspend fun pruneExpiredAndCap(nowMillis: Long, maxBytes: Long) {
        dao.relayDeleteExpired(nowMillis)
        var currentBytes = dao.relayTotalBytes()
        while (currentBytes > maxBytes) {
            val batch = dao.relayLowestPriorityOldest(20)
            if (batch.isEmpty()) break
            for (item in batch) {
                if (currentBytes <= maxBytes) break
                dao.relayRemove(item.envelopeId)
                currentBytes -= item.byteSize.toLong()
            }
        }
    }

    override suspend fun clear() = dao.relayClear()
}

class RoomOutboxStore(
    private val dao: MeshStorageDao,
) : OutboxStore {
    override suspend fun enqueue(item: OutboxItem) {
        dao.outboxUpsert(
            OutboxEnvelopeEntity(
                envelopeId = item.envelope.id,
                envelopeJson = WireCodec.encodeEnvelope(item.envelope),
                conversationId = item.conversationId,
                messageId = item.messageId,
                expiresAt = item.envelope.expiresAt,
                sentIntoMesh = item.sentIntoMesh,
            ),
        )
    }

    override suspend fun getPending(nowMillis: Long): List<OutboxItem> =
        dao.outboxGetPending(nowMillis).mapNotNull { entity ->
            val env = WireCodec.decodeEnvelope(entity.envelopeJson) ?: return@mapNotNull null
            OutboxItem(
                envelope = env,
                conversationId = entity.conversationId,
                messageId = entity.messageId,
                sentIntoMesh = entity.sentIntoMesh,
            )
        }

    override suspend fun getByEnvelopeId(envelopeId: String): OutboxItem? {
        val entity = dao.outboxGetById(envelopeId) ?: return null
        val env = WireCodec.decodeEnvelope(entity.envelopeJson) ?: return null
        return OutboxItem(
            envelope = env,
            conversationId = entity.conversationId,
            messageId = entity.messageId,
            sentIntoMesh = entity.sentIntoMesh,
        )
    }

    override suspend fun markSentIntoMesh(envelopeId: String) = dao.outboxMarkSent(envelopeId)

    override suspend fun remove(envelopeId: String) = dao.outboxRemove(envelopeId)

    override suspend fun count(): Int = dao.outboxCount()

    override suspend fun clear() = dao.outboxClear()
}

class RoomBlockedKeysStore(
    private val dao: MeshStorageDao,
) : BlockedKeysStore {
    override suspend fun isBlocked(publicKeyBase64: String): Boolean =
        dao.isKeyBlocked(publicKeyBase64)

    override suspend fun block(publicKeyBase64: String) {
        dao.blockKey(BlockedKeyEntity(publicKeyBase64, System.currentTimeMillis()))
    }

    override suspend fun unblock(publicKeyBase64: String) = dao.unblockKey(publicKeyBase64)

    override suspend fun clear() = dao.clearBlockedKeys()
}
