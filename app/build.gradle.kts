// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val versionJsonFile = rootProject.file("version.json")
check(versionJsonFile.exists()) { "Missing central version.json at ${versionJsonFile.absolutePath}" }
val versionJsonText = versionJsonFile.readText(Charsets.UTF_8)
val sharedVersionName = Regex(""""version"\s*:\s*"([^"]+)"""").find(versionJsonText)?.groupValues?.get(1)
    ?: error("Missing 'version' in version.json")
val sharedVersionCode = Regex(""""androidVersionCode"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: error("Missing 'androidVersionCode' in version.json")
val sharedMinSdk = Regex(""""minAndroidSdk"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: 26
val sharedTargetSdk = Regex(""""targetAndroidSdk"\s*:\s*(\d+)""").find(versionJsonText)?.groupValues?.get(1)?.toInt()
    ?: 35
val sharedAppId = Regex(""""androidApplicationId"\s*:\s*"([^"]+)"""").find(versionJsonText)?.groupValues?.get(1)
    ?: "com.daremediadownloader.android"

val releaseKeystorePath: String? = System.getenv("DMD_KEYSTORE_PATH")
val releaseKeystorePassword: String? = System.getenv("DMD_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("DMD_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("DMD_KEY_PASSWORD")
val hasReleaseSigning: Boolean = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    File(releaseKeystorePath).exists()

android {
    namespace = "com.daremediadownloader.android"
    compileSdk = 35

    defaultConfig {
        applicationId = sharedAppId
        minSdk = sharedMinSdk
        targetSdk = sharedTargetSdk
        versionCode = sharedVersionCode
        versionName = sharedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Required by youtubedl-android so bundled Python/yt-dlp/FFmpeg native packages extract cleanly
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Media3 ExoPlayer for built-in audio & video playback
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)

    // Embedded yt-dlp + FFmpeg engine for Android
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    // Thumbnails
    implementation(libs.coil.compose)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)

    // Instrumented tests
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
