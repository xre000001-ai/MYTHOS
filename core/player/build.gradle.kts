plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "app.mythos.core.player"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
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

val nuvioPlayerAars = files(
    "${rootDir}/app/libs/lib-common-release.aar",
    "${rootDir}/app/libs/lib-datasource-release.aar",
    "${rootDir}/app/libs/lib-datasource-okhttp-release.aar",
    "${rootDir}/app/libs/lib-exoplayer-release.aar",
    "${rootDir}/app/libs/lib-exoplayer-hls-release.aar",
    "${rootDir}/app/libs/lib-extractor-release.aar",
    "${rootDir}/app/libs/lib-decoder-ffmpeg-release.aar",
    "${rootDir}/app/libs/lib-decoder-av1-release.aar",
    "${rootDir}/app/libs/lib-decoder-iamf-release.aar",
    "${rootDir}/app/libs/lib-decoder-mpegh-release.aar",
    "${rootDir}/app/libs/nuvio-libass-release.aar",
)

dependencies {
    api(project(":core:model"))
    api(libs.bundles.media3)
    // compileOnly + testImplementation avoids AGP's "local .aar inside library bundleAar" error;
    // :app bundles all 11 NuvioTV AARs via implementation(files(...)).
    compileOnly(nuvioPlayerAars)
    testImplementation(nuvioPlayerAars)
    implementation(libs.androidx.core.ktx)
    implementation(libs.okhttp)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
