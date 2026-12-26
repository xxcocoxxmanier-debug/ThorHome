plugins { id("com.android.application") version "8.7.3" }

android {
    namespace = "probe"
    compileSdk = 35
    defaultConfig { minSdk = 30; targetSdk = 35; versionCode = 1; versionName = "1" }
    flavorDimensions += "emu"
    productFlavors {
        create("azahar") { applicationId = "org.azahar_emu.azahar" }
        create("ppsspp") { applicationId = "org.ppsspp.ppsspp" }
        create("n64") { applicationId = "org.mupen64plusae.v3.fzurita" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
