import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signeringsuppgifter för Google Play läses från keystore.properties (lokalt)
// eller från miljövariabler (GitHub Actions). Saknas de byggs bara debug-versionen.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "app.nissen"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.nissen"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.1"
        // Google-nyckeln för gatubilden (Street View). Från miljövariabeln MAPS_API_KEY i GitHub Actions eller
        // mapsApiKey i keystore.properties lokalt. Saknas den byggs appen utan gatubild.
        val mapsKey = signingValue("mapsApiKey", "MAPS_API_KEY") ?: ""
        buildConfigField("String", "MAPS_API_KEY", "\"$mapsKey\"")
        manifestPlaceholders["mapsApiKey"] = mapsKey
    }

    signingConfigs {
        create("release") {
            val storePath = signingValue("storeFile", "KEYSTORE_FILE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = signingValue("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingValue("storeFile", "KEYSTORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Årsprenumerationen (Google Play kräver version 8 eller senare)
    implementation("com.android.billingclient:billing:8.0.0")
    // Gatubilden (Street View) från Google
    implementation("com.google.android.gms:play-services-maps:19.2.0")
    // Flygbilden: Googles karta som Compose-vy (sköter kartans livscykel)
    implementation("com.google.maps.android:maps-compose:6.12.2")
    // Kartan (MapLibre med kartbilder från OpenFreeMap, utan nyckel)
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    testImplementation("junit:junit:4.13.2")
}
