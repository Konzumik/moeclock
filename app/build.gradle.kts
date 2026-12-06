import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// One permanent key for release builds (local and CI), so a new APK installs over the old one.
// Locally it comes from keystore.properties, on GitHub Actions from repository secrets.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun signingValue(key: String, env: String): String? = signing.getProperty(key) ?: System.getenv(env)
val keystorePath = signingValue("storeFile", "SIGNING_STORE_FILE")

android {
    namespace = "dev.konzumik.moeclock"
    // Compose 1.13 / Material 3 1.5 need the 37.2 SDK to compile; the app still targets 36
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.konzumik.moeclock"
        targetSdk = 36
        versionCode = 4
        versionName = "0.2.2"
    }

    // Same code, two minimum Android versions: the code checks the system version at runtime. "legacy" is the
    // widget for Android 8–11 (no lock screen: the Magisk module is for Evolution X, Android 12+).
    flavorDimensions += "android"
    productFlavors {
        create("modern") {
            dimension = "android"
            minSdk = 31
        }
        create("legacy") {
            dimension = "android"
            minSdk = 26
            versionNameSuffix = "-android8"
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("permanent") {
                storeFile = rootProject.file(keystorePath)
                storePassword = signingValue("storePassword", "SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "SIGNING_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("permanent") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // The flavors share code with runtime version checks, which always pass (or fail) under modern's minSdk 31.
    lint {
        disable += "ObsoleteSdkInt"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}

/** ./gradlew dist → dist/MoeClock-<version>.apk (Android 12+) and dist/MoeClock-<version>-android8.apk (8–11) */
tasks.register<Copy>("dist") {
    dependsOn("assembleModernRelease", "assembleLegacyRelease")
    val version = android.defaultConfig.versionName
    from(layout.buildDirectory.dir("outputs/apk")) { include("modern/release/*.apk", "legacy/release/*.apk") }
    into(rootProject.layout.projectDirectory.dir("dist"))
    eachFile { path = name }
    includeEmptyDirs = false
    rename("app-modern-release.apk", "MoeClock-$version.apk")
    rename("app-legacy-release.apk", "MoeClock-$version-android8.apk")
}
