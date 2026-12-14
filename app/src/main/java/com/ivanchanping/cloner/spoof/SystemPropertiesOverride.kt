package com.ivanchanping.cloner.spoof

import android.util.Log
import top.canyie.pine.Pine
import top.canyie.pine.callback.MethodHook
import java.util.concurrent.ConcurrentHashMap

/**
 * SystemPropertiesOverride — reusable primitive ported from App Cloner 4.0.10's
 * com.applisto.appcloner.classes.secondary.util.SystemPropertiesOverride. Many identity features rely on it
 * (ChangeAndroidId's 82 serial props, BuildProps' ro.product.* / ro.build.*, ChangeSystemUserAgent, ChangeOpenId, …).
 *
 * WHAT: makes android.os.SystemProperties.get(key[, def]) return a per-key override, so code that reads device
 *   identity via getprop (ro.product.model, ro.serialno, http.agent, …) sees the spoofed value.
 * HOW: Pine inline-hooks the hidden android.os.SystemProperties.get(String) and get(String,String) and, in
 *   beforeCall, returns the override when the requested key is in the map — the SAME proven Pine mechanism as
 *   ChangeAndroidId's getString hook (verified working on a real arm64 phone). Hidden class reached via
 *   Class.forName after Pine.ensureInitialized (which lifts the hidden-api restriction on 9+).
 * USAGE: put(key,value) for each override, then install() once (Pine must already be initialized).
 * VERIFY: read(key) reflectively calls the same hidden getter, so the app can confirm the override on-screen.
 * STATUS: built; verifiable via read() on-device.
 */
object SystemPropertiesOverride {
    const val TAG = "ClonerSpoof"
    private val overrides = ConcurrentHashMap<String, String>()

    @Volatile var installed = false
    @Volatile var error: String? = null

    fun put(key: String, value: String) { overrides[key] = value }

    fun install() {
        if (installed) return
        try {
            val sp = Class.forName("android.os.SystemProperties")
            val get1 = sp.getMethod("get", String::class.java)
            val get2 = sp.getMethod("get", String::class.java, String::class.java)
            val hook = object : MethodHook() {
                override fun beforeCall(callFrame: Pine.CallFrame) {
                    val key = callFrame.args?.getOrNull(0) as? String ?: return
                    val v = overrides[key] ?: return
                    callFrame.setResult(v)
                }
            }
            Pine.hook(get1, hook)
            Pine.hook(get2, hook)
            installed = true
            Log.i(TAG, "SystemProperties.get hooked; ${overrides.size} overrides")
        } catch (t: Throwable) {
            error = t.toString()
            Log.w(TAG, "SystemPropertiesOverride install failed", t)
        }
    }

    /** Reflectively read android.os.SystemProperties.get(key) — used to verify the override took effect. */
    fun read(key: String): String = try {
        val m = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        (m.invoke(null, key) as? String) ?: ""
    } catch (t: Throwable) {
        "read-fail:${t.javaClass.simpleName}"
    }
}
