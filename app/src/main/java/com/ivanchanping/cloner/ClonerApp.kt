package com.ivanchanping.cloner

import android.app.Application
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.util.Log
import com.ivanchanping.cloner.spoof.AndroidIdSpoof
import com.ivanchanping.cloner.spoof.DeviceProfileSpoof
import com.ivanchanping.cloner.spoof.SpoofReporter
import top.canyie.pine.Pine
import top.canyie.pine.PineConfig

/**
 * ClonerApp — the app's Application (registered as android:name=".ClonerApp").
 * WHAT: on process start it captures the REAL android_id, initializes Pine, then installs the android_id spoof
 *   (AndroidIdSpoof) so the rest of the process reads the spoofed value. This is the in-process injection point that
 *   mirrors how App Cloner's runtime installs its feature classes at a clone's startup.
 * WHY: an identity spoof must be in place before any app code reads the identifier -> earliest hook point is here.
 * STATUS: Pine init is wrapped in try/catch; a failure is recorded (AndroidIdSpoof.pineError) and surfaced on the
 *   screen + logcat, NOT crashed — so the make-or-break "does Pine load on this runtime" is observable, not fatal.
 */
class ClonerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            AndroidIdSpoof.originalAndroidId =
                Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        } catch (t: Throwable) {
            Log.w(AndroidIdSpoof.TAG, "read original android_id failed", t)
        }
        try {
            PineConfig.debug = false
            PineConfig.debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            Pine.ensureInitialized()
            AndroidIdSpoof.install(AndroidIdSpoof.DEFAULT_SEED)
            AndroidIdSpoof.pineLoaded = true
        } catch (t: Throwable) {
            AndroidIdSpoof.pineError = t.toString()
            Log.e(AndroidIdSpoof.TAG, "Pine init/install FAILED (make-or-break for the hook approach)", t)
        }
        // Device-profile spoof (pure reflection on android.os.Build fields; no Pine dependency, so it runs even
        // if Pine failed). Must run BEFORE SpoofReporter so the uploaded report reflects the spoofed Build.MODEL.
        DeviceProfileSpoof.install(AndroidIdSpoof.DEFAULT_SEED)
        // Auto-upload the result (pine status + original/spoofed/live android_id) so it's read on the box
        // without the user couriering logs. Runs whether or not Pine loaded (so pineError is reported too).
        SpoofReporter.report(this)
    }
}
