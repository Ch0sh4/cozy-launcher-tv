import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keyProps = Properties().apply {
    val f = rootProject.file("keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "de.cozy.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "de.cozy.launcher"
        minSdk = 23
        //noinspection ExpiredTargetSdkVersion
        targetSdk = 28
        versionCode = 6
        versionName = "1.5"
        ndk { abiFilters += listOf("armeabi-v7a") }
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/" + (keyProps.getProperty("storeFile") ?: "cozy.jks"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // without your own keystore/keystore.properties the debug key is used
            signingConfig = signingConfigs.getByName(if (keyProps.isEmpty) "debug" else "release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint { checkReleaseBuilds = false }
}
