import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Where the NDI SDK lives. Resolution order: `ndi.sdk.dir` in local.properties, the NDI_SDK_DIR environment
// variable, then the "NDI 6 SDK (Android)" folder in the project root. Use forward slashes in local.properties.
val ndiSdkDir: File = run {
    val props = Properties()
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { props.load(it) }
    val configured = props.getProperty("ndi.sdk.dir") ?: System.getenv("NDI_SDK_DIR")
    if (configured != null) file(configured) else rootProject.file("NDI 6 SDK (Android)")
}
require(ndiSdkDir.resolve("Lib").isDirectory && ndiSdkDir.resolve("Include").isDirectory) {
    "NDI SDK not found at '${ndiSdkDir.path}'. Set ndi.sdk.dir in local.properties (forward slashes) or the " +
        "NDI_SDK_DIR environment variable to the folder that contains Include/ and Lib/."
}

android {
    namespace = "com.example.ndicontroller"
    compileSdk = 35
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "com.example.ndicontroller"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Phones are arm64-v8a; x86_64 is for emulators. Override: -Pabis=arm64-v8a
        ndk { abiFilters += ((findProperty("abis") as String?)?.split(",") ?: listOf("arm64-v8a", "x86_64")) }
        externalNativeBuild {
            cmake { arguments += "-DNDI_SDK_DIR=${ndiSdkDir.absolutePath.replace('\\', '/')}" }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    // libndi.so comes from the NDI SDK folder; libndifile.so is not needed.
    sourceSets["main"].jniLibs.srcDir(ndiSdkDir.resolve("Lib"))
    packaging { jniLibs { excludes += "**/libndifile.so" } }

    // Release signing comes from keystore.properties (git-ignored). Without it, release builds are unsigned.
    val keystoreProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

// NDI's license requires shipping its notices file with the binaries. Copy it from the SDK at build time so the
// SDK's files are never committed to this repo; the app shows them in its About screen.
val ndiNoticesDir: File = layout.buildDirectory.dir("generated/ndiNotices").get().asFile
val copyNdiNotices = tasks.register<Copy>("copyNdiNotices") {
    from(ndiSdkDir.resolve("Lib/arm64-v8a/libndi_licenses.txt")) { rename { "ndi_licenses.txt" } }
    from(ndiSdkDir.resolve("Lib/arm64-v8a/libndi_bonjour_license.txt")) { rename { "ndi_bonjour_license.txt" } }
    into(ndiNoticesDir)
}
android.sourceSets["main"].assets.srcDir(ndiNoticesDir)
// Anything that reads the assets folder (packaging, lint) must run after the copy.
tasks.configureEach { if (name != "copyNdiNotices" && (name.contains("Assets") || name.contains("Lint", ignoreCase = true))) dependsOn(copyNdiNotices) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
