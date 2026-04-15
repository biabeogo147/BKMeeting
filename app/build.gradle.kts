plugins {
    id("com.android.application")
}

// Local debug tasks need modelassets inside the base APK so the app can run from IDE/emulator
// without bundletool. Bundle tasks must keep those assets only inside the install-time asset pack.
val requestedTaskNames = gradle.startParameter.taskNames.map { it.lowercase() }
val includeModelAssetsInBaseDebugApk = !requestedTaskNames.any { it.contains("bundle") } && requestedTaskNames.any { taskName ->
    val normalized = taskName.lowercase()
    normalized.contains("assembledebug")
            || normalized.contains("installdebug")
            || normalized.contains("connecteddebugandroidtest")
            || normalized.contains("debugandroidtest")
}

android {
    namespace = "com.navis.bkacs"
    compileSdk = 36

    assetPacks += listOf(":modelassets")

    defaultConfig {
        applicationId = "com.navis.bkacs"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    sourceSets {
        getByName("main") {
            assets.setSrcDirs(listOf("src/main/baseassets"))
        }
        getByName("debug") {
            if (includeModelAssetsInBaseDebugApk) {
                assets.srcDir("../modelassets/src/main/assets")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.all {
            it.jvmArgs("-Dnet.bytebuddy.experimental=true")
        }
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {

    implementation("androidx.core:core:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.4")
    implementation("androidx.lifecycle:lifecycle-livedata:2.8.4")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    implementation("com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0")
    implementation("com.github.gkonovalov.android-vad:webrtc:2.0.10")
    implementation("com.google.android.material:material:1.10.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("be.tarsos.dsp:core:2.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:4.11.0")
    testImplementation("org.mockito:mockito-inline:4.11.0")
    testImplementation("org.robolectric:robolectric:4.11.1")
    testImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
