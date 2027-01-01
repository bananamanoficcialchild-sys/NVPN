plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val nvpnVersionName: String = (project.findProperty("nvpnVersionName") as String?)
    ?.trim()?.takeIf { it.isNotEmpty() } ?: "2.2.0"
val nvpnVersionCode: Int = (project.findProperty("nvpnVersionCode") as String?)
    ?.trim()?.toIntOrNull() ?: run {
    val parts = nvpnVersionName.removePrefix("v").split(".")
    val maj = parts.getOrNull(0)?.toIntOrNull() ?: 1
    val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val pat = parts.getOrNull(2)?.toIntOrNull() ?: 0
    maj * 10000 + min * 100 + pat
}
val nvpnDevBuild: Boolean = ((project.findProperty("nvpnDeveloperBuild") as String?)
    ?.trim()?.equals("true", ignoreCase = true) == true)

android {
    namespace = "io.github.bananamanoficcialchild.nvpn"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.bananamanoficcialchild.nvpn"
        minSdk = 26
        targetSdk = 35
        versionCode = nvpnVersionCode
        versionName = nvpnVersionName

        buildConfigField("boolean", "DEVELOPER_BUILD", nvpnDevBuild.toString())
        buildConfigField("String", "GITHUB_REPO", "\"bananamanoficcialchild-sys/NVPN\"")
        buildConfigField("String", "UPDATE_MANIFEST_NAME", "\"nvpn.json\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("NVPN_KEYSTORE_PATH")
                ?: (project.findProperty("nvpnKeystorePath") as String?)
            val ksPass = System.getenv("NVPN_KEYSTORE_PASSWORD")
                ?: (project.findProperty("nvpnKeystorePassword") as String?)
            val keyAliasVal = System.getenv("NVPN_KEY_ALIAS")
                ?: (project.findProperty("nvpnKeyAlias") as String?)
            val keyPassVal = System.getenv("NVPN_KEY_PASSWORD")
                ?: (project.findProperty("nvpnKeyPassword") as String?)
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = keyAliasVal
                keyPassword = keyPassVal
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false // Zero .idsig files!
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val relSigning = signingConfigs.getByName("release")
            if (relSigning.storeFile != null) {
                signingConfig = relSigning
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Required on Android 10-16 so libsingbox.so is extracted to nativeLibraryDir with +x permission
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = false
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            val hostLibDir = System.getProperty("nvpn.hostLibDir")
                ?: System.getenv("NVPN_HOST_LIB_DIR")
            if (!hostLibDir.isNullOrBlank()) {
                it.systemProperty("nvpn.hostLibDir", hostLibDir)
                it.systemProperty("java.library.path", hostLibDir)
            }
            val singboxBin = System.getProperty("nvpn.singbox.bin")
                ?: System.getProperty("nvpn.singboxBin")
                ?: System.getenv("NVPN_SINGBOX_BIN")
            if (!singboxBin.isNullOrBlank()) {
                it.systemProperty("nvpn.singbox.bin", singboxBin)
                it.systemProperty("nvpn.singboxBin", singboxBin)
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
