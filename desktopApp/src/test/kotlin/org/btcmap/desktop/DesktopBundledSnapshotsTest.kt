package org.btcmap.desktop

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.runBlocking
import org.btcmap.db.Database
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The prebuilt database must be on the desktop classpath: a fresh install
 * copies it instead of parsing snapshots. The JSON snapshots are web-only, so
 * they must not be packaged on desktop. Pin both facts here instead.
 */
class DesktopBundledSnapshotsTest {

    @Test
    fun jsonSnapshotsAreNotOnTheDesktopClasspath() {
        val classLoader = Thread.currentThread().contextClassLoader
        for (name in listOf(
            "bundled-places.json",
            "bundled-areas.json",
            "bundled-comments.json",
            "bundled-events.json",
        )) {
            assertNull(classLoader.getResource(name), "$name must be web-only")
        }
    }

    @Test
    fun bundledDatabaseIsOnTheClasspathAndMatchesTheCurrentSchema() = runBlocking {
        val name = Database.bundledFileName()
        val stream = Thread.currentThread().contextClassLoader.getResourceAsStream(name)
            ?: throw FileNotFoundException(name)
        val file = File.createTempFile("btcmap-bundled", ".sqlite").apply { deleteOnExit() }
        stream.use { input -> file.outputStream().use { input.copyTo(it) } }

        val conn = BundledSQLiteDriver().open(file.absolutePath)
        try {
            assertEquals(Database.VERSION, conn.queryLong("PRAGMA user_version;").toInt())
            assertEquals("ok", conn.queryString("PRAGMA integrity_check;"))

            val markers = mutableMapOf<String, String>()
            conn.prepare("SELECT pref_key, pref_value FROM pref;").use { statement ->
                while (statement.step()) {
                    markers[statement.getText(0)] = statement.getText(1)
                }
            }
            for (table in listOf("place", "event", "comment", "area")) {
                assertEquals(
                    "complete",
                    markers["${table}_seed_state"],
                    "$table seed marker is not complete",
                )
            }
            assertTrue(conn.queryLong("SELECT count(*) FROM place;") > 0)

            val fresh = Database(BundledSQLiteDriver(), ":memory:").apply { connect() }
            try {
                assertEquals(schemaObjects(fresh.conn), schemaObjects(conn))
            } finally {
                fresh.conn.close()
            }
        } finally {
            conn.close()
        }
    }

    private fun schemaObjects(conn: SQLiteConnection): List<String> {
        val objects = mutableListOf<String>()
        conn.prepare(
            """
            SELECT type, name, tbl_name, sql FROM sqlite_master
            WHERE name NOT LIKE 'sqlite_%'
            ORDER BY type, name;
            """.trimIndent(),
        ).use { statement ->
            while (statement.step()) {
                val sql = statement.getText(3).replace(Regex("\\s+"), " ").trim()
                objects.add("${statement.getText(0)}|${statement.getText(1)}|${statement.getText(2)}|$sql")
            }
        }
        return objects
    }

    private fun SQLiteConnection.queryLong(sql: String): Long =
        prepare(sql).use { statement ->
            statement.step()
            statement.getLong(0)
        }

    private fun SQLiteConnection.queryString(sql: String): String =
        prepare(sql).use { statement ->
            statement.step()
            statement.getText(0)
        }
}
