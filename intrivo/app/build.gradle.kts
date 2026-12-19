plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.blacklaunch.intrivo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.blacklaunch.intrivo"
        minSdk = 26
        targetSdk = 36
        versionCode = 32
        versionName = "0.9.8.3-alpha"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Моделі ML Kit (текст і штрихкоди) вбудовані в програму — лише для телефонів, на яких вона живе.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Справжній ключ — лише із секретів GitHub (у репозиторії його немає), той самий, що в EdgeGlyph: збірка розпаковує
    // його в тимчасову папку й передає шлях і паролі через змінні середовища. Немає секретів — тестовий ключ.
    val releaseStore = System.getenv("RELEASE_STORE_FILE")?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (releaseStore != null) "release" else "debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Крок 0 (дампи ML Kit на телефоні): фото — з папки поза репозиторієм (`-PocrPhotos=<папка>`), у репозиторій не йдуть.
    providers.gradleProperty("ocrPhotos").orNull?.let { sourceSets["androidTest"].assets.srcDir(it) }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Розбір дампів ML Kit на ПК (`-PocrDumps=<папка>`, OcrReplay): дампи поза репозиторієм.
        unitTests.all { t -> providers.gradleProperty("ocrDumps").orNull?.let { t.systemProperty("ocrDumps", it) } }
    }
}

// Схема бази в репозиторії — кожна зміна матиме явну міграцію.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Фото преадвайсу: камера й розпізнавання тексту та штрихкодів на телефоні (без мережі).
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.mlkit)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.text)
    // Коди для термінала (QR) — малюємо самі, без мережі.
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
