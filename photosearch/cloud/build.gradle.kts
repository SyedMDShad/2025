plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "bd.shad.cloud"
    compileSdk = 35
    defaultConfig {
        minSdk = 29
        // the part never looks for its own update: the whole app updates
        buildConfigField("int", "VERSION_CODE", "Integer.MAX_VALUE")
        buildConfigField("String", "VERSION_NAME", "\"\"")
        // the keys of Telegram and Google come from the build, never from this file
        for (k in listOf("TG_API_ID", "TG_API_HASH", "G_CLIENT_ID", "G_CLIENT_SECRET")) buildConfigField("String", k, "\"${System.getenv(k) ?: ""}\"")
        consumerProguardFiles("proguard-rules.pro")
    }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    // Telegram's own library, fetched by the build into photosearch/tdlib
    sourceSets { getByName("main") { java.srcDir(rootProject.file("tdlib/java")); jniLibs.srcDir(rootProject.file("tdlib/libs")) } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":skin"))
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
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
    implementation("org.bouncycastle:bcprov-jdk15to18:1.72")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
