plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shiva.vyomplus"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shiva.vyomplus"
        minSdk = 26
        targetSdk = 34
        versionCode = 100
        versionName = "0.50.0"
    }

    // A permanent key lets a new build install over the old one. The key file itself is never in the
    // repository: CI recreates it from the VYOM_KEYSTORE_BASE64 secret. Without it, the usual debug key is used.
    val vyomKeystore = System.getenv("VYOM_KEYSTORE")
    if (!vyomKeystore.isNullOrBlank()) signingConfigs.getByName("debug") {
        storeFile = file(vyomKeystore)
        storePassword = "vyomplus"
        keyAlias = "vyomplus"
        keyPassword = "vyomplus"
    }
    buildTypes {
        // The APK people install is this one. Debuggable Compose apps scroll and animate noticeably worse.
        debug { isDebuggable = false }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.biometric:biometric:1.2.0-alpha05")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Finds the subject of a lock screen photo for the depth effect (on the phone, via Play services)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    // QR scanning through Google Play services (no camera permission, no Firebase)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}
