plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val verCode = (project.findProperty("verCode") as String?)?.toIntOrNull() ?: 1
val keyFile = file("pdf-release.jks")
val keyPass = (project.findProperty("keyPass") as String?) ?: ""

android {
    namespace = "bd.shad.pdf"
    compileSdk = 35

    defaultConfig {
        applicationId = "bd.shad.pdf"
        minSdk = 29
        targetSdk = 35
        versionCode = verCode
        versionName = "1.0.$verCode"
        // Phones (arm64) and the test emulator (x86_64) only, to keep the app small.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        create("fixed") {
            if (keyFile.exists()) {
                storeFile = keyFile
                storePassword = keyPass
                keyAlias = "pdf"
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keyFile.exists()) signingConfigs.getByName("fixed") else signingConfigs.getByName("debug")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += listOf("traineddata") }
    packaging { resources { excludes += listOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") } }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    // PDF work: merge, split, compress, password, signature
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Smart scanner with live edge finding (Google on-device)
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    // English text reading, on the phone
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Bangla (+ English) text reading, on the phone
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
}
