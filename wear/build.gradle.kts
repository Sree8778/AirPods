import java.util.Properties

// Release signing: the upload key's details live in keystore.properties at the project root, which is
// never committed (see keystore.properties.example). Without it, release builds are signed with the
// debug key so they can still be installed for testing; Play rejects those, so upload only builds
// made with the real key.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.podbridge.wear"
    compileSdk = 36

    defaultConfig {
        // Must match the phone app so the Wear OS Data Layer pairs them.
        applicationId = "dev.podbridge"
        minSdk = 30
        targetSdk = 35   // Play requires API 35 for Wear OS apps since 31 Aug 2026
        // 1_000_000 + the phone's version code, so the two never collide in the shared Play listing.
        versionCode = 1_000_003
        versionName = "0.1.2"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) create("release") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Tile
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.wear.protolayout:protolayout-material:1.2.1")
    implementation("com.google.guava:guava:33.3.1-android")
    debugImplementation("androidx.wear.tiles:tiles-renderer:1.4.1")   // debug-only tile preview screen

    // Watch-face complication
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")

    // App screen
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.wear.compose:compose-material:1.4.1")
    implementation("androidx.wear.compose:compose-foundation:1.4.1")
    implementation("androidx.core:core-ktx:1.16.0")

    testImplementation("junit:junit:4.13.2")
}
