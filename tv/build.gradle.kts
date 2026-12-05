plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Android TV / Google TV build: Compose for TV (tv-material), talking to the headset directly over the TV's
// Bluetooth, like the phone app does. It runs every brand in Brands (:devices:all) and draws what their controllers
// can do; it never names a brand.
android {
    namespace = "com.occaecat.hush.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.occaecat.hush"
        minSdk = 31 // Android TV 12+, same floor as :core
        targetSdk = 36
        versionCode = 18
        versionName = "0.18.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions.unitTests.isReturnDefaultValues = true
    lint {
        // The brand modules carry phone-only classes that post notifications (Sony's foreground service). They are not
        // declared in this app's manifest and never start here (Shell.TV), so the TV asks for no notification permission.
        disable += "NotificationPermission"
    }
}

dependencies {
    implementation(project(":devices:all"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.tv.material)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
