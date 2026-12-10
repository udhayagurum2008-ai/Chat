package com.example.core.backup

import android.content.Context
import android.net.Uri
import com.example.mesh.WireCodec
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class BackupProfileSnapshot(
    val displayName: String,
    val aboutText: String,
    val avatarColorIndex: Int,
    val friendCode: String,
    val themeMode: String = "SYSTEM",
    val chatTextSize: String = "DEFAULT",
    val chatWallpaper: String = "MIDNIGHT_GRID",
    val sendReadReceipts: Boolean = true,
)

@Serializable
data class BackupConversationSnapshot(
    val id: String,
    val title: String,
    val subtitle: String,
    val friendCode: String,
    val peerPubKeyBase64: String,
    val peerEncPubKeyBase64: String = "",
    val type: String = "DIRECT",
    val avatarColorIndex: Int = 0,
    val lastMessagePreview: String = "",
    val lastMessageTimeMillis: Long = 0L,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val isVerified: Boolean = false,
    val isMessageRequest: Boolean = false,
    val isBlocked: Boolean = false,
    val groupKeyBase64: String = "",
    val groupMembersCsv: String = "",
    val channelCreatorPubKey: String = "",
    val isChannelOwner: Boolean = false,
    val isFollowingChannel: Boolean = true,
    val disappearingTimerSeconds: Long = 0L,
)

@Serializable
data class BackupMessageSnapshot(
    val id: String,
    val conversationId: String,
    val senderName: String,
    val isOutgoing: Boolean,
    val kind: String = "TEXT",
    val body: String,
    val timestampMillis: Long,
    val deliveryStatus: String = "DELIVERED",
    val hopPath: String = "Restored from backup",
    val hopCount: Int = 1,
    val replyToSender: String? = null,
    val replyToPreview: String? = null,
    val reactionEmoji: String? = null,
    val isStarred: Boolean = false,
    val isForwarded: Boolean = false,
    val isEdited: Boolean = false,
    val isDeletedForEveryone: Boolean = false,
    val attachmentFileName: String? = null,
    val attachmentPageCount: Int? = null,
    val attachmentSizeLabel: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSubject: String? = null,
    val pollJson: String? = null,
    val expiresAtMillis: Long = 0L,
)

@Serializable
data class BackupStudyNoteSnapshot(
    val id: String,
    val title: String,
    val fileName: String,
    val subjectFolder: String = "General",
    val mimeType: String = "application/pdf",
    val pageCount: Int = 1,
    val sizeBytes: Long = 0L,
    val sha256Hex: String = "",
    val senderName: String = "You",
    val conversationId: String? = null,
    val bookmarkedPagesCsv: String = "",
    val isStarred: Boolean = false,
    val createdAtMillis: Long = 0L,
    val fileBytesBase64: String? = null,
)

@Serializable
data class CampusBackupPayload(
    val version: Int = 1,
    val exportedAtMillis: Long,
    val ed25519KeysetBase64: String,
    val x25519KeysetBase64: String,
    val profile: BackupProfileSnapshot,
    val conversations: List<BackupConversationSnapshot> = emptyList(),
    val messages: List<BackupMessageSnapshot> = emptyList(),
    val studyNotes: List<BackupStudyNoteSnapshot> = emptyList(),
    val blockedKeys: List<String> = emptyList(),
)

@Serializable
private data class EncryptedBackupContainer(
    val magic: String = BACKUP_MAGIC,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = PBKDF2_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
)

private const val BACKUP_MAGIC = "CMESH_BAK_V1"
private const val PBKDF2_ITERATIONS = 120_000
private const val KEY_LENGTH_BITS = 256
private const val GCM_TAG_BITS = 128

/**
 * Offline passphrase-encrypted backup & restore engine for Campus Mesh.
 * Uses PBKDF2-HMAC-SHA256 (120,000 iterations) + AES-256-GCM with AAD.
 * Zero internet, zero cloud — saves locally via SAF or sends directly phone-to-phone via Nearby.
 */
object EncryptedBackupManager {
    const val MIME_TYPE = "application/x-campusmesh-backup"
    const val FILE_EXTENSION = ".cmeshbak"
    const val MAX_INLINE_NOTE_BYTES = 1_500_000L // Inline small PDFs up to 1.5 MB per note
    const val MIN_PASSPHRASE_LENGTH = 8

    private val secureRandom = SecureRandom()
    private val aadBytes = "CMESH_BACKUP_V1".toByteArray(Charsets.UTF_8)

    fun encryptBackup(payload: CampusBackupPayload, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters"
        }
        val plaintext = WireCodec.json
            .encodeToString(CampusBackupPayload.serializer(), payload)
            .toByteArray(Charsets.UTF_8)

        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val secretKey = deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aadBytes)
        val ciphertext = cipher.doFinal(plaintext)

        val container = EncryptedBackupContainer(
            magic = BACKUP_MAGIC,
            kdf = "PBKDF2WithHmacSHA256",
            iterations = PBKDF2_ITERATIONS,
            saltBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(salt),
            ivBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(iv),
            ciphertextBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(ciphertext),
        )
        return WireCodec.json
            .encodeToString(EncryptedBackupContainer.serializer(), container)
            .toByteArray(Charsets.UTF_8)
    }

    fun decryptBackup(fileBytes: ByteArray, passphrase: String): CampusBackupPayload? {
        if (fileBytes.isEmpty() || passphrase.isEmpty()) return null
        return runCatching {
            val rawJson = fileBytes.toString(Charsets.UTF_8)
            val container = WireCodec.json.decodeFromString<EncryptedBackupContainer>(rawJson)
            if (container.magic != BACKUP_MAGIC) return null
            if (container.iterations < 10_000 || container.iterations > 1_000_000) return null

            val salt = Base64.getUrlDecoder().decode(container.saltBase64)
            val iv = Base64.getUrlDecoder().decode(container.ivBase64)
            val ciphertext = Base64.getUrlDecoder().decode(container.ciphertextBase64)
            val secretKey = deriveAesKey(passphrase, salt, container.iterations)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aadBytes)
            val plaintext = cipher.doFinal(ciphertext)
            WireCodec.json.decodeFromString<CampusBackupPayload>(plaintext.toString(Charsets.UTF_8))
        }.getOrNull()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isBackupFileName(fileName: String, mimeType: String): Boolean {
        return fileName.endsWith(FILE_EXTENSION, ignoreCase = true) ||
            mimeType.equals(MIME_TYPE, ignoreCase = true)
    }

    fun suggestedBackupFileName(friendCode: String): String {
        val clean = friendCode.uppercase().filter { it.isLetterOrDigit() || it == '-' }.ifBlank { "CAMPUS" }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        return "CampusMesh_${clean}_$stamp$FILE_EXTENSION"
    }

    suspend fun writeBackupToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } != null
            }.getOrDefault(false)
        }

    suspend fun readBackupFromUri(context: Context, uri: Uri): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes()
                }
            }.getOrNull()
        }

    suspend fun saveTempBackupForNearby(context: Context, fileName: String, bytes: ByteArray): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(dir, safeName)
            file.writeBytes(bytes)
            file
        }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }
}
