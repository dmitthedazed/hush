plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.occaecat.hush"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.occaecat.hush"
        minSdk = 31
        targetSdk = 36
        versionCode = 18
        versionName = "0.18.0"
    }

    buildTypes {
        release {
            // R8 in full: shrinks and optimises code and resources (the APK and its start-up both drop by a lot).
            // What must survive it is listed in proguard-rules.pro; everything else is free to be renamed.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions.unitTests.isReturnDefaultValues = true
    // Android's per-app language list follows the values-<lang> folders CI pulls from Crowdin (docs/TRANSLATING.md).
    androidResources {
        generateLocaleConfig = true
    }
}

dependencies {
    // The list of brands (Brands, shared with the TV and watch apps), the contract and the watch link.
    implementation(project(":devices:all"))
    // The phone app also hosts pieces of the brands themselves (Sony's service, deep links, images in About).
    implementation(project(":devices:sony"))
    implementation(project(":devices:apple"))
    implementation(project(":devices:jabra"))
    // Plugins are separate APKs; the app only hosts the API they speak.
    implementation(project(":plugin:api"))
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    // Home screen widgets.
    implementation(libs.glance.appwidget)
    implementation(libs.glance.preview)
    implementation(libs.glance.appwidget.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
