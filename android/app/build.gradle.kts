import java.util.Properties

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
        versionCode = 20300 // 2.3.0; must grow with every release
        versionName = "2.3.0" // same as the desktop app (app.py __version__)
        // shortcut: 64-bit ARM phones only (nearly every phone since 2019); add "armeabi-v7a" for older ones
        ndk { abiFilters += "arm64-v8a" }
    }

    // The release key lives outside the repo: a properties file (storeFile, storePassword, keyAlias,
    // keyPassword) named by the Gradle property extractor.signing, set in ~/.gradle/gradle.properties.
    val releaseKey = providers.gradleProperty("extractor.signing").orNull?.let { path ->
        Properties().apply { File(path).reader(Charsets.UTF_8).use(::load) }
    }
    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = File(releaseKey.getProperty("storeFile"))
                storePassword = releaseKey.getProperty("storePassword")
                keyAlias = releaseKey.getProperty("keyAlias")
                keyPassword = releaseKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Without the key (anyone else's checkout) it still builds, signed with that PC's debug key.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
