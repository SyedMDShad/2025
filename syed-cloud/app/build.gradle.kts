plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val verCode = (project.findProperty("verCode") as String?)?.toIntOrNull() ?: 1
val keyFile = file("cloud-release.jks")
val keyPass = (project.findProperty("keyPass") as String?) ?: ""
// Optional values baked in at build time from GitHub secrets. When empty, they are typed in the app's Settings.
fun secret(name: String) = (System.getenv(name) ?: "").replace("\"", "")

// TDLib (Telegram's official client library), built from source by the workflow into ../tdlib.
val tdlibDir = rootProject.file("tdlib")

android {
    namespace = "bd.shad.cloud"
    compileSdk = 35

    defaultConfig {
        applicationId = "bd.shad.cloud"
        minSdk = 29
        targetSdk = 35
        versionCode = verCode
        versionName = "1.0.$verCode"
        buildConfigField("String", "TG_API_ID", "\"${secret("TG_API_ID")}\"")
        buildConfigField("String", "TG_API_HASH", "\"${secret("TG_API_HASH")}\"")
        buildConfigField("String", "G_CLIENT_ID", "\"${secret("G_CLIENT_ID")}\"")
        buildConfigField("String", "G_CLIENT_SECRET", "\"${secret("G_CLIENT_SECRET")}\"")
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    sourceSets {
        getByName("main") {
            java.srcDir(File(tdlibDir, "java"))
            jniLibs.srcDir(File(tdlibDir, "libs"))
        }
    }

    signingConfigs {
        create("fixed") {
            if (keyFile.exists()) {
                storeFile = keyFile
                storePassword = keyPass
                keyAlias = "cloud"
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
    packaging {
        jniLibs { useLegacyPackaging = false }
        resources { excludes += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES") }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.79")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
