plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.gnuplatz.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gnuplatz.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0-phase2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The native engine is an executable shipped as libgnuplot.so. It must
        // be extracted to the read-only native library directory so it can be
        // executed on Android 8-15 without ever running from writable storage.
        manifestPlaceholders["extractNativeLibs"] = "true"
        // Only ABIs with a built libgnuplot.so are supported. This also strips
        // 32-bit dependency libraries so the APK is not offered on devices
        // where the engine cannot run.
        ndk {
            abiFilters += setOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            // Phase 6 configures release signing. Phase 1 release builds are
            // unsigned; use debug builds for installation and engine tests.
        }
    }

    sourceSets {
        getByName("main") {
            // Licence texts and the gnuplot source patch are packaged into the
            // APK assets alongside the modified libgnuplot.so binary.
            assets.srcDirs(
                rootProject.file("licenses"),
                rootProject.file("native/gnuplot/patches"),
            )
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
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Necessary so Android extracts libgnuplot.so with execute permission
            // into applicationInfo.nativeLibraryDir on every supported release.
            useLegacyPackaging = true
            pickFirsts += setOf("lib/**/libgnuplot.so")
        }
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.caverock:androidsvg-aar:1.4")

    // Playground navigation and local script library (Room).
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Real org.json for JVM tests; android.jar's copy is only a stub on the JVM.
    testImplementation("org.json:json:20240303")

    // 2025-era AndroidX Test releases: Espresso 3.6.x crashes on Android 17
    // because InputManager.getInstance() was removed.
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
