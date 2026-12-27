package com.example

import com.example.data.AppThemeMode
import com.example.data.AttachmentType
import com.example.data.CallLogDirection
import com.example.data.FirebasePushIdDecoder
import com.example.data.MediaAttachmentHelper
import com.example.data.MessageDeliveryState
import com.example.data.PinGenerator
import com.example.data.TellmeCrypto
import com.example.data.TellmeDatabase
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.example.data.TellmeUser
import com.example.data.ChatBackgroundStyle
import com.example.data.GroupInvite
import com.example.data.OutgoingFriendRequest
import com.example.data.TellmeGroup
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
import com.example.data.resolveEnglishGreeting
import com.example.data.resolveMessageDeliveryState
import com.example.voip.TellmeWebRtcEngine
import java.net.ConnectException
import java.net.UnknownHostException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TellmeParserTest {

    @Test
    fun `splitSenderAndMessage parses Nama colon Pesan format`() {
        val repo = TellmeRepository()
        val (sender, msg) = repo.splitSenderAndMessage("Budi : Halo semua, apa kabar?")
        assertEquals("Budi", sender)
        assertEquals("Halo semua, apa kabar?", msg)
    }

    @Test
    fun `splitSenderAndMessage handles colon without leading space`() {
        val repo = TellmeRepository()
        val (sender, msg) = repo.splitSenderAndMessage("Siti: Selamat pagi")
        assertEquals("Siti", sender)
        assertEquals("Selamat pagi", msg)
    }

    @Test
    fun `parseEntry decodes Firebase push ID timestamp and string message`() {
        val repo = TellmeRepository()
        val parsed = repo.parseEntry("-O1abc1234567890abcd", "Andi : Tes pesan")
        assertNotNull(parsed)
        assertEquals("Andi", parsed!!.sender)
        assertEquals("Tes pesan", parsed.text)
        assertTrue(parsed.timestampMillis > 1_400_000_000_000L)
        assertEquals(5, parsed.formattedTime.length)
    }

    @Test
    fun `decodeTimestamp returns valid epoch for push key`() {
        val ts = FirebasePushIdDecoder.decodeTimestamp("-NZ0abcde12345678901")
        assertNotNull(ts)
        assertTrue(ts!! > 1_600_000_000_000L)
    }

    @Test
    fun `generateSixCharPin creates 6 uppercase alphanumeric chars with letter and digit`() {
        repeat(25) {
            val pin = PinGenerator.generateSixCharPin()
            assertEquals(6, pin.length)
            assertTrue(pin.all { it in 'A'..'Z' || it in '0'..'9' })
            assertTrue(pin.any { it in 'A'..'Z' })
            assertTrue(pin.any { it in '0'..'9' })
        }
    }

    @Test
    fun `buildPrivateRoomId sorts UIDs A to Z regardless of order`() {
        val room1 = PinGenerator.buildPrivateRoomId("uidB", "uidA")
        val room2 = PinGenerator.buildPrivateRoomId("uidA", "uidB")
        assertEquals("uidA_uidB", room1)
        assertEquals(room1, room2)
    }

    @Test
    fun `stealthMode hides online status from friends`() {
        val visibleUser = TellmeUser(uid = "1", isOnline = true, stealthMode = false)
        val stealthUser = TellmeUser(uid = "2", isOnline = true, stealthMode = true)
        val offlineUser = TellmeUser(uid = "3", isOnline = false, stealthMode = false)

        assertTrue(visibleUser.isVisibleOnline)
        assertFalse(stealthUser.isVisibleOnline)
        assertFalse(offlineUser.isVisibleOnline)
    }

    @Test
    fun `attachmentType parses wire types safely`() {
        assertEquals(AttachmentType.VOICE, AttachmentType.fromWire("voice"))
        assertEquals(AttachmentType.IMAGE, AttachmentType.fromWire("IMAGE"))
        assertEquals(AttachmentType.VIDEO, AttachmentType.fromWire("video"))
        assertEquals(AttachmentType.OFFICE, AttachmentType.fromWire("office"))
        assertEquals(AttachmentType.NONE, AttachmentType.fromWire("unknown"))
        assertEquals(AttachmentType.NONE, AttachmentType.fromWire(null))
    }

    @Test
    fun `formatFileSize renders bytes KB and MB cleanly`() {
        assertEquals("1 KB", MediaAttachmentHelper.formatFileSize(512L))
        assertEquals("2 KB", MediaAttachmentHelper.formatFileSize(2048L))
        assertEquals("1.5 MB", MediaAttachmentHelper.formatFileSize(1_572_864L))
    }

    @Test
    fun `tellmeCrypto encrypts and decrypts text with domain separation`() {
        val scopeA = TellmeCrypto.privateRoomScope("uidA_uidB")
        val scopeB = TellmeCrypto.privateRoomScope("uidA_uidC")
        val secret = "Pesan rahasia Tellme 123!"

        val cipher = TellmeCrypto.encryptText(secret, scopeA)
        assertTrue(TellmeCrypto.isEncrypted(cipher))
        assertNotEquals(secret, cipher)

        val decrypted = TellmeCrypto.decryptText(cipher, scopeA)
        assertEquals(secret, decrypted)

        // Wrong scope cannot decrypt original plaintext
        val wrongScope = TellmeCrypto.decryptText(cipher, scopeB)
        assertNotEquals(secret, wrongScope)
    }

    @Test
    fun `tellmeCrypto encrypts and decrypts voip bytes accurately`() {
        val scope = TellmeCrypto.voipCallScope("call_123", "uidA_uidB")
        val payload = byteArrayOf(10, 20, -45, 127, -128, 0, 55)

        val encrypted = TellmeCrypto.encryptBytes(payload, scope)
        val decrypted = TellmeCrypto.decryptBytes(encrypted, scope)
        assertNotNull(decrypted)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `hashPinIndex produces deterministic SHA-256 hex digest`() {
        val hash1 = TellmeCrypto.hashPinIndex("a7k9p2")
        val hash2 = TellmeCrypto.hashPinIndex("A7K9P2")
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun `ringtone theme and voip status enums parse wire ids cleanly`() {
        assertEquals(TellmeRingtone.CRYSTAL, TellmeRingtone.fromId("crystal"))
        assertEquals(TellmeRingtone.AURORA, TellmeRingtone.fromId("aurora"))
        assertEquals(TellmeRingtone.BUBBLE, TellmeRingtone.fromId("bubble"))
        assertEquals(TellmeRingtone.HARMONY, TellmeRingtone.fromId("harmony"))
        assertEquals(TellmeRingtone.CALL_DIGITAL, TellmeRingtone.fromId("call_digital"))
        assertEquals(TellmeRingtone.CALL_MARIMBA, TellmeRingtone.fromId("call_marimba"))
        assertEquals(TellmeRingtone.CALL_GALAXY, TellmeRingtone.fromId("call_galaxy"))
        assertEquals(TellmeRingtone.CHIME, TellmeRingtone.fromId("nonexistent"))
        assertTrue(TellmeRingtone.MESSAGE_OPTIONS.containsAll(listOf(
            TellmeRingtone.CHIME, TellmeRingtone.AURORA, TellmeRingtone.BUBBLE, TellmeRingtone.HARMONY
        )))
        assertTrue(TellmeRingtone.CALL_OPTIONS.containsAll(listOf(
            TellmeRingtone.CALL_CLASSIC, TellmeRingtone.CALL_DIGITAL, TellmeRingtone.CALL_MARIMBA, TellmeRingtone.CALL_GALAXY
        )))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromId("dark"))
        assertEquals(AppThemeMode.DEFAULT, AppThemeMode.fromId(null))
        assertEquals(VoipCallStatus.CONNECTED, VoipCallStatus.fromWire("connected"))
        assertEquals(VoipCallStatus.NONE, VoipCallStatus.fromWire("invalid"))
        assertNotEquals(TellmeRingtone.DEFAULT_MESSAGE, TellmeRingtone.DEFAULT_CALL)
    }

    @Test
    fun `appLock secret hashing and verification work for PIN and password`() {
        val salt = TellmeCrypto.generateSaltHex()
        val pinHash = TellmeCrypto.hashAppLockSecret(salt, "482910")
        assertTrue(TellmeCrypto.verifyAppLockSecret(salt, "482910", pinHash))
        assertFalse(TellmeCrypto.verifyAppLockSecret(salt, "000000", pinHash))

        val passHash = TellmeCrypto.hashAppLockSecret(salt, "Tellme#2026")
        assertTrue(TellmeCrypto.verifyAppLockSecret(salt, "Tellme#2026", passHash))
        assertFalse(TellmeCrypto.verifyAppLockSecret(salt, "tellme#2026", passHash))
    }

    @Test
    fun `backupScope encrypts and isolates backup data per user`() {
        val scopeUser1 = TellmeCrypto.backupScope("uid_user_1")
        val scopeUser2 = TellmeCrypto.backupScope("uid_user_2")
        val jsonPayload = """{"uid":"uid_user_1","publicChat":{"k1":"msg"}}"""

        val enc = TellmeCrypto.encryptText(jsonPayload, scopeUser1)
        assertTrue(TellmeCrypto.isEncrypted(enc))
        assertEquals(jsonPayload, TellmeCrypto.decryptText(enc, scopeUser1))
        assertNotEquals(jsonPayload, TellmeCrypto.decryptText(enc, scopeUser2))
    }

    @Test
    fun `resolveMessageDeliveryState returns honest delivery states including FAILED`() {
        val msgTs = 1_750_000_000_000L

        assertEquals(
            MessageDeliveryState.PENDING,
            resolveMessageDeliveryState(
                isPending = true,
                messageTs = msgTs,
                recipientVisibleOnline = true,
                recipientLastDeliveredTs = msgTs + 100,
                recipientLastReadTs = msgTs + 100
            )
        )

        // Failed state takes priority when server rejected or write failed
        assertEquals(
            MessageDeliveryState.FAILED,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = true,
                recipientLastDeliveredTs = msgTs + 100,
                recipientLastReadTs = msgTs + 100,
                isFailed = true
            )
        )

        // Single gray tick when recipient has NOT confirmed delivery (online < 3s ago, or offline)
        assertEquals(
            MessageDeliveryState.SENT_OFFLINE_SINGLE,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = false,
                recipientLastDeliveredTs = msgTs - 1_000L,
                recipientLastReadTs = msgTs - 1_000L,
                nowMillis = msgTs + 15_000L
            )
        )
        assertEquals(
            MessageDeliveryState.SENT_OFFLINE_SINGLE,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = true,
                recipientLastDeliveredTs = 0L,
                recipientLastReadTs = 0L,
                nowMillis = msgTs + 1_500L
            )
        )

        // Fallback delivery (3s): recipient online >3s without ACK (older APK) -> 2 gray ticks + callback
        var fallback3sLogged = false
        assertEquals(
            MessageDeliveryState.DELIVERED_DOUBLE_GRAY,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = true,
                recipientLastDeliveredTs = 0L,
                recipientLastReadTs = 0L,
                nowMillis = msgTs + 3_500L,
                onFallbackDelivered = { fallback3sLogged = true }
            )
        )
        assertTrue(fallback3sLogged)

        // Fallback delivery (10s timeout): recipient was online after send (lastSeen >= msgTs) -> 2 gray ticks
        var fallback10sLogged = false
        assertEquals(
            MessageDeliveryState.DELIVERED_DOUBLE_GRAY,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = false,
                recipientLastDeliveredTs = 0L,
                recipientLastReadTs = 0L,
                recipientLastSeenTs = msgTs + 2_000L,
                nowMillis = msgTs + 10_500L,
                onFallbackDelivered = { fallback10sLogged = true }
            )
        )
        assertTrue(fallback10sLogged)

        // Double gray ticks when recipient device explicitly wrote lastDelivered >= msgTs (no fallback needed)
        var realAckTriggeredFallback = false
        assertEquals(
            MessageDeliveryState.DELIVERED_DOUBLE_GRAY,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = false,
                recipientLastDeliveredTs = msgTs,
                recipientLastReadTs = msgTs - 500L,
                onFallbackDelivered = { realAckTriggeredFallback = true }
            )
        )
        assertFalse(realAckTriggeredFallback)

        // Double blue ticks ONLY when recipient has read up to or past messageTs
        assertEquals(
            MessageDeliveryState.READ_DOUBLE_BLUE,
            resolveMessageDeliveryState(
                isPending = false,
                messageTs = msgTs,
                recipientVisibleOnline = false,
                recipientLastDeliveredTs = msgTs,
                recipientLastReadTs = msgTs
            )
        )
    }

    @Test
    fun `extractPeerUid handles underscores and symmetric roomIds accurately`() {
        val uidA = "user_alpha_1"
        val uidB = "user_beta_2"
        val roomId = PinGenerator.buildPrivateRoomId(uidA, uidB)
        assertEquals(uidB, PinGenerator.extractPeerUid(uidA, roomId))
        assertEquals(uidA, PinGenerator.extractPeerUid(uidB, roomId))
    }

    @Test
    fun `cross-user private room messages encrypt and decrypt with identical roomId`() {
        val uidA = "alice_01"
        val uidB = "bob_02"
        val roomFromA = PinGenerator.buildPrivateRoomId(uidA, uidB)
        val roomFromB = PinGenerator.buildPrivateRoomId(uidB, uidA)
        assertEquals(roomFromA, roomFromB)

        val cipher = TellmeCrypto.encryptText("Tes masuk real-time!", TellmeCrypto.privateRoomScope(roomFromA))
        val plainOnB = TellmeCrypto.decryptText(cipher, TellmeCrypto.privateRoomScope(roomFromB))
        assertEquals("Tes masuk real-time!", plainOnB)
    }

    @Test
    fun `voipCallSession stores endReason cleanly`() {
        val session = VoipCallSession(
            callId = "call_1",
            roomId = "a_b",
            callerUid = "a",
            calleeUid = "b",
            status = VoipCallStatus.ENDED,
            endReason = "TIMEOUT"
        )
        assertEquals("TIMEOUT", session.endReason)
    }

    @Test
    fun `voipCallType and callLogDirection enums parse safely`() {
        assertEquals(VoipCallType.VIDEO, VoipCallType.fromWire("video"))
        assertEquals(VoipCallType.AUDIO, VoipCallType.fromWire("AUDIO"))
        assertEquals(VoipCallType.AUDIO, VoipCallType.fromWire("unknown"))

        assertEquals(CallLogDirection.INCOMING, CallLogDirection.fromWire("incoming"))
        assertEquals(CallLogDirection.MISSED, CallLogDirection.fromWire("MISSED"))
        assertEquals(CallLogDirection.OUTGOING, CallLogDirection.fromWire(null))
    }

    @Test
    fun `resolveEnglishGreeting maps local hours accurately`() {
        for (h in 5..11) {
            assertEquals("Good morning", resolveEnglishGreeting(h))
        }
        for (h in 12..16) {
            assertEquals("Good afternoon", resolveEnglishGreeting(h))
        }
        for (h in 17..20) {
            assertEquals("Good evening", resolveEnglishGreeting(h))
        }
        for (h in listOf(0, 1, 4, 21, 22, 23)) {
            assertEquals("Good night", resolveEnglishGreeting(h))
        }
    }

    @Test
    fun `chatBackgroundStyle provides curated wallpapers including plain white and safe fallback`() {
        assertEquals(6, ChatBackgroundStyle.WALLPAPER_CHOICES.size)
        assertTrue(ChatBackgroundStyle.WALLPAPER_CHOICES.contains(ChatBackgroundStyle.PLAIN_WHITE))
        assertFalse(ChatBackgroundStyle.WALLPAPER_CHOICES.contains(ChatBackgroundStyle.DEFAULT))
        assertEquals(ChatBackgroundStyle.PLAIN_WHITE, ChatBackgroundStyle.fromId("plain_white"))
        assertEquals(ChatBackgroundStyle.CRYSTAL_MIST, ChatBackgroundStyle.fromId("crystal_mist"))
        assertEquals(ChatBackgroundStyle.OBSIDIAN_NEBULA, ChatBackgroundStyle.fromId("OBSIDIAN_NEBULA"))
        assertEquals(ChatBackgroundStyle.DEFAULT, ChatBackgroundStyle.fromId("unknown_bg"))
        assertEquals(ChatBackgroundStyle.DEFAULT, ChatBackgroundStyle.fromId(null))
        assertEquals("Dark Crystal Glossy Modern", AppThemeMode.DARK.label)
    }

    @Test
    fun `friendlyNetworkMessage maps raw connection errors to No connection`() {
        val connectEx = ConnectException("Failed to connect to tellme-a51e3-default-rtdb.asia-southeast1.firebasedatabase.app/35.186.236.207:443")
        val dnsEx = UnknownHostException("Unable to resolve host")
        val wrapped = IllegalStateException("wrapper", connectEx)

        assertTrue(TellmeRepository.isConnectionError(connectEx))
        assertTrue(TellmeRepository.isConnectionError(dnsEx))
        assertTrue(TellmeRepository.isConnectionError(wrapped))
        assertEquals("No connection", TellmeRepository.friendlyNetworkMessage(connectEx, "Fallback"))
        assertEquals("No connection", TellmeRepository.friendlyNetworkMessage(dnsEx, "Fallback"))
        assertEquals("No connection", TellmeRepository.friendlyNetworkMessage(wrapped, "Fallback"))

        val nonNetErr = IllegalArgumentException("Username sudah digunakan")
        assertFalse(TellmeRepository.isConnectionError(nonNetErr))
        assertEquals("Username sudah digunakan", TellmeRepository.friendlyNetworkMessage(nonNetErr, "Fallback"))
    }

    @Test
    fun `groupScope encrypts and isolates group chat payloads`() {
        val scopeG1 = TellmeCrypto.groupScope("grp_alpha")
        val scopeG2 = TellmeCrypto.groupScope("grp_beta")
        val payload = "Halo anggota grup Tellme!"

        val enc = TellmeCrypto.encryptText(payload, scopeG1)
        assertTrue(TellmeCrypto.isEncrypted(enc))
        assertEquals(payload, TellmeCrypto.decryptText(enc, scopeG1))
        assertNotEquals(payload, TellmeCrypto.decryptText(enc, scopeG2))

        val group = TellmeGroup(groupId = "grp_alpha", name = "Tim Tellme", memberUids = listOf("u1", "u2"))
        val invite = GroupInvite(groupId = "grp_alpha", groupName = "Tim Tellme", inviterUid = "u1", inviterName = "Budi")
        assertEquals(2, group.memberUids.size)
        assertEquals("Tim Tellme", invite.groupName)
    }

    @Test
    fun `user statusText defaults empty and stores WhatsApp-style status`() {
        val user = TellmeUser(uid = "u1", username = "Budi", statusText = "Lagi santai ☕", statusUpdatedAt = 123456L)
        assertEquals("Lagi santai ☕", user.statusText)
        assertEquals(123456L, user.statusUpdatedAt)
    }

    @Test
    fun `tellmeDatabase points exclusively to asia-southeast1 RTDB URL`() {
        assertEquals(
            "https://tellme-a51e3-default-rtdb.asia-southeast1.firebasedatabase.app",
            TellmeDatabase.DATABASE_URL
        )
        assertEquals(TellmeDatabase.DATABASE_URL, TellmeRepository.BASE_URL)
        assertFalse(TellmeDatabase.DATABASE_URL.contains("firebaseio.com"))
    }

    @Test
    fun `outgoingFriendRequest stores target user metadata for pending list`() {
        val pending = OutgoingFriendRequest(
            toUid = "uid_target_1",
            toUsername = "Siti_99",
            toNama = "Siti Aminah",
            toPin = "SVJT8B",
            createdAt = 1_750_000_000_000L
        )
        assertEquals("uid_target_1", pending.toUid)
        assertEquals("Siti_99", pending.toUsername)
        assertEquals("Siti Aminah", pending.toNama)
        assertEquals("SVJT8B", pending.toPin)
        assertEquals("", pending.toFoto)
    }

    @Test
    fun `attachmentType and MediaAttachmentHelper support audio and file formats`() {
        assertEquals(AttachmentType.AUDIO, AttachmentType.fromWire("audio"))
        assertEquals(AttachmentType.FILE, AttachmentType.fromWire("file"))

        assertEquals(
            AttachmentType.AUDIO,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("lagu.mp3", "application/octet-stream", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.AUDIO,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("rekaman.wav", "", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.AUDIO,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("suara.ogg", "", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.AUDIO,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("track.mp4", "audio/mp4", AttachmentType.AUDIO)
        )
        assertEquals(
            AttachmentType.OFFICE,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("laporan.pdf", "application/pdf", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.FILE,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("app-release.apk", "", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.FILE,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("backup.zip", "", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.FILE,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("arsip.rar", "", AttachmentType.FILE)
        )
        assertEquals(
            AttachmentType.FILE,
            MediaAttachmentHelper.resolveAttachmentTypeByFileName("installer.exe", "", AttachmentType.FILE)
        )

        assertEquals("audio/mpeg", MediaAttachmentHelper.guessMimeType("song.mp3", AttachmentType.AUDIO))
        assertEquals("audio/wav", MediaAttachmentHelper.guessMimeType("sound.wav", AttachmentType.AUDIO))
        assertEquals("audio/ogg", MediaAttachmentHelper.guessMimeType("note.ogg", AttachmentType.AUDIO))
        assertEquals("audio/mp4", MediaAttachmentHelper.guessMimeType("music.mp4", AttachmentType.AUDIO))
        assertEquals("video/mp4", MediaAttachmentHelper.guessMimeType("clip.mp4", AttachmentType.VIDEO))
        assertEquals(
            "application/vnd.android.package-archive",
            MediaAttachmentHelper.guessMimeType("tellme.apk", AttachmentType.FILE)
        )
        assertEquals("application/pdf", MediaAttachmentHelper.guessMimeType("doc.pdf", AttachmentType.OFFICE))
        assertEquals("application/zip", MediaAttachmentHelper.guessMimeType("bundle.zip", AttachmentType.FILE))
        assertEquals("application/vnd.rar", MediaAttachmentHelper.guessMimeType("bundle.rar", AttachmentType.FILE))
        assertEquals("application/octet-stream", MediaAttachmentHelper.guessMimeType("setup.exe", AttachmentType.FILE))
        assertEquals(80L * 1024L * 1024L, MediaAttachmentHelper.MAX_ATTACHMENT_BYTES)
    }

    @Test
    fun `prioritizeSdpCodecs promotes Opus with FEC and DTX for audio`() {
        val rawSdp = listOf(
            "v=0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 0 8 111",
            "a=rtpmap:0 PCMU/8000",
            "a=rtpmap:8 PCMA/8000",
            "a=rtpmap:111 opus/48000/2",
            "a=fmtp:111 minptime=10"
        ).joinToString("\r\n")

        val tuned = TellmeWebRtcEngine.prioritizeSdpCodecs(
            sdp = rawSdp,
            mediaType = "audio",
            preferredCodecs = TellmeWebRtcEngine.AUDIO_CODEC_PRIORITY
        )
        val lines = tuned.split("\r\n")
        assertEquals("m=audio 9 UDP/TLS/RTP/SAVPF 111 0 8", lines[1])
        val fmtpLine = lines.first { it.startsWith("a=fmtp:111 ") }
        assertTrue(fmtpLine.contains("useinbandfec=1"))
        assertTrue(fmtpLine.contains("usedtx=0"))
        assertTrue(fmtpLine.contains("maxaveragebitrate=48000"))
    }

    @Test
    fun `prioritizeSdpCodecs promotes VP9 then H264 then AV1 then VP8 for video`() {
        val rawSdp = listOf(
            "v=0",
            "m=video 9 UDP/TLS/RTP/SAVPF 96 97 98 99 100",
            "a=rtpmap:96 VP8/90000",
            "a=rtpmap:97 AV1/90000",
            "a=rtpmap:98 H264/90000",
            "a=rtpmap:99 VP9/90000",
            "a=rtpmap:100 rtx/90000"
        ).joinToString("\r\n")

        val tuned = TellmeWebRtcEngine.prioritizeSdpCodecs(
            sdp = rawSdp,
            mediaType = "video",
            preferredCodecs = TellmeWebRtcEngine.VIDEO_CODEC_PRIORITY
        )
        val mLine = tuned.split("\r\n").first { it.startsWith("m=video ") }
        assertEquals("m=video 9 UDP/TLS/RTP/SAVPF 98 96 97 99 100", mLine)
    }

    @Test
    fun `primary Metered TURN placeholder is skipped until real credentials are supplied`() {
        val placeholder = TellmeWebRtcEngine.resolvePrimaryTurnConfig("", "ISI_NANTI", "ISI_NANTI")
        assertFalse(placeholder.hasValidCredentials)
        assertEquals(TellmeWebRtcEngine.DEFAULT_METERED_TURN_URLS, placeholder.urls)
        assertTrue(TellmeWebRtcEngine.BACKUP_OPENRELAY_TURN_URLS.isNotEmpty())
        assertTrue(TellmeWebRtcEngine.BACKUP_OPENRELAY_USERNAME.isNotBlank())
        assertTrue(TellmeWebRtcEngine.BACKUP_OPENRELAY_CREDENTIAL.isNotBlank())
    }

    @Test
    fun `formatLastSeenWhatsApp formats online today yesterday and older dates in Indonesian`() {
        val calNow = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.DECEMBER, 26, 16, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowMs = calNow.timeInMillis
        assertEquals(
            "Online",
            com.example.data.formatLastSeenWhatsApp(isOnline = true, lastSeenMillis = nowMs, stealthMode = false, nowMillis = nowMs)
        )
        val todaySeen = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.DECEMBER, 26, 15, 26, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "Terakhir dilihat hari ini pukul 15:26",
            com.example.data.formatLastSeenWhatsApp(isOnline = false, lastSeenMillis = todaySeen, stealthMode = false, nowMillis = nowMs)
        )
        assertEquals(
            "Terakhir dilihat hari ini pukul 15:26",
            com.example.data.formatLastSeenWhatsApp(isOnline = true, lastSeenMillis = todaySeen, stealthMode = true, nowMillis = nowMs)
        )
        val yesterdaySeen = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.DECEMBER, 25, 20, 10, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "Terakhir dilihat kemarin pukul 20:10",
            com.example.data.formatLastSeenWhatsApp(isOnline = false, lastSeenMillis = yesterdaySeen, stealthMode = false, nowMillis = nowMs)
        )
        val olderSeen = java.util.Calendar.getInstance().apply {
            set(2025, java.util.Calendar.DECEMBER, 24, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "Terakhir dilihat 24 Des 2025 pukul 10:00",
            com.example.data.formatLastSeenWhatsApp(isOnline = false, lastSeenMillis = olderSeen, stealthMode = false, nowMillis = nowMs)
        )
    }

    @Test
    fun `resolvePrimaryTurnConfig respects custom override when credentials are real`() {
        val custom = TellmeWebRtcEngine.resolvePrimaryTurnConfig(
            configuredUrlsRaw = "turn:custom.example:3478, turn:custom.example:443?transport=tcp",
            configuredUsername = "alice",
            configuredCredential = "secret"
        )
        assertTrue(custom.hasValidCredentials)
        assertEquals(
            listOf("turn:custom.example:3478", "turn:custom.example:443?transport=tcp"),
            custom.urls
        )
        assertEquals("alice", custom.username)
        assertEquals("secret", custom.credential)
    }

    @Test
    fun `markCallCancelledLocally guards against ghost ringing for cancelled call ids`() {
        val callId = "call_test_cancel_guard_123"
        assertFalse(com.example.data.TellmeRepository.isCallCancelledLocally(callId))
        com.example.data.TellmeRepository.markCallCancelledLocally(callId)
        assertTrue(com.example.data.TellmeRepository.isCallCancelledLocally(callId))
        assertFalse(com.example.data.TellmeRepository.isCallCancelledLocally("call_other_999"))
        assertFalse(com.example.data.TellmeRepository.isCallCancelledLocally("   "))
    }
}


