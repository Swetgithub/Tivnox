plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.tivnox.control"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.tivnox.control"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val store = System.getenv("TIVNOX_RELEASE_STORE")
            if (!store.isNullOrBlank()) {
                signingConfig = signingConfigs.create("release").apply {
                    storeFile = file(store)
                    storePassword = System.getenv("TIVNOX_RELEASE_STORE_PASSWORD")
                    keyAlias = System.getenv("TIVNOX_RELEASE_KEY_ALIAS")
                    keyPassword = System.getenv("TIVNOX_RELEASE_KEY_PASSWORD")
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":engine"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
}
