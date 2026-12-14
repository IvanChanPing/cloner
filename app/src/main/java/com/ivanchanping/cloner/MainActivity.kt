package com.ivanchanping.cloner

import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ivanchanping.cloner.spoof.AndroidIdSpoof
import com.ivanchanping.cloner.spoof.DeviceProfileSpoof
import com.ivanchanping.cloner.spoof.SystemPropertiesOverride

/**
 * MainActivity — the "Change Android ID (slice 1)" proof screen (launcher label "Cloner").
 * WHAT: a labelled list showing whether Pine loaded, the device's ORIGINAL android_id (captured in ClonerApp before
 *   the hook), the EXPECTED spoofed id, the CURRENT live read, a verdict line, and a "Re-read android_id" button.
 *   When the spoof works, Current == Expected != Original.
 * WHY: the human click-path proof that AndroidIdSpoof's Pine hook intercepts Settings.Secure.getString; the
 *   automated proof is the instrumented test AndroidIdSpoofTest on the CI emulator.
 * STATUS: built; UI click-path UNVERIFIED until run on the emulator / a device.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // androidIdSpoofScreen — vertical list of labelled text lines + a button, padded 24dp from edges
                    var current by remember {
                        mutableStateOf(
                            Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "null"
                        )
                    }
                    val active = current == AndroidIdSpoof.spoofedAndroidId &&
                        current != AndroidIdSpoof.originalAndroidId
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Cloner — Change Android ID (slice 1)")
                        Text("Pine loaded: ${AndroidIdSpoof.pineLoaded}")
                        AndroidIdSpoof.pineError?.let { Text("Pine error: $it") }
                        Text("Original android_id: ${AndroidIdSpoof.originalAndroidId}")
                        Text("Expected spoofed:    ${AndroidIdSpoof.spoofedAndroidId}")
                        Text("Current read:        $current")
                        // verdictText — "SPOOF ACTIVE" when the live read equals the spoofed id and differs from original
                        Text(if (active) "SPOOF ACTIVE ✓" else "spoof NOT active")
                        // reportUploadText — shows whether the auto-upload to the box reached it (sent HTTP 200) or why it failed
                        Text("Report upload: ${AndroidIdSpoof.uploadStatus ?: "pending"}")
                        // deviceProfileText — the spoofed device (manufacturer + model) now reported by Build, vs the real one
                        Text("Device now: ${Build.MANUFACTURER} ${Build.MODEL}")
                        Text("Device was: ${DeviceProfileSpoof.originalProfile}")
                        // sysPropText — reflective read of ro.product.model, proving the SystemProperties.get hook works
                        Text("ro.product.model: ${SystemPropertiesOverride.read("ro.product.model")} (SP hook=${SystemPropertiesOverride.installed})")
                        // osVersionText — spoofed Android version (Build.VERSION.RELEASE)
                        Text("Android version: ${Build.VERSION.RELEASE}")
                        // reReadButton — re-reads Settings.Secure android_id live and updates "Current read"
                        Button(onClick = {
                            current = Settings.Secure.getString(
                                contentResolver, Settings.Secure.ANDROID_ID
                            ) ?: "null"
                        }) { Text("Re-read android_id") }
                    }
                }
            }
        }
    }
}
