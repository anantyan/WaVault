import java.io.File

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.anantyan.wavault.core.nativeengine"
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

dependencies {
    implementation(project(":core:model"))

    implementation(libs.jna.aar) {
        artifact {
            type = "aar"
        }
    }
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}

val rustCrateDir = rootProject.layout.projectDirectory.dir("rust/wavault_core").asFile
val jniLibsDir = layout.projectDirectory.dir("src/main/jniLibs").asFile
val kotlinBindingsDir = layout.projectDirectory.dir("src/main/kotlin").asFile

tasks.register("buildRustLibs") {
    group = "build"
    description = "Builds Rust cdylib for arm64-v8a, armeabi-v7a, x86_64 and generates UniFFI Kotlin bindings."
    notCompatibleWithConfigurationCache("Invokes external cargo-ndk and uniffi-bindgen processes.")

    val crateDir = rustCrateDir
    val outJniDir = jniLibsDir
    val outKtDir = kotlinBindingsDir

    doLast {
        val envNdk = System.getenv("ANDROID_NDK_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
        val ndkHome = if (envNdk != null && envNdk.isDirectory) {
            envNdk
        } else {
            val sdkCandidates = listOfNotNull(
                System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }?.let(::File),
                System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }?.let(::File),
                System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let { File(it, "Android/Sdk") },
            )
            sdkCandidates.firstNotNullOfOrNull { sdk ->
                val ndkRoot = File(sdk, "ndk")
                if (!ndkRoot.isDirectory) return@firstNotNullOfOrNull null
                val preferred = File(ndkRoot, "27.0.12077973")
                if (preferred.isDirectory) preferred
                else ndkRoot.listFiles()?.filter { it.isDirectory }?.maxByOrNull { it.name }
            } ?: error("ANDROID_NDK_HOME not found. Install Android NDK 27.0.12077973 or set ANDROID_NDK_HOME.")
        }

        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val bundledCargo = File(System.getProperty("user.home"), if (isWindows) ".cargo/bin/cargo.exe" else ".cargo/bin/cargo")
        val cargo = if (bundledCargo.isFile) bundledCargo.absolutePath else if (isWindows) "cargo.exe" else "cargo"

        outJniDir.mkdirs()
        outKtDir.mkdirs()

        fun runStreaming(args: List<String>, extraEnv: Map<String, String> = emptyMap()): Int {
            val proc = ProcessBuilder(args)
                .directory(crateDir)
                .redirectErrorStream(true)
                .apply { environment().putAll(extraEnv) }
                .start()
            proc.outputStream.close()
            proc.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { logger.lifecycle(it) }
            }
            return proc.waitFor()
        }

        val ndkArgs = listOf(
            cargo,
            "ndk",
            "--platform", "26",
            "-t", "arm64-v8a",
            "-t", "armeabi-v7a",
            "-t", "x86_64",
            "-o", outJniDir.absolutePath,
            "build",
            "--release",
        )
        logger.lifecycle("Building Rust libs using NDK: ${ndkHome.absolutePath}")
        val ndkExit = runStreaming(ndkArgs, mapOf("ANDROID_NDK_HOME" to ndkHome.absolutePath))
        if (ndkExit != 0) {
            error("cargo ndk failed with exit code $ndkExit")
        }

        val bindgenArgs = listOf(
            cargo,
            "run",
            "--features", "bindgen-cli",
            "--bin", "uniffi-bindgen",
            "--",
            "generate",
            "src:wavault_core",
            "--language", "kotlin",
            "--no-format",
            "--out-dir", outKtDir.absolutePath,
        )
        logger.lifecycle("Generating UniFFI Kotlin bindings into: ${outKtDir.absolutePath}")
        val bindgenExit = runStreaming(bindgenArgs)
        if (bindgenExit != 0) {
            error("uniffi-bindgen failed with exit code $bindgenExit")
        }
    }
}
