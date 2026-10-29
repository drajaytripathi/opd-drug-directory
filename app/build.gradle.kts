plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.drajaytripathi.opddrugs"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.drajaytripathi.opddrugs"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.003"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        buildConfig = true // version shown in Settings
    }
}

// no libraries: the whole UI is app/src/main/assets/index.html in a WebView
