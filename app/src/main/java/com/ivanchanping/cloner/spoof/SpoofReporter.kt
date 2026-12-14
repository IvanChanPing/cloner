package com.ivanchanping.cloner.spoof

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/**
 * SpoofReporter — one-shot AUTO-UPLOAD of the Change-Android-ID result to the box-readable imelog collector,
 * so the hook's outcome is read on the box with ZERO user couriering (logging-auto-upload rule). Fires once from
 * ClonerApp.onCreate right after the hook is installed; the user's only job is to open the app once.
 * WHAT it sends: device model/sdk/abi, whether Pine loaded (+ any pineError), the ORIGINAL vs EXPECTED-spoofed vs
 * LIVE-read android_id, and the SPOOF_ACTIVE verdict (live == spoofed != original).
 * HOW: fire-and-forget background thread; POST bound to a VALIDATED INTERNET network so no non-internet iface
 * steals the route; one small body (no logcat pump, no queue → no OOM risk).
 * Endpoint: https://204-168-163-118.sslip.io/imelog/cloner-androidid  (read on the box via imelog.log).
 */
object SpoofReporter {
    private const val ENDPOINT = "https://204-168-163-118.sslip.io/imelog/cloner-androidid"

    fun report(context: Context) {
        Thread {
            try {
                val live = try {
                    Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                } catch (t: Throwable) { "read-failed:$t" }
                val active = live == AndroidIdSpoof.spoofedAndroidId &&
                    live != AndroidIdSpoof.originalAndroidId
                val body = buildString {
                    append("cloner Change-Android-ID slice-1\n")
                    append("device=").append(Build.MODEL).append(" / ").append(Build.MANUFACTURER)
                    append(" sdk=").append(Build.VERSION.SDK_INT)
                    append(" abi=").append(Build.SUPPORTED_ABIS.joinToString(",")).append('\n')
                    append("pineLoaded=").append(AndroidIdSpoof.pineLoaded).append('\n')
                    append("pineError=").append(AndroidIdSpoof.pineError).append('\n')
                    append("original=").append(AndroidIdSpoof.originalAndroidId).append('\n')
                    append("spoofedExpected=").append(AndroidIdSpoof.spoofedAndroidId).append('\n')
                    append("liveRead=").append(live).append('\n')
                    append("SPOOF_ACTIVE=").append(active).append('\n')
                    append("deviceOriginal=").append(DeviceProfileSpoof.originalProfile).append('\n')
                    append("deviceSpoofed=").append(DeviceProfileSpoof.spoofedProfile).append('\n')
                    append("osRelease=").append(Build.VERSION.RELEASE).append('\n')
                    append("roProductModel=").append(SystemPropertiesOverride.read("ro.product.model")).append('\n')
                    append("spHookInstalled=").append(SystemPropertiesOverride.installed).append('\n')
                    // Comprehensive one-shot identity diagnostic: every identifier through every read-path (real vs
                    // spoofed coverage, real ground-truth, restricted-ID ceiling). This is why one on-device run
                    // tells us everything we need without another install. Wrapped so it can't break the core report.
                    append(try { DeviceIdentityProbe.collect(context) } catch (t: Throwable) { "probe-failed: $t\n" })
                }
                val code = post(context, body)
                AndroidIdSpoof.uploadStatus = "sent HTTP $code"
                Log.i(AndroidIdSpoof.TAG, "reported; SPOOF_ACTIVE=$active HTTP=$code")
            } catch (t: Throwable) {
                AndroidIdSpoof.uploadStatus = "fail: ${t.javaClass.simpleName}: ${t.message}"
                Log.w(AndroidIdSpoof.TAG, "report failed", t)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun post(context: Context, body: String): Int {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        // The validated-network bind is only a defense against a non-internet iface (Wi-Fi-Direct) stealing the
        // route — this app has none. getAllNetworks() needs ACCESS_NETWORK_STATE and is deprecated; if it throws
        // or finds nothing we fall through to a plain default-network POST (needs only INTERNET), so a
        // ConnectivityManager failure can NEVER defeat the upload. (SecurityException here is what blocked 0.7.)
        val net = try {
            cm?.allNetworks?.firstOrNull { n ->
                val c = cm.getNetworkCapabilities(n)
                c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        } catch (t: Throwable) {
            Log.w(AndroidIdSpoof.TAG, "network bind unavailable, using default route", t); null
        }
        val url = URL(ENDPOINT)
        val conn = (net?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("X-Device", Build.MODEL ?: "unknown")
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            try { conn.inputStream.use { it.readBytes() } } catch (_: Throwable) { conn.errorStream?.use { it.readBytes() } }
            return code
        } finally {
            conn.disconnect()
        }
    }
}
