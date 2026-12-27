plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "org.fweardroid.phone"
    buildFeatures { buildConfig = true }
    defaultConfig { applicationId = "org.fweardroid.phone" }
}
dependencies {
    implementation(project(":shared"))
    implementation("com.android.tools.build:apksig:8.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    val replacement = providers.environmentVariable("FWD_SPAKE2_AAR").orNull
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1") {
        if (replacement != null) exclude(group = "com.github.MuntashirAkon.spake2-java", module = "spake2-android")
    }
    if (replacement != null) {
        require(file(replacement).isFile) { "FWD_SPAKE2_AAR must point to an existing AAR" }
        implementation(files(replacement))
    }
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
}

// Signed receivers are generated variant assets, also for lint and instrumentation tasks.
abstract class CompanionAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val packages: ConfigurableFileCollection
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction fun bundle() {
        val dir = destination.get().asFile.apply { mkdirs() }
        for (flavor in listOf("wear", "tv")) {
            val file = packages.files.single { it.name.startsWith("receiver-$flavor-") }
            check(file.isFile) { "Signed $flavor APK missing. For release builds configure FWD_SIGNING as documented." }
            file.copyTo(dir.resolve("$flavor.apk"), overwrite = true)
        }
    }
}

androidComponents.onVariants { variant ->
    val build = variant.name
    val suffix = build.replaceFirstChar { it.uppercase() }
    val bundle = tasks.register<CompanionAssets>("bundleCompanions$suffix") {
        for (flavor in listOf("wear", "tv")) {
            dependsOn(":receiver:assemble${flavor.replaceFirstChar { it.uppercase() }}$suffix")
            packages.from(project(":receiver").layout.buildDirectory.file("outputs/apk/$flavor/$build/receiver-$flavor-$build.apk"))
        }
    }
    variant.sources.assets?.addGeneratedSourceDirectory(bundle, CompanionAssets::destination)
}
