plugins {
    id("com.android.application")
}

import java.io.File

// Local debug workflows need modelassets inside the base APK so the app can run from IDE/emulator
// without bundletool. IDE "Run" may package via tasks like package<Variant>Debug rather than
// assemble/install, so mirror modelassets for every non-bundle debug build. Bundle workflows must
// keep those assets only inside the install-time asset pack split.
val requestedTaskNames = gradle.startParameter.taskNames.map { it.lowercase() }
val usesInstallTimeAssetPack = requestedTaskNames.any { taskName ->
    val normalized = taskName.lowercase()
    normalized.contains("bundle")
            || normalized.contains("assetpack")
            || normalized.contains("makeapkfrombundle")
            || normalized.contains("extractapksfrombundle")
}
val blockedQnnOfficialSingleApkReleaseTasks = setOf(
        "assembleqnnofficialarm64release",
        ":app:assembleqnnofficialarm64release",
        "packageqnnofficialarm64release",
        ":app:packageqnnofficialarm64release",
        "installqnnofficialarm64release",
        ":app:installqnnofficialarm64release",
)
val qnnOfficialReleaseRequiresSplitDelivery = requestedTaskNames.any { taskName ->
    blockedQnnOfficialSingleApkReleaseTasks.contains(taskName)
}
val qnnOfficialReleaseDeliveryMessage = """
qnnOfficialArm64 does not support strict single-APK release delivery.

Supported release path:
  ./gradlew :app:bundleQnnOfficialArm64Release --no-daemon

Reason:
 - release models are shipped through the install-time asset-pack module :modelassets
 - the unchanged offline qnnOfficialArm64 payload does not fit the normal single-tappable APK path

See:
 - README.md
 - docs/qualcomm-npu-operations.md
 - modelassets/README.md
""".trimIndent()

if (qnnOfficialReleaseRequiresSplitDelivery) {
    throw GradleException(qnnOfficialReleaseDeliveryMessage)
}

val officialQnnOrtVersion = "1.24.3"
val officialQnnRuntimeVersion = "2.45.0"
val modelRepositoryRoot = rootProject.file(
        "modelassets/src/main/assets/model-repository"
)
val modelRepositoryTool = rootProject.file("tools/model_repository_assets.py")
val pythonCommandPrefix = providers.environmentVariable("PYTHON")
        .orNull
        ?.let { listOf(it) }
        ?: if (System.getProperty("os.name").lowercase().contains("windows")) {
            listOf(
                    providers.environmentVariable("CONDA_EXE").orElse("conda").get(),
                    "run",
                    "-n",
                    "speech2text",
                    "python",
            )
        } else {
            listOf("python3")
        }
val cpuModelAssetsRoot = layout.buildDirectory.dir(
        "generated/modelRepository/cpuCompat/assets"
)
val qnnDebugModelAssetsRoot = layout.buildDirectory.dir(
        "generated/modelRepository/qnnOfficialArm64/assets"
)
val qnnAssetPackRepository = rootProject.file(
        "modelassetspack/src/main/assets/model-repository"
)
val officialQnnSupportLibraries = setOf(
        "libc++.so",
        "libcutils.so",
        "libhardware.so",
        "libhidlbase.so",
        "libutils.so",
)

fun officialQnnSupportLibFiles(): List<File> {
    val directory = file("src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a")
    return directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("so", ignoreCase = true) }
            ?.sortedBy(File::getName)
            ?: emptyList()
}

tasks.register("printQnnRuntimePackageStatus") {
    group = "verification"
    description = "Print the current official Android QNN runtime packaging status."
    doLast {
        val nativeLibs = officialQnnSupportLibFiles()
        val missingSupportLibs = officialQnnSupportLibraries - nativeLibs.map(File::getName).toSet()
        println("BKMeeting QNN runtime package status")
        println("  ORT runtime source: Maven com.microsoft.onnxruntime:onnxruntime-android-qnn:$officialQnnOrtVersion")
        println("  QNN runtime source: Maven com.qualcomm.qti:qnn-runtime:$officialQnnRuntimeVersion")
        println("  Official support lib count: ${nativeLibs.size}")
        if (nativeLibs.isEmpty()) {
            println("  Official support libs: (none staged under app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a)")
        } else {
            nativeLibs.forEach { println("  Official support lib: ${it.name}") }
        }
        println("  Missing expected support libs: ${if (missingSupportLibs.isEmpty()) "(none)" else missingSupportLibs.joinToString(", ")}")
        println("  Ready for official runtime validation: ${missingSupportLibs.isEmpty()}")
    }
}

tasks.register("verifyQnnRuntimePackageInputs") {
    group = "verification"
    description = "Fail if the official Android QNN runtime support libraries are not staged for validation."
    doLast {
        val nativeLibs = officialQnnSupportLibFiles()
        val availableLibraries = nativeLibs.map(File::getName).toSet()
        val failures = mutableListOf<String>()
        if (nativeLibs.isEmpty()) {
            failures.add("missing official Android QNN support libraries under app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a")
        }
        val missingSupportLibs = officialQnnSupportLibraries - availableLibraries
        if (missingSupportLibs.isNotEmpty()) {
            failures.add("missing official Android QNN support libraries: ${missingSupportLibs.joinToString(", ")}")
        }
        if (failures.isNotEmpty()) {
            throw GradleException(
                    "QNN runtime package inputs are incomplete:\n - " + failures.joinToString("\n - ")
            )
        }
    }
}

tasks.register<Exec>("verifyModelRepository") {
    group = "verification"
    description = "Validate canonical model index, manifests, paths, and checksums."
    inputs.dir(modelRepositoryRoot)
    commandLine(
            pythonCommandPrefix + listOf(
            modelRepositoryTool.absolutePath,
            "verify",
            "--repository",
            modelRepositoryRoot.absolutePath,
            )
    )
}

tasks.register<Exec>("prepareCpuModelRepository") {
    group = "model repository"
    description = "Generate the CPU-only model repository used by main CPU builds."
    inputs.dir(modelRepositoryRoot)
    outputs.dir(cpuModelAssetsRoot)
    commandLine(
            pythonCommandPrefix + listOf(
            modelRepositoryTool.absolutePath,
            "filter",
            "--repository",
            modelRepositoryRoot.absolutePath,
            "--destination",
            cpuModelAssetsRoot.get().dir("model-repository").asFile.absolutePath,
            "--surface",
            "cpuCompat",
            )
    )
}

tasks.register<Exec>("prepareQnnDebugModelRepository") {
    group = "model repository"
    description = "Generate the NPU-only repository used by main QNN debug builds."
    inputs.dir(modelRepositoryRoot)
    outputs.dir(qnnDebugModelAssetsRoot)
    commandLine(
            pythonCommandPrefix + listOf(
            modelRepositoryTool.absolutePath,
            "filter",
            "--repository",
            modelRepositoryRoot.absolutePath,
            "--destination",
            qnnDebugModelAssetsRoot.get().dir("model-repository").asFile.absolutePath,
            "--surface",
            "qnnOfficialArm64",
            )
    )
}

tasks.register<Exec>("prepareQnnAssetPackRepository") {
    group = "model repository"
    description = "Generate the NPU-only install-time asset-pack repository."
    inputs.dir(modelRepositoryRoot)
    outputs.dir(qnnAssetPackRepository)
    commandLine(
            pythonCommandPrefix + listOf(
            modelRepositoryTool.absolutePath,
            "filter",
            "--repository",
            modelRepositoryRoot.absolutePath,
            "--destination",
            qnnAssetPackRepository.absolutePath,
            "--surface",
            "qnnOfficialArm64",
            )
    )
}

tasks.register("printQnnOfficialArm64ReleaseDeliveryTruth") {
    group = "help"
    description = "Print the supported qnnOfficialArm64 release delivery path and why a single APK is blocked."
    doLast {
        println(qnnOfficialReleaseDeliveryMessage)
    }
}

android {
    namespace = "com.navis.bkacs"
    compileSdk = 36

    if (usesInstallTimeAssetPack) {
        assetPacks += listOf(":modelassetspack")
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "runtimeSurface"

    defaultConfig {
        applicationId = "com.navis.bkacs"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    productFlavors {
        create("cpuCompat") {
            dimension = "runtimeSurface"
            buildConfigField("String", "RUNTIME_SURFACE", "\"cpuCompat\"")
            buildConfigField("boolean", "QNN_RUNTIME_PACKAGED", "false")
            ndk {
                abiFilters += listOf("x86_64", "arm64-v8a")
            }
        }
        create("qnnOfficialArm64") {
            dimension = "runtimeSurface"
            buildConfigField("String", "RUNTIME_SURFACE", "\"qnnOfficialArm64\"")
            buildConfigField("boolean", "QNN_RUNTIME_PACKAGED", "true")
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
    }

    buildTypes {
        create("benchmark") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".benchmark"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        jniLibs {
            // QNN HTP loads companion native libraries at runtime, so keep .so files extracted
            // onto the filesystem instead of relying on in-APK loading paths.
            useLegacyPackaging = true
        }
    }

    sourceSets {
        getByName("main") {
            assets.setSrcDirs(listOf("src/main/baseassets"))
            jniLibs.setSrcDirs(emptyList<String>())
        }
        getByName("qnnOfficialArm64") {
            jniLibs.setSrcDirs(listOf("src/qnnOfficialArm64/minimal-jniLibs"))
        }
        maybeCreate("cpuCompatDebug").assets.srcDir(cpuModelAssetsRoot)
        maybeCreate("cpuCompatRelease").assets.srcDir(cpuModelAssetsRoot)
        if (!usesInstallTimeAssetPack) {
            maybeCreate("qnnOfficialArm64Debug").assets.srcDir(qnnDebugModelAssetsRoot)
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

tasks.configureEach {
    when (name) {
        "mergeCpuCompatDebugAssets",
        "mergeCpuCompatReleaseAssets" -> dependsOn("prepareCpuModelRepository")
        "mergeQnnOfficialArm64DebugAssets" -> dependsOn("prepareQnnDebugModelRepository")
    }
}

dependencies {

    implementation("androidx.core:core:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.4")
    implementation("androidx.lifecycle:lifecycle-livedata:2.8.4")
    add("cpuCompatImplementation", "com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    add("qnnOfficialArm64Implementation", "com.microsoft.onnxruntime:onnxruntime-android-qnn:$officialQnnOrtVersion")
    add("qnnOfficialArm64Implementation", "com.qualcomm.qti:qnn-runtime:$officialQnnRuntimeVersion")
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
    androidTestImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
