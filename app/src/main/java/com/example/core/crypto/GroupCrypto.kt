package com.example.core.crypto

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class ParsedGroupInvite(
    val groupId: String,
    val title: String,
    val groupKeyBase64: String,
    val creatorName: String,
    val creatorPubKey: String,
)

data class ParsedChannelInvite(
    val channelId: String,
    val title: String,
    val description: String,
    val creatorPubKey: String,
    val creatorName: String,
)

/**
 * Pure-JVM & Android AES-256-GCM group encryption plus compact group/channel invite URI codecs.
 * Each message uses a fresh 96-bit random IV and binds [groupId] as Authenticated Associated Data (AAD).
 */
object GroupCrypto {

    const val AES_GCM_PREFIX = "AESGCM1:"
    private const val KEY_BYTES = 32 // AES-256
    private const val IV_BYTES = 12 // 96-bit GCM nonce
    private const val TAG_BITS = 128

    private val rng = SecureRandom()

    fun generateGroupKeyBase64(): String {
        val key = ByteArray(KEY_BYTES)
        rng.nextBytes(key)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key)
    }

    fun encrypt(groupKeyBase64: String, groupId: String, plaintext: ByteArray): String? {
        return runCatching {
            val keyBytes = Base64.getUrlDecoder().decode(groupKeyBase64)
            if (keyBytes.size != KEY_BYTES) return null
            val iv = ByteArray(IV_BYTES)
            rng.nextBytes(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv),
            )
            cipher.updateAAD("CMESH_GRP|$groupId".toByteArray(Charsets.UTF_8))
            val ct = cipher.doFinal(plaintext)
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            AES_GCM_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(combined)
        }.getOrNull()
    }

    fun decrypt(groupKeyBase64: String, groupId: String, wirePayload: String): ByteArray? {
        if (!wirePayload.startsWith(AES_GCM_PREFIX)) return null
        return runCatching {
            val keyBytes = Base64.getUrlDecoder().decode(groupKeyBase64)
            if (keyBytes.size != KEY_BYTES) return null
            val combined = Base64.getUrlDecoder().decode(wirePayload.removePrefix(AES_GCM_PREFIX))
            if (combined.size <= IV_BYTES + 16) return null
            val iv = combined.copyOfRange(0, IV_BYTES)
            val ct = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(TAG_BITS, iv),
            )
            cipher.updateAAD("CMESH_GRP|$groupId".toByteArray(Charsets.UTF_8))
            cipher.doFinal(ct)
        }.getOrNull()
    }

    fun buildGroupInviteUri(
        groupId: String,
        title: String,
        groupKeyBase64: String,
        creatorName: String,
        creatorPubKey: String,
    ): String {
        return "cmesh://v1/group?id=${enc(groupId)}&n=${enc(title.take(40))}&k=${enc(groupKeyBase64)}&by=${enc(creatorName.take(30))}&sig=${enc(creatorPubKey)}"
    }

    fun parseGroupInviteUri(raw: String): ParsedGroupInvite? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("cmesh://v1/group?")) return null
        val params = parseQueryParams(trimmed.substringAfter("?"))
        val id = params["id"].orEmpty()
        val name = params["n"].orEmpty()
        val key = params["k"].orEmpty()
        if (id.isBlank() || name.isBlank() || key.isBlank()) return null
        return ParsedGroupInvite(
            groupId = id,
            title = name,
            groupKeyBase64 = key,
            creatorName = params["by"].orEmpty().ifBlank { "Student" },
            creatorPubKey = params["sig"].orEmpty(),
        )
    }

    fun buildChannelInviteUri(
        channelId: String,
        title: String,
        description: String,
        creatorPubKey: String,
        creatorName: String,
    ): String {
        return "cmesh://v1/channel?id=${enc(channelId)}&n=${enc(title.take(40))}&d=${enc(description.take(80))}&sig=${enc(creatorPubKey)}&by=${enc(creatorName.take(30))}"
    }

    fun parseChannelInviteUri(raw: String): ParsedChannelInvite? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("cmesh://v1/channel?")) return null
        val params = parseQueryParams(trimmed.substringAfter("?"))
        val id = params["id"].orEmpty()
        val name = params["n"].orEmpty()
        val sig = params["sig"].orEmpty()
        if (id.isBlank() || name.isBlank() || sig.isBlank()) return null
        return ParsedChannelInvite(
            channelId = id,
            title = name,
            description = params["d"].orEmpty(),
            creatorPubKey = sig,
            creatorName = params["by"].orEmpty().ifBlank { "Campus Admin" },
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun parseQueryParams(query: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotBlank()) out[k] = v
            }
        }
        return out
    }
}
