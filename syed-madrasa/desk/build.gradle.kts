plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
kotlin { jvmToolchain(21) }
sourceSets { main { kotlin.srcDir("../core/src") } }

val cv = "1.6.2"
configurations.all { exclude("androidx.annotation"); exclude("androidx.collection") }
dependencies {
    implementation("org.jetbrains.compose.ui:ui-desktop:$cv")
    implementation("org.jetbrains.compose.foundation:foundation-desktop:$cv")
    implementation("org.jetbrains.compose.material3:material3-desktop:$cv")
    implementation("org.jetbrains.compose.material:material-icons-extended-desktop:$cv")
    implementation("org.jetbrains.compose.collection-internal:collection-desktop:1.6.0-beta02")
    implementation("org.jetbrains.compose.annotation-internal:annotation-desktop:1.8.0-alpha01")
    implementation("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.7.97")
    // as old as the SQLite in Android 10, so nothing newer slips in
    implementation("org.xerial:sqlite-jdbc:3.21.0.1")
    implementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
tasks.test { useJUnit(); testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }; maxHeapSize = "2g" }
tasks.register<JavaExec>("shots") { classpath = sourceSets["main"].runtimeClasspath; mainClass.set("ShotsKt"); args = (findProperty("only") as String? ?: "").split(",").filter { it.isNotBlank() } }
tasks.register("printcp") { val cp = sourceSets["main"].runtimeClasspath; doLast { println("CP=" + cp.asPath) } }
tasks.register<JavaExec>("olddata") { classpath = sourceSets["main"].runtimeClasspath; mainClass.set("MakeOld"); args = listOf("$projectDir/build/olddata") }
