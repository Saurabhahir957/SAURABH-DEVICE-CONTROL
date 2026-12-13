plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.saurabh.sdc"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.saurabh.sdc"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
}
