plugins {
    id("com.android.application")
}

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.jar.JarInputStream
import java.util.zip.ZipFile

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

fun qnnNativeLibFiles(): List<File> {
    val directory = file("src/main/jniLibs/arm64-v8a")
    return directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("so", ignoreCase = true) }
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
        val aarInspection = customOrtRuntimeAars.singleOrNull()?.let(::inspectOrtAar)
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
        println("  Ready for custom runtime validation: ${customOrtRuntimeAars.size == 1 && nativeLibs.isNotEmpty() && aarInspection?.exposesQnnJavaApi == true}")
    }
}

tasks.register("verifyQnnRuntimePackageInputs") {
    group = "verification"
    description = "Fail if the custom ORT AAR and native QNN runtime libraries are not staged for validation."
    doLast {
        val nativeLibs = qnnNativeLibFiles()
        val aarInspection = customOrtRuntimeAars.singleOrNull()?.let(::inspectOrtAar)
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
    if (customOrtRuntimeAars.isEmpty()) {
        implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    } else {
        implementation(files(customOrtRuntimeAars.single()))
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
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
