plugins {
    id("com.android.application")
}

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.jar.JarInputStream
import java.util.zip.ZipFile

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
val includeModelAssetsInBaseDebugApk = !usesInstallTimeAssetPack

val customOrtRuntimeAars = fileTree("libs") {
    include("onnxruntime*.aar")
    exclude("onnxruntime-extensions-android*.aar")
}.files.sortedBy(File::getName)

if (customOrtRuntimeAars.size > 1) {
    throw GradleException(
            "Expected at most one custom ONNX Runtime Android AAR in app/libs, found: "
                    + customOrtRuntimeAars.joinToString(", ") { it.name }
    )
}

val customOrtAarInspection = customOrtRuntimeAars.singleOrNull()?.let(::inspectOrtAar)
val qnnRuntimePackaged = customOrtRuntimeAars.size == 1
        && customOrtAarInspection?.exposesQnnJavaApi == true
        && qnnNativeLibFiles().isNotEmpty()

fun qnnNativeLibFiles(): List<File> {
    val directory = file("src/main/jniLibs/arm64-v8a")
    return directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("so", ignoreCase = true) }
            ?.sortedBy(File::getName)
            ?: emptyList()
}

fun qnnHexagonSkelAssetFiles(): List<File> {
    val directory = file("src/main/qnnassets/qnn/hexagon")
    return directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("libQnnHtpV") && it.name.endsWith("Skel.so") }
            ?.sortedBy(File::getName)
            ?: emptyList()
}

data class OrtAarInspection(
        val hasClassesJar: Boolean,
        val hasSessionOptionsClass: Boolean,
        val exposesQnnJavaApi: Boolean,
        val embeddedArm64Libs: List<String>,
)

fun inspectOrtAar(aarFile: File): OrtAarInspection {
    ZipFile(aarFile).use { aarZip ->
        val classesJarEntry = aarZip.getEntry("classes.jar")
        val embeddedArm64Libs = aarZip.entries().asSequence()
                .map { it.name.replace('\\', '/') }
                .filter { it.startsWith("jni/arm64-v8a/") && it.endsWith(".so") }
                .sorted()
                .toList()
        if (classesJarEntry == null) {
            return OrtAarInspection(
                    hasClassesJar = false,
                    hasSessionOptionsClass = false,
                    exposesQnnJavaApi = false,
                    embeddedArm64Libs = embeddedArm64Libs,
            )
        }

        val classesJarBytes = aarZip.getInputStream(classesJarEntry).readBytes()
        JarInputStream(ByteArrayInputStream(classesJarBytes)).use { classesJar ->
            var hasSessionOptionsClass = false
            var exposesQnnJavaApi = false
            var jarEntry = classesJar.nextJarEntry
            while (jarEntry != null) {
                if (jarEntry.name == "ai/onnxruntime/OrtSession\$SessionOptions.class") {
                    hasSessionOptionsClass = true
                    val classBytes = classesJar.readBytes()
                    exposesQnnJavaApi = String(classBytes, StandardCharsets.ISO_8859_1).contains("addQnn")
                    break
                }
                jarEntry = classesJar.nextJarEntry
            }
            return OrtAarInspection(
                    hasClassesJar = true,
                    hasSessionOptionsClass = hasSessionOptionsClass,
                    exposesQnnJavaApi = exposesQnnJavaApi,
                    embeddedArm64Libs = embeddedArm64Libs,
            )
        }
    }
}

tasks.register("printQnnRuntimePackageStatus") {
    group = "verification"
    description = "Print the current custom ORT AAR/native library packaging status for QNN validation."
    doLast {
        val nativeLibs = qnnNativeLibFiles()
        val hexagonSkels = qnnHexagonSkelAssetFiles()
        val aarInspection = customOrtAarInspection
        val ortSource = customOrtRuntimeAars.singleOrNull()?.name
                ?: "Maven com.microsoft.onnxruntime:onnxruntime-android:1.19.2"
        println("BKMeeting QNN runtime package status")
        println("  ORT runtime source: $ortSource")
        println("  Custom ORT AAR count: ${customOrtRuntimeAars.size}")
        if (customOrtRuntimeAars.isNotEmpty()) {
            println("  Custom ORT AAR: ${customOrtRuntimeAars.single().absolutePath}")
            println("  Custom ORT AAR has classes.jar: ${aarInspection?.hasClassesJar == true}")
            println("  Custom ORT AAR has SessionOptions class: ${aarInspection?.hasSessionOptionsClass == true}")
            println("  Custom ORT AAR exposes addQnn(Map): ${aarInspection?.exposesQnnJavaApi == true}")
            val embeddedLibs = aarInspection?.embeddedArm64Libs.orEmpty()
            if (embeddedLibs.isEmpty()) {
                println("  Custom ORT AAR embedded arm64 libs: (none found under jni/arm64-v8a)")
            } else {
                embeddedLibs.forEach { println("  Custom ORT AAR embedded arm64 lib: $it") }
            }
        }
        println("  Native QNN lib count: ${nativeLibs.size}")
        if (nativeLibs.isEmpty()) {
            println("  Native QNN libs: (none staged under app/src/main/jniLibs/arm64-v8a)")
        } else {
            nativeLibs.forEach { println("  Native QNN lib: ${it.name}") }
        }
        println("  Hexagon skel asset count: ${hexagonSkels.size}")
        if (hexagonSkels.isEmpty()) {
            println("  Hexagon skel assets: (none staged under app/src/main/qnnassets/qnn/hexagon)")
        } else {
            hexagonSkels.forEach { println("  Hexagon skel asset: ${it.name}") }
        }
        println("  Ready for custom runtime validation: ${customOrtRuntimeAars.size == 1 && nativeLibs.isNotEmpty() && hexagonSkels.isNotEmpty() && aarInspection?.exposesQnnJavaApi == true}")
    }
}

tasks.register("verifyQnnRuntimePackageInputs") {
    group = "verification"
    description = "Fail if the custom ORT AAR and native QNN runtime libraries are not staged for validation."
    doLast {
        val nativeLibs = qnnNativeLibFiles()
        val hexagonSkels = qnnHexagonSkelAssetFiles()
        val aarInspection = customOrtAarInspection
        val failures = mutableListOf<String>()
        if (customOrtRuntimeAars.isEmpty()) {
            failures.add("missing custom ORT Android AAR under app/libs (expected onnxruntime*.aar)")
        } else {
            if (aarInspection?.hasClassesJar != true) {
                failures.add("custom ORT Android AAR is missing classes.jar")
            }
            if (aarInspection?.hasSessionOptionsClass != true) {
                failures.add("custom ORT Android AAR does not contain ai.onnxruntime.OrtSession\$SessionOptions")
            }
            if (aarInspection?.exposesQnnJavaApi != true) {
                failures.add("custom ORT Android AAR does not expose SessionOptions.addQnn(Map)")
            }
        }
        if (nativeLibs.isEmpty()) {
            failures.add("missing native QNN/HTP libraries under app/src/main/jniLibs/arm64-v8a")
        }
        if (hexagonSkels.isEmpty()) {
            failures.add("missing Hexagon HTP skel assets under app/src/main/qnnassets/qnn/hexagon")
        }
        if (failures.isNotEmpty()) {
            throw GradleException(
                    "QNN runtime package inputs are incomplete:\n - " + failures.joinToString("\n - ")
            )
        }
    }
}

android {
    namespace = "com.navis.bkacs"
    compileSdk = 36

    if (usesInstallTimeAssetPack) {
        assetPacks += listOf(":modelassets")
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
        create("qnnArm64") {
            dimension = "runtimeSurface"
            buildConfigField("String", "RUNTIME_SURFACE", "\"qnnArm64\"")
            buildConfigField("boolean", "QNN_RUNTIME_PACKAGED", qnnRuntimePackaged.toString())
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
    }

    buildTypes {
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
            assets.setSrcDirs(listOf("src/main/baseassets", "src/main/qnnassets"))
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
    add("cpuCompatImplementation", "com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    if (customOrtRuntimeAars.isEmpty()) {
        add("qnnArm64Implementation", "com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    } else {
        add("qnnArm64Implementation", files(customOrtRuntimeAars.single()))
    }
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
