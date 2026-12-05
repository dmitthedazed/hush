plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

// The engine behind every driver-based brand: it opens the control channel a Driver names (RFCOMM, GATT or a demo's
// fake headset), runs the driver on it and maps what the driver reports onto the device contract. A brand module
// built on it lists its models and nothing else.
android {
    namespace = "com.occaecat.hush.kit"
    compileSdk = 36
    defaultConfig { minSdk = 31 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    api(project(":devices:api"))
    api(project(":protocol:headset"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
