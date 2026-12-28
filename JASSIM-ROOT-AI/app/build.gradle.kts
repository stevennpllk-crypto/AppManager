plugins {
    id("com.android.application")
}
android {
    namespace = "com.jassim.rootai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jassim.rootai"
        minSdk = 26
        targetSdk = 28
        versionCode = 1
        versionName = "1.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}
