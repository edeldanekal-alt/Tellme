package com.example.data

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Application-layer AES-256-GCM encryption for Tellme RTDB & Cloud Backup payloads:
 * - Private 1-on-1 chat rooms (keyed per sorted roomId)
 * - Public chat room (chat-umum encrypted envelope)
 * - Private user profile fields (email, nama, foto, pin keyed per uid)
 * - Real-time VoIP audio frames (keyed per callId + roomId)
 * - Google Drive cloud chat backup (keyed per uid)
 * - Salted multi-round SHA-256 verification for App Lock (6-digit PIN / Password)
 */
object TellmeCrypto {
    private const val ENVELOPE_PREFIX = "ENC1:"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val PROTOCOL_DOMAIN = "com.aistudio.tellme.kqmtxz|tellme-a51e3|v2"
    private val secureRandom = SecureRandom()

    fun isEncrypted(value: String?): Boolean {
        return value != null && value.startsWith(ENVELOPE_PREFIX)
    }

    fun encryptText(plainText: String, scopeContext: String): String {
        val rawBytes = plainText.toByteArray(StandardCharsets.UTF_8)
        return encryptBytes(rawBytes, scopeContext)
    }

    fun decryptText(maybeEncrypted: String, scopeContext: String): String {
        if (!isEncrypted(maybeEncrypted)) return maybeEncrypted
        val decrypted = decryptBytes(maybeEncrypted, scopeContext) ?: return ""
        return String(decrypted, StandardCharsets.UTF_8)
    }

    fun encryptBytes(plainBytes: ByteArray, scopeContext: String): String {
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveAesKey(scopeContext)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)
        return "$ENVELOPE_PREFIX${encodeBase64(iv)}:${encodeBase64(cipherBytes)}"
    }

    fun decryptBytes(envelope: String, scopeContext: String): ByteArray? {
        if (!isEncrypted(envelope)) return null
        return runCatching {
            val payload = envelope.removePrefix(ENVELOPE_PREFIX)
            val sep = payload.indexOf(':')
            if (sep <= 0) return null
            val iv = decodeBase64(payload.substring(0, sep)) ?: return null
            val cipherBytes = decodeBase64(payload.substring(sep + 1)) ?: return null
            if (iv.size != IV_BYTES || cipherBytes.isEmpty()) return null
            val key = deriveAesKey(scopeContext)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherBytes)
        }.getOrNull()
    }

    fun privateRoomScope(roomId: String): String = "private_chat:$roomId"

    fun groupScope(groupId: String): String = "group_chat:$groupId"

    fun publicChatScope(): String = "public_chat:chat-umum"

    fun userProfileScope(uid: String): String = "user_profile:$uid"

    fun voipCallScope(callId: String, roomId: String): String = "voip_call:$roomId:$callId"

    fun backupScope(uid: String): String = "gdrive_backup:$uid"

    fun hashPinIndex(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$PROTOCOL_DOMAIN|pin|${pin.trim().uppercase()}".toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashAppLockSecret(salt: String, secret: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var material = "$PROTOCOL_DOMAIN|applock|$salt|$secret".toByteArray(StandardCharsets.UTF_8)
        repeat(64) { round ->
            md.reset()
            md.update(byteArrayOf(round.toByte()))
            material = md.digest(material)
        }
        return material.joinToString("") { "%02x".format(it) }
    }

    fun verifyAppLockSecret(salt: String, candidate: String, expectedHash: String): Boolean {
        if (salt.isBlank() || expectedHash.isBlank() || candidate.isEmpty()) return false
        val actual = hashAppLockSecret(salt, candidate)
        return MessageDigest.isEqual(
            actual.toByteArray(StandardCharsets.UTF_8),
            expectedHash.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun deriveAesKey(scopeContext: String): SecretKeySpec {
        val md = MessageDigest.getInstance("SHA-256")
        var material = "$PROTOCOL_DOMAIN|$scopeContext".toByteArray(StandardCharsets.UTF_8)
        repeat(8) { round ->
            md.reset()
            md.update(byteArrayOf(round.toByte()))
            material = md.digest(material)
        }
        return SecretKeySpec(material, "AES")
    }

    private const val B64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encodeBase64(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) B64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) B64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decodeBase64(encoded: String): ByteArray? {
        val clean = encoded.filterNot { it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        if (clean.length % 4 != 0) return null

        val lookup = IntArray(128) { -1 }.apply {
            B64_ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
        }

        val pad = when {
            clean.endsWith("==") -> 2
            clean.endsWith("=") -> 1
            else -> 0
        }
        val out = ByteArray((clean.length / 4) * 3 - pad)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = clean[i].code
            val c1 = clean[i + 1].code
            val c2 = clean[i + 2]
            val c3 = clean[i + 3]
            if (c0 >= 128 || c1 >= 128) return null
            val v0 = lookup[c0]
            val v1 = lookup[c1]
            val v2 = if (c2 == '=') 0 else if (c2.code < 128) lookup[c2.code] else -1
            val v3 = if (c3 == '=') 0 else if (c3.code < 128) lookup[c3.code] else -1
            if (v0 < 0 || v1 < 0 || v2 < 0 || v3 < 0) return null

            val triple = (v0 shl 18) or (v1 shl 12) or (v2 shl 6) or v3
            out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (c2 != '=' && outIdx < out.size) {
                out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            }
            if (c3 != '=' && outIdx < out.size) {
                out[outIdx++] = (triple and 0xFF).toByte()
            }
            i += 4
        }
        return out
    }
}
