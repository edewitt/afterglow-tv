plugins {
    id("com.android.application")
}

android {
    namespace = "com.home.livingroom"
    compileSdk = (findProperty("compileSdk") as String?)?.toInt() ?: 34
    (findProperty("buildToolsVersion") as String?)?.let { buildToolsVersion = it }
    defaultConfig {
        applicationId = "com.home.livingroom"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }
    buildTypes {
        release {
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
    lint {
        // AGP 8.5 lint cannot parse decimal preview SDK folder names (e.g. android-37.0)
        checkReleaseBuilds = false
    }
}

tasks.register<JavaExec>("selfTest") {
    group = "verification"
    description = "Run dependency-free SelfTest assertions"
    classpath(
        tasks.named("compileDebugJavaWithJavac"),
        tasks.named("compileDebugUnitTestJavaWithJavac"),
        android.bootClasspath
    )
    mainClass.set("com.home.livingroom.SelfTest")
    jvmArgs("-ea")
}
