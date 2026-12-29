plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.kapt)
    alias(libs.plugins.hilt)
}

// Mock connected-services backend (backend/ in this repo). Override per build:
//   ./gradlew -Ptoyota.backendUrl=http://10.0.0.5:8000 :app:launcher:assembleDebug
val backendUrl = (project.findProperty("toyota.backendUrl") as String?) ?: "http://192.168.86.42:8000"

android {
    namespace = "com.oabdullo.launcher.core.connect"
    compileSdk = 34
    defaultConfig {
        minSdk = 33
        buildConfigField("String", "BACKEND_URL", "\"$backendUrl\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)
}
