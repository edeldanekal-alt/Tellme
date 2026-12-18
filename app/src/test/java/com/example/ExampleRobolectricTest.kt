package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.tellme.kqmtxz.R
import com.example.data.CallLogDirection
import com.example.data.CallLogEntry
import com.example.data.MediaAttachmentHelper
import com.example.data.MessageDeliveryState
import com.example.data.PrivateMessage
import com.example.data.TellmeCrypto
import com.example.data.TellmeGroup
import com.example.data.TellmeOfflineCache
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeUser
import com.example.data.VoipCallType
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `tellmeFirebaseBootstrap initializes FirebaseApp and safeAuth without crashing on API 28`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ready = TellmeFirebaseBootstrap.ensureInitialized(context)
    assertTrue("Expected FirebaseApp to initialize", ready)
    assertTrue("Expected default FirebaseApp instance", FirebaseApp.getApps(context).isNotEmpty())
    assertNotNull("Expected safeAuth to be non-null", TellmeFirebaseBootstrap.safeAuth(context))
  }

  @Test
  fun `parseCallLogEntry decrypts own encrypted log and rejects wrong user`() {
    val repo = TellmeRepository()
    val myUid = "uid_owner_99"
    val wrongUid = "uid_attacker_01"
    val plain = JSONObject().apply {
      put("id", "log_101")
      put("peerUid", "uid_peer_1")
      put("peerName", "Rina")
      put("peerFoto", "https://example.com/rina.jpg")
      put("callType", "VIDEO")
      put("direction", "MISSED")
      put("timestampMillis", 1_750_000_123_000L)
      put("durationSec", 0)
    }.toString()

    val node = JSONObject().apply {
      put("enc", TellmeCrypto.encryptText(plain, TellmeCrypto.userProfileScope(myUid)))
      put("ts", 1_750_000_123_000L)
    }

    val parsed = repo.parseCallLogEntry("log_101", node, myUid)
    assertNotNull(parsed)
    assertEquals("log_101", parsed!!.id)
    assertEquals("Rina", parsed.peerName)
    assertEquals(VoipCallType.VIDEO, parsed.callType)
    assertEquals(CallLogDirection.MISSED, parsed.direction)
    assertEquals(1_750_000_123_000L, parsed.timestampMillis)

    val rejected = repo.parseCallLogEntry("log_101", node, wrongUid)
    assertNull(rejected)
  }

  @Test
  fun `explicitSignedOut preference toggles cleanly to force multi account picker after logout`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = TellmePreferences(context)
    prefs.setExplicitSignedOut(true)
    assertTrue(prefs.isExplicitlySignedOut())
    prefs.setExplicitSignedOut(false)
    assertFalse(prefs.isExplicitlySignedOut())
  }

  @Test
  fun `isGifPhoto detects data uris urls and GIF89a headers accurately`() {
    assertTrue(MediaAttachmentHelper.isGifPhoto("data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"))
    assertTrue(MediaAttachmentHelper.isGifPhoto("https://cdn.example.com/avatar.gif?v=2"))
    // Base64 of "GIF89a..." inside generic image data URI
    assertTrue(MediaAttachmentHelper.isGifPhoto("data:image/png;base64,R0lGODlhAQAB"))
    assertFalse(MediaAttachmentHelper.isGifPhoto("data:image/jpeg;base64,/9j/4AAQSkZJRgABAQ"))
    assertFalse(MediaAttachmentHelper.isGifPhoto(null))
  }

  @Test
  fun `tellmeOfflineCache encrypts and restores chats friends and groups for offline read mode`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cache = TellmeOfflineCache(context)
    val myUid = "uid_offline_test_1"
    val user = TellmeUser(uid = myUid, username = "Raka", statusText = "Ada di Tellme", statusUpdatedAt = 999L)
    val friend = TellmeUser(uid = "uid_friend_2", username = "Sinta", statusText = "Ngopi ☕")
    val group = TellmeGroup(groupId = "grp_1", name = "Keluarga", creatorUid = myUid, memberUids = listOf(myUid, "uid_friend_2"))
    val pMsg = PrivateMessage(
      id = "msg_1",
      senderUid = "uid_friend_2",
      senderName = "Sinta",
      text = "Halo Raka offline!",
      timestampMillis = 1_750_000_000_000L,
      formattedTime = "10:00",
      deliveryState = MessageDeliveryState.DELIVERED_DOUBLE_GRAY
    )
    val gMsg = PrivateMessage(
      id = "gmsg_1",
      senderUid = myUid,
      senderName = "Raka",
      text = "Selamat pagi grup",
      timestampMillis = 1_750_000_005_000L,
      formattedTime = "10:01"
    )
    val call = CallLogEntry(
      id = "call_1",
      peerUid = "uid_friend_2",
      peerName = "Sinta",
      callType = VoipCallType.VIDEO,
      direction = CallLogDirection.INCOMING,
      timestampMillis = 1_750_000_010_000L,
      durationSec = 42
    )

    cache.saveUser(user)
    cache.saveFriends(myUid, listOf(friend))
    cache.saveGroups(myUid, listOf(group))
    cache.saveCallLogs(myUid, listOf(call))
    cache.savePrivateChat(myUid, "${myUid}_uid_friend_2", listOf(pMsg))
    cache.saveGroupChat(myUid, "grp_1", listOf(gMsg))

    val loaded = cache.loadSnapshot(myUid)
    assertNotNull(loaded)
    assertEquals("Raka", loaded!!.user?.username)
    assertEquals("Ada di Tellme", loaded.user?.statusText)
    assertEquals(1, loaded.friends.size)
    assertEquals("Ngopi ☕", loaded.friends.first().statusText)
    assertEquals(1, loaded.groups.size)
    assertEquals("Keluarga", loaded.groups.first().name)
    assertEquals(1, loaded.callLogs.size)
    assertEquals(42, loaded.callLogs.first().durationSec)
    assertEquals("Halo Raka offline!", loaded.privateChats["${myUid}_uid_friend_2"]?.firstOrNull()?.text)
    assertEquals("Selamat pagi grup", loaded.groupChats["grp_1"]?.firstOrNull()?.text)
  }
}
