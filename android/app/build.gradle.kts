import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val ndk = "30.0.16248370"
val workspace: File = rootDir.parentFile

// The crate and the AAR are two halves of one library: they must be the same version.
val locked = Regex("name = \"rustls-platform-verifier-android\"\\s+version = \"([^\"]+)\"")
    .find(providers.fileContents(layout.projectDirectory.file("../../Cargo.lock")).asText.get())?.groupValues?.get(1)
require(locked == libs.versions.rustlsVerifier.get()) {
    "Cargo.lock has rustls-platform-verifier-android $locked, the AAR in android/maven is ${libs.versions.rustlsVerifier.get()}"
}

android {
    namespace = "io.github.dominikponniah.verso"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = ndk

    defaultConfig {
        applicationId = "io.github.dominikponniah.verso"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        debug { applicationIdSuffix = ".dev" }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

/** Builds the bridge (shared/verso-bridge) for the phone and writes its Kotlin bindings from the built library. */
abstract class RustBridge : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Internal abstract val workspace: DirectoryProperty
    @get:Internal abstract val ndkDirectory: Property<String>
    @get:OutputDirectory abstract val libraries: DirectoryProperty
    @get:OutputDirectory abstract val bindings: DirectoryProperty

    @TaskAction
    fun build() {
        val root = workspace.get().asFile
        exec.exec {
            workingDir = root
            environment("ANDROID_NDK_HOME", ndkDirectory.get())
            commandLine(
                "cargo", "ndk", "--target", "arm64-v8a", "--platform", "31", "--output-dir", libraries.get().asFile.path,
                "build", "--release", "--locked", "--package", "verso-bridge",
            )
        }
        exec.exec {
            workingDir = root
            commandLine(
                "cargo", "run", "--quiet", "--locked", "--package", "verso-bridge", "--features", "bindgen",
                "--bin", "uniffi-bindgen", "--", "generate",
                // The unstripped library in target/: the bindings are read from its symbols.
                "--library", "target/aarch64-linux-android/release/libverso_bridge.so",
                "--language", "kotlin", "--no-format", "--out-dir", bindings.get().asFile.path,
            )
        }
    }
}

val rustBridge = tasks.register<RustBridge>("rustBridge") {
    workspace.set(rootDir.parentFile)
    sources.from(
        fileTree(File(rootDir.parentFile, "shared")) { include("**/*.rs", "**/Cargo.toml", "**/uniffi.toml") },
        File(rootDir.parentFile, "Cargo.toml"),
        File(rootDir.parentFile, "Cargo.lock"),
    )
    ndkDirectory.set(androidComponents.sdkComponents.ndkDirectory.map { it.asFile.path })
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(rustBridge, RustBridge::libraries)
        variant.sources.java?.addGeneratedSourceDirectory(rustBridge, RustBridge::bindings)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.jna) { artifact { type = "aar" } }
    implementation(libs.rustls.verifier) { artifact { type = "aar" } }
    implementation(libs.coil.compose)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.lucide)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.work.runtime)
    testImplementation(libs.junit)
}
