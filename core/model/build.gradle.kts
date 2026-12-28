plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)

    // The pure policy objects in this module (skip rules, resume position, airtime) are covered by
    // plain JVM tests; without these the module's test source set cannot compile at all.
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
