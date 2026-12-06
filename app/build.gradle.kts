plugins {
    id("com.android.application")
}

android {
    namespace = "com.fyt.darkmode"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fyt.darkmode"
        minSdk = 26
        targetSdk = 29
        versionCode = 4
        versionName = "1.2.1-beta.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
}
