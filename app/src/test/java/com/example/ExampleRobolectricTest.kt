package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.tellme.kqmtxz.R
import com.example.data.CallLogDirection
import com.example.data.TellmeCrypto
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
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
}
