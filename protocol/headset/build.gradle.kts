plugins {
    alias(libs.plugins.kotlin.jvm)
}

// What every driver-based brand shares: the Driver contract (a wire protocol as a state machine over bytes), the
// state it reports, checksums and byte helpers, and the fake headset a demo and the tests talk to.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
}

dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    testImplementation(libs.junit)
}
