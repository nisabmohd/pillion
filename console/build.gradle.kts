// Everything that talks to the bike: frames (protocol/), the Bluetooth link (ble/) and reading
// Google Maps' turn text (nav/). No UI here. Protocol and parser fixes go in this module only.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.pillion.console"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
