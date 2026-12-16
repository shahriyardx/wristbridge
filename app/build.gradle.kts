import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.wristbridge"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.wristbridge"
        minSdk = 33
        targetSdk = 36
        versionCode = 101
        versionName = "1.0.1"
    }

    // Release signing reads ~/.wristbridge/keystore.properties (never committed). Without it, release builds are unsigned.
    val keystoreFile = file("${System.getProperty("user.home")}/.wristbridge/keystore.properties")
    if (keystoreFile.exists()) {
        val props = Properties().apply { keystoreFile.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = file(props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    // `-Pwb.testRelease` signs the shrunk release build with the debug key, to test it over an installed debug build.
    if (project.hasProperty("wb.testRelease")) buildTypes.getByName("release").signingConfig = signingConfigs.getByName("debug")

    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }

    buildFeatures { compose = true }

    sourceSets["test"].resources.srcDir("../protocol/fixtures")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.material3)
    implementation(libs.concurrent.futures)
    implementation(libs.wear.input)
    implementation(libs.datastore.preferences)
    implementation(libs.health.services)
    implementation("androidx.concurrent:concurrent-futures-ktx:1.3.0")

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    testImplementation(libs.kotlinx.coroutines.test)
}
