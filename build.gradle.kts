// Built in CI only (.github/workflows/android-app.yml), with Gradle 9.6.0 and JDK 17.
// AGP 9 compiles Kotlin itself (built-in Kotlin), so no Kotlin Android plugin is applied.
// The Compose compiler and serialization plugins are pinned to the Kotlin version
// AGP 9.5.3 ships (2.2.10); KSP to a KSP2 release that supports AGP 9 built-in Kotlin.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
