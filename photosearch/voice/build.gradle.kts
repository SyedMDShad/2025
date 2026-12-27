plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "bd.shad.voice"
    compileSdk = 35
    defaultConfig {
        minSdk = 29
        // the part never looks for its own update: the whole app updates
        buildConfigField("int", "VERSION_CODE", "Integer.MAX_VALUE")
        buildConfigField("String", "VERSION_NAME", "\"\"")
        consumerProguardFiles("proguard-rules.pro")
    }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

// The full set of signs is over 20 MB of code. Only the ones that Ic.kt names are taken out of it.
val allSigns by configurations.creating { isTransitive = false }
val used = Regex("Icons\\.(\\w+)\\.(\\w+)").findAll(file("src/main/java/bd/shad/voice/Ic.kt").readText()).map { "androidx/compose/material/icons/${it.groupValues[1].lowercase()}/${it.groupValues[2]}Kt.class" }.toSet()
val signs = tasks.register<Jar>("signs") {
    archiveFileName.set("signs.jar"); destinationDirectory.set(layout.buildDirectory.dir("signs")); includeEmptyDirs = false
    from({ allSigns.map { aar -> zipTree(zipTree(aar).matching { include("classes.jar") }.singleFile) } }) { include(used + "META-INF/*.kotlin_module") }
}

dependencies {
    allSigns("androidx.compose.material:material-icons-extended-android:1.7.6@aar")
    implementation(project(":skin"))
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation(files(signs))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
