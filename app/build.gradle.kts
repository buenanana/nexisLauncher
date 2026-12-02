plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nexis.launcher"
    compileSdk = 35

    signingConfigs {
        create("nexis") {
            storeFile = file("nexis-release.jks")
            storePassword = System.getenv("NEXIS_SIGNING_PASSWORD")
            keyAlias = "nexis"
            keyPassword = System.getenv("NEXIS_SIGNING_PASSWORD")
        }
    }

    defaultConfig {
        applicationId = "com.nexis.launcher"
        minSdk = 29
        targetSdk = 35
        versionCode = 181
        versionName = "3.5.35"
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("nexis")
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
