plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.allan.frameplayer"
    compileSdk = gradle.extra["compileSdk"] as Int

    defaultConfig {
        applicationId = "com.allan.frameplayer"
        minSdk = gradle.extra["minSdk"] as Int
        targetSdk = gradle.extra["targetSdk"] as Int
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = gradle.extra["sourceCompatibility"] as JavaVersion
        targetCompatibility = gradle.extra["targetCompatibility"] as JavaVersion
    }
    buildFeatures.compose = true
}

dependencies {
    implementation(project(":Module-AndroidUi"))
    implementation(project(":Module-AndroidUiEx"))
    implementation(project(":Module-AndroidCommon"))
    implementation(project(":Module-AuGsonMMKV"))
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.ui.compose)
}
