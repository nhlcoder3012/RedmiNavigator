import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Configuration read from secrets.properties (gitignored) or RN_* environment variables. NOT hardcoded.
val secrets = Properties().apply {
    val f = rootProject.file("secrets.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun secret(name: String, default: String = ""): String =
    (secrets.getProperty(name)?.takeIf { it.isNotBlank() } ?: System.getenv("RN_$name") ?: default).trim()

fun quoted(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.redminavigator"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.redminavigator"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "VIETMAP_API_KEY", quoted(secret("VIETMAP_API_KEY")))
        buildConfigField("String", "VIETMAP_TILEMAP_KEY", quoted(secret("VIETMAP_TILEMAP_KEY")))
        buildConfigField("String", "VIETMAP_BASE_URL", quoted(secret("VIETMAP_BASE_URL", "https://maps.vietmap.vn")))
        buildConfigField("String", "ROUTING_PROVIDER", quoted(secret("ROUTING_PROVIDER", "vietmap")))
        buildConfigField("String", "VALHALLA_BASE_URL", quoted(secret("VALHALLA_BASE_URL")))
        buildConfigField("String", "MAP_STYLE_URL", quoted(secret("MAP_STYLE_URL")))
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            // Release signing: configure your own keystore (not committed). The debug key is used temporarily for testing.
            signingConfig = signingConfigs.getByName("debug")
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
    implementation(project(":core:model"))
    implementation(project(":core:navigation"))
    implementation(project(":core:routing"))
    implementation(project(":core:location"))
    implementation(project(":core:map"))
    implementation(project(":core:notification"))
    implementation(project(":core:smartwatch"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
