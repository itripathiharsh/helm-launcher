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
val voiceEngine: Configuration by configurations.creating
val robolectricJars by tasks.registering(Copy::class) {
    from(robolectric8, robolectric15)
    into(layout.buildDirectory.dir("robolectric"))
}

/** Lays out the "Hey Dashscape" engine for voice/pack.sh. It is a download of its own and not part of the app. */
tasks.register<Sync>("voiceEngine") {
    from({ voiceEngine.map(::zipTree) }) { include("jni/**") }
    into(layout.buildDirectory.dir("voice"))
}

android {
    namespace = "com.helm.launcher"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.helm.launcher"
        minSdk = 24
        targetSdk = 36
        versionCode = 18
        versionName = "2.13.1"
        buildConfigField("String", "VOICE_FROM", "\"https://github.com/itripathiharsh/helm-launcher/releases/download/voice-1/\"")
        buildConfigField("String", "UPDATE_NEWS", "\"https://api.github.com/repos/itripathiharsh/helm-launcher/releases/latest\"")
        buildConfigField("String", "UPDATE_HOME", "\"https://github.com/\"")
        buildConfigField("boolean", "LIGHT", "false")
        buildConfigField("boolean", "PLAY", "false")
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
        // Dashscape without notification access: no songs, calls or messages, but it installs from a file where Play Protect stops the full one.
        create("light") {
            initWith(getByName("release"))
            versionNameSuffix = "-light"
            matchingFallbacks += "release"
            buildConfigField("boolean", "LIGHT", "true")
        }
        // For Google Play, which allows no updates and no program code from anywhere else: without the updater, the "Hey Dashscape" download and the CarReadout download.
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("boolean", "PLAY", "true")
        }
        // The release, installed next to the real Dashscape, with its updates from this PC: adb reverse tcp:8099 tcp:8099. "Hey Dashscape" comes from its real place, so it works on a unit without the PC.
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".trial"
            matchingFallbacks += "release"
            buildConfigField("String", "UPDATE_NEWS", "\"http://127.0.0.1:8099/latest\"")
            buildConfigField("String", "UPDATE_HOME", "\"http://127.0.0.1:8099/\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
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
    implementation(libs.xz)
    // Kotlin 2 has everything of stdlib-common in stdlib itself.
    implementation(libs.okhttp) { exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-common") }
    // Only for its newer secure connections (TLS 1.3): Android 9 and older have none, and the route server takes nothing else.
    implementation(libs.play.basement) { exclude(group = "androidx.fragment") }
    // Finds "Hey Dashscape" in sound, on the unit itself. Comes from its makers' own release page: see settings.gradle.kts.
    voiceEngine("k2-fsa:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")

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

// On Google Play the app has carried the name Dashscape from the start. The one from GitHub keeps its old id, or its updates would stop.
androidComponents { onVariants(selector().withBuildType("play")) { it.applicationId.set("com.dashscape.launcher") } }

// Head units are all ARM.
androidComponents { onVariants(selector().all()) { it.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**") } }
