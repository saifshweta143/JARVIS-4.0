
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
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

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")

    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")

    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("io.github.sceneview:sceneview:4.18.0")
}
