plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.maker.sankalp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.maker.sankalp"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "0.3.0"
    }

    flavorDimensions += "edition"
    productFlavors {
        // lite: no Accessibility service, no Device admin (Google Play Protect does not block it)
        create("lite") {
            dimension = "edition"
            versionNameSuffix = "-lite"
        }
        // full: adds Guard (Accessibility) + Device admin for uninstall/settings protection
        create("full") {
            dimension = "edition"
            versionNameSuffix = "-full"
        }
    }

    // Fixed debug keystore: every build has the same signature, so new APKs
    // install over the old one (no uninstall needed, data/streak stays).
    val ks = file("debug.keystore")
    if (ks.exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = ks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
