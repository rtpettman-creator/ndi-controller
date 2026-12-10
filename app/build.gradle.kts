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

        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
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

    buildTypes {
        release {
            isMinifyEnabled = false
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
