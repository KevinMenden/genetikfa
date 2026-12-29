// GenetikFA für Android. Bauen: ./gradlew assembleDebug, Tests: ./gradlew test
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "GenetikFA"
// Plattformunabhängige Logik (ohne Android-SDK testbar), entspricht Packages/GenetikCore
includeBuild("core")
include(":app")
