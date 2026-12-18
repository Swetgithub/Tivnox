plugins {
    id("com.android.application")
    kotlin("android")
}

fun secret(name: String): String? {
    val property = project.findProperty(name) as String?
    if (!property.isNullOrBlank()) {
        return property
    }
    return System.getenv(name)?.takeIf { it.isNotBlank() }
}

val serverUrl = (project.findProperty("TIVNOX_SERVER_URL") as String?)
    ?: System.getenv("TIVNOX_SERVER_URL")
    ?: "https://localhost"

android {
    namespace = "com.tivnox.control"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.tivnox.control"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
    }
    buildFeatures {
        buildConfig = true
    }
    flavorDimensions += "environment"
    productFlavors {
        create("staging") {
            dimension = "environment"
            buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        }
        create("production") {
            dimension = "environment"
            buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        }
    }
    signingConfigs {
        val store = secret("TIVNOX_RELEASE_STORE")
        if (!store.isNullOrBlank()) {
            create("release") {
                storeFile = file(store)
                storePassword = secret("TIVNOX_RELEASE_STORE_PASSWORD")
                keyAlias = secret("TIVNOX_RELEASE_KEY_ALIAS")
                keyPassword = secret("TIVNOX_RELEASE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    applicationVariants.configureEach {
        val flavor = flavorName
        val version = versionName
        val debug = buildType.name == "debug"
        outputs.configureEach {
            val apk = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            apk.outputFileName = if (debug) {
                "tivnox-display-$flavor-debug-$version.apk"
            } else {
                "tivnox-display-$flavor-$version.apk"
            }
        }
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
