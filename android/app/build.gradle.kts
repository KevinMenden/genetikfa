import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

// Signatur für Release-Builds: aus Umgebungsvariablen (CI) oder android/keystore.properties (lokal).
// Der Schlüssel darf sich NIE ändern, sonst lassen sich Updates nicht installieren und die Daten gehen verloren.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? = System.getenv(env) ?: keystoreProps.getProperty(prop)

android {
    namespace = "de.kevinmenden.genetikfa"
    // Compose 1.13 verlangt Android 37.1 (Minor-API-Level)
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // NIE ändern: neue applicationId = neue App = leere Daten (wie die Bundle-ID unter iOS)
        applicationId = "de.kevinmenden.genetikfa"
        minSdk = 29
        targetSdk = 36
        // Versionscode = CI-Laufnummer, lokal 1
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "0.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val store = signingValue("ANDROID_KEYSTORE_PATH", "storeFile")
            if (store != null) {
                storeFile = file(store)
                storePassword = signingValue("ANDROID_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("ANDROID_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("ANDROID_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Läuft neben der echten App, ohne deren Daten anzufassen
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            val release = signingConfigs.getByName("release")
            if (release.storeFile != null) signingConfig = release
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    sourceSets {
        // Room-Schemata für Migrationstests: Robolectric liest die Assets der Debug-Variante
        // (Test-Assets werden für Unit-Tests nicht zusammengeführt). Nur in Debug-Builds, nie im Release.
        getByName("debug").assets.srcDir(file("schemas"))
        // Eingebautes Wissen (Knowledge/ im Repo), sobald vorhanden
        getByName("main").assets.srcDir(rootProject.file("../Knowledge"))
        // Reader-Skript und -Stil, gemeinsam mit iOS (Shared/reader.js, Shared/reader.css)
        getByName("main").assets.srcDir(rootProject.file("../Shared"))
    }
}

tasks.withType<Test>().configureEach {
    // Gemeinsame Testdaten mit der iOS-Version
    systemProperty("fixtures", rootProject.file("../Tests/Fixtures").absolutePath)
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation("de.kevinmenden.genetikfa:core")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.material3.navigation.suite)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.room.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
