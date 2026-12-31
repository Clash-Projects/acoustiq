import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val acoustiqBuildNumber = (System.getenv("ACOUSTIQ_BUILD_NUMBER")?.toIntOrNull() ?: 103)
val acoustiqChannel = (System.getenv("ACOUSTIQ_CHANNEL")?.takeIf { it.isNotBlank() } ?: "stable")

android {
    namespace = "com.clashprojects.acoustiq"
    compileSdk = 37
    ndkVersion = "28.2.13676358"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(17))
        }
    }

    sourceSets {
        getByName("main") {
            java.srcDirs("src/main/kotlin")
        }
    }

    defaultConfig {
        applicationId = "com.clashprojects.acoustiq"
        minSdk = 26
        targetSdk = 35
        versionCode = acoustiqBuildNumber
        versionName = "1.2.0"

        buildConfigField("int", "ACOUSTIQ_BUILD_NUMBER", acoustiqBuildNumber.toString())
        buildConfigField("String", "ACOUSTIQ_CHANNEL", "\"$acoustiqChannel\"")

        val devAbi = (project.findProperty("devAbi") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        if (devAbi != null) {
            ndk {
                abiFilters += devAbi.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }
        }

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    val hasReleaseSigning = keystoreProperties.isNotEmpty() ||
        (System.getenv("ANDROID_KEYSTORE_PATH") != null &&
            System.getenv("ANDROID_KEYSTORE_PASSWORD") != null &&
            System.getenv("ANDROID_KEY_ALIAS") != null &&
            System.getenv("ANDROID_KEY_PASSWORD") != null)

    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            } else if (System.getenv("ANDROID_KEYSTORE_PATH") != null) {
                storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH"))
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        release {
            // Never silently ship a release APK signed with debug.keystore.
            if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) } && !hasReleaseSigning) {
                throw GradleException("Missing release signing config (key.properties or ANDROID_KEYSTORE_* env vars).")
            }
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        // Release-speed local testing without slow R8 shrinking
        create("fast") {
            initWith(getByName("debug"))
            isDebuggable = false
            isProfileable = true
            isMinifyEnabled = false
            matchingFallbacks += listOf("release", "debug")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    packaging {
        resources {
            // Strip unused post-quantum BouncyCastle data and duplicate license files brought in by smbj.
            excludes += setOf(
                "org/bouncycastle/pqc/**",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/NOTICE.md",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("androidx.compose.foundation.ExperimentalFoundationApi")
    }
}

dependencies {
    implementation(project(":decent-usb-audio-driver"))
    implementation(libs.google.oboe)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.palette)
    implementation(libs.material)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
    implementation(libs.fletchmckee.liquid)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation(libs.smbj)
    implementation(libs.androidx.media)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    // Real org.json implementation so backup JSON round-trip tests do not hit Android's stub jar.
    testImplementation("org.json:json:20240303")
}
