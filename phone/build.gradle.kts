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

// The phone always needs installable receivers, even when its own output is unsigned.
abstract class CompanionAssets @javax.inject.Inject constructor(
    private val processes: ExecOperations
) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val packages: ConfigurableFileCollection
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val signatureFile: RegularFileProperty
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val signatureTool: RegularFileProperty
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction fun bundle() {
        val dir = destination.get().asFile.apply { mkdirs() }
        for (flavor in listOf("wear", "tv")) {
            val file = packages.files.single { it.name.startsWith("receiver-$flavor-") }
            val output = dir.resolve("$flavor.apk")
            if (signatureFile.isPresent) {
                processes.exec {
                    commandLine("python3", signatureTool.get().asFile, "restore",
                        signatureFile.get().asFile, flavor, file, output)
                }
            } else {
                file.copyTo(output, overwrite = true)
            }
        }
    }
}

androidComponents.onVariants { variant ->
    val build = variant.name
    val suffix = build.replaceFirstChar { it.uppercase() }
    val reproduce = build == "release" && android.buildTypes.getByName("release").signingConfig == null
    val apkSuffix = if (reproduce) "-unsigned" else ""
    val releaseVersion = android.defaultConfig.versionName
    val bundle = tasks.register<CompanionAssets>("bundleCompanions$suffix") {
        if (reproduce) {
            signatureFile.set(rootProject.layout.projectDirectory.file("signatures/v$releaseVersion.json"))
            signatureTool.set(rootProject.layout.projectDirectory.file("tools/signatures.py"))
        }
        for (flavor in listOf("wear", "tv")) {
            dependsOn(":receiver:assemble${flavor.replaceFirstChar { it.uppercase() }}$suffix")
            packages.from(project(":receiver").layout.buildDirectory.file("outputs/apk/$flavor/$build/receiver-$flavor-$build$apkSuffix.apk"))
        }
    }
    variant.sources.assets?.addGeneratedSourceDirectory(bundle, CompanionAssets::destination)
}
