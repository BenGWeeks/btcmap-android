/**
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import sqlite3InitModule from './sqlite3.mjs';
import { importBundle } from './bundled-import.mjs';

let sqlite3 = null;
// The class the worker opens databases with: the OPFS pool's database class
// when the browser offers one, otherwise sqlite3's in-memory database. The
// SAH-pool VFS needs no COOP/COEP headers, unlike the plain OPFS VFS.
let Db = null;
// Why the database could not be opened, if it could not. Requests are answered
// with this instead of being left pending.
let initError = null;
// The connection the app opened, used by custom commands such as bundle import.
let activeDatabaseId = null;
// The OPFS pool helper (null when OPFS is unavailable) and the prebuilt
// snapshot the host configured for fresh installs.
let poolUtil = null;
let snapshotUrl = null;
let snapshotVersion = null;

const BUSY_MESSAGE = 'Could not open the local database. BTC Map is probably ' +
    'already open in another tab; close the other tabs and reload this page.';

// Maps to track active database connections and prepared statements by their unique IDs.
const databases = new Map(); // stores databaseId -> SQLiteDbObject
const statements = new Map(); // stores statementId -> SQLiteStatementObject
const statementSql = new Map(); // stores statementId -> trimmed SQL text
// Driver transaction state, so a worker-side import can wait for or defer
// concurrent Kotlin transactions rather than colliding with their BEGIN.
let driverInTransaction = false;
let bundleImportActive = false;
const pendingDuringImport = [];

// Counters to generate unique IDs for new database connections and statements.
let nextDatabaseId = 0;
let nextStatementId = 0;

function configureSnapshotRequest(id, requestData) {
    snapshotUrl = requestData.url || null;
    snapshotVersion = requestData.version ?? null;
}

function checkSnapshotChunk(chunk) {
    if (chunk.byteLength < 64) {
        throw new Error('Bundled database header is truncated');
    }
    const view = new DataView(chunk.buffer, chunk.byteOffset, chunk.byteLength);
    const version = view.getUint32(60, false);
    if (snapshotVersion != null && version !== snapshotVersion) {
        throw new Error(
            `Bundled database schema ${version} does not match ${snapshotVersion}`,
        );
    }
}

function sahPoolPath(fileName) {
    // The SAH pool normalizes SQLite open paths with URL parsing, so
    // importDb/unlink must use the same `/name` form.
    return new URL(fileName, 'file://localhost/').pathname;
}

async function installSnapshotIfNeeded(fileName) {
    if (!poolUtil || !snapshotUrl) return;
    const poolPath = sahPoolPath(fileName);
    if (poolUtil.getFileNames().includes(poolPath)) return;

    const started = performance.now();
    const response = await fetch(snapshotUrl);
    if (!response.ok) {
        throw new Error(`Could not fetch ${snapshotUrl}: ${response.status}`);
    }
    if (!response.body) throw new Error(`Empty response for ${snapshotUrl}`);
    const reader = response.body.getReader();
    let pendingHeader = new Uint8Array(0);
    let checkedHeader = false;
    let written = 0;
    await poolUtil.importDb(poolPath, async () => {
        while (true) {
            const { done, value } = await reader.read();
            if (done) return undefined;
            if (!checkedHeader) {
                if (pendingHeader.byteLength === 0 && value.byteLength >= 64) {
                    checkSnapshotChunk(value);
                    checkedHeader = true;
                    written += value.byteLength;
                    return value;
                }
                const combined = new Uint8Array(pendingHeader.byteLength + value.byteLength);
                combined.set(pendingHeader);
                combined.set(value, pendingHeader.byteLength);
                pendingHeader = combined;
                if (pendingHeader.byteLength < 64) continue;
                checkSnapshotChunk(pendingHeader);
                checkedHeader = true;
                const chunk = pendingHeader;
                pendingHeader = new Uint8Array(0);
                written += chunk.byteLength;
                return chunk;
            }
            written += value.byteLength;
            return value;
        }
    });
    console.info(
        'btcmap: imported bundled database',
        written,
        'bytes in',
        Math.round(performance.now() - started),
        'ms',
    );
}

async function openRequest(id, requestData) {
    try {
        try {
            await installSnapshotIfNeeded(requestData.fileName);
        } catch (error) {
            // A missing, mismatched or interrupted snapshot must not prevent
            // the app from opening an empty database and using JSON seeding.
            console.warn('btcmap: using JSON snapshots instead of prebuilt database', error);
            if (poolUtil) {
                try {
                    const poolPath = sahPoolPath(requestData.fileName);
                    if (poolUtil.getFileNames().includes(poolPath)) {
                        poolUtil.unlink(poolPath);
                    }
                } catch {
                    // Best effort cleanup of a failed import.
                }
            }
        }
        const newDatabaseId = nextDatabaseId++;
        const newDatabase = new Db(requestData.fileName);
        databases.set(newDatabaseId, newDatabase);
        activeDatabaseId = newDatabaseId;
        postMessage({'id': id, data: {'databaseId': newDatabaseId}});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function prepareRequest(id, requestData) {
    try {
        const newStatementId = nextStatementId++;
        const resultData = {
            'statementId': newStatementId,
            'parameterCount': 0,
            'columnNames': []
        };
        const database = databases.get(requestData.databaseId);
        if (!database) {
            postMessage({'id': id, error: "Invalid database ID: " + requestData.databaseId});
            return;
        }
        const statement = database.prepare(requestData.sql);
        statements.set(newStatementId, statement);
        statementSql.set(newStatementId, (requestData.sql || '').trim());
        resultData.parameterCount = sqlite3.capi.sqlite3_bind_parameter_count(statement);
        for (let i = 0; i < statement.columnCount; i++) {
            resultData.columnNames.push(sqlite3.capi.sqlite3_column_name(statement, i));
        }
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function stepRequest(id, requestData) {
    const statement = statements.get(requestData.statementId);
    if (!statement) {
        postMessage({'id': id, error: "Invalid statement ID: " + requestData.statementId});
        return;
    }
    try {
        const resultData = {
            'rows': [],
            'columnTypes': []
        };
        statement.reset();
        statement.clearBindings();
        for (let i = 0; i < requestData.bindings.length; i++) {
            statement.bind(i + 1, requestData.bindings[i]);
        }
        while (statement.step()) {
            if (!resultData.columnTypes.length) {
                for (let i = 0; i < statement.columnCount; i++) {
                    resultData.columnTypes.push(sqlite3.capi.sqlite3_column_type(statement, i));
                }
            }
            resultData.rows.push(statement.get([]));
        }
        const sql = statementSql.get(requestData.statementId) || '';
        if (isBeginSql(sql)) {
            driverInTransaction = true;
        } else if (isEndSql(sql)) {
            driverInTransaction = false;
        }
        postMessage({'id': id, data: resultData});
    } catch (error) {
        postMessage({'id': id, error: error.message});
    }
}

function closeRequest(id, requestData) {
    if (requestData.statementId !== undefined && requestData.statementId != null) {
        const statement = statements.get(requestData.statementId);
        if (!statement) {
            postMessage({'id': id, error: "Invalid statement ID: " + requestData.statementId});
            return;
        }
        try {
            statement.finalize();
            statements.delete(requestData.statementId);
            statementSql.delete(requestData.statementId);
        } catch (error) {
            postMessage({'id': id, error: error.message});
        }
    }

    if (requestData.databaseId !== undefined && requestData.databaseId != null) {
        const database = databases.get(requestData.databaseId);
        if (!database) {
            postMessage({'id': id, error: "Invalid database ID: " + requestData.databaseId});
            return;
        }
        try {
            database.close();
            databases.delete(requestData.databaseId);
            if (activeDatabaseId === requestData.databaseId) activeDatabaseId = null;
        } catch (error) {
            postMessage({'id': id, error: error.message});
        }
    }
}


function activeDatabase() {
    if (activeDatabaseId != null) {
        const database = databases.get(activeDatabaseId);
        if (database) return database;
    }
    let latest = null;
    for (const database of databases.values()) latest = database;
    return latest;
}

function isBeginSql(sql) {
    return /^BEGIN\b/i.test(sql);
}

function isEndSql(sql) {
    if (/^ROLLBACK\s+TO\b/i.test(sql)) return false;
    return /^(COMMIT|END|ROLLBACK)\b/i.test(sql);
}

function isReadSql(sql) {
    return /^(SELECT|PRAGMA|EXPLAIN|VALUES)\b/i.test(sql);
}

// While a bundle import holds its single transaction open, reads may still run
// on the same connection (they see the batch rows just inserted), but writes
// are queued until the import finishes so they cannot join or disturb it.
function isBlockedWhileImporting(requestMsg) {
    if (!requestMsg || !requestMsg.data) return false;
    const data = requestMsg.data;
    if (data.cmd === 'prepare') {
        return !isReadSql((data.sql || '').trim());
    }
    if (data.cmd === 'step') {
        return !isReadSql((statementSql.get(data.statementId) || '').trim());
    }
    return false;
}

// Runs a bundled snapshot import entirely inside this worker: fetch, JSON
// parse, field mapping and prepared-statement inserts never touch the UI
// thread or go through thousands of driver messages.
async function handleBundleImport(id, requestData) {
    let outcome;
    try {
        // Let an already-open Kotlin transaction finish first. Its writes are
        // held in pendingDuringImport while the import runs, so the import's
        // own transaction can never collide with it.
        while (driverInTransaction) {
            await new Promise((resolve) => setTimeout(resolve, 0));
        }
        bundleImportActive = true;
        const database = activeDatabase();
        if (!database) throw new Error('Database is not open');
        const imported = await importBundle({
            db: database,
            bundle: requestData.bundle,
            url: requestData.url,
            onProgress: (count) => postMessage({
                id,
                data: { kind: 'bundleImport', status: 'progress', imported: count },
            }),
        });
        outcome = { status: 'done', imported };
    } catch (error) {
        outcome = {
            status: 'error',
            imported: 0,
            error: error && error.message ? error.message : String(error),
        };
    } finally {
        bundleImportActive = false;
        const queued = pendingDuringImport.splice(0);
        for (const message of queued) {
            handleMessage({ data: message });
        }
    }
    postMessage({
        id,
        data: { kind: 'bundleImport', ...outcome },
    });
}

// A map that links command names (strings) to their respective handler functions.
const commandMap = {
    'open': openRequest,
    'prepare': prepareRequest,
    'step': stepRequest,
    'close': closeRequest,
    'configureSnapshot': configureSnapshotRequest,
};

function handleMessage(e) {
    const requestMsg = e.data;
    if (bundleImportActive && isBlockedWhileImporting(requestMsg)) {
        pendingDuringImport.push(requestMsg);
        return;
    }
    if (!Object.hasOwn(requestMsg, 'data') && requestMsg.data == null) {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, missing 'data'."}
        );
        return;
    }
    if (!Object.hasOwn(requestMsg.data, 'cmd') && requestMsg.data.cmd == null) {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, missing 'cmd'."}
        );
        return;
    }
    const command = requestMsg.data.cmd;
    if (command === 'importBundle') {
        handleBundleImport(requestMsg.id, requestMsg.data);
        return;
    }
    const requestHandler = commandMap[command];
    if (requestHandler) {
        requestHandler(requestMsg.id, requestMsg.data);
    } else {
        postMessage(
            {'id': requestMsg.id, 'error': "Invalid request, unknown command: '" + command + "'."}
        );
    }
}

const messageQueue = [];
onmessage = (e) => {
    if (Db) {
        handleMessage(e);
    } else if (initError) {
        postMessage({'id': e.data?.id, 'error': initError});
    } else {
        messageQueue.push(e);
    }
};

/**
 * Answers every queued request with [initError], so the host's database open
 * fails with a message instead of waiting forever.
 */
function failQueuedRequests() {
    while (messageQueue.length > 0) {
        postMessage({'id': messageQueue.shift().data?.id, 'error': initError});
    }
}

/**
 * Whether this context can open an OPFS database. Private windows (Firefox
 * among them) reject the directory lookup even though the API exists, and
 * those get an in-memory database instead of a shared, locked one.
 */
async function hasOpfs() {
    try {
        if (!navigator.storage || !navigator.storage.getDirectory) return false;
        await navigator.storage.getDirectory();
        return true;
    } catch {
        return false;
    }
}

function isPoolBusyError(error) {
    if (!error) return false;
    const name = String(error.name || '');
    const message = String(error.message || error);
    return name === 'NoModificationAllowedError' ||
        name === 'InvalidStateError' ||
        /lock|busy|in use|already open|access handle/i.test(message);
}

function sleep(ms) {
    return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Installs the single-tab OPFS pool, retrying briefly while a previous page
 * or worker is still releasing its handles (notably during a reload or an OAuth
 * redirect back to the app). `preserveOnInitFailure` keeps the stored database
 * intact when an attempt fails, so the retry or the next page load can open it.
 */
async function openOpfsPool() {
    const attempts = 5;
    let lastError;
    for (let attempt = 0; attempt < attempts; attempt++) {
        try {
            return await sqlite3.installOpfsSAHPoolVfs({
                name: 'btcmap-sahpool',
                preserveOnInitFailure: true,
                forceReinitIfPreviouslyFailed: true,
            });
        } catch (error) {
            lastError = error;
            if (!isPoolBusyError(error) || attempt === attempts - 1) throw error;
            console.info(
                'btcmap: OPFS database is busy, retrying',
                attempt + 1,
                error,
            );
            await sleep(200 * (attempt + 1));
        }
    }
    throw lastError;
}

sqlite3InitModule().then(async instance => {
    sqlite3 = instance;
    if (await hasOpfs()) {
        try {
            poolUtil = await openOpfsPool();
            Db = poolUtil.OpfsSAHPoolDb;
        } catch (error) {
            console.warn('btcmap: could not open the OPFS database', error);
            if (isPoolBusyError(error)) {
                // The pool is single-tab: a second tab (or a page still in
                // back/forward cache) cannot share it. Refuse to start rather
                // than silently writing to a throwaway in-memory database
                // while another page holds the real one.
                initError = BUSY_MESSAGE;
                failQueuedRequests();
                return;
            }
            // OPFS exists but is unusable here (for example a private window
            // or a browser whose sync access handles are blocked). Fall back
            // to the same per-tab in-memory database as a browser without OPFS.
            console.info('btcmap: OPFS unavailable, using an in-memory database');
            poolUtil = null;
            Db = sqlite3.oo1.DB;
        }
    } else {
        // No OPFS at all: a private window, or a browser that does not offer
        // it. Every tab gets its own in-memory database, so there is nothing
        // to lock, and the app re-seeds from the CDN on the next start.
        console.info('btcmap: no OPFS, using an in-memory database');
        Db = sqlite3.oo1.DB;
    }
    while (messageQueue.length > 0) {
        handleMessage(messageQueue.shift());
    }
}).catch(error => {
    console.error('sqlite worker failed:', error);
    initError = 'Could not load the local database: ' + error;
    failQueuedRequests();
});
