plugins {
    id("com.android.application") version "9.3.0"
}

android {
    namespace = "io.github.michaelga0.tpms"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.michaelga0.tpms"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
