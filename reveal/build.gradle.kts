plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.compose)
}

android {
    namespace = "dev.connor.reveal"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        minSdk = 33
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.ui)
    implementation(libs.foundation)
}
