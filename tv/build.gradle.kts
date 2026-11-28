plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Số bản dựng do GitHub Actions truyền vào (-PbuildNo=<số lần chạy>), build ở máy thì là 0.
val buildNo = (project.findProperty("buildNo") as String?)?.toIntOrNull() ?: 0

android {
    namespace = "com.dichgame.tv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.dichgame.tv"
        minSdk = 26
        targetSdk = 34
        versionCode = 3 + buildNo
        versionName = "1.2"
        buildConfigField("int", "BUILD_NO", "$buildNo")
    }
    // Cùng cách ký với app điện thoại, xem app/build.gradle.kts.
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file(System.getenv("KEYSTORE_FILE") ?: "$rootDir/keystore/dichgame.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "dichgame123"
            keyAlias = System.getenv("KEY_ALIAS") ?: "dichgame"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "dichgame123"
        }
    }
    buildTypes {
        release {
            val releaseKs = file(System.getenv("KEYSTORE_FILE") ?: "$rootDir/keystore/dichgame.jks")
            if (releaseKs.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
        }
        debug {
            val releaseKs = file(System.getenv("KEYSTORE_FILE") ?: "$rootDir/keystore/dichgame.jks")
            signingConfig = when {
                file("${rootDir}/debug.keystore").exists() -> signingConfigs.getByName("debugConfig")
                releaseKs.exists() -> signingConfigs.getByName("release")
                else -> signingConfigs.getByName("debug")
            }
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    // Phần cập nhật trong app dùng chung với app điện thoại (update-common/)
    sourceSets.getByName("main").java.srcDir("$rootDir/update-common/src")
}
