plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "app.mythos"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.mythos.media"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 265
        versionName = "2.0.11"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    androidResources {
        localeFilters += listOf("en")
    }

    val keystorePath = System.getenv("MYTHOS_KEYSTORE_PATH").orEmpty()
    val hasReleaseSigning = keystorePath.isNotBlank() && file(keystorePath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                val storePass = System.getenv("MYTHOS_KEYSTORE_PASSWORD").orEmpty()
                val keyPass = System.getenv("MYTHOS_KEY_PASSWORD").orEmpty().ifBlank { storePass }
                storeFile = file(keystorePath)
                storePassword = storePass
                keyAlias = System.getenv("MYTHOS_KEY_ALIAS").orEmpty()
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = true
            proguardFiles(
                getDefaultProguardFile("proguard-android.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                // Fall back to standard debug signing so sideload APK installs cleanly when no release keystore secret is set
                signingConfig = signingConfigs.getByName("debug")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Lets composables skip recomposition for our val-only model types (list them in
    // compose-stability.conf) instead of re-rendering every row on any state change.
    composeCompiler {
        stabilityConfigurationFile.set(rootProject.layout.projectDirectory.file("compose-stability.conf"))
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE",
                "/META-INF/LICENSE.txt",
                "/META-INF/NOTICE",
                "/META-INF/NOTICE.txt",
                "/META-INF/resources/webjars/crypto-js/4.2.0/docs/**",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
        // Exact NuvioTV jniLibs packaging for dual ExoPlayer (static FFmpeg/AV1/IAMF/MPEG-H/libass) + MPV (libmpv 0.2.2).
        // Keeps all 4 ABIs so the universal APK is truly universal; splits.abi below also emits compact ~30–33 MiB per-ABI APKs.
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf(
                "**/libc++_shared.so",
                "**/libavcodec.so",
                "**/libavdevice.so",
                "**/libavfilter.so",
                "**/libavformat.so",
                "**/libavutil.so",
                "**/libswscale.so",
                "**/libswresample.so",
            )
        }
    }

    // Emit compact per-ABI APKs (~30–33 MiB each) plus a true 4-ABI universal APK (~99 MiB).
    // Disabled during bundleRelease via -PmythosDisableSplits=true (AGP 8.13 issue #402800800).
    val abiSplitsEnabled = providers.gradleProperty("mythosDisableSplits").orNull != "true"
    splits {
        abi {
            isEnable = abiSplitsEnabled
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = abiSplitsEnabled
        }
    }
}

// Globally exclude stock media3 modules replaced by NuvioTV's local AARs in app/libs/
configurations.all {
    exclude(group = "androidx.media3", module = "media3-exoplayer")
    exclude(group = "androidx.media3", module = "media3-common")
    exclude(group = "androidx.media3", module = "media3-datasource")
    exclude(group = "androidx.media3", module = "media3-datasource-okhttp")
    exclude(group = "androidx.media3", module = "media3-exoplayer-hls")
    exclude(group = "androidx.media3", module = "media3-extractor")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    // Exact NuvioTV Media3 1.8.0 fork + static decoder/libass AARs (zero .so collision with mpv-android-lib:0.2.2)
    implementation(files(
        "libs/lib-common-release.aar",
        "libs/lib-datasource-release.aar",
        "libs/lib-datasource-okhttp-release.aar",
        "libs/lib-exoplayer-release.aar",
        "libs/lib-exoplayer-hls-release.aar",
        "libs/lib-extractor-release.aar",
        "libs/lib-decoder-ffmpeg-release.aar",
        "libs/lib-decoder-av1-release.aar",
        "libs/lib-decoder-iamf-release.aar",
        "libs/lib-decoder-mpegh-release.aar",
        "libs/nuvio-libass-release.aar",
    ))

    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:preferences"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:sources"))
    implementation(project(":core:player"))
    implementation(project(":core:casting"))
    implementation(project(":core:downloads"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.network.cache.control)
    implementation(libs.coil.svg)
    implementation(libs.coil.gif)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
