plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.shipit.r8configanalyzer"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.shipit.r8configanalyzer"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    val defaultRules = getDefaultProguardFile(
        "proguard-android-optimize.txt",
    )

    buildTypes {
        // The capture stage installs the debug APK, so debug is built
        // exactly like release: R8 on, not debuggable, debug-signed.
        debug {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(defaultRules, "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(defaultRules, "proguard-rules.pro")
        }
    }

    flavorDimensions += "state"
    productFlavors {
        create("broken") {
            dimension = "state"
            applicationIdSuffix = ".broken"
            resValue("string", "app_name", "R8 Demo (broken)")
            proguardFile("keep-broken.pro")
        }
        create("fixed") {
            dimension = "state"
            applicationIdSuffix = ".fixed"
            resValue("string", "app_name", "R8 Demo (fixed)")
            proguardFile("keep-fixed.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
}
