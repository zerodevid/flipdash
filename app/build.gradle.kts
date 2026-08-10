plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.zero.flipdash"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.zero.flipdash"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// Deliberately zero dependencies: org.json, HttpURLConnection and android.graphics.Canvas
// cover everything this app needs, and the cover screen benefits from a tiny, cheap process.
dependencies {}
