import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.ivanchanping.cloner"
    // compileSdk 37.2: the Compose BOM 2026.11.01 libraries (androidx.core 1.19.0, Compose 1.13.0) declare minCompileSdk 37
    // (CI run 48628179676 checkDebugAarMetadata). Compile-only; runtime behaviour still follows targetSdk 36. Same as safari26.
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.ivanchanping.cloner"
        // minSdk 24 (App Cloner 4.0.18 declares 23, REA ev_28769675…): material3 1.5.0 in Compose BOM 2026.11.01 declares minSdk 24
        // (manifest merger, CI run 48629110410) and AndroidX's default for new releases is 24. Drops Android 6.0 only. Design choice.
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // One fixed signing key for every build (local + CI) so each APK installs over the last.
    // CI decodes secret CLONER_DEBUG_KEYSTORE_BASE64 and exports CLONER_DEBUG_KEYSTORE_FILE
    // (key lives on the box at /root/.config/keystores/cloner.keystore; SHA-256 in that folder's cloner.keystore.env).
    signingConfigs {
        getByName("debug") {
            System.getenv("CLONER_DEBUG_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }?.let {
                storeFile = file(it); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android"
            }
        }
    }

    buildTypes { release { isMinifyEnabled = false } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    tasks.withType<KotlinCompile>().configureEach { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }

    buildFeatures { compose = true }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)

    // Pine (top.canyie.pine:core) — the SAME non-root in-process ART inline-hook library App Cloner's engine
    // uses (ChangeAndroidId imports top.canyie.pine.Pine). Needed to intercept identifier-read methods.
    implementation(libs.pine.core)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
