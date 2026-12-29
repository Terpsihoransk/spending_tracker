import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.gms.google.services)
}

val configFile = rootProject.file("config.properties")
val configProperties = Properties()
if (configFile.exists()) {
    configProperties.load(configFile.inputStream())
}
val baseUrlOverride = (project.findProperty("baseUrl") as? String)?.takeIf { it.isNotBlank() }

android {
    namespace = "spending.tracker.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "spending.tracker.android"
        minSdk = 26
        targetSdk = 37
        versionCode = (project.findProperty("APP_VERSION_CODE") as? String)?.toInt() ?: 1
        versionName = project.findProperty("APP_VERSION_NAME") as? String ?: "0.0.1"

        // Конфигурация из config.properties
        buildConfigField("String", "BASE_URL", "\"${baseUrlOverride ?: configProperties.getProperty("BASE_URL", "http://10.0.2.2:8081/api/v1/")}\"")
        buildConfigField("Long", "HTTP_TIMEOUT_MS", configProperties.getProperty("HTTP_TIMEOUT_MS", "30000") + "L")
        buildConfigField("Boolean", "HTTP_LOGGING_ENABLED", configProperties.getProperty("HTTP_LOGGING_ENABLED", "false"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    // WorkManager (фоновая доставка очереди после остановки приложения)
    implementation(libs.androidx.work.runtime.ktx)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Koin
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    // Ktor
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.client.logging)

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Unit tests (JVM)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

}

// Robolectric нужен доступ к AndroidManifest → включаем includeAndroidResources.
android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}
