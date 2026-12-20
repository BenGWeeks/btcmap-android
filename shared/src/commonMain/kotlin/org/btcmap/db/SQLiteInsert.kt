package org.btcmap.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import kotlin.use

/**
 * Inserts [rows] with a multi-row `INSERT ... VALUES` statement, packing as many
 * rows per statement as [maxSqlVariables] allows.
 *
 * The web SQLite driver sends one worker message per statement step, so binding
 * many rows into one statement is the difference between thousands of
 * round-trips and a handful on a cold seed. Reusing the same prepared statement
 * for every full group avoids re-parsing the large placeholder SQL too.
 *
 * [prefix] is the part of the SQL before `VALUES`, including the column list.
 * [bindRow] binds one row starting at the zero-based [offset] parameter index.
 */
internal suspend fun <T> SQLiteConnection.insertRows(
    prefix: String,
    columnCount: Int,
    rows: List<T>,
    bindRow: (SQLiteStatement, Int, T) -> Unit,
) {
    if (rows.isEmpty()) return

    val rowsPerStatement = (maxSqlVariables / columnCount).coerceAtLeast(1)
    val fullGroups = rows.size / rowsPerStatement

    if (fullGroups > 0) {
        prepare("$prefix VALUES ${placeholders(rowsPerStatement, columnCount)};").use { stmt ->
            repeat(fullGroups) { group ->
                val start = group * rowsPerStatement
                for (index in 0 until rowsPerStatement) {
                    bindRow(stmt, index * columnCount, rows[start + index])
                }
                stmt.step()
                stmt.reset()
            }
        }
    }

    val remainder = rows.size % rowsPerStatement
    if (remainder > 0) {
        val start = fullGroups * rowsPerStatement
        prepare("$prefix VALUES ${placeholders(remainder, columnCount)};").use { stmt ->
            for (index in 0 until remainder) {
                bindRow(stmt, index * columnCount, rows[start + index])
            }
            stmt.step()
        }
    }
}

/** `(?, ?, …), (?, ?, …)` for [rows] rows of [columns] bound parameters. */
private fun placeholders(rows: Int, columns: Int): String = buildString {
    repeat(rows) { row ->
        if (row > 0) append(',')
        append('(')
        repeat(columns) { column ->
            if (column > 0) append(',')
            append('?')
        }
        append(')')
    }
}
