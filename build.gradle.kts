import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import java.util.Properties

plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    kotlin("android") version "2.2.21" apply false
    kotlin("jvm") version "2.2.21" apply false
    kotlin("plugin.serialization") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
}

val signFile = file(providers.environmentVariable("FWD_SIGNING")
    .getOrElse(System.getProperty("user.home") + "/.config/f-weardroid/signing.properties"))

subprojects {
    fun CommonExtension<*, *, *, *, *, *>.setupAndroid() {
        compileSdk = 36
        defaultConfig {
            minSdk = 26
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        buildFeatures { compose = true }
        packaging.resources.excludes += setOf(
            "META-INF/DEPENDENCIES", "META-INF/versions/*/OSGI-INF/MANIFEST.MF",
            "META-INF/LICENSE.md", "META-INF/LICENSE-notice.md"
        )
    }
    plugins.withId("com.android.library") {
        extensions.configure<com.android.build.api.dsl.LibraryExtension> { setupAndroid() }
    }
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            setupAndroid()
            bundle.language.enableSplit = false
            // Avoid opaque Play dependency metadata in the APK signing block.
            dependenciesInfo {
                includeInApk = false
                includeInBundle = false
            }
            defaultConfig {
                targetSdk = 36
                versionCode = 7
                versionName = "0.1.5"
            }
            if (signFile.isFile) {
                val secrets = Properties().apply { signFile.inputStream().use(::load) }
                signingConfigs.create("distribution") {
                    storeFile = signFile.parentFile.resolve(secrets.getProperty("storeFile"))
                    storePassword = secrets.getProperty("storePassword")
                    keyAlias = secrets.getProperty("keyAlias")
                    keyPassword = secrets.getProperty("keyPassword")
                }
            }
            buildTypes {
                getByName("release") {
                    // The release commit carries the public APK signatures. Embedding
                    // that commit's own hash would make a reproducible build circular.
                    vcsInfo.include = false
                    signingConfig = signingConfigs.findByName("distribution")
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("proguard-rules.pro"))
                }
            }
        }
    }
    plugins.withId("org.jetbrains.kotlin.android") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension> {
            compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
        }
    }
}
