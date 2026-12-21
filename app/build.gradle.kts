plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version aus dem Release-Tag, z. B. -Plumi.version=v1.2.3 (sonst 1.0 für lokale Builds)
val lumiVersion = (findProperty("lumi.version") as String?)?.removePrefix("v")?.takeIf { it.isNotBlank() }
fun versionCodeOf(v: String): Int {
    val p = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)
    return p[0] * 10_000 + p[1] * 100 + p[2]
}

// Signatur für Releases: aus Umgebungsvariablen (GitHub Actions), sonst der Debug-Schlüssel.
val releaseKeystore = System.getenv("LUMI_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }

android {
    namespace = "com.minimal.launcher"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.minimal.launcher"
        minSdk = 33
        targetSdk = 37
        versionCode = lumiVersion?.let(::versionCodeOf) ?: 1
        versionName = lumiVersion ?: "1.0"
        // Repository, aus dem sich die App selbst aktualisiert
        buildConfigField("String", "UPDATE_REPO", "\"0eiki0/LumiLauncher\"")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("LUMI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LUMI_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "androiddebugkey"
                keyPassword = System.getenv("LUMI_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: System.getenv("LUMI_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // In GitHub Actions mit dem Release-Schlüssel, lokal mit dem Debug-Schlüssel.
            // Wichtig: Updates funktionieren nur, wenn alle Versionen mit demselben Schlüssel signiert sind.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.testLogging { showStandardStreams = true }
            (project.findProperty("lawnchair.backup") as String?)?.let { test.systemProperty("lawnchair.backup", it) }
            (project.findProperty("shots.dir") as String?)?.let {
                test.systemProperty("shots.dir", it)
                test.systemProperty("roborazzi.test.record", "true")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.browser:browser:1.9.0")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
