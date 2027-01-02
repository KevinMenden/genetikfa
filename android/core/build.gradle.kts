plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

group = "de.kevinmenden.genetikfa"
version = "1"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    // Gemeinsame Testdaten mit der Swift-Version (Tests/Fixtures im Repo)
    systemProperty("fixtures", rootDir.resolve("../../Tests/Fixtures").absolutePath)
    // Tests lesen Knowledge/ und Tests/Fixtures: bei Änderungen dort neu ausführen
    inputs.dir(rootDir.resolve("../../Knowledge"))
    inputs.dir(rootDir.resolve("../../Tests/Fixtures"))
}
