import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jlleitschuh.gradle.ktlint")
}

android {
    namespace = "com.hunar.agent"
    compileSdk = 37
    compileSdkMinor = 0
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.hunar.agent"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        // The local keystore is not committed, so CI and a fresh clone fall back to the
        // default debug keystore. Both are debug builds; neither is a release key.
        getByName("debug") {
            val local = rootProject.file("keystore/debug.keystore")
            if (local.exists()) {
                storeFile = local
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // The engine. The BOM pins every llama-bro module to one version; the runtime build of
    // llama.cpp is recorded in the README and in ModelSpec.
    implementation(platform("io.github.whyisitworking:llamabro-bom:2.4.0-alpha"))
    implementation("io.github.whyisitworking:llamabro")
    // Optional native backends, so DevicePolicy.Prefer(Gpu) / Prefer(Npu) can actually be honoured.
    implementation("io.github.whyisitworking:llamabro-opencl")
    implementation("io.github.whyisitworking:llamabro-hexagon")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.yaml:snakeyaml:2.2")
}
