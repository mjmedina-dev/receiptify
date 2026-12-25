import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The app's own signing key, kept outside the project: keystore.properties says where. Never commit it.
val keys = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "com.receiptify.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.receiptify.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 251106
        versionName = "25.11.6"
        // Phones only: emulator libraries would double the size.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    androidResources {
        localeFilters += listOf("en")
        noCompress += "traineddata"
    }

    signingConfigs {
        if (!keys.isEmpty) create("release") {
            storeFile = file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // Installs beside the real app, with its own receipts.
            applicationIdSuffix = ".debug"
            // Still the test build with the debug key, but Android only pre-compiles apps that aren't debuggable, and
            // Compose stutters without that. Set to true to attach a debugger or read the app's files with run-as.
            isDebuggable = false
        }
        // A developer tool, not the app: reads saved tag photos with the scanner's own code (see src/replay).
        create("replay") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".replay"
            isDebuggable = true
            // -PshrunkReplay: shrunk just as the release is, to check that the scanner survives it.
            if (project.hasProperty("shrunkReplay")) {
                isDebuggable = false
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Until there's a key of its own, the debug key: fine for a phone, refused by Google Play.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Compose keeps state between test classes, so a second screen test in the same process fails: one process each.
        unitTests.all { it.setForkEvery(1); it.maxParallelForks = 2 }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    // Camera
    val camerax = "1.4.2"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    // On-device (bundled, offline) barcode + text reading
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    // Thai, Arabic and Cyrillic, which ML Kit can't read. Language files are in assets/tessdata (tessdata_fast, Apache 2.0).
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")

    testImplementation("junit:junit:4.13.2")
    // Opens the real screens on the computer, without a phone.
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
