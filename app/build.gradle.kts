plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vknxworks.filesctrl"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.vknxworks.filesctrl"
        minSdk = 35
        targetSdk = 36
        // CI passes the run number so every build installs over the previous one.
        // Bump both to publish a new release (see CHANGELOG.md).
        versionCode = 91
        versionName = "1.21.13"

        // 64-bit ARM phones only (arm64-v8a), like every Ctrl app. The NFS client (libnfs) is native.
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=none") }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Release signing. On GitHub Actions the build job has no signing key at all: it sets UNSIGNED_RELEASE=true
    // and gets app-release-unsigned.apk, which a separate job signs with apksigner (see .github/workflows/build.yml).
    // An unsigned APK cannot be installed, so nothing unsigned can ship. A keystore from environment variables
    // still works (SIGNING_KEYSTORE_PATH, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD).
    // Local builds without one fall back to the debug key; a release build on CI that has neither a key nor
    // UNSIGNED_RELEASE=true fails, so a debug-signed APK is never published as a release.
    val ksPath = System.getenv("SIGNING_KEYSTORE_PATH")
    val onCi = System.getenv("CI") == "true" || System.getenv("GITHUB_ACTIONS") == "true"
    val haveReleaseKey = !ksPath.isNullOrBlank() && file(ksPath).exists() &&
        !System.getenv("SIGNING_STORE_PASSWORD").isNullOrBlank() && !System.getenv("SIGNING_KEY_ALIAS").isNullOrBlank()
    val wantsRelease = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
    val unsignedRelease = System.getenv("UNSIGNED_RELEASE") == "true"
    if (onCi && wantsRelease && !haveReleaseKey && !unsignedRelease) {
        throw GradleException("Release signing values are missing on CI and UNSIGNED_RELEASE=true is not set; refusing to sign the release with the debug key.")
    }
    signingConfigs {
        if (haveReleaseKey) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    // Only the app's own four languages: the libraries' strings in 80 other languages are left out.
    androidResources {
        localeFilters += listOf("en", "nl", "fr", "de")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // UNSIGNED_RELEASE=true: no signing here at all, the output is app-release-unsigned.apk.
            signingConfig = if (unsignedRelease) null else (signingConfigs.findByName("release") ?: signingConfigs.getByName("debug"))
        }
        // Debug builds install next to the released app (their own id, documents provider and data).
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true // The Shizuku helper's interface (IShellFiles)
    }
    packaging {
        jniLibs { useLegacyPackaging = false }
    }
    testOptions {
        // The protocol tests run on the JVM against real servers; Android calls just return defaults there.
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources { excludes += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST") }
    }
    // No dependency metadata blob in the APK: it's encrypted for Google Play, so nobody checking the build can read it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    constraints {
        // Libraries pulled in by the SMB share list (dcerpc) and the archive readers, raised to the first releases
        // without known flaws: Guava (GHSA-xxph-c9ww-hj94) and Commons Lang (GHSA-j288-q9x7-2f5v).
        implementation("com.google.guava:guava:33.7.2-android")
        implementation("org.apache.commons:commons-lang3:3.18.0")
    }
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("dev.chrisbanes.haze:haze:1.7.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-service:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // App lock (fingerprint) and window helpers.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.window:window:1.3.0")

    // Network file systems (NFS is native, via libnfs).
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("com.rapid7.client:dcerpc:0.12.13") // SMB share listing
    implementation("com.hierynomus:sshj:0.40.0")
    implementation("commons-net:commons-net:3.11.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.86")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.86")

    // Archives: browse, extract and create zip, 7z, rar (RAR4), tar and compressed files.
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10") // xz, lzma and 7z's LZMA/LZMA2
    implementation("com.github.luben:zstd-jni:1.5.6-9@aar") // Zstandard (.zst)
    implementation("org.brotli:dec:0.1.2") // Brotli (.br)
    implementation("net.lingala.zip4j:zip4j:2.11.5") // zip with ZipCrypto/AES passwords
    implementation("com.github.junrar:junrar:7.6.1") // RAR (RAR4)

    // Optional Shizuku support: Android/data and Android/obb.
    val shizuku = "13.1.5"
    implementation("dev.rikka.shizuku:api:$shizuku")
    implementation("dev.rikka.shizuku:provider:$shizuku")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.slf4j:slf4j-simple:2.0.13")

    val coil = "3.1.0"
    implementation("io.coil-kt.coil3:coil-compose:$coil")
    implementation("io.coil-kt.coil3:coil-video:$coil")
    implementation("io.coil-kt.coil3:coil-gif:$coil") // animated GIF/WebP in the picture viewer
    implementation("androidx.exifinterface:exifinterface:1.4.1") // date and camera in the picture info sheet
}
