plugins { kotlin("jvm") version "2.2.21"; application }
repositories { mavenCentral() }
dependencies { implementation("computer.iroh:iroh:2.0.0"); implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0") }
application { mainClass.set("MainKt") }
