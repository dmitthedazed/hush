plugins {
    alias(libs.plugins.android.library)
}

// The plugin API: what a Hush plugin (a separate APK) and the app say to each other. AIDL for the wire, plain Kotlin
// for the vocabulary (snapshots, events, actions, permissions). No Hush internals and no brand's protocol: a plugin
// depends on this module alone.
android {
    namespace = "com.occaecat.hush.plugin"
    compileSdk = 36

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        aidl = true
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
