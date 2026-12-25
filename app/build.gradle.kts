plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.thor.home"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.thor.home"
        minSdk = 30
        targetSdk = 35
        // Sur GitHub, le numéro de compilation augmente à chaque fois : la mise à jour s'installe par-dessus
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "7.7.$build"
    }

    // Clé fixe et personnelle, pour que chaque APK ait la même signature
    signingConfigs {
        getByName("debug") {
            storeFile = file("thorhome.keystore")
            storePassword = "android"
            keyAlias = "thorhome"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signé avec la clé debug pour que l'APK release soit directement installable
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
}
