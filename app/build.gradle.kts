plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ssxde.resumewatch"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ssxde.resumewatch"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-beta"
    }

    // Permanent release key comes from GitHub Secrets (KEYSTORE_B64 + KEYSTORE_PASS).
    // Without it, the build falls back to a throwaway debug key.
    val ksPath: String? = System.getenv("SK_KEYSTORE")
    signingConfigs {
        create("release") {
            if (ksPath != null) {
                storeFile = file(ksPath)
                storePassword = System.getenv("SK_KEYSTORE_PASS")
                keyAlias = "scamkiller"
                keyPassword = System.getenv("SK_KEYSTORE_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ksPath != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies { }
