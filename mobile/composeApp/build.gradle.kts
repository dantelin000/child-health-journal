import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
    id("app.cash.sqldelight")
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            // Static: the app links SQLCipher (Swift package), which supplies the sqlite3 symbols.
            isStatic = true
        }
    }
    // Unit tests on the simulator use the system SQLite (no encryption) instead of SQLCipher.
    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.withType<TestExecutable>().configureEach { linkerOpts("-lsqlite3") }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("app.cash.sqldelight:coroutines-extensions:2.0.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        iosMain.dependencies {
            implementation("app.cash.sqldelight:native-driver:2.0.2")
            implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.5.4")
            // AES-GCM is not in CommonCrypto; this bundles a static OpenSSL build for it.
            implementation("dev.whyoleg.cryptography:cryptography-core:0.4.0")
            implementation("dev.whyoleg.cryptography:cryptography-provider-openssl3-prebuilt:0.4.0")
        }
        iosTest.dependencies {
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
        }
        getByName("androidInstrumentedTest").dependencies {
            implementation("androidx.test:runner:1.6.2")
            implementation("androidx.test.ext:junit:1.2.1")
            implementation("androidx.test.espresso:espresso-core:3.6.1")
            implementation("androidx.test.services:storage:1.5.0")
            implementation("androidx.compose.ui:ui-test-junit4-android:1.8.2")
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation("androidx.fragment:fragment-ktx:1.8.6")
            implementation("androidx.biometric:biometric:1.1.0")
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.sqlite:sqlite-ktx:2.4.0")
            implementation("app.cash.sqldelight:android-driver:2.0.2")
            implementation("net.zetetic:sqlcipher-android:4.6.1@aar")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        }
    }
}

// Show why a simulator test failed in the CI log.
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
    }
}

sqldelight {
    databases {
        create("HealthDb") {
            packageName.set("com.dantelin.healthjournal.db")
        }
    }
    // iOS links SQLCipher instead of the system SQLite (see iosApp).
    linkSqlite.set(false)
}

android {
    namespace = "com.dantelin.healthjournal"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dantelin.healthjournal"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.2.0-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Lets tests save screenshots that Gradle copies off the emulator.
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
    }

    // Release signing key comes from GitHub encrypted secrets, never from the repository.
    val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
    val keystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
    val releaseSigning = if (!keystorePath.isNullOrBlank() && !keystorePassword.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(keystorePath)
            storeType = "pkcs12"
            storePassword = keystorePassword
            keyAlias = "healthjournal"
            keyPassword = keystorePassword
        }
    } else null

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = releaseSigning
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.8.2")
    androidTestUtil("androidx.test.services:test-services:1.5.0")
}
