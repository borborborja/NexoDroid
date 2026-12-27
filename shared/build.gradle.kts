plugins {
    id("com.android.library")
    kotlin("android")
    kotlin("plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}
android { namespace = "org.fweardroid.shared" }
dependencies {
    api(project(":core"))
    api(platform("androidx.compose:compose-bom:2025.12.01"))
    api("androidx.compose.material3:material3")
    api("androidx.compose.material:material-icons-extended:1.7.8")
    api("androidx.compose.ui:ui-tooling-preview")
    api("androidx.activity:activity-compose:1.12.4")
    api("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    api("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    api("io.coil-kt:coil-compose:2.7.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

abstract class LicenseAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val documents: ConfigurableFileCollection
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction fun collectNotices() {
        val dir = destination.get().asFile.resolve("licenses")
        dir.deleteRecursively()
        dir.mkdirs()
        documents.forEach { it.copyTo(dir.resolve(it.name)) }
    }
}

androidComponents.onVariants { variant ->
    val suffix = variant.name.replaceFirstChar { it.uppercase() }
    val task = tasks.register<LicenseAssets>("licenses$suffix") {
        documents.from(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"),
            rootProject.fileTree("LICENSES") { include("*.txt") })
    }
    variant.sources.assets?.addGeneratedSourceDirectory(task, LicenseAssets::destination)
}
