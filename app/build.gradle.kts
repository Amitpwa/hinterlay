import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Google's official AdMob test IDs. Safe to click; earn nothing.
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerId = "ca-app-pub-3940256099942544/6300978111"
val testInterstitialId = "ca-app-pub-3940256099942544/1033173712"
val testRewardedId = "ca-app-pub-3940256099942544/5224354917"
val testNativeId = "ca-app-pub-3940256099942544/2247696110"

fun prop(name: String, fallback: String): String =
    (project.findProperty(name) as String?)?.trim()?.takeIf { it.isNotEmpty() } ?: fallback

// Release signing: keystore.properties (git-ignored) sits next to settings.gradle.kts.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// AR video is parked (2026-12): its code, models and manifest entries live in src/ar and are left out unless you build with
// -Phinterlay.ar=true. Off = no ARCore / Filament / SceneView libraries and no screen-recording permission in the app.
val arEnabled = (findProperty("hinterlay.ar") as String?)?.toBoolean() == true

android {
    namespace = "com.hinterlay.app"

    sourceSets {
        getByName("main") {
            val featureDir = if (arEnabled) "src/ar/java" else "src/noar/java"
            java.directories.add(featureDir)
            kotlin.directories.add(featureDir) // AGP 9 built-in Kotlin compiles from the kotlin set
            if (arEnabled) assets.directories.add("src/ar/assets")
        }
        // Build-type manifests are merged on top of main, so the AR entries only appear when AR is on.
        if (arEnabled) {
            getByName("debug").manifest.srcFile("src/ar/AndroidManifest.xml")
            getByName("release").manifest.srcFile("src/ar/AndroidManifest.xml")
        }
    }

    signingConfigs {
        if (keystoreProps.containsKey("storeFile")) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    compileSdk = 36
    ndkVersion = "28.2.13676358"
    // RNNoise voice clean-up (src/main/cpp).
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }

    defaultConfig {
        applicationId = "com.hinterlay.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 21
        versionName = "2.8"

        buildConfigField("String", "FACEBOOK_APP_ID", "\"${prop("FACEBOOK_APP_ID", "")}\"")
        // Comma-separated AdMob test device ids (printed in logcat the first time ads load). Blank = none.
        buildConfigField("String", "ADMOB_TEST_DEVICE_IDS", "\"${prop("ADMOB_TEST_DEVICE_IDS", "")}\"")
        // Optional services. Leave blank to switch them off.
        buildConfigField("String", "CLARITY_PROJECT_ID", "\"${prop("CLARITY_PROJECT_ID", "")}\"")
        // Community sharing uploads a creation only when this is true (and Firebase is set up). Keep false until the privacy policy says so.
        buildConfigField("boolean", "COMMUNITY_SHARING", "${prop("COMMUNITY_SHARING", "false")}")
        buildConfigField("String", "PAYPAL_DONATE_URL", "\"${prop("PAYPAL_DONATE_URL", "")}\"")
        // Test only: -Phinterlay.crashtest=true builds an app that crashes on purpose when started with
        // --es hinterlay_test_crash java|native (to check Crashlytics). Never ship a build made with it.
        buildConfigField("boolean", "CRASH_TEST", prop("hinterlay.crashtest", "false"))
        buildConfigField(
            "String", "PRIVACY_POLICY_URL",
            "\"${prop("PRIVACY_POLICY_URL", "https://example.com/hinterlay/privacy")}\""
        )
    }

    buildTypes {
        // Branch marketing-videos: the debug build is a separate "capture" app for screen recordings
        // (com.hinterlay.app.capture, installs next to .debug): no ads, no consent form, no rate prompt,
        // no Firebase. Release builds are unchanged (CAPTURE = false). Never release from this branch.
        debug {
            applicationIdSuffix = ".capture"
            versionNameSuffix = "-capture"
            buildConfigField("boolean", "CAPTURE", "true")
            resValue("string", "app_package", "com.hinterlay.app.capture")
            manifestPlaceholders["quickExported"] = "true" // debug only: lets adb open the lock-screen camera for testing
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "AD_BANNER_ID", "\"$testBannerId\"")
            buildConfigField("String", "AD_INTERSTITIAL_ID", "\"$testInterstitialId\"")
            buildConfigField("String", "AD_REWARDED_ID", "\"$testRewardedId\"")
            buildConfigField("String", "AD_NATIVE_ID", "\"$testNativeId\"")
        }
        release {
            buildConfigField("boolean", "CAPTURE", "false")
            resValue("string", "app_package", "com.hinterlay.app")
            manifestPlaceholders["quickExported"] = "false"
            isMinifyEnabled = true
            isShrinkResources = true
            // Bundle native symbol tables so Play can read native crash stacks (clears the console warning).
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = prop("ADMOB_APP_ID", testAppId)
            buildConfigField("String", "AD_BANNER_ID", "\"${prop("ADMOB_BANNER_ID", testBannerId)}\"")
            buildConfigField("String", "AD_INTERSTITIAL_ID", "\"${prop("ADMOB_INTERSTITIAL_ID", testInterstitialId)}\"")
            buildConfigField("String", "AD_REWARDED_ID", "\"${prop("ADMOB_REWARDED_ID", testRewardedId)}\"")
            // Native (themed) ads in Inspire, Library, More and the export screen. Blank = those placements stay empty.
            buildConfigField("String", "AD_NATIVE_ID", "\"${prop("ADMOB_NATIVE_ID", "")}\"")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true // AGP 9 turned these off by default; app_package uses one
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

if (prop("ADMOB_APP_ID", "").isEmpty()) {
    logger.warn("Hinterlay: ADMOB_APP_ID not set - release builds will use Google TEST ads (no revenue).")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.config) // remote min/recommended version for in-app updates
    implementation(libs.firebase.crashlytics)     // crash reports, only after consent (cloud/Crash.kt)
    implementation(libs.firebase.crashlytics.ndk) // native crashes too (libhlaudio)
    implementation(libs.play.app.update)  // Play In-App Updates (forced and flexible)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.mlkit.image.labeling)
    implementation(libs.androidx.palette)
    implementation(libs.clarity)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.mlkit.face)
    implementation(libs.play.billing)
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)
    implementation(libs.mlkit.subject.segmentation)
    implementation(libs.kotlinx.coroutines.play.services)

    // AR real-world video (Part B). SceneView = ARCore + Filament + Compose ARScene.
    if (arEnabled) {
        implementation(libs.arsceneview)
        implementation(libs.arcore)
    }
}

// Firebase is optional: the app builds and runs without it, and cloud features switch on once
// app/google-services.json exists (see docs/SETUP_FIREBASE.md).
// Branch marketing-videos: Firebase has no app for com.hinterlay.app.capture, so the capture build goes without it.
val captureBranch = true
if (file("google-services.json").exists() && !captureBranch) {
    apply(plugin = "com.google.gms.google-services")
    // Crashlytics: release builds upload their R8 mapping file and the native symbols of libhlaudio, so crash stacks
    // come back readable in the Firebase console. Debug builds upload nothing (and never collect: see cloud/Crash.kt).
    apply(plugin = "com.google.firebase.crashlytics")
    android.buildTypes.getByName("release") {
        (this as org.gradle.api.plugins.ExtensionAware).extensions
            .configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension>("firebaseCrashlytics") {
                mappingFileUploadEnabled = true
                nativeSymbolUploadEnabled = true
            }
    }
    android.buildTypes.getByName("debug") {
        (this as org.gradle.api.plugins.ExtensionAware).extensions
            .configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension>("firebaseCrashlytics") {
                mappingFileUploadEnabled = false
                nativeSymbolUploadEnabled = false
            }
    }
    // Native symbols are not uploaded by the normal build: run the upload after every release APK/bundle.
    tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
        finalizedBy("uploadCrashlyticsSymbolFileRelease")
    }
}
