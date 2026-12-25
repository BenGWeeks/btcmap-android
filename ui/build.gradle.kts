@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    // MapLibre Compose's desktop artifact is Java 25 bytecode, so the toolchain
    // must be at least 25; the Android target still emits JVM 17 bytecode.
    jvmToolchain(25)

    android {
        namespace = "org.btcmap.ui"
        // MapLibre Compose 0.22.0 requires compileSdk 37.2 or later.
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 29
        androidResources.enable = true

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_25)
        }
    }

    // The Compose UI on the browser. MapLibre Compose 0.22.0 publishes a wasmJs
    // artifact, so the shared screens and the map can target the web.
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "BTCMapKit"
            binaryOption("bundleId", "org.btcmap.BTCMapKit")
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        // Android and the JVM are both JVM-backed and share the same platform
        // actuals. Keep them in one source set instead of copying each into
        // `androidMain` and `jvmMain`.
        val commonMain by getting
        val androidMain by getting
        val jvmMain by getting
        val jvmCommonMain by creating {
            dependsOn(commonMain)
        }
        androidMain.dependsOn(jvmCommonMain)
        jvmMain.dependsOn(jvmCommonMain)

        // MapLibre exposes offline storage on Android, desktop and iOS.
        val offlineMain = create("offlineMain") {
            dependsOn(commonMain)
        }
        jvmCommonMain.dependsOn(offlineMain)
        iosMain.get().dependsOn(offlineMain)

        iosMain.dependencies {
            implementation(libs.okio)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.core)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.coil.network.ktor3)
            implementation(libs.coil.svg)
        }

        commonMain.dependencies {
            implementation(compose.components.resources)
            implementation(project(":shared"))
            // The db-stats page reads the shared database's connection, so the
            // SQLite types must be on the compile classpath.
            implementation(libs.androidx.sqlite)
            // Exposed because the Android app hosts these composables through a
            // ComposeView, which needs the Compose types on its classpath.
            api(compose.runtime)
            api(compose.ui)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(libs.maplibre.compose)
            implementation(libs.maplibre.location)
            api(libs.kotlinx.datetime)
            implementation(libs.coil.compose)
        }

        androidMain.dependencies {
            // WindowCompat, for the system-bar icon appearance over the map.
            implementation(libs.androidx.core)
        }

        // `jvmMain` deliberately declares no Compose or MapLibre native runtime.
        // `:ui` is a library: a consumer packaging it for another platform would
        // inherit whatever host-native jars are on its runtime classpath, and the
        // Conveyor plugin reads exactly that classpath as the set of inputs every
        // package shares. The desktop app adds the right natives per platform,
        // and the tests below add this host's.

        jvmCommonMain.dependencies {
            // Pinyin for the basemap POI sheet's Chinese names.
            implementation(libs.jpinyin)
        }

        getByName("wasmJsMain") {
            dependencies {
                api(compose.runtime)
                api(compose.ui)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(libs.androidx.sqlite)
                implementation(libs.maplibre.compose)
                implementation(libs.maplibre.location)
                api(libs.kotlinx.datetime)
                implementation(libs.coil.compose)
            }
        }

        jvmTest.dependencies {
            implementation(kotlin("test"))
            // Decodes the shared QR generator's output in QrCodeTest.
            implementation(libs.zxing.core)
            // The shared search runs against a real database, so the tests open
            // one with the same driver the app uses on the JVM.
            implementation(libs.androidx.sqlite.bundled.jvm)
            // `runComposeUiTest`, for the tests that drive a composable.
            implementation(compose.uiTest)
            // The tests render on this machine only, so they take this machine's
            // native runtimes (the library itself deliberately carries none).
            implementation(compose.desktop.currentOs)
            implementation(libs.maplibre.compose.runtime.linux.x64)
        }
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    // Skiko, which the Compose test scene renders through, uses the FFM API.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // The bundled Material Symbols font the marker glyph test loads.
    systemProperty("btcmap.iconFontDir", rootProject.file("app/src/main/assets").absolutePath)
}

compose.resources {
    packageOfResClass = "org.btcmap.ui.resources"
}
