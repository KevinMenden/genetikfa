// Eigenständiger Build, damit die Kernlogik ohne Android-SDK gebaut und getestet werden kann:
//   cd android/core && ../gradlew test
pluginManagement {
    repositories {
        maven("https://repo1.maven.org/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        maven("https://repo1.maven.org/maven2")
        mavenCentral()
    }
    versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}
rootProject.name = "core"
