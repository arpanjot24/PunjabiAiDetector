plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.punjabiai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.punjabiai"
        minSdk = 24
        targetSdk = 35
        // CI passes these from the git tag; local builds default to 1 / "1.0".
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "1.0"
    }
    flavorDimensions += "edition"
    productFlavors {
        create("lite") {
            dimension = "edition"
            manifestPlaceholders["appLabel"] = "ਪੰਜਾਬੀ AI ਜਾਂਚ"
        }
        // Separate app (own package) with an on-device LLM; versioned on its own "pro-v" release channel.
        create("pro") {
            dimension = "edition"
            applicationIdSuffix = ".pro"
            minSdk = 26  // native libs are built against Android 8.0 (API 26)
            versionCode = (findProperty("proVersionCode") as String?)?.toInt() ?: 1
            versionName = (findProperty("proVersionName") as String?) ?: "1.0"
            manifestPlaceholders["appLabel"] = "ਪੰਜਾਬੀ AI ਜਾਂਚ Pro"
            ndk { abiFilters += "arm64-v8a" }  // native LLM libs are built for 64-bit ARM only
        }
    }
    // Key details come from Gradle properties: -P flags, ~/.gradle/gradle.properties, or ORG_GRADLE_PROJECT_* env vars in CI.
    val storePath = findProperty("RELEASE_STORE_FILE") as String?
    signingConfigs {
        if (storePath != null) create("release") {
            storeFile = file(storePath)
            storePassword = findProperty("RELEASE_STORE_PASSWORD") as String
            keyAlias = findProperty("RELEASE_KEY_ALIAS") as String
            keyPassword = findProperty("RELEASE_KEY_PASSWORD") as String
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
