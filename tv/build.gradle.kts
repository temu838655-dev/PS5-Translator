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
    // Release chỉ được ký bằng keystore được cấp qua GitHub Actions Secrets.
    // Không có mật khẩu/alias/keystore mặc định trong source công khai.
    val releaseKeystorePath = System.getenv("KEYSTORE_FILE").orEmpty()
    val releaseKeystore = releaseKeystorePath.takeIf { it.isNotBlank() }?.let { file(it) }
    val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD").orEmpty()
    val releaseKeyAlias = System.getenv("KEY_ALIAS").orEmpty()
    val releaseKeyPassword = System.getenv("KEY_PASSWORD").orEmpty()
    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (releaseKeystore != null) storeFile = releaseKeystore
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }
    buildTypes {
        release {
            if (releaseKeystore?.isFile == true &&
                releaseStorePassword.isNotBlank() &&
                releaseKeyAlias.isNotBlank() &&
                releaseKeyPassword.isNotBlank()
            ) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
        }
        debug {
            if (file("${rootDir}/debug.keystore").exists()) {
                signingConfig = signingConfigs.getByName("debugConfig")
            }
        }
    }
    tasks.matching { it.name.startsWith("package") && it.name.contains("Release") }.configureEach {
        doFirst {
            check(
                releaseKeystore?.isFile == true &&
                    releaseStorePassword.isNotBlank() &&
                    releaseKeyAlias.isNotBlank() &&
                    releaseKeyPassword.isNotBlank()
            ) { "Release signing is disabled: configure KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD via protected CI secrets." }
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
