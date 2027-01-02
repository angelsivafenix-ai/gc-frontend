// ============================================================================
// GC Frontend — Fase 3 Slice 1
// Estratégia: namespace = org.dolphinemu.dolphinemu (código JNI do Dolphin
// compila sem mudanças), applicationId = app.gcfrontend (identidade própria).
// O core nativo NÃO é recompilado: os .so prontos (extraídos do APK do
// Dolphin) vivem em src/main/jniLibs/arm64-v8a/.
// ============================================================================

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

@Suppress("UnstableApiUsage")
android {
    namespace = "org.dolphinemu.dolphinemu"
    compileSdk = 37

    buildFeatures {
        compose = true
        viewBinding = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
    }

    defaultConfig {
        applicationId = "app.gcfrontend"
        minSdk = 24
        targetSdk = 37
        versionCode = 12
        versionName = "1.0a.1-alpha"

        // Campos que o código do Dolphin lê (About/screen de configs)
        buildConfigField("String", "GIT_HASH", "\"local\"")
        buildConfigField("String", "BRANCH", "\"phase3\"")

        // Label do app (referenciado no manifest)
        resValue("string", "app_name_suffixed", "GC Frontend")

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        debug {
            isJniDebuggable = true
        }
    }

    packaging {
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    // === Camada do Dolphin (portada — mesmas deps do projeto original) ===
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.slidingpanelayout)
    implementation(libs.material)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.profileinstaller)

    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.androidx.leanback)
    implementation(libs.androidx.tvprovider)
    implementation(libs.androidx.swiperefreshlayout)

    implementation(libs.coil)
    implementation(libs.coil.compose)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.filepicker)

    // === Jetpack Compose (UI original + a que o Dolphin já usa) ===
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.runtime.livedata)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.accompanist)
}