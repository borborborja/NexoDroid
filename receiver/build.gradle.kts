plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "org.fweardroid.receiver"
    flavorDimensions += "screen"
    productFlavors {
        create("wear") {
            dimension = "screen"
            applicationId = "org.fweardroid.wear"
            minSdk = 28
        }
        create("tv") {
            dimension = "screen"
            applicationId = "org.fweardroid.tv"
        }
    }
}
dependencies {
    implementation(project(":shared"))
    implementation("com.google.zxing:core:3.5.3")
    "wearImplementation"("androidx.wear.compose:compose-foundation:1.5.6")
    "wearImplementation"("androidx.wear.compose:compose-material3:1.5.6")
}
