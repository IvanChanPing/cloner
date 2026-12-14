package com.ivanchanping.cloner.spoof

import android.content.ContentResolver
import android.provider.Settings
import android.util.Log
import top.canyie.pine.Pine
import top.canyie.pine.callback.MethodHook

/**
 * AndroidIdSpoof — reproduces App Cloner's "Change Android ID" identity-spoof feature (the archetype),
 * ported FRESH from REA of App Cloner 4.0.10's com.applisto.appcloner.classes.secondary.ChangeAndroidId.
 *
 * WHAT: after install(seed), every in-process read of Settings.Secure.getString(cr,"android_id") returns a
 *   DETERMINISTIC spoofed id derived from `seed` (same seed -> same id) instead of the device's real one.
 * HOW: Pine (top.canyie.pine — the SAME lib App Cloner uses) inline-hooks
 *   Settings.Secure.getString(ContentResolver,String); in beforeCall, when the requested name is "android_id",
 *   it sets the spoofed value as the result and skips the real lookup — the exact pine-hook pattern ChangeAndroidId
 *   uses for Build.getSerial / IdProviderImpl.getUDID / ContentProviderProxy.call.
 *   SLICE 1 covers this single read-path. ChangeAndroidId's remaining paths (SecureSettingsHook,
 *   Settings.Secure.sNameValueCache poison, ContentResolver call/query cursor rewrite, 82 vendor serial props,
 *   Build.SERIAL/ro.serialno) are the follow-up feature work.
 * DERIVATION (verbatim from ChangeAndroidId, RANDOM mode / non-new-install branch): longHash(seedString) with the
 *   1125899906842597L seed and *31 FNV-style accumulator, formatted "%08x".
 * STATUS: built; end-to-end proof is AndroidIdSpoofTest on the CI emulator (API<=34, where Pine is officially
 *   supported). Whether Pine's native lib loads on the x86_64 emulator image is the make-or-break this slice observes
 *   (pineError surfaced on screen + logcat tag "ClonerSpoof").
 */
object AndroidIdSpoof {
    const val TAG = "ClonerSpoof"
    const val DEFAULT_SEED = 8675309

    @Volatile var spoofedAndroidId: String = ""
    @Volatile var originalAndroidId: String = ""
    @Volatile var pineLoaded: Boolean = false
    @Volatile var pineError: String? = null
    @Volatile var uploadStatus: String? = null

    private fun longHash(s: String): Long {
        var j = 1125899906842597L
        for (c in s) j = j * 31 + c.code
        return j
    }

    /** The exact value ChangeAndroidId computes for RANDOM mode with an explicit identity seed. */
    fun deriveAndroidId(seed: Int): String = String.format("%08x", longHash(seed.toString()))

    /** Install the Pine inline hook. Call once, as early as possible (ClonerApp.onCreate). */
    fun install(seed: Int) {
        spoofedAndroidId = deriveAndroidId(seed)
        val m = Settings.Secure::class.java.getMethod(
            "getString", ContentResolver::class.java, String::class.java
        )
        Pine.hook(m, object : MethodHook() {
            override fun beforeCall(callFrame: Pine.CallFrame) {
                val args = callFrame.args ?: return
                val name = args.getOrNull(1) as? String ?: return
                if (name == Settings.Secure.ANDROID_ID) {
                    callFrame.setResult(spoofedAndroidId)
                    Log.i(TAG, "intercepted Settings.Secure.getString(android_id) -> $spoofedAndroidId")
                }
            }
        })
        // Also poison the in-process Settings.Secure value cache (apps whose repeated reads hit the cached
        // provider path). Verbatim approach from ChangeAndroidId; wrapped so a failure can NEVER break the
        // proven getString hook above (on redroid translation this reflection SIGSEGVs; on a real phone Pine's
        // hidden-api bypass makes it reachable).
        try {
            val cacheField = Settings.Secure::class.java.getDeclaredField("sNameValueCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null)
            if (cache != null) {
                val mvField = cache.javaClass.getDeclaredField("mValues")
                mvField.isAccessible = true
                val mv = mvField.get(cache)
                if (mv != null) {
                    val put = mv.javaClass.getMethod("put", Any::class.java, Any::class.java)
                    put.invoke(mv, "android_id", spoofedAndroidId)
                    Log.i(TAG, "sNameValueCache poisoned with spoofed android_id")
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "sNameValueCache poison skipped", t)
        }
        Log.i(TAG, "android_id spoof installed; seed=$seed spoofed=$spoofedAndroidId")
    }
}
