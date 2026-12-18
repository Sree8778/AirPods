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
    namespace = "dev.podbridge"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.podbridge"
        minSdk = 33
        targetSdk = 36
        // Phone and watch share one Play listing, so their version codes must never collide:
        // the phone uses 1, 2, 3…; the watch uses 1_000_000 + the same number. Bump both each release.
        versionCode = 3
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

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.browser:browser:1.8.0")
    // Galaxy Watch / Wear OS companion: sync state and receive commands
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    // Play services pulls in Fragment 1.1, which mishandles permission results; use a current one.
    implementation("androidx.fragment:fragment-ktx:1.8.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    // OpenStreetMap map view for the Find My map (no API key needed)
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("androidx.savedstate:savedstate-ktx:1.3.0")

    // Lets us reach the hidden classic-L2CAP BluetoothSocket constructor (AirPods control channel, PSM 0x1001).
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")

    testImplementation("junit:junit:4.13.2")
}
