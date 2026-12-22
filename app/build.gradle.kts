plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.pixelchess"
    compileSdk = 35
    defaultConfig { applicationId = "com.pixelchess"; minSdk = 26; targetSdk = 35; versionCode = 7; versionName = "0.7" }
    // fixed test key, so new APKs install over old ones; never use it for a store release
    signingConfigs { getByName("debug") { storeFile = file("test.keystore") } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
}
