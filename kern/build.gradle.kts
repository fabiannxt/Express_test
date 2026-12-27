import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Reine Rechen- und Lernlogik, ohne Android. Dadurch schnell und überall testbar.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.serialization.json)
    testImplementation(libs.junit)
}

// Die Tests prüfen auch die echten Inhalte und Audiodateien der App.
val appInhalte = rootProject.layout.projectDirectory.dir("app/src/main/assets")

tasks.test {
    inputs.dir(appInhalte)
    systemProperty("assets", appInhalte.asFile.path)
}
