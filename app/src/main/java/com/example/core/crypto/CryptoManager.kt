package com.example.core.crypto

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.PublicKeySign
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.signature.SignatureConfig
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DeviceIdentityKeys(
    val shortDeviceId: String,
    val ed25519PublicBytes: ByteArray,
    val x25519PublicBytes: ByteArray,
    val ed25519Fingerprint: String,
    val x25519Fingerprint: String,
    val isKeystoreBacked: Boolean,
) {
    val ed25519PublicBase64: String
        get() = Base64.encodeToString(ed25519PublicBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    val x25519PublicBase64: String
        get() = Base64.encodeToString(x25519PublicBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

data class ParsedContactQr(
    val friendCode: String,
    val displayName: String,
    val ed25519PublicBase64: String,
    val x25519PublicBase64: String,
)

class CryptoManager(private val appContext: Context) {

    private val mutex = Mutex()
    private var initialized = false
    private var keystoreBacked = true

    private lateinit var signingHandle: KeysetHandle
    private lateinit var hybridHandle: KeysetHandle
    private lateinit var aeadHandle: KeysetHandle
    private var cachedIdentity: DeviceIdentityKeys? = null

    suspend fun ensureIdentityKeys(): DeviceIdentityKeys = mutex.withLock {
        cachedIdentity?.let { return it }
        withContext(Dispatchers.IO) {
            registerTinkIfNeeded()
            aeadHandle = loadOrCreateKeyset(KEYSET_LOCAL_AEAD, "AES256_GCM")
            signingHandle = loadImportedKeyset(KEY_IMPORTED_ED25519)
                ?: loadOrCreateKeyset(KEYSET_ED25519, "ED25519")
            hybridHandle = loadImportedKeyset(KEY_IMPORTED_X25519)
                ?: loadOrCreateKeyset(
                    KEYSET_X25519,
                    "DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM",
                )

            val edPubBytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(
                signingHandle.publicKeysetHandle,
            )
            val xPubBytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(
                hybridHandle.publicKeysetHandle,
            )

            val edHash = sha256(edPubBytes)
            val xHash = sha256(xPubBytes)

            val identity = DeviceIdentityKeys(
                shortDeviceId = edHash.take(4).joinToString("") { "%02X".format(it) },
                ed25519PublicBytes = edPubBytes,
                x25519PublicBytes = xPubBytes,
                ed25519Fingerprint = formatFingerprint(edHash),
                x25519Fingerprint = formatFingerprint(xHash),
                isKeystoreBacked = keystoreBacked,
            )
            cachedIdentity = identity
            identity
        }
    }

    suspend fun sign(payload: ByteArray): ByteArray {
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            val signer = signingHandle.getPrimitive(PublicKeySign::class.java)
            signer.sign(payload)
        }
    }

    suspend fun verifyWithSelf(signature: ByteArray, payload: ByteArray): Boolean {
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            try {
                val verifier = signingHandle.publicKeysetHandle.getPrimitive(PublicKeyVerify::class.java)
                verifier.verify(signature, payload)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun encryptLocal(plaintext: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray {
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            val aead = aeadHandle.getPrimitive(Aead::class.java)
            aead.encrypt(plaintext, associatedData)
        }
    }

    suspend fun decryptLocal(ciphertext: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray {
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            val aead = aeadHandle.getPrimitive(Aead::class.java)
            aead.decrypt(ciphertext, associatedData)
        }
    }

    /**
     * End-to-end encrypts a private message payload for a peer using Tink X25519/HPKE
     * (DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM). Relay nodes cannot decrypt this.
     */
    suspend fun encryptForPeer(
        recipientX25519PublicBase64: String,
        plaintext: ByteArray,
        contextInfo: ByteArray = ByteArray(0),
    ): ByteArray? {
        if (recipientX25519PublicBase64.isBlank()) return null
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            runCatching {
                val pubBytes = Base64.decode(
                    recipientX25519PublicBase64,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
                )
                val peerPublicHandle = TinkProtoKeysetFormat.parseKeysetWithoutSecret(pubBytes)
                val hybridEncrypt = peerPublicHandle.getPrimitive(HybridEncrypt::class.java)
                hybridEncrypt.encrypt(plaintext, contextInfo)
            }.getOrNull()
        }
    }

    /**
     * Decrypts an incoming X25519/HPKE ciphertext addressed to this device's Keystore-backed keyset.
     */
    suspend fun decryptFromPeer(
        ciphertext: ByteArray,
        contextInfo: ByteArray = ByteArray(0),
    ): ByteArray? {
        ensureIdentityKeys()
        return withContext(Dispatchers.Default) {
            runCatching {
                val hybridDecrypt = hybridHandle.getPrimitive(HybridDecrypt::class.java)
                hybridDecrypt.decrypt(ciphertext, contextInfo)
            }.getOrNull()
        }
    }

    fun deriveFriendCode(displayName: String, ed25519PublicBytes: ByteArray): String {
        val letters = displayName
            .uppercase()
            .filter { it in 'A'..'Z' }
            .take(4)
            .ifEmpty { "MESH" }
        val hash = sha256(ed25519PublicBytes)
        val suffix = buildString(4) {
            for (i in 0 until 4) {
                val idx = (hash[i].toInt() and 0xFF) % FRIEND_CODE_ALPHABET.length
                append(FRIEND_CODE_ALPHABET[idx])
            }
        }
        return "$letters-$suffix"
    }

    fun buildProfileQrUri(
        displayName: String,
        friendCode: String,
        keys: DeviceIdentityKeys,
    ): String {
        return Uri.Builder()
            .scheme("cmesh")
            .authority("v1")
            .appendPath("add")
            .appendQueryParameter("fc", friendCode)
            .appendQueryParameter("n", displayName.trim().take(40))
            .appendQueryParameter("sig", keys.ed25519PublicBase64)
            .appendQueryParameter("enc", keys.x25519PublicBase64)
            .build()
            .toString()
    }

    fun parseProfileQrUri(raw: String): ParsedContactQr? {
        return try {
            val uri = Uri.parse(raw.trim())
            if (uri.scheme != "cmesh" || uri.host != "v1") return null
            val fc = uri.getQueryParameter("fc")?.trim()?.uppercase().orEmpty()
            val name = uri.getQueryParameter("n")?.trim().orEmpty()
            val sig = uri.getQueryParameter("sig")?.trim().orEmpty()
            val enc = uri.getQueryParameter("enc")?.trim().orEmpty()
            if (fc.isBlank() || name.isBlank() || sig.isBlank()) return null
            ParsedContactQr(fc, name, sig, enc)
        } catch (_: Exception) {
            null
        }
    }

    fun computeSafetyNumberBlocks(
        localEd25519PublicBase64: String,
        peerEd25519PublicBase64: String,
    ): List<String> {
        val ordered = listOf(localEd25519PublicBase64, peerEd25519PublicBase64).sorted()
        val combined = (ordered[0] + "|" + ordered[1]).toByteArray(Charsets.UTF_8)
        // Two SHA-256 rounds produce 64 bytes -> 12 five-digit groups (60 digits)
        val digest1 = sha256(combined)
        val digest2 = sha256(digest1 + combined)
        val pool = digest1 + digest2
        return (0 until 12).map { blockIndex ->
            val offset = blockIndex * 4
            val value = ((pool[offset].toInt() and 0xFF) shl 24) or
                ((pool[offset + 1].toInt() and 0xFF) shl 16) or
                ((pool[offset + 2].toInt() and 0xFF) shl 8) or
                (pool[offset + 3].toInt() and 0xFF)
            val positive = value.toLong() and 0xFFFFFFFFL
            "%05d".format(positive % 100_000L)
        }
    }

    suspend fun exportIdentityKeysetsBase64(): Pair<String, String>? {
        ensureIdentityKeys()
        return withContext(Dispatchers.IO) {
            runCatching {
                val edBytes = TinkProtoKeysetFormat.serializeKeyset(
                    signingHandle,
                    InsecureSecretKeyAccess.get(),
                )
                val xBytes = TinkProtoKeysetFormat.serializeKeyset(
                    hybridHandle,
                    InsecureSecretKeyAccess.get(),
                )
                val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                Base64.encodeToString(edBytes, flags) to Base64.encodeToString(xBytes, flags)
            }.getOrNull()
        }
    }

    suspend fun importIdentityKeysetsBase64(
        ed25519Base64: String,
        x25519Base64: String,
    ): DeviceIdentityKeys? {
        if (ed25519Base64.isBlank() || x25519Base64.isBlank()) return null
        ensureIdentityKeys()
        val imported = mutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    val edBytes = Base64.decode(ed25519Base64, flags)
                    val xBytes = Base64.decode(x25519Base64, flags)
                    // Validate both keysets parse cleanly and provide their expected primitives
                    val parsedEd = TinkProtoKeysetFormat.parseKeyset(edBytes, InsecureSecretKeyAccess.get())
                    parsedEd.getPrimitive(PublicKeySign::class.java)
                    val parsedX = TinkProtoKeysetFormat.parseKeyset(xBytes, InsecureSecretKeyAccess.get())
                    parsedX.getPrimitive(HybridDecrypt::class.java)

                    val aead = aeadHandle.getPrimitive(Aead::class.java)
                    val encEd = aead.encrypt(edBytes, KEY_IMPORTED_ED25519.toByteArray(Charsets.UTF_8))
                    val encX = aead.encrypt(xBytes, KEY_IMPORTED_X25519.toByteArray(Charsets.UTF_8))

                    appContext.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_IMPORTED_ED25519, Base64.encodeToString(encEd, flags))
                        .putString(KEY_IMPORTED_X25519, Base64.encodeToString(encX, flags))
                        .commit()
                    cachedIdentity = null
                    true
                }.getOrDefault(false)
            }
        }
        return if (imported) ensureIdentityKeys() else null
    }

    suspend fun wipeAllKeys() = mutex.withLock {
        withContext(Dispatchers.IO) {
            appContext.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            cachedIdentity = null
        }
    }

    private fun registerTinkIfNeeded() {
        if (!initialized) {
            SignatureConfig.register()
            HybridConfig.register()
            AeadConfig.register()
            initialized = true
        }
    }

    private fun loadImportedKeyset(prefKey: String): KeysetHandle? {
        val prefs = appContext.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(prefKey, null) ?: return null
        return runCatching {
            val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            val encrypted = Base64.decode(encoded, flags)
            val aead = aeadHandle.getPrimitive(Aead::class.java)
            val decrypted = aead.decrypt(encrypted, prefKey.toByteArray(Charsets.UTF_8))
            TinkProtoKeysetFormat.parseKeyset(decrypted, InsecureSecretKeyAccess.get())
        }.getOrNull()
    }

    private fun loadOrCreateKeyset(keysetName: String, templateName: String): KeysetHandle {
        val template = KeyTemplates.get(templateName)
        return try {
            AndroidKeysetManager.Builder()
                .withSharedPref(appContext, keysetName, PREF_FILE_NAME)
                .withKeyTemplate(template)
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
        } catch (_: Exception) {
            // Fallback on emulators or devices where Android Keystore is unavailable
            keystoreBacked = false
            AndroidKeysetManager.Builder()
                .withSharedPref(appContext, "${keysetName}_fallback", PREF_FILE_NAME)
                .withKeyTemplate(template)
                .build()
                .keysetHandle
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun formatFingerprint(hash: ByteArray): String =
        hash.take(8).chunked(2).joinToString(" ") { pair ->
            pair.joinToString("") { "%02X".format(it) }
        }

    companion object {
        private const val PREF_FILE_NAME = "campus_mesh_tink_keysets"
        private const val MASTER_KEY_URI = "android-keystore://campus_mesh_master_key"
        private const val KEYSET_ED25519 = "cmesh_ed25519_signing_keyset"
        private const val KEYSET_X25519 = "cmesh_x25519_hpke_keyset"
        private const val KEYSET_LOCAL_AEAD = "cmesh_local_aead_keyset"
        private const val KEY_IMPORTED_ED25519 = "cmesh_imported_ed25519_enc"
        private const val KEY_IMPORTED_X25519 = "cmesh_imported_x25519_enc"
        private const val FRIEND_CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    }
}
