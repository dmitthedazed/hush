plugins {
    alias(libs.plugins.android.library)
}

// Sony's engine without UI: the MDR transport (on :protocol:mdr), the session controller, and the labels and demo
// states :devices:sony draws. The apps reach it through :devices:sony; :link is here for the shared Phase.
android {
    namespace = "com.occaecat.hush.core"
    compileSdk = 36

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The headset simulator runs HeadphonesController on the JVM: Android stubs answer with defaults.
    testOptions.unitTests.isReturnDefaultValues = true
    // The captured headsets live with the protocol; read them as files, not from a jar.
    sourceSets { getByName("test") { resources.directories.add("../../protocol/mdr/src/test/resources") } }
}

dependencies {
    api(project(":protocol:mdr"))
    api(project(":link"))
    api(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
    testImplementation(testFixtures(project(":protocol:mdr")))
    testImplementation(libs.kotlinx.coroutines.test)
}
