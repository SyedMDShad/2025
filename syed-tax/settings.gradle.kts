pluginManagement {
    repositories {
        google()
        // Google's copy of Maven Central first: Maven Central itself sometimes refuses busy CI runners.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's copy of Maven Central first: Maven Central itself sometimes refuses busy CI runners.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral() }
}
rootProject.name = "SYED Tax"
include(":app")
