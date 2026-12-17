package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.tellme.kqmtxz.R
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertNotNull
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
}
