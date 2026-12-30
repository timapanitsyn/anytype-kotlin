package com.anytypeio.anytype.device

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevFirebaseRegistrationTest {
    @Test
    fun devApplicationCanRequestFcmRegistrationToken() {
        assumeTrue(
            "Enable explicitly with -e verifyDevFcm true",
            InstrumentationRegistry.getArguments().getString("verifyDevFcm") == "true"
        )

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("io.anytype.app.dev", BuildConfig.APPLICATION_ID)
        assertEquals(BuildConfig.APPLICATION_ID, context.packageName)

        val app = FirebaseApp.getInstance()
        val packagedOptions = requireNotNull(FirebaseOptions.fromResource(context))
        assertEquals(context.packageName, app.applicationContext.packageName)
        assertTrue("Firebase must use the Dev application's packaged options", packagedOptions == app.options)
        assertTrue("FCM sender ID must be configured", !app.options.gcmSenderId.isNullOrBlank())

        val token = Tasks.await(FirebaseMessaging.getInstance().token, 40, TimeUnit.SECONDS)
        assertTrue("FCM registration returned an empty token", token.isNotBlank())
    }
}
