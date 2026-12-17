plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.saurabh.sdc"; compileSdk = 34
    defaultConfig {
        applicationId = "com.saurabh.sdc"; minSdk = 26; targetSdk = 34; versionCode = 3; versionName = "2.1.0"
        buildConfigField("String", "API_URL", "\"${(project.findProperty("sdcApiUrl") as String? ?: "https://sdc-consent-api-live.onrender.com").trimEnd('/')}\"")
        buildConfigField("String", "WEB_URL", "\"${(project.findProperty("sdcWebUrl") as String? ?: "https://sdc-consent-website.onrender.com").trimEnd('/')}\"")
    }
    flavorDimensions += "role"
    productFlavors {
        create("parent") {
            dimension = "role"
            applicationIdSuffix = ".parent"
            versionNameSuffix = "-parent"
            buildConfigField("String", "APP_ROLE", "\"parent\"")
            resValue("string", "app_name", "SDC Parent")
        }
        create("child") {
            dimension = "role"
            applicationIdSuffix = ".child"
            versionNameSuffix = "-child"
            buildConfigField("String", "APP_ROLE", "\"child\"")
            resValue("string", "app_name", "SDC Child Guardian")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "3g" } } }
    buildTypes { release { isMinifyEnabled = false; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) } }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3"); implementation("androidx.compose.material:material-icons-core"); implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.1"); implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.camera:camera-core:1.3.4"); implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4"); implementation("androidx.camera:camera-view:1.3.4")
    implementation("io.github.webrtc-sdk:android:125.6422.07")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Screenshot tests (JVM only, not shipped in the APK)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.20.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.20.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.work:work-testing:2.9.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
