android {
    namespace = "com.sudantha1.nexus"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sudantha1.nexus"
        minSdk = 24
        targetSdk = 35
        // GitHub Actions run number එකෙන් versionCode auto වැඩි වෙනවා
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0.$versionCode"
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("nexus-release.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}
