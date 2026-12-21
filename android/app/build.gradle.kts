plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.felria.assistant"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.felria.assistant"
        minSdk = 31
        targetSdk = 34
        versionCode = 17
        versionName = "0.14.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75")
}

