package com.ivanchanping.cloner

import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ivanchanping.cloner.spoof.AndroidIdSpoof
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * AndroidIdSpoofTest — end-to-end proof, on the CI emulator, that the Change-Android-ID spoof actually fires.
 * It runs in the app's own process, where ClonerApp.onCreate has already initialized Pine and installed the hook,
 * so a REAL Settings.Secure.getString(cr,"android_id") must return the spoofed value. This is the make-or-break
 * check for whether Pine loads + hooks on the emulator image (asserts pineLoaded, surfaces pineError on failure).
 */
@RunWith(AndroidJUnit4::class)
class AndroidIdSpoofTest {
    @Test
    fun androidIdIsSpoofed() {
        assertTrue("Pine failed to load/install: ${AndroidIdSpoof.pineError}", AndroidIdSpoof.pineLoaded)
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val got = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        assertEquals(AndroidIdSpoof.spoofedAndroidId, got)
    }
}
