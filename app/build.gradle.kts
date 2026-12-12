plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "dev.xzyyysh.cheesseyloader"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        applicationId = "dev.xzyyysh.cheesseyloader"
        minSdk = 28
        targetSdk = 37
        versionCode = 5
        versionName = "1.4"
    }

    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("keystore/cheessey.jks")
            storePassword = "womp-womp"
            keyAlias = "cheessey"
            keyPassword = "womp-womp"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = true
            isShrinkResources = true
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("apk")
    }

    packaging {
        jniLibs {
            pickFirsts += "lib/arm64-v8a/libshadowhook.so"
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(project(":chessEngine"))
    implementation(project(":cheessey"))
    implementation(project(":CheesseyGUI"))
    implementation(libs.appcompat)
    implementation(libs.material)
}