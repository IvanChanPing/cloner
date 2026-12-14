package com.ivanchanping.cloner.spoof

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager

/**
 * DeviceIdentityProbe — a ONE-SHOT, comprehensive on-device identity diagnostic, uploaded with the spoof report.
 *
 * WHAT: captures, for the WHOLE identifier surface App Cloner spoofs (see docs/FEATURE_SPEC_IDENTITY.md), the value
 *   each identifier currently returns through EVERY read-path — so from a single real-arm64 run we learn, without
 *   another install: (a) which read-paths our current hooks already cover vs which still leak the REAL value (gaps),
 *   (b) the phone's REAL identifier ground-truth (what a clone must override), and (c) which restricted identifiers a
 *   STANDALONE app cannot even read (confirming they need the clone/APK-rewrite engine, not a runtime hook).
 * WHY: this is the only real-arm64 data point we get (CI/redroid can't run Pine), and the user allows one more install;
 *   so the build must capture everything we could ever need, not just the 3 shipped features' happy path.
 * HOW: pure reads, each isolated in probe{} try/catch — a SecurityException/NPE is CAPTURED AS DATA (the answer to
 *   "can a standalone app read this?"), never a crash. Called from SpoofReporter on its background thread (ANR-safe;
 *   getprop exec + ContentResolver.query must not touch the main thread). Output = one labelled line per path, read
 *   on the box in imelog.log. Reads only; installs/changes nothing.
 * READING THE RESULT: for a spoofed identifier, every path SHOULD show the spoofed value; any path showing the real
 *   value (compare against the real_* lines) is an uncovered read-path to hook next. restricted_* lines that show
 *   EXC:SecurityException / null confirm the standalone ceiling.
 * STATUS: built; compile-only until this build runs on the phone (its whole purpose is that one on-device upload).
 */
object DeviceIdentityProbe {

    private fun StringBuilder.probe(label: String, block: () -> Any?) {
        val v = try {
            block()?.toString() ?: "null"
        } catch (t: Throwable) {
            "EXC:${t.javaClass.simpleName}:${t.message}"
        }
        append(label).append('=').append(v).append('\n')
    }

    @SuppressLint("HardwareIds", "MissingPermission")
    fun collect(context: Context): String = buildString {
        val cr = context.contentResolver
        append("---- DeviceIdentityProbe ----\n")

        // (B) android_id through every read-path — any path != spoofed is a gap.
        append("# android_id read-paths (expect spoofed = ${AndroidIdSpoof.spoofedAndroidId}; real = ${AndroidIdSpoof.originalAndroidId})\n")
        probe("aid.secure.getString") { Settings.Secure.getString(cr, Settings.Secure.ANDROID_ID) }
        probe("aid.system.getString") { Settings.System.getString(cr, "android_id") }
        probe("aid.secure.query") {
            cr.query(Settings.Secure.CONTENT_URI, arrayOf("name", "value"), "name=?", arrayOf("android_id"), null)
                ?.use { c -> if (c.moveToFirst()) c.getString(1) else "no-row" }
        }
        probe("aid.cache.reflect") {
            val f = Settings.Secure::class.java.getDeclaredField("sNameValueCache").apply { isAccessible = true }
            val cache = f.get(null)
            val mv = cache?.javaClass?.getDeclaredField("mValues")?.apply { isAccessible = true }?.get(cache)
            mv?.javaClass?.getMethod("get", Any::class.java)?.invoke(mv, "android_id")
        }

        // (C) Build.* fields — REAL ground-truth + which we currently set. (spoofed: MANUFACTURER/BRAND/MODEL/DEVICE/PRODUCT + VERSION.RELEASE)
        append("# Build.* (real ground-truth; our device-profile spoof sets a subset)\n")
        for (name in listOf("MANUFACTURER","BRAND","MODEL","DEVICE","PRODUCT","FINGERPRINT","HARDWARE",
                            "BOARD","BOOTLOADER","HOST","DISPLAY","ID","TAGS","TYPE","USER","RADIO","SERIAL")) {
            probe("build.$name") { Build::class.java.getField(name).get(null) }
        }
        probe("build.VERSION.RELEASE") { Build.VERSION.RELEASE }
        probe("build.VERSION.SDK_INT") { Build.VERSION.SDK_INT }
        probe("build.VERSION.SECURITY_PATCH") { Build.VERSION.SECURITY_PATCH }
        probe("build.VERSION.INCREMENTAL") { Build.VERSION.INCREMENTAL }

        // (D) SystemProperties via the hidden Java getter — our SP hook should return spoofed for the overridden keys.
        append("# SystemProperties.get (hooked path; overridden keys should show spoofed, SP hook=${SystemPropertiesOverride.installed} err=${SystemPropertiesOverride.error})\n")
        for (key in listOf("ro.product.model","ro.product.manufacturer","ro.product.brand","ro.product.device",
                           "ro.product.name","ro.build.version.release","ro.build.fingerprint","ro.serialno",
                           "ro.boot.serialno","ro.boot.hardware","http.agent","ro.product.cpu.abi")) {
            probe("sp.$key") { SystemPropertiesOverride.read(key) }
        }

        // (F) getprop subprocess — the NATIVE path. Our Java SystemProperties hook does NOT cover this; shows whether
        //     an app reading identity via `getprop` bypasses us (important gap intelligence).
        append("# getprop subprocess (native path — NOT covered by the Java SystemProperties hook)\n")
        for (key in listOf("ro.serialno","ro.product.model","ro.boot.serialno")) {
            probe("getprop.$key") {
                val p = Runtime.getRuntime().exec(arrayOf("getprop", key))
                val out = p.inputStream.bufferedReader().readText().trim()
                p.waitFor(); if (out.isEmpty()) "empty" else out
            }
        }

        // (E) Restricted identifiers — confirm the STANDALONE ceiling (these need the clone/APK-rewrite engine).
        append("# restricted identifiers (expect SecurityException/null for a standalone app -> needs clone engine)\n")
        if (Build.VERSION.SDK_INT >= 26) probe("restricted.Build.getSerial") { Build.getSerial() }
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        if (Build.VERSION.SDK_INT >= 26) probe("restricted.getImei") { tm?.imei }
        probe("restricted.getDeviceId") { @Suppress("DEPRECATION") tm?.deviceId }
        probe("restricted.getSubscriberId") { @Suppress("DEPRECATION") tm?.subscriberId }
        probe("restricted.getSimSerialNumber") { @Suppress("DEPRECATION") tm?.simSerialNumber }
        probe("restricted.wifiMac") {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION") wm?.connectionInfo?.macAddress
        }
        append("---- end probe ----\n")
    }
}
