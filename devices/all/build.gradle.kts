plugins {
    alias(libs.plugins.android.library)
    // The tests fake a DeviceController, whose render slot is a composable.
    alias(libs.plugins.kotlin.compose)
}

// Every brand Hush ships, listed once for the phone, TV and watch apps, and the mapping of any brand's controller onto
// the watch link (:link). The TV and watch apps depend on this module and never on a brand.
android {
    namespace = "com.occaecat.hush.brands"
    compileSdk = 36

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    api(project(":devices:api"))
    api(project(":link"))
    // One line per brand, and one in Brands.all.
    implementation(project(":devices:sony"))
    implementation(project(":devices:apple"))
    implementation(project(":devices:jabra"))
    // Driver-based brands (devices/kit runs them).
    implementation(project(":devices:nothing"))
    implementation(project(":devices:samsung"))
    implementation(project(":devices:huawei"))
    implementation(project(":devices:oneplus"))
    implementation(project(":devices:oppo"))
    implementation(project(":devices:realme"))
    implementation(project(":devices:sennheiser"))
    implementation(project(":devices:bose"))
    implementation(project(":devices:soundcore"))
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
}
