package com.example.mesh

import com.example.core.crypto.CryptoManager
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.signature.SignatureConfig
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface MeshSignerVerifier {
    suspend fun getPublicKeyBase64(): String
    suspend fun getShortDeviceId(): String
    suspend fun signBase64(data: ByteArray): String
    suspend fun verifyBase64(publicKeyBase64: String, signatureBase64: String, data: ByteArray): Boolean

    suspend fun getEncryptionPublicKeyBase64(): String = ""

    suspend fun encryptForPeerBase64(
        recipientEncPubKeyBase64: String,
        plaintext: ByteArray,
        contextInfo: ByteArray = ByteArray(0),
    ): String? = null

    suspend fun decryptFromPeerBase64(
        ciphertextBase64: String,
        contextInfo: ByteArray = ByteArray(0),
    ): ByteArray? = null
}

class TinkMeshSignerVerifier(
    private val cryptoManager: CryptoManager,
) : MeshSignerVerifier {

    init {
        runCatching { SignatureConfig.register() }
        runCatching { HybridConfig.register() }
    }

    override suspend fun getPublicKeyBase64(): String =
        cryptoManager.ensureIdentityKeys().ed25519PublicBase64

    override suspend fun getShortDeviceId(): String =
        cryptoManager.ensureIdentityKeys().shortDeviceId

    override suspend fun getEncryptionPublicKeyBase64(): String =
        cryptoManager.ensureIdentityKeys().x25519PublicBase64

    override suspend fun signBase64(data: ByteArray): String {
        val sig = cryptoManager.sign(data)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sig)
    }

    override suspend fun verifyBase64(
        publicKeyBase64: String,
        signatureBase64: String,
        data: ByteArray,
    ): Boolean = withContext(Dispatchers.Default) {
        if (publicKeyBase64.isBlank() || signatureBase64.isBlank()) return@withContext false
        runCatching {
            val pubBytes = Base64.getUrlDecoder().decode(publicKeyBase64)
            val sigBytes = Base64.getUrlDecoder().decode(signatureBase64)
            val handle = TinkProtoKeysetFormat.parseKeysetWithoutSecret(pubBytes)
            val verifier = handle.getPrimitive(PublicKeyVerify::class.java)
            verifier.verify(sigBytes, data)
            true
        }.getOrDefault(false)
    }

    override suspend fun encryptForPeerBase64(
        recipientEncPubKeyBase64: String,
        plaintext: ByteArray,
        contextInfo: ByteArray,
    ): String? {
        val ct = cryptoManager.encryptForPeer(recipientEncPubKeyBase64, plaintext, contextInfo)
            ?: return null
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ct)
    }

    override suspend fun decryptFromPeerBase64(
        ciphertextBase64: String,
        contextInfo: ByteArray,
    ): ByteArray? {
        val ct = runCatching { Base64.getUrlDecoder().decode(ciphertextBase64) }.getOrNull()
            ?: return null
        return cryptoManager.decryptFromPeer(ct, contextInfo)
    }
}
