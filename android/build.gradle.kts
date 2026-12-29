plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.roborazzi) apply false
}

// Kernmodul mittesten: ./gradlew test läuft auch die Tests in core
tasks.register("test") {
    dependsOn(gradle.includedBuild("core").task(":test"))
    dependsOn(":app:testDebugUnitTest")
}
