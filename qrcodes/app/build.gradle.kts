plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.blacklaunch.qrcodes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.blacklaunch.qrcodes"
        minSdk = 26
        targetSdk = 36
        versionCode = 139
        versionName = "1.48.0"

        // Вбудовані моделі ML Kit мають нативні бібліотеки; лишаємо лише ARM — це всі реальні телефони (як у Black Glass).
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Справжній ключ — лише із секретів GitHub (у репозиторії його немає): збірка розпаковує його в тимчасову папку
    // й передає шлях і паролі через змінні середовища. Немає секретів — підписуємо тестовим ключем, як раніше.
    val releaseStore = System.getenv("RELEASE_STORE_FILE")?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        // Той самий тестовий ключ, що й у Black Glass: нові збірки ставляться поверх, а згодом програми
        // зможуть ділитися темою (лише між програмами з нашим ключем).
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
        debug {
            // -Pbeside: пробна збірка окремою програмою «Glyph тест» — стає поруч зі справжнім Glyph, його кодів не чіпає.
            val beside = project.hasProperty("beside")
            if (beside) applicationIdSuffix = ".beside"
            manifestPlaceholders["label"] = if (beside) "Glyph тест" else "@string/app_name"
        }
        release {
            manifestPlaceholders["label"] = "@string/app_name"
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (releaseStore != null) "release" else "debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Знімки екранів (Robolectric малює справжній Compose без телефону): усі теми й мови — щоб перевіряти вигляд
        // до того, як збірка піде на телефон. Лише з -Pscreens (звичайні тести лишаються швидкими).
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            if (!project.hasProperty("screens")) it.exclude("**/screens/**")
            it.maxHeapSize = "3g"
            // Дзеркало Maven для Robolectric (у хмарній пісочниці Maven Central інколи відмовляє).
            (project.findProperty("robolectricRepo") as String?)?.let { repo -> it.systemProperty("robolectric.dependency.repo.url", repo) }
        }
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

    // Камера й розпізнавання — моделі вбудовані в APK, працюють без мережі.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.mlkit)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.text)

    // Малювання QR-коду (і на екрані, і для друку — векторно).
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
