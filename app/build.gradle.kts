plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.aboutlibraries)
}

// Stable signing for CI builds: the keystore and its passwords come from
// GitHub secrets via environment variables, never from the repository.
// Without them, debug builds keep the default ephemeral debug key.
val graceMaikiKeystorePath = System.getenv("GRACE_MAIKI_KEYSTORE_PATH")
val graceMaikiKeystore = graceMaikiKeystorePath?.let { file(it) }?.takeIf { it.isFile }

android {
    namespace = "com.galaxyrio.gracelauncher"
    compileSdk = 37
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.maikikiriki.gracemaiki"
        minSdk = 28
        targetSdk = 37
        // Vista Launcher phase 1: versionName stays "1.0.0" in every APK
        // until Maik says it is optimal; only then do visible versions start
        // rising. versionCode is internal and must keep rising so Android
        // accepts installing each new APK over the previous one.
        versionCode = 21
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("graceMaiki") {
            storeFile = graceMaikiKeystore
            storePassword = System.getenv("GRACE_MAIKI_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("GRACE_MAIKI_KEY_ALIAS")
            keyPassword = System.getenv("GRACE_MAIKI_KEY_PASSWORD")
            storeType = "PKCS12"
        }
    }

    buildTypes {
        debug {
            if (graceMaikiKeystore != null) {
                signingConfig = signingConfigs.getByName("graceMaiki")
            }
        }
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        // VistaShizukuService AIDL (optional Shizuku app actions).
        aidl = true
    }
    androidResources {
        // Map bundled fonts directly; variable weights share the same native
        // font buffer instead of inflating separate copies on the UI thread.
        noCompress += "ttf"
    }
    dependenciesInfo {
        // Disables dependency metadata when building APKs.
        includeInApk = false
        // Disables dependency metadata when building Android App Bundles.
        includeInBundle = false
    }
    lint {
        // Community translations can be incomplete; Android falls back to English.
        // Keep reporting missing strings without blocking release builds.
        warning += "MissingTranslation"
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.window.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.room.runtime)
    implementation(libs.material.kolor)
    implementation(libs.aboutlibraries.core)
    // Optional Shizuku app actions (off by default; MIT API).
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    // Encrypted storage for the user's own voice-AI API key (Keystore).
    implementation(libs.androidx.security.crypto)
    // On-device feed translation to Spanish (ML Kit; models download on demand).
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

aboutLibraries {
    offlineMode = true
    collect {
        includeTestVariants = false
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        excludeFields.add("License.content")
    }
}
