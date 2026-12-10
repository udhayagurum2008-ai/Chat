package com.example.mesh

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class RelayPolicy {
    OFF,
    ONLY_WHILE_CHARGING,
    ALWAYS,
}

data class OutboxItem(
    val envelope: MeshEnvelope,
    val conversationId: String,
    val messageId: String,
    val sentIntoMesh: Boolean = false,
)

interface DedupeStore {
    suspend fun contains(id: String): Boolean
    suspend fun record(id: String, seenAtMillis: Long)
    suspend fun size(): Int
    suspend fun clear()
}

interface RelayStore {
    suspend fun put(envelope: MeshEnvelope, byteSize: Int, storedAtMillis: Long)
    suspend fun get(id: String): MeshEnvelope?
    suspend fun getAllValid(nowMillis: Long): List<MeshEnvelope>
    suspend fun remove(id: String)
    suspend fun totalBytes(): Long
    suspend fun count(): Int
    suspend fun pruneExpiredAndCap(nowMillis: Long, maxBytes: Long)
    suspend fun clear()
}

interface OutboxStore {
    suspend fun enqueue(item: OutboxItem)
    suspend fun getPending(nowMillis: Long): List<OutboxItem>
    suspend fun getByEnvelopeId(envelopeId: String): OutboxItem?
    suspend fun markSentIntoMesh(envelopeId: String)
    suspend fun remove(envelopeId: String)
    suspend fun count(): Int
    suspend fun clear()
}

interface BlockedKeysStore {
    suspend fun isBlocked(publicKeyBase64: String): Boolean
    suspend fun block(publicKeyBase64: String)
    suspend fun unblock(publicKeyBase64: String)
    suspend fun clear()
}

/**
 * In-memory stores implementing the exact 10,000-ID dedupe cap, relay byte cap, and outbox semantics.
 * Used for pure-JVM multi-phone unit tests.
 */
class InMemoryDedupeStore(
    private val maxCapacity: Int = MeshConstants.DEDUPE_MAX_IDS,
) : DedupeStore {
    private val mutex = Mutex()
    private val map = LinkedHashMap<String, Long>(256, 0.75f, false)

    override suspend fun contains(id: String): Boolean = mutex.withLock { map.containsKey(id) }

    override suspend fun record(id: String, seenAtMillis: Long) = mutex.withLock {
        map[id] = seenAtMillis
        while (map.size > maxCapacity) {
            val eldestKey = map.entries.firstOrNull()?.key ?: break
            map.remove(eldestKey)
        }
    }

    override suspend fun size(): Int = mutex.withLock { map.size }
    override suspend fun clear() = mutex.withLock { map.clear() }
}

class InMemoryRelayStore : RelayStore {
    private data class Entry(
        val envelope: MeshEnvelope,
        val byteSize: Int,
        val storedAtMillis: Long,
    )

    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Entry>()

    override suspend fun put(envelope: MeshEnvelope, byteSize: Int, storedAtMillis: Long) = mutex.withLock {
        entries[envelope.id] = Entry(envelope, byteSize, storedAtMillis)
    }

    override suspend fun get(id: String): MeshEnvelope? = mutex.withLock { entries[id]?.envelope }

    override suspend fun getAllValid(nowMillis: Long): List<MeshEnvelope> = mutex.withLock {
        entries.values
            .filter { it.envelope.expiresAt > nowMillis }
            .map { it.envelope }
    }

    override suspend fun remove(id: String) = mutex.withLock {
        entries.remove(id)
        Unit
    }

    override suspend fun totalBytes(): Long = mutex.withLock {
        entries.values.sumOf { it.byteSize.toLong() }
    }

    override suspend fun count(): Int = mutex.withLock { entries.size }

    override suspend fun pruneExpiredAndCap(nowMillis: Long, maxBytes: Long) = mutex.withLock {
        val expired = entries.filterValues { it.envelope.expiresAt <= nowMillis }.keys.toList()
        expired.forEach { entries.remove(it) }

        var total = entries.values.sumOf { it.byteSize.toLong() }
        if (total > maxBytes) {
            // Evict lowest priority, oldest stored first
            val candidates = entries.values
                .sortedWith(compareBy<Entry> { it.envelope.priority }.thenBy { it.storedAtMillis })
            for (c in candidates) {
                if (total <= maxBytes) break
                entries.remove(c.envelope.id)
                total -= c.byteSize.toLong()
            }
        }
    }

    override suspend fun clear() = mutex.withLock { entries.clear() }
}

class InMemoryOutboxStore : OutboxStore {
    private val mutex = Mutex()
    private val items = LinkedHashMap<String, OutboxItem>()

    override suspend fun enqueue(item: OutboxItem) = mutex.withLock {
        items[item.envelope.id] = item
    }

    override suspend fun getPending(nowMillis: Long): List<OutboxItem> = mutex.withLock {
        items.values.filter { it.envelope.expiresAt > nowMillis }
    }

    override suspend fun getByEnvelopeId(envelopeId: String): OutboxItem? = mutex.withLock {
        items[envelopeId]
    }

    override suspend fun markSentIntoMesh(envelopeId: String) {
        mutex.withLock {
            items[envelopeId]?.let { items[envelopeId] = it.copy(sentIntoMesh = true) }
        }
    }

    override suspend fun remove(envelopeId: String) = mutex.withLock {
        items.remove(envelopeId)
        Unit
    }

    override suspend fun count(): Int = mutex.withLock { items.size }
    override suspend fun clear() = mutex.withLock { items.clear() }
}

class InMemoryBlockedKeysStore : BlockedKeysStore {
    private val mutex = Mutex()
    private val blocked = HashSet<String>()

    override suspend fun isBlocked(publicKeyBase64: String): Boolean = mutex.withLock {
        publicKeyBase64 in blocked
    }

    override suspend fun block(publicKeyBase64: String) = mutex.withLock {
        blocked.add(publicKeyBase64)
        Unit
    }

    override suspend fun unblock(publicKeyBase64: String) = mutex.withLock {
        blocked.remove(publicKeyBase64)
        Unit
    }

    override suspend fun clear() = mutex.withLock {
        blocked.clear()
    }
}
