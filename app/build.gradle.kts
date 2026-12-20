plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
              implementation("com.alphacephei:vosk-android:0.3.47")
}
