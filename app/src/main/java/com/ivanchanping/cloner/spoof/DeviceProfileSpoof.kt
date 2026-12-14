package com.ivanchanping.cloner.spoof

import android.os.Build
import android.util.Log

/**
 * DeviceProfileSpoof — reproduces App Cloner's device-profile spoof (the Build.* side of "Randomize device profile"),
 * ported from REA of App Cloner 4.0.10's com.applisto.appcloner.classes.secondary.BuildProps.
 *
 * WHAT: after install(seed), android.os.Build.MANUFACTURER/BRAND/MODEL/DEVICE/PRODUCT report a DETERMINISTIC
 *   fake device (chosen from a small table of real devices by `seed`), instead of the real hardware — so any app
 *   reading Build.MODEL etc. (device fingerprinting / profiling) sees the spoofed device.
 * HOW: BuildProps.setBuildProp's core — reflection-set each static field on android.os.Build
 *   (ReflectionUtil.setStaticFieldValue). This is the SAME mechanism ChangeAndroidId uses for Build.SERIAL
 *   (proven working on a real arm64 phone). Each set is try/caught so one failure can't break the others or
 *   the proven android_id hook. (SLICE: this covers the Build.* field reads. BuildProps also overrides the
 *   matching ro.product.* SystemProperties via Pine — follow-up for apps that read getprop directly.)
 * STATUS: built; self-verifiable on-device because the proof screen + SpoofReporter read Build.MODEL/MANUFACTURER.
 */
object DeviceProfileSpoof {
    const val TAG = "ClonerSpoof"

    /** A few real device profiles (manufacturer, brand, model, device, product) — picked by seed. */
    private data class Profile(
        val manufacturer: String, val brand: String, val model: String,
        val device: String, val product: String, val osRelease: String
    )

    private val PROFILES = listOf(
        Profile("samsung", "samsung", "SM-S918B", "dm3q", "dm3qxeea", "14"),   // Galaxy S23 Ultra
        Profile("Google", "google", "Pixel 8 Pro", "husky", "husky", "15"),    // Pixel 8 Pro
        Profile("OnePlus", "OnePlus", "CPH2581", "OP594DL1", "OP594DL1", "14") // OnePlus 12
    )

    @Volatile var originalProfile: String = ""
    @Volatile var spoofedProfile: String = ""

    fun install(seed: Int) {
        originalProfile = "${Build.MANUFACTURER} ${Build.MODEL}"
        val p = PROFILES[seed.mod(PROFILES.size)]
        setField("MANUFACTURER", p.manufacturer)
        setField("BRAND", p.brand)
        setField("MODEL", p.model)
        setField("DEVICE", p.device)
        setField("PRODUCT", p.product)
        spoofedProfile = "${p.manufacturer} ${p.model}"
        // OS-version spoof: android.os.Build.VERSION.RELEASE (String, settable like Build.MODEL) + ro.build.version.release.
        setVersionField("RELEASE", p.osRelease)
        SystemPropertiesOverride.put("ro.build.version.release", p.osRelease)
        // ro.product.* side (apps that read device identity via getprop) — via SystemPropertiesOverride (Pine on
        // android.os.SystemProperties.get). Shares the proven Pine mechanism. install() no-ops if Pine isn't up.
        SystemPropertiesOverride.put("ro.product.model", p.model)
        SystemPropertiesOverride.put("ro.product.manufacturer", p.manufacturer)
        SystemPropertiesOverride.put("ro.product.brand", p.brand)
        SystemPropertiesOverride.put("ro.product.device", p.device)
        SystemPropertiesOverride.put("ro.product.name", p.product)
        SystemPropertiesOverride.install()
        Log.i(TAG, "device profile spoof installed; seed=$seed -> $spoofedProfile (was $originalProfile)")
    }

    private fun setField(name: String, value: String) {
        try {
            val f = Build::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(null, value)
        } catch (t: Throwable) {
            Log.w(TAG, "set Build.$name failed", t)
        }
    }

    private fun setVersionField(name: String, value: String) {
        try {
            val f = Build.VERSION::class.java.getDeclaredField(name)
            f.isAccessible = true
            f.set(null, value)
        } catch (t: Throwable) {
            Log.w(TAG, "set Build.VERSION.$name failed", t)
        }
    }
}
