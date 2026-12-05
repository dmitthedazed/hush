plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.occaecat.hush.soundcore"
    compileSdk = 36
    defaultConfig { minSdk = 31 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":devices:kit"))
    implementation(project(":protocol:soundcore"))
}
