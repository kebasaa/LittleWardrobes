import java.time.LocalDate

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing comes from the CI (repository secrets, see the workflow). Without
// it the release build is left unsigned and only the debug APK is installable.
val keystore: String? = System.getenv("SIGNING_KEYSTORE_FILE")?.ifEmpty { null }

// The date in the About screen: the release's (from the CI, an ISO time), else today.
val releaseDate: String = System.getenv("RELEASE_DATE")?.take(10)?.ifEmpty { null } ?: LocalDate.now().toString()

android {
    namespace = "io.github.kebasaa.littlewardrobes"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.kebasaa.littlewardrobes"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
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

    buildFeatures {
        compose = true
        buildConfig = true   // the version and release date for About
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true   // Robolectric
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
}
