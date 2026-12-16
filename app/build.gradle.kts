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
        versionCode = 1
        versionName = "0.1.0"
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
