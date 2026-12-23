plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Updates in der App (GitHub-Releases). Für F-Droid mit -Pupdater=false bauen.
val updater = providers.gradleProperty("updater").orNull != "false"

android {
    namespace = "io.github.consti75.fichierm3"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.consti75.fichierm3"
        minSdk = 26
        targetSdk = 36
        versionCode = 24
        versionName = "1.12.0"
        buildConfigField("boolean", "UPDATER", "$updater")
        // FFmpeg-Bibliotheken nur für echte Handys und Tablets
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Fester Signaturschlüssel aus GitHub-Secrets (siehe README, Abschnitt „Signatur“).
    // Ohne Schlüssel (z. B. lokal) wird mit dem Debug-Schlüssel signiert.
    val keystoreFile = System.getenv("SIGNING_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keystoreFile != null) {
            create("fixed") {
                storeFile = keystoreFile
                storeType = "PKCS12"
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = "fichierm3"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("fixed") ?: signingConfigs.getByName("debug")
            vcsInfo.include = false
        }
        debug {
            signingConfigs.findByName("fixed")?.let { signingConfig = it }
        }
    }

    if (updater) sourceSets {
        getByName("release").manifest.srcFile("src/updater/AndroidManifest.xml")
        getByName("debug").manifest.srcFile("src/updater/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Für reproduzierbare Builds (F-Droid vergleicht seinen Build mit der signierten APK):
    // keine Signatur-Blöcke mit Abhängigkeitsliste und keine Git-Angaben in der APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Bibliotheken komprimiert in der APK: deutlich kleinerer Download
    packaging { jniLibs.useLegacyPackaging = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    // Player: Media3/ExoPlayer (Apache 2.0) mit FFmpeg-Decodern aus NextLib (GPLv3, z. B. AC3, DTS, TrueHD)
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.11.1-0.19.0")
    // Archive und Comics (RAR, 7z, TAR …): libarchive, Apache 2.0 / BSD
    implementation("me.zhanghai.android.libarchive:library:1.1.7")
    // QR-Code scannen (Open Source, Apache 2.0)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}
