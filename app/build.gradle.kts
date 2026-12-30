import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Release signing comes from the CI (repository secrets, see the workflow). Without
// it the release build is left unsigned and only the debug APK is installable.
val keystore: String? = System.getenv("SIGNING_KEYSTORE_FILE")?.ifEmpty { null }

// The date in the About screen: the day of the built commit, in UTC. The CI and F-Droid's build server both set
// SOURCE_DATE_EPOCH to the commit time, so that F-Droid's build is the same as the released APK
// (docs/f-droid.md). Without it (a local IDE sync), today.
val releaseDate: String = System.getenv("SOURCE_DATE_EPOCH")?.trim()?.toLongOrNull()
    ?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
    ?: LocalDate.now().toString()

android {
    namespace = "io.github.kebasaa.littlewardrobes"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.kebasaa.littlewardrobes"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.9.1"
        buildConfigField("String", "RELEASE_DATE", "\"$releaseDate\"")
    }

    signingConfigs {
        // Debug builds use the committed debug.keystore (Android's public debug
        // values, not a secret) rather than a fresh key per CI run, so each new
        // debug APK installs over the last one.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // Installs next to the release build (its own package).
            applicationIdSuffix = ".debug"
        }
    }

    // No encrypted list of the dependencies in the APK's signature block: F-Droid's scanner refuses it
    // (docs/f-droid.md). The App Bundle keeps it for Google Play.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    buildFeatures {
        compose = true
        buildConfig = true   // the version and release date for About
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Robolectric. Its SDK is set in src/test/resources/robolectric.properties.
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

// Room writes the schema of every database version to app/schemas/<database class>/<version>.json
// (work_plan.md Part D: committed, never edited). Builds run only in CI, which offers the
// folder as the "room-schemas" artifact so a new schema version can be committed.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Robolectric on Java 17+ needs these (robolectric.org, "Getting Started").
tasks.withType<Test>().configureEach {
    // Gradle gives the test process 512 MB, too little for the Compose tests under Robolectric. What they leave
    // in memory adds up from class to class, so a new process takes over now and then.
    maxHeapSize = "2g"
    forkEvery = 40
    // The message of a failed test in the log of the CI, not only its line.
    testLogging.exceptionFormat = TestExceptionFormat.FULL
    jvmArgs(
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED",
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.net=ALL-UNNAMED",
        "--add-opens=java.base/java.security=ALL-UNNAMED",
        "--add-opens=java.base/java.text=ALL-UNNAMED",
        "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
        "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
        "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
    )
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    // Photos and video stills from local files, without the singleton and the network modules.
    implementation(libs.coil.compose.core)
    implementation(libs.coil.video)

    // Growth charts. Vico declares AppCompat but uses nothing of it, and neither does the app.
    implementation(libs.vico.compose) {
        exclude(group = "androidx.appcompat", module = "appcompat")
    }

    // Plays videos, with the app's own buttons.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui.compose)

    // Pairing (household sync): the camera picture for scanning the QR code, and making and reading QR codes.
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // For the Room databases that only tests use: KSP does not apply ksp(...) to test sources.
    kspTest(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    // Compose UI tests run under Robolectric against MainActivity (declared in the main
    // manifest, so they work for the debug and the release unit tests alike).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.espresso.core)
}
