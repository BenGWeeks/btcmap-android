package org.btcmap.db

/**
 * The SQLite bound-variable limit for this platform, kept conservative enough
 * that a multi-row INSERT never exceeds it. Android 10 (minSdk 29) ships SQLite
 * with a limit of 999; sqlite-wasm 3.54 uses the modern default of 32766.
 */
internal expect val maxSqlVariables: Int
