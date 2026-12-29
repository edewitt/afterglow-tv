plugins {
    id("com.android.application")
}

android {
    namespace = "com.home.livingroom"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.home.livingroom"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release {
            // R8 strips unused code; the default rules keep the @JavascriptInterface bridge methods
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug") // shortcut: debug key, fine for sideloading your own TV
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
