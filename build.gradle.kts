plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.20"
}

android {
    namespace = "com.malikindustries.jarvis"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.malikindustries.jarvis"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "4.0"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
}
