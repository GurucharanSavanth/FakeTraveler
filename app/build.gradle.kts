import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
}

android {
    namespace = "cl.coders.faketraveler"
    compileSdk = 36
    // Local SDK's 36.0.0 build-tools install is corrupted; 36.1.0 is healthy (v2 used the same pin).
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "cl.coders.faketraveler"
        minSdk = 26
        targetSdk = 36
        versionCode = 300
        versionName = "3.0.0"
        // MapLibre ships 12 MB per ABI; 32-bit x86 devices running Android 8+ are effectively extinct.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    // An encrypted blob only Google can read, which F-Droid rejects.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin { jvmToolchain(21) }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4)
                it.timeout = Duration.ofMinutes(5) // a deadlocked test should fail, not hang the build
            }
        }
    }

    lint {
        warningsAsErrors = true
        // MockLocation: intent by design.
        // OldTargetApi/GradleDependency/AndroidGradlePluginVersion: version pins are intentional;
        // these are staleness advisories, not real defects.
        disable += listOf(
            "MockLocation",
            "OldTargetApi",
            "GradleDependency",
            "AndroidGradlePluginVersion",
            "LogNotTimber", // Timber is here only as MapLibre's own dependency
        )
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

detekt {
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.service)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.android)
    implementation(libs.maplibre)
    implementation(libs.geographiclib)

    detektPlugins(libs.detekt.formatting)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
