@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import java.io.File
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "btcmap.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        getByName("wasmJsMain") {
            dependencies {
                implementation(project(":shared"))
                implementation(project(":ui"))
                implementation(compose.runtime)
                implementation(compose.ui)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(libs.androidx.sqlite)
                // The browser has no bundled SQLite: the connection is a Web
                // Worker implementing androidx.sqlite's worker protocol.
                implementation(libs.androidx.sqlite.web)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.js)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.datetime)
                implementation(libs.kotlinx.browser)
                implementation(libs.coil.compose)
                implementation(libs.coil.network.ktor3)
                implementation(libs.coil.svg)
                // The SQLite build the database worker loads. Its JS and wasm
                // files are copied next to the worker script below.
                npm("@sqlite.org/sqlite-wasm", "3.55.0-build1")
            }
        }
    }
}

/**
 * The Material Symbols subset the icon ligatures need. It is committed rather
 * than copied from the Android font because the full variable typeface is 11 MB
 * and parsing it stalls the browser's main thread; `bundle_web_font.py`
 * regenerates it.
 */

/**
 * The prebuilt database shared with Android and desktop, served to the web
 * app alongside the web-only JSON fallback snapshots in this module's
 * resources. The prebuilt database lets a fresh install skip JSON parsing and
 * row insertion; the JSON snapshots are the fallback when it cannot be
 * installed.
 */
val bundlesDir = layout.buildDirectory.dir("generated/bundles")

val copyBundles = tasks.register<Sync>("copyBundles") {
    from(rootProject.file("app/src/main/assets")) {
        include("bundled-*.sqlite")
    }
    into(bundlesDir.map { it.dir("bundles") })
}

/**
 * The bundled MapLibre styles, with their `asset://` sprite and glyph URLs
 * rewritten to the OpenFreeMap hosts the web app can fetch directly. Serving
 * them from the app's own CDN origin avoids an extra uncached cross-origin
 * request before the map can start.
 */
val webMapStylesDir = layout.buildDirectory.dir("generated/webMapStyles")

val bundleWebMapStyles = tasks.register("bundleWebMapStyles") {
    val sourceDir = rootProject.file("app/src/main/assets/map-styles")
    inputs.dir(sourceDir)
    outputs.dir(webMapStylesDir)
    doLast {
        val outRoot = webMapStylesDir.get().asFile
        outRoot.deleteRecursively()
        val usedStyles = setOf("light", "dark", "liberty", "positron", "bright")
        sourceDir.listFiles()
            ?.filter { it.isDirectory && it.name in usedStyles && File(it, "style.json").isFile }
            ?.sortedBy { it.name }
            ?.forEach { styleDir ->
                val style = File(styleDir, "style.json").readText()
                    .replace(
                        "asset://map-styles/ofm-sprites/sprite",
                        "https://tiles.openfreemap.org/sprites/ofm_f384/ofm",
                    )
                    .replace(
                        "asset://map-styles/glyphs/",
                        "https://tiles.openfreemap.org/fonts/",
                    )
                val target = File(outRoot, "map-styles/${styleDir.name}.json")
                target.parentFile.mkdirs()
                target.writeText(style)
            }
    }
}

/**
 * The small set of catalog strings the plain-HTML startup shell can show before
 * the Wasm app (and its i18n runtime) has loaded. They are generated from the
 * shared string tables, so the shell follows the same translations as the app.
 */
val webStartupStringsDir = layout.buildDirectory.dir("generated/webStartupStrings")

val generateWebStartupStrings = tasks.register("generateWebStartupStrings") {
    val tablesDir = rootProject.layout.projectDirectory.dir("shared/src/commonMain/kotlin/org/btcmap/i18n/tables")
    val output = webStartupStringsDir.map { it.file("startup-strings.js") }
    inputs.dir(tablesDir)
    outputs.file(output)
    doLast {
        val keys = setOf(
            "loading_app",
            "could_not_start",
            "reload",
            "app_needs_javascript",
            "browser_unsupported",
            "app_failed_to_load",
            "app_check_connection",
            "app_taking_too_long",
            "app_could_not_download",
        )

        fun unescapeKotlin(value: String): String = buildString {
            var i = 0
            while (i < value.length) {
                val c = value[i++]
                if (c != '\\' || i >= value.length) {
                    append(c)
                    continue
                }
                when (val escaped = value[i++]) {
                    '$' -> append('$')
                    '"' -> append('"')
                    '\\' -> append('\\')
                    'n' -> append('\n')
                    't' -> append('\t')
                    else -> append(escaped)
                }
            }
        }

        fun jsString(value: String): String = buildString {
            append('"')
            for (c in value) {
                when (c) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }

        val catalogs = linkedMapOf<String, Map<String, String>>()
        tablesDir.asFile.listFiles()
            ?.filter { it.isFile && it.extension == "kt" }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val locale = file.nameWithoutExtension.lowercase().replace('_', '-')
                val entries = linkedMapOf<String, String>()
                file.readLines().forEach { line ->
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("\"")) return@forEach
                    val keyEnd = trimmed.indexOf('"', 1)
                    if (keyEnd < 0) return@forEach
                    val rest = trimmed.substring(keyEnd + 1)
                    val marker = " to \""
                    if (!rest.startsWith(marker)) return@forEach
                    val key = trimmed.substring(1, keyEnd)
                    if (key !in keys) return@forEach
                    val lastQuote = trimmed.lastIndexOf('"')
                    if (lastQuote <= keyEnd + 1 + marker.length) return@forEach
                    entries[key] = unescapeKotlin(
                        trimmed.substring(keyEnd + 1 + marker.length, lastQuote),
                    )
                }
                catalogs[locale] = entries
            }

        val json = catalogs.entries.joinToString(",\n") { (locale, entries) ->
            "  ${jsString(locale)}: {" + entries.entries.joinToString(", ") { (key, value) ->
                "${jsString(key)}: ${jsString(value)}"
            } + "}"
        }
        val out = output.get().asFile
        out.parentFile.mkdirs()
        out.writeText("window.BTCMAP_STARTUP_STRINGS = {\n$json\n};\n")
    }
}

/**
 * The icon font URL with a content-derived query, so a rebundled font gets a
 * new browser/CDN cache key while keeping the year-long immutable cache.
 */
val webBuildConfigDir = layout.buildDirectory.dir("generated/webBuildConfig")

val generateWebBuildConfig = tasks.register("generateWebBuildConfig") {
    val fontFile = layout.projectDirectory.file("src/wasmJsMain/resources/material-symbols.ttf")
    val output = webBuildConfigDir.map { it.file("org/btcmap/web/WebAssets.kt") }
    inputs.file(fontFile)
    outputs.file(output)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(fontFile.asFile.readBytes())
            .joinToString("") { "%02x".format(it) }
            .take(12)
        val source = output.get().asFile
        source.parentFile.mkdirs()
        source.writeText(
            """
            |// Generated by :webApp:generateWebBuildConfig; do not edit.
            |package org.btcmap.web
            |
            |internal const val WEB_ICON_FONT_URL = "material-symbols.ttf?v=$digest"
            |""".trimMargin() + "\n",
        )
    }
}

/**
 * The database worker and the SQLite wasm runtime it imports. They are served
 * beside the app rather than webpack-bundled, so the worker can be a plain
 * static file.
 *
 * The runtime's module layout is version-specific: 3.55's `index.mjs` imports
 * sibling modules such as `sqlite3-bundler-friendly-*.mjs` and
 * `sqlite3-worker1-promiser.mjs`, and `sqlite3.wasm` exports symbols the same
 * version's JS requires. Because the files are not webpack-bundled, serving
 * them under fixed names lets a browser mix a cached wasm with a newer JS
 * module (or vice versa) after a deploy. Bundle the worker, `bundled-import.mjs`
 * and every SQLite runtime file (except the Node-only `node.mjs`) under one
 * content-addressed directory, so a deploy that changes any of them changes the
 * whole directory URL the app requests.
 */
val sqliteWorkerDir = layout.buildDirectory.dir("generated/sqliteWorker")
val webSqliteConfigFile = webBuildConfigDir.map { it.file("org/btcmap/web/WebSqlite.kt") }

val bundleSqliteWorker = tasks.register("bundleSqliteWorker") {
    dependsOn(":kotlinWasmNpmInstall")
    val sqliteDist = rootProject.layout.projectDirectory.dir("build/wasm/node_modules/@sqlite.org/sqlite-wasm/dist")
    val sqliteDistFiles = fileTree(sqliteDist) {
        include("*.mjs", "*.js", "*.wasm")
        exclude("node.mjs")
    }
    val workerSource = layout.projectDirectory.file("sqliteWorker/sqlite-worker.mjs")
    val importSource = layout.projectDirectory.file("sqliteWorker/bundled-import.mjs")
    inputs.files(sqliteDistFiles, workerSource, importSource)
    outputs.dir(sqliteWorkerDir)
    outputs.file(webSqliteConfigFile)
    doLast {
        val files = listOf(
            "sqlite-worker.mjs" to workerSource.asFile,
            "bundled-import.mjs" to importSource.asFile,
        ) + sqliteDistFiles.files.sortedBy { it.name }.map { file ->
            (if (file.name == "index.mjs") "sqlite3.mjs" else file.name) to file
        }
        val digest = MessageDigest.getInstance("SHA-256")
        for ((name, file) in files.sortedBy { it.first }) {
            digest.update(name.toByteArray())
            digest.update(0.toByte())
            digest.update(file.readBytes())
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }.take(12)

        val outRoot = sqliteWorkerDir.get().asFile
        outRoot.deleteRecursively()
        val outDir = File(outRoot, hash).apply { mkdirs() }
        for ((name, file) in files) {
            file.copyTo(File(outDir, name), overwrite = true)
        }

        val source = webSqliteConfigFile.get().asFile
        source.parentFile.mkdirs()
        source.writeText(
            """
            |// Generated by :webApp:bundleSqliteWorker; do not edit.
            |package org.btcmap.web
            |
            |internal const val WEB_SQLITE_WORKER_URL = "$hash/sqlite-worker.mjs"
            |""".trimMargin() + "\n",
        )
    }
}

kotlin.sourceSets.getByName("wasmJsMain").kotlin.srcDir(webBuildConfigDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(sqliteWorkerDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(bundlesDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(webMapStylesDir)
kotlin.sourceSets.getByName("wasmJsMain").resources.srcDir(webStartupStringsDir)

tasks.configureEach {
    if (name.startsWith("compile") && name.endsWith("KotlinWasmJs")) {
        dependsOn(generateWebBuildConfig, bundleSqliteWorker)
    }
}

tasks.named("wasmJsProcessResources") {
    dependsOn(bundleSqliteWorker, copyBundles, bundleWebMapStyles, generateWebStartupStrings)
}
