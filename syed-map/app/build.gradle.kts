plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val verCode = (project.findProperty("verCode") as String?)?.toIntOrNull() ?: 1
val keyFile = file("map-release.jks")
val keyPass = (project.findProperty("keyPass") as String?) ?: ""

android {
    namespace = "bd.shad.map"
    compileSdk = 35

    defaultConfig {
        applicationId = "bd.shad.map"
        minSdk = 29
        targetSdk = 35
        versionCode = verCode
        versionName = "1.3"
        // Where the app looks for updates. Only a test build looks elsewhere.
        val updates = (project.findProperty("updates") as String?) ?: "https://github.com/SyedMDShad/2025/releases/download/map-data-2/"
        buildConfigField("String", "UPDATES", "\"$updates\"")
    }

    signingConfigs {
        create("fixed") {
            if (keyFile.exists()) {
                storeFile = keyFile
                storePassword = keyPass
                keyAlias = "map"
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
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    androidResources { noCompress += listOf("map") }
    packaging { resources { excludes += listOf("META-INF/*.md", "META-INF/LICENSE*", "META-INF/NOTICE*") } }
    testOptions { unitTests { isReturnDefaultValues = true; isIncludeAndroidResources = true } }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")   // the pages of steps, speed meter and weather
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.mapsforge:vtm:0.25.0")
    implementation("org.mapsforge:vtm-android:0.25.0")
    runtimeOnly("org.mapsforge:vtm-android:0.25.0:natives-arm64-v8a")
    runtimeOnly("org.mapsforge:vtm-android:0.25.0:natives-armeabi-v7a")
    // The phone in the test run has an Intel chip. The app for people leaves this out.
    if (project.hasProperty("emulator")) runtimeOnly("org.mapsforge:vtm-android:0.25.0:natives-x86_64")
    implementation("com.caverock:androidsvg:1.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("org.json:json:20240303")
}
