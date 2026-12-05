plugins {
    alias(libs.plugins.android.application)
}

// The first Hush plugin: ColorOS / realme UI integration (My Devices card, Bluetooth settings switches, the quick
// connect card) through libxposed. A separate APK on purpose: it talks to Hush over the plugin API only, and the
// Xposed hooks, the ColorOS provider and everything else tied to one phone maker stay out of the main app.
android {
    namespace = "com.occaecat.hush.plugin.coloros"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.occaecat.hush.plugin.coloros"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    implementation(project(":plugin:api"))
    compileOnly(libs.libxposed.api)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
