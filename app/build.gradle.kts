import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The signing key stays outside the repository.
val keyFile = File(System.getProperty("user.home"), ".config/needle/keystore.properties")
val key = Properties().apply { if (keyFile.exists()) keyFile.inputStream().use { load(it) } }

android {
    namespace = "app.needle.player"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.needle.player"
        minSdk = 31
        targetSdk = 35
        versionCode = 10
        versionName = "0.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (keyFile.exists()) create("needle") {
            storeFile = File(key.getProperty("storeFile"))
            storePassword = key.getProperty("password")
            keyAlias = "needle"
            keyPassword = key.getProperty("password")
        }
    }
    buildTypes {
        // One key for both, so a final build can replace a test build without losing saved data.
        val sign = signingConfigs.findByName("needle") ?: signingConfigs.getByName("debug")
        // The test app lives beside the real one, so tests never touch its data.
        debug { signingConfig = sign; applicationIdSuffix = ".debug" }
        release {
            signingConfig = sign
            isMinifyEnabled = true
            // Real phones only; the emulator needs the others: -Pemulator
            if (!project.hasProperty("emulator")) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("io.github.kyant0:taglib:1.0.6")
    implementation("androidx.palette:palette-ktx:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
