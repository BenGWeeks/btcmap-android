package org.btcmap.desktop

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.runBlocking
import org.btcmap.db.Database
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopHomeTest {

    private fun tempHome(): File =
        Files.createTempDirectory("btcmap-home").toFile().apply { deleteOnExit() }

    private fun createDatabaseAt(file: File, marker: String) = runBlocking {
        file.parentFile?.mkdirs()
        val db = Database(BundledSQLiteDriver(), file.absolutePath).apply { connect() }
        try {
            db.preference.upsert("marker", marker)
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun linuxUsesXdgDirectoriesAndIgnoresBtcmapHome() {
        val home = tempHome()
        val dataHome = File(home, "xdg-data")
        val cacheHome = File(home, "xdg-cache")
        val ignored = File(home, "btcmap-home")

        val desktopHome = DesktopHome(
            home = home,
            environment = mapOf(
                "XDG_DATA_HOME" to dataHome.path,
                "XDG_CACHE_HOME" to cacheHome.path,
                "BTCMAP_HOME" to ignored.path,
            ),
            osName = "Linux",
        )

        assertEquals(File(dataHome, "btcmap/btcmap.db"), desktopHome.databaseFile())
        assertEquals(File(cacheHome, "btcmap/map-cache/cache.db"), desktopHome.cacheFile())
        assertFalse(ignored.exists())
    }

    @Test
    fun linuxFallsBackToStandardXdgDefaults() {
        val home = tempHome()
        val desktopHome = DesktopHome(home = home, environment = emptyMap(), osName = "Linux")

        assertEquals(File(home, ".local/share/btcmap/btcmap.db"), desktopHome.databaseFile())
        assertEquals(File(home, ".cache/btcmap/map-cache/cache.db"), desktopHome.cacheFile())
    }

    @Test
    fun macAndWindowsUsePlatformDirectories() {
        val home = tempHome()
        val mac = DesktopHome(home = home, environment = emptyMap(), osName = "Mac OS X")
        assertEquals(
            File(home, "Library/Application Support/btcmap/btcmap.db"),
            mac.databaseFile(),
        )
        assertEquals(File(home, "Library/Caches/btcmap/map-cache/cache.db"), mac.cacheFile())

        val localAppData = File(home, "AppData/Local")
        val windows = DesktopHome(
            home = home,
            environment = mapOf("LOCALAPPDATA" to localAppData.path),
            osName = "Windows 11",
        )
        assertEquals(File(localAppData, "btcmap/btcmap.db"), windows.databaseFile())
        assertEquals(File(localAppData, "btcmap/map-cache/cache.db"), windows.cacheFile())
    }

    @Test
    fun migratesLegacyDatabaseAndCacheWhenCanonicalDatabaseIsMissing() = runBlocking {
        val home = tempHome()
        val dataHome = File(home, "xdg-data")
        val cacheHome = File(home, "xdg-cache")
        val legacy = File(home, ".btcmap")
        createDatabaseAt(File(legacy, "btcmap.db"), marker = "legacy")
        val legacyCacheEntry = File(legacy, "map-cache/cache.db").apply {
            parentFile.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }

        val desktopHome = DesktopHome(
            home = home,
            environment = mapOf(
                "XDG_DATA_HOME" to dataHome.path,
                "XDG_CACHE_HOME" to cacheHome.path,
            ),
            osName = "Linux",
        )

        val databaseFile = desktopHome.databaseFile()
        assertEquals(File(dataHome, "btcmap/btcmap.db"), databaseFile)
        assertTrue(databaseFile.isFile)
        assertFalse(File(legacy, "btcmap.db").exists())
        assertFalse(legacyCacheEntry.exists())

        val migratedCache = File(cacheHome, "btcmap/map-cache/cache.db")
        assertEquals(listOf<Byte>(1, 2, 3), migratedCache.readBytes().toList())

        val db = desktopHome.database()
        try {
            assertEquals("legacy", db.preference.select("marker"))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun migratesDatabaseSidecars() {
        val home = tempHome()
        val dataHome = File(home, "xdg-data")
        val legacy = File(home, ".btcmap").apply { mkdirs() }
        File(legacy, "btcmap.db").writeText("db")
        File(legacy, "btcmap.db-wal").writeText("wal")
        File(legacy, "btcmap.db-shm").writeText("shm")

        val desktopHome = DesktopHome(
            home = home,
            environment = mapOf("XDG_DATA_HOME" to dataHome.path),
            osName = "Linux",
        )

        val target = desktopHome.databaseFile()
        assertEquals("db", target.readText())
        assertEquals("wal", File(target.parentFile, "btcmap.db-wal").readText())
        assertEquals("shm", File(target.parentFile, "btcmap.db-shm").readText())
        assertFalse(File(legacy, "btcmap.db-wal").exists())
        assertFalse(File(legacy, "btcmap.db-shm").exists())
    }

    @Test
    fun doesNotTouchLegacyStateWhenCanonicalDatabaseExists() {
        val home = tempHome()
        val dataHome = File(home, "xdg-data")
        val canonical = File(dataHome, "btcmap/btcmap.db").apply {
            parentFile.mkdirs()
            writeText("canonical")
        }
        val legacy = File(home, ".btcmap/btcmap.db").apply {
            parentFile.mkdirs()
            writeText("legacy")
        }

        DesktopHome(
            home = home,
            environment = mapOf("XDG_DATA_HOME" to dataHome.path),
            osName = "Linux",
        )

        assertEquals("canonical", canonical.readText())
        assertEquals("legacy", legacy.readText())
    }

    @Test
    fun doesNotMigrateCacheWithoutALegacyDatabase() {
        val home = tempHome()
        val cacheHome = File(home, "xdg-cache")
        val legacyCache = File(home, ".btcmap/map-cache/cache.db").apply {
            parentFile.mkdirs()
            writeText("cache")
        }

        DesktopHome(
            home = home,
            environment = mapOf("XDG_CACHE_HOME" to cacheHome.path),
            osName = "Linux",
        )

        assertTrue(legacyCache.isFile)
        assertFalse(File(cacheHome, "btcmap/map-cache/cache.db").exists())
    }
}
