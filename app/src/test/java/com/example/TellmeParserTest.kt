package com.example

import com.example.data.AttachmentType
import com.example.data.FirebasePushIdDecoder
import com.example.data.MediaAttachmentHelper
import com.example.data.PinGenerator
import com.example.data.TellmeRepository
import com.example.data.TellmeUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
