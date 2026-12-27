import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Your own key, if you have one: see "Publishing" in docs/INSTALL.md. Without it the debug key is used, which is fine for sideloading.
val signing = Properties().apply { rootProject.file("signing.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

// One configuration each: Gradle would otherwise keep only the newer of two versions of the same library.
val robolectric8: Configuration by configurations.creating
val robolectric15: Configuration by configurations.creating
val robolectricJars by tasks.registering(Copy::class) {
    from(robolectric8, robolectric15)
    into(layout.buildDirectory.dir("robolectric"))
}

android {
    namespace = "com.helm.launcher"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.helm.launcher"
        minSdk = 24
        targetSdk = 36
        versionCode = 6
        versionName = "2.4.0"
    }
    if (!signing.isEmpty) signingConfigs.create("own") {
        storeFile = rootProject.file(signing.getProperty("storeFile"))
        storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias")
        keyPassword = signing.getProperty("keyPassword")
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // The wake-word engine is large, so it travels compressed and is unpacked when Helm is installed.
    packaging.jniLibs.useLegacyPackaging = true
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Android runtimes come through Gradle, so nothing is downloaded outside its cache.
                it.dependsOn(robolectricJars)
                val scratch = layout.buildDirectory.dir("tmp/tests").get().asFile
                it.doFirst { scratch.mkdirs() }
                it.systemProperty("java.io.tmpdir", scratch.path)
                it.systemProperty("robolectric.offline", "true")
                it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.maxHeapSize = "1500m"
                it.maxParallelForks = 3
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    // Finds "Hey Helm" in sound, on the unit itself. Comes from its makers' own release page: see settings.gradle.kts.
    implementation("k2-fsa:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")

    // Android 8.1 is what most head units really run; Android 15 is the newest we target closely.
    robolectric8("org.robolectric:android-all-instrumented:8.1.0-robolectric-4611349-i7") { isTransitive = false }
    robolectric15("org.robolectric:android-all-instrumented:15-robolectric-14663667-2-i7") { isTransitive = false }

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Head units are all ARM. The emulator's versions of the wake-word engine would only make the download bigger.
androidComponents { onVariants(selector().withBuildType("release")) { it.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**") } }
