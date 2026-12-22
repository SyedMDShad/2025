plugins { id("com.android.application") }

val vc = (System.getenv("VERSION_CODE") ?: "1").toInt()

android {
    namespace = "com.saad.systools"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.saad.systoolsapp"
        minSdk = 26
        targetSdk = 35
        versionCode = vc
        versionName = "1.0.$vc"
    }
    // The key is created during the build and never stored in this public repo
    signingConfigs {
        create("release") {
            storeFile = file("release.jks")
            storePassword = System.getenv("KEY_PASS")
            keyAlias = "tools"
            keyPassword = System.getenv("KEY_PASS")
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("release") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies { implementation("androidx.core:core:1.13.1") }
