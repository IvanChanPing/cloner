# Changelog

## 0.9 — 2026-12-14
- Added a comprehensive one-shot on-device identity diagnostic (`DeviceIdentityProbe`) to the auto-upload, so this single real-hardware run captures everything we could ever need without another install: every identifier through every read-path (android_id via getString/query/System/reflective-cache; all `Build.*` fields; `ro.*` via the hooked Java `SystemProperties.get`; `ro.*` via the native `getprop` subprocess; restricted IMEI/serial/subscriber/SIM/wifi-MAC). It reveals (a) which read-paths our current hooks already cover vs which still leak the real value, (b) the phone's real identifier ground-truth, and (c) which restricted identifiers a standalone app can't read at all (needs the clone engine). All reads are isolated try/catch so a SecurityException is captured as data, never a crash. Files: spoof/DeviceIdentityProbe.kt (new), spoof/SpoofReporter.kt. No new permissions — the SecurityException on restricted IDs is itself the answer.

## 0.8 — 2026-12-14
- Fixed the result auto-upload, which failed on-device with "SecurityException … Neither user nor current process has android.permission.ACCESS_NETWORK_STATE" (visible on the 0.7 screen). The uploader binds to a validated network via ConnectivityManager.getAllNetworks(), which requires that permission — now declared in the manifest — and the bind is wrapped so any failure falls back to a plain send, so the report can never be blocked by it. The upload now also carries the spoofed OS version, the live ro.product.model read, and whether the system-properties hook is installed, so one successful upload captures the full on-screen result. (On-device verification pending the next install.)

## 0.7 — 2026-12-14
- Device profile spoof now also fakes the Android OS version (`Build.VERSION.RELEASE` + `ro.build.version.release`) to match the spoofed device — so an app profiling the device also sees a consistent OS version. The screen shows the spoofed "Android version".

## 0.6 — 2026-12-14
- Device profile spoof now also covers the system-properties path: a reusable component (SystemPropertiesOverride) hooks `android.os.SystemProperties.get` so apps reading device identity via getprop (`ro.product.*`) also see the fake device. The screen shows a live `ro.product.model` read to confirm it. This component is shared infrastructure the other identity features (serial props, OAID, build props) will reuse.

## 0.5 — 2026-12-14
- Second identity feature: **Device profile spoof** (from REA of App Cloner 4.0.10 BuildProps). The app now reports a fake device (manufacturer / brand / model / device / product, chosen from a few real devices) instead of the real hardware — so apps that fingerprint via android.os.Build see the spoofed device. The screen shows "Device now" (spoofed) vs "Device was" (real).

## 0.4 — 2026-12-14
- Change Android ID now also hides the spoof from apps that read the cached value path (poisons the in-process Settings.Secure value cache), on top of the primary intercept proven on-device. Wrapped so it can never break the working path.
- The app now shows whether its result upload reached the server (so a phone test no longer needs a screenshot).
- CI: disabled the emulator test job — GitHub's free runners can't run this hook (ARM-only library + no ARM hardware acceleration); verification is on a real phone.

## 0.3 — 2026-12-14
- Change Android ID now auto-reports its result (Pine loaded?, original vs spoofed vs live android_id, verdict) to a server I can read, so verifying on a phone just means opening the app once — no logs to send. Added the INTERNET permission for this.
- CI: the on-emulator test can't prove the hook here (the hook library is ARM-only and free CI emulators can't run ARM accelerated), so this build is for a real phone; the app still builds and publishes a release each push.

## 0.2 — 2026-12-14
- First App Cloner feature ported (fresh code, from REA of 4.0.10 `ChangeAndroidId`): **Change Android ID**. The app now spoofs its own `Settings.Secure` android_id to a deterministic value via a Pine (`top.canyie.pine`) inline hook installed at startup. A proof screen shows original vs expected-spoofed vs live read, with a "Re-read android_id" button.
- Added the hook runtime: Pine `core:0.3.0` dependency + `ClonerApp` Application + `AndroidIdSpoof`.
- CI: added an instrumented-test job that runs `AndroidIdSpoofTest` on an Android 34 emulator (the end-to-end proof the spoof actually fires; Android 34 is where Pine is officially supported).

## 0.1 — 2026-12-10
- Empty app shell: one screen showing "Cloner (empty shell)", package com.ivanchanping.cloner, fixed signing key, GitHub Actions build.
- Build fix: compile against Android API 37.2 (needed by the Compose libraries); target API stays 36.
- Build fix: minimum Android version 7.0 (API 24), required by the Compose material library; App Cloner itself allows 6.0.
