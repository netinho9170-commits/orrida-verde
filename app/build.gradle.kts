plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "br.com.corridaverde"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.com.corridaverde"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    signingConfigs {
        create("cv") {
            storeFile = file("corridaverde.keystore")
            storePassword = "corridaverde"
            keyAlias = "corridaverde"
            keyPassword = "corridaverde"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("cv") }
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("cv") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.0")
}
