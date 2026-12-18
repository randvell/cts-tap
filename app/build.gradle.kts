plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.randvell.ctstap"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.randvell.ctstap"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    // Release signing comes from the environment (GitHub Actions secrets).
    // Without it, a release build is left unsigned; debug builds use the debug key.
    val keystorePath = System.getenv("CTS_KEYSTORE_FILE")
    signingConfigs {
        if (!keystorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("CTS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CTS_KEY_ALIAS")
                keyPassword = System.getenv("CTS_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    dependenciesInfo {
        // No Google-encrypted dependency blob in the APK; keeps builds inspectable.
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // Calls the hidden voice-interaction API that opens Circle to Search (Apache-2.0).
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
}
