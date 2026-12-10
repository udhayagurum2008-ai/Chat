package com.example.mesh

import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object MeshConstants {
    const val SERVICE_ID = "com.campusmesh.p2p.v1"
    const val PROTOCOL_VERSION = 1
    const val DEFAULT_TTL = 8
    const val MAX_ENVELOPE_BYTES = 256 * 1024
    const val MAX_FUTURE_SKEW_MS = 5L * 60L * 1000L
    const val RATE_LIMIT_WINDOW_MS = 60L * 1000L
    const val RATE_LIMIT_MAX_PER_MIN = 10
    const val DEDUPE_MAX_IDS = 10_000
    const val DEFAULT_SYNC_BYTE_BUDGET = 512 * 1024
    const val DEFAULT_ENVELOPE_LIFETIME_MS = 24L * 60L * 60L * 1000L
    const val CHUNK_SIZE_BYTES = 32 * 1024
    const val MAX_CHUNK_RELAY_BYTES = 2 * 1024 * 1024
    const val MAX_RELAY_FILE_BYTES = 5 * 1024 * 1024
    const val FILE_CHUNK_RATE_LIMIT_PER_MIN = 160
    const val HPKE_PAYLOAD_PREFIX = "HPKE1:"
}

@Serializable
enum class EnvelopeType(val defaultPriority: Int) {
    SOS(100),
    RECEIPT(80),
    DM(70),
    CONTACT_REQUEST(65),
    GROUP(60),
    CHANNEL(50),
    FILE_OFFER(45),
    FILE_CHUNK(40),
    STATUS(30),
    PRESENCE(20),
}

@Serializable
data class MeshEnvelope(
    val id: String,
    val type: EnvelopeType,
    val senderPubKey: String,
    val recipientId: String,
    val createdAt: Long,
    val expiresAt: Long,
    val ttl: Int = MeshConstants.DEFAULT_TTL,
    val priority: Int = type.defaultPriority,
    val payload: String,
    val signature: String = "",
) {
    /**
     * Canonical bytes signed by the originator's Ed25519 key.
     * Excludes [ttl] so intermediate relays can decrement hop count without breaking signature verification.
     */
    fun canonicalSignableBytes(): ByteArray {
        val canonical = buildString {
            append("CMESH1|")
            append(id).append('|')
            append(type.name).append('|')
            append(senderPubKey).append('|')
            append(recipientId).append('|')
            append(createdAt).append('|')
            append(expiresAt).append('|')
            append(priority).append('|')
            append(payload)
        }
        return canonical.toByteArray(Charsets.UTF_8)
    }

    fun estimatedByteSize(): Int =
        id.length + senderPubKey.length + recipientId.length + payload.length + signature.length + 128
}

@Serializable
data class ReceiptPayload(
    val originalEnvelopeId: String,
    val recipientPubKey: String,
    val deliveredAt: Long,
    val status: String = "DELIVERED",
)

object DmAction {
    const val MESSAGE = "MESSAGE"
    const val REACTION = "REACTION"
    const val EDIT = "EDIT"
    const val DELETE_FOR_EVERYONE = "DELETE_FOR_EVERYONE"
}

@Serializable
data class DmPayload(
    val text: String,
    val senderName: String,
    val friendCode: String,
    val kind: String = "TEXT",
    val conversationHint: String = "",
    val action: String = DmAction.MESSAGE,
    val messageId: String = "",
    val targetMessageId: String? = null,
    val reactionEmoji: String? = null,
    val replyToSender: String? = null,
    val replyToPreview: String? = null,
    val isForwarded: Boolean = false,
    val mediaBase64: String? = null,
    val mediaMime: String? = null,
    val mediaDurationMs: Long = 0L,
    val isViewOnce: Boolean = false,
    val senderEncPubKey: String = "",
)

@Serializable
data class PresencePayload(
    val displayName: String,
    val friendCode: String,
    val isTyping: Boolean = false,
    val senderEncPubKey: String = "",
)

@Serializable
data class FileOfferPayload(
    val fileId: String,
    val fileName: String,
    val mimeType: String,
    val subjectFolder: String = "General",
    val sizeBytes: Long,
    val pageCount: Int = 1,
    val totalChunks: Int,
    val fileSha256Hex: String,
    val senderName: String,
    val friendCode: String,
    val senderEncPubKey: String = "",
    val messageId: String = "",
    val conversationHint: String = "",
    val transportMode: String = "CHUNKED_RELAY",
)

object GroupAction {
    const val MESSAGE = "MESSAGE"
    const val POLL_CREATE = "POLL_CREATE"
    const val POLL_VOTE = "POLL_VOTE"
    const val MEMBER_JOIN = "MEMBER_JOIN"
    const val MEMBER_REMOVE = "MEMBER_REMOVE"
    const val KEY_ROTATE = "KEY_ROTATE"
}

@Serializable
data class GroupMessagePayload(
    val action: String = GroupAction.MESSAGE,
    val groupId: String,
    val groupName: String = "",
    val messageId: String = "",
    val senderName: String,
    val friendCode: String,
    val text: String = "",
    val replyToSender: String? = null,
    val replyToPreview: String? = null,
    val pollQuestion: String? = null,
    val pollOptions: List<String> = emptyList(),
    val pollAllowMultiple: Boolean = false,
    val pollTargetMessageId: String? = null,
    val pollOptionIndex: Int = -1,
    val targetMemberCode: String? = null,
)

@Serializable
data class PollOptionItem(
    val text: String,
    val voterCodes: List<String> = emptyList(),
)

@Serializable
data class PollStateJson(
    val question: String,
    val allowMultiple: Boolean = false,
    val options: List<PollOptionItem> = emptyList(),
)

@Serializable
data class ChannelPostPayload(
    val channelId: String,
    val channelName: String,
    val channelDescription: String = "",
    val postId: String,
    val senderName: String,
    val text: String,
)

@Serializable
data class StatusUpdatePayload(
    val statusId: String,
    val senderName: String,
    val friendCode: String,
    val text: String,
    val bgColorIndex: Int = 0,
    val mediaBase64: String? = null,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
)

@Serializable
data class SosAlertPayload(
    val alertId: String,
    val category: String,
    val message: String,
    val manualLocation: String = "",
    val senderName: String,
    val friendCode: String,
    val createdAtMillis: Long,
)

@Serializable
sealed class WireFrame {
    @Serializable
    @SerialName("hello")
    data class Hello(
        val protocolVersion: Int,
        val shortDeviceId: String,
        val displayName: String,
        val friendCode: String,
        val senderPubKey: String,
        val senderEncPubKey: String = "",
        val capabilities: String = "BLE",
        val estimatedReachable: Int = 1,
        val timestampMillis: Long,
        val signature: String,
    ) : WireFrame() {
        fun canonicalSignableBytes(): ByteArray =
            "HELLO|$protocolVersion|$shortDeviceId|$displayName|$friendCode|$senderPubKey|$senderEncPubKey|$capabilities|$timestampMillis"
                .toByteArray(Charsets.UTF_8)
    }

    @Serializable
    @SerialName("digest")
    data class InventoryDigest(
        val envelopeIds: List<String>,
    ) : WireFrame()

    @Serializable
    @SerialName("request")
    data class RequestMissing(
        val envelopeIds: List<String>,
    ) : WireFrame()

    @Serializable
    @SerialName("envelope")
    data class EnvelopePacket(
        val envelope: MeshEnvelope,
    ) : WireFrame()

    @Serializable
    @SerialName("file_meta")
    data class FileTransferMeta(
        val nearbyPayloadId: Long,
        val fileId: String,
        val fileName: String,
        val mimeType: String,
        val subjectFolder: String = "General",
        val sizeBytes: Long,
        val pageCount: Int = 1,
        val fileSha256Hex: String,
        val senderName: String,
        val friendCode: String,
        val senderPubKey: String,
        val senderEncPubKey: String = "",
        val messageId: String = "",
    ) : WireFrame()
}

object WireCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "frameType"
    }

    fun encodeFrame(frame: WireFrame): ByteArray =
        json.encodeToString(WireFrame.serializer(), frame).toByteArray(Charsets.UTF_8)

    fun decodeFrame(bytes: ByteArray): WireFrame? =
        runCatching {
            json.decodeFromString(WireFrame.serializer(), bytes.toString(Charsets.UTF_8))
        }.getOrNull()

    fun encodeEnvelope(envelope: MeshEnvelope): String =
        json.encodeToString(envelope)

    fun decodeEnvelope(raw: String): MeshEnvelope? =
        runCatching { json.decodeFromString<MeshEnvelope>(raw) }.getOrNull()
}

data class EndpointDescriptor(
    val shortDeviceId: String,
    val protocolVersion: Int,
    val capabilities: String,
) {
    fun encode(): String = "$shortDeviceId|$protocolVersion|$capabilities"

    companion object {
        fun parse(raw: String): EndpointDescriptor? {
            val parts = raw.split("|")
            if (parts.size < 3) return null
            val version = parts[1].toIntOrNull() ?: return null
            if (parts[0].isBlank()) return null
            return EndpointDescriptor(
                shortDeviceId = parts[0].trim(),
                protocolVersion = version,
                capabilities = parts[2].trim(),
            )
        }
    }
}

@Serializable
data class FileChunk(
    val fileId: String,
    val chunkIndex: Int,
    val totalChunks: Int,
    val chunkSha256Hex: String,
    val fileSha256Hex: String,
    val dataBase64: String,
)

enum class ChunkAcceptResult {
    ACCEPTED_IN_PROGRESS,
    DUPLICATE_IGNORED,
    COMPLETED_VERIFIED,
    REJECTED_BAD_CHUNK_HASH,
    REJECTED_BAD_FILE_HASH,
    REJECTED_INVALID_INDEX,
}

/**
 * Splits small files (<= 5 MB) into checksummed 32 KB chunks and reassembles out-of-order
 * chunks with SHA-256 integrity verification and resume support.
 */
object FileChunker {

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun split(
        fileId: String,
        bytes: ByteArray,
        chunkSize: Int = MeshConstants.CHUNK_SIZE_BYTES,
    ): List<FileChunk> {
        require(chunkSize > 0) { "chunkSize must be > 0" }
        val fileHash = sha256Hex(bytes)
        if (bytes.isEmpty()) {
            return listOf(
                FileChunk(
                    fileId = fileId,
                    chunkIndex = 0,
                    totalChunks = 1,
                    chunkSha256Hex = sha256Hex(ByteArray(0)),
                    fileSha256Hex = fileHash,
                    dataBase64 = "",
                ),
            )
        }
        val total = (bytes.size + chunkSize - 1) / chunkSize
        val encoder = Base64.getEncoder()
        return List(total) { idx ->
            val start = idx * chunkSize
            val end = minOf(start + chunkSize, bytes.size)
            val slice = bytes.copyOfRange(start, end)
            FileChunk(
                fileId = fileId,
                chunkIndex = idx,
                totalChunks = total,
                chunkSha256Hex = sha256Hex(slice),
                fileSha256Hex = fileHash,
                dataBase64 = encoder.encodeToString(slice),
            )
        }
    }
}

class ChunkReassembler(
    val fileId: String,
    val totalChunks: Int,
    val expectedFileSha256Hex: String,
) {
    private val received = HashMap<Int, ByteArray>()
    var assembledBytes: ByteArray? = null
        private set

    fun missingChunkIndices(): List<Int> =
        (0 until totalChunks).filter { it !in received }

    fun progressFraction(): Float =
        if (totalChunks <= 0) 0f else received.size.toFloat() / totalChunks.toFloat()

    fun addChunk(chunk: FileChunk): ChunkAcceptResult {
        if (chunk.fileId != fileId ||
            chunk.totalChunks != totalChunks ||
            chunk.chunkIndex !in 0 until totalChunks
        ) {
            return ChunkAcceptResult.REJECTED_INVALID_INDEX
        }
        if (chunk.chunkIndex in received) {
            return ChunkAcceptResult.DUPLICATE_IGNORED
        }
        val raw = runCatching { Base64.getDecoder().decode(chunk.dataBase64) }.getOrNull()
            ?: return ChunkAcceptResult.REJECTED_BAD_CHUNK_HASH
        if (FileChunker.sha256Hex(raw) != chunk.chunkSha256Hex) {
            return ChunkAcceptResult.REJECTED_BAD_CHUNK_HASH
        }
        received[chunk.chunkIndex] = raw
        if (received.size < totalChunks) {
            return ChunkAcceptResult.ACCEPTED_IN_PROGRESS
        }
        val totalSize = (0 until totalChunks).sumOf { received[it]!!.size }
        val merged = ByteArray(totalSize)
        var offset = 0
        for (i in 0 until totalChunks) {
            val part = received[i]!!
            System.arraycopy(part, 0, merged, offset, part.size)
            offset += part.size
        }
        return if (FileChunker.sha256Hex(merged) == expectedFileSha256Hex) {
            assembledBytes = merged
            ChunkAcceptResult.COMPLETED_VERIFIED
        } else {
            ChunkAcceptResult.REJECTED_BAD_FILE_HASH
        }
    }
}
