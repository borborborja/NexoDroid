plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    `java-library`
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    api("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation(kotlin("test-junit"))
    testImplementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

tasks.register<JavaExec>("seed") {
    description = "Generate the starter catalog from a signed F-Droid v2 index"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("org.fweardroid.core.SeedKt")
    args(rootProject.file(providers.gradleProperty("catalogInput").getOrElse(".local/catalog")).absolutePath,
        rootProject.file(providers.gradleProperty("seedOutput").getOrElse("shared/src/main/assets/official.jsonl")).absolutePath)
}

tasks.register<JavaExec>("checkDiff") {
    description = "Check idempotence of an official v2 diff against its signed full index"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("org.fweardroid.core.CheckDiffKt")
    maxHeapSize = "256m"
    args(rootProject.file(".local/catalog").absolutePath)
}

tasks.register<JavaExec>("checkAlternatives") {
    description = "Manually download and verify all optional repository indexes using the production client"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("org.fweardroid.core.CheckAlternativesKt")
    maxHeapSize = "256m"
}
