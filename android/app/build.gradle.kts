plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.youtubeaudioextractor"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.youtubeaudioextractor"
        minSdk = 29 // Android 10+: saves into Music/ through MediaStore, no storage permission
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        // shortcut: 64-bit ARM phones only (nearly every phone since 2019); add "armeabi-v7a" for older ones
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            // shortcut: signed with this PC's debug key; switch to a real release key before publishing builds
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // The bundled Python and FFmpeg run from the extracted native-library folder.
    packaging { jniLibs.useLegacyPackaging = true }
}

dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    testImplementation("junit:junit:4.13.2")
}
