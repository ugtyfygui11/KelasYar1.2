plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.kelasyar.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kelasyar.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"
        // only the two app languages are packaged -> smaller APK
        resourceConfigurations += listOf("en", "fa")
    }

    buildTypes {
        release {
            // smaller, faster APK. Signed with the debug key so it installs without a keystore.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
