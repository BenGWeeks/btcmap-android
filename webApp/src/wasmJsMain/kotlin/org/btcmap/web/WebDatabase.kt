package org.btcmap.web

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import kotlinx.coroutines.delay
import org.w3c.dom.Worker

/** Custom worker message ids start well above the driver's sequential ids. */
private const val IMPORT_ID_BASE = 1_000_000_000

/** Creates the module worker the database driver talks to. */
@JsFun("(url) => new Worker(url, { type: 'module' })")
private external fun createModuleWorker(url: String): Worker

/**
 * Releases the worker's OPFS locks when the page is hidden or cached for
 * back/forward navigation (for example while OAuth sends the tab through
 * openstreetmap.org), and reloads if the browser restores that cached page so
 * it starts with a fresh worker instead of the terminated one.
 */
@JsFun(
    """(worker) => {
    window.addEventListener('pagehide', () => {
        try {
            worker.terminate();
        } catch (_) {
        }
    });
    window.addEventListener('pageshow', (event) => {
        if (event.persisted) window.location.reload();
    });
}""",
)
private external fun installWorkerLifecycle(worker: Worker)

/** Records the worker's bundle-import progress/done/error messages. */
@JsFun(
    """(worker) => {
    if (!globalThis.__btcmapBundleImportsInstalled) {
        globalThis.__btcmapBundleImportsInstalled = true;
        globalThis.__btcmapBundleImports = {};
        worker.addEventListener('message', (event) => {
            const message = event.data;
            if (!message || typeof message.id !== 'number' || message.id < 1000000000) return;
            const data = message.data || {};
            if (data.kind !== 'bundleImport') return;
            globalThis.__btcmapBundleImports[message.id] = {
                status: message.error ? 'error' : data.status,
                imported: data.imported || 0,
                error: message.error || data.error || '',
            };
        });
    }
}""",
)
private external fun installBundleImportListener(worker: Worker)

/** Configures the prebuilt database to install for a fresh OPFS profile. */
@JsFun(
    """(worker, url, version) => {
    worker.postMessage({
        id: 2000000000,
        data: { cmd: 'configureSnapshot', url: url, version: version },
    });
}""",
)
private external fun configureSnapshot(worker: Worker, url: String, version: Int)

/** Starts a worker-side snapshot import. */
@JsFun(
    """(worker, id, url, bundle) => {
    worker.postMessage({
        id: id,
        data: { cmd: 'importBundle', url: url, bundle: bundle },
    });
}""",
)
private external fun postBundleImport(worker: Worker, id: Int, url: String, bundle: String)

/** Returns `status|imported|error` for an import, or an empty string if absent. */
@JsFun(
    """(id) => {
    const states = globalThis.__btcmapBundleImports;
    const state = states && states[id];
    if (!state) return '';
    return state.status + '|' + state.imported + '|' + state.error;
}""",
)
private external fun bundleImportState(id: Int): String

/**
 * The browser's SQLite: a Web Worker running `sqlite-wasm` over the OPFS
 * storage pool, which is what persists the database across reloads. A context
 * without OPFS (a private window) gets an in-memory database for that tab
 * instead, which works but is discarded when the tab closes.
 *
 * Bundled snapshots are imported by the worker itself rather than parsed and
 * bound through Kotlin/Wasm on the UI thread.
 */
class WebDatabase private constructor(
    private val worker: Worker,
    snapshotUrl: String,
    snapshotVersion: Int,
) : SQLiteDriver by WebWorkerSQLiteDriver(worker) {

    private var nextImportId = IMPORT_ID_BASE

    init {
        installBundleImportListener(worker)
        configureSnapshot(worker, snapshotUrl, snapshotVersion)
    }

    /**
     * Imports the named snapshot snapshot (`places`, `events`, `comments` or
     * `areas`) inside the worker and returns the number of rows imported,
     * reporting the running total through [onProgress].
     */
    suspend fun importBundle(
        bundle: String,
        url: String,
        onProgress: (Long) -> Unit = {},
    ): Long {
        val id = nextImportId++
        postBundleImport(worker, id, url, bundle)
        var lastReported = -1L
        while (true) {
            delay(50)
            val state = bundleImportState(id)
            if (state.isEmpty()) continue
            val parts = state.split('|', limit = 3)
            val status = parts[0]
            val imported = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            if (imported != lastReported && (status == "progress" || imported > 0)) {
                lastReported = imported
                onProgress(imported)
            }
            when (status) {
                "progress" -> Unit
                "done" -> return imported
                "error" -> throw IllegalStateException(parts.getOrNull(2).orEmpty())
            }
        }
    }

    companion object {
        fun create(snapshotUrl: String, snapshotVersion: Int): WebDatabase {
            val worker = createModuleWorker(WEB_SQLITE_WORKER_URL)
            installWorkerLifecycle(worker)
            return WebDatabase(
                worker = worker,
                snapshotUrl = snapshotUrl,
                snapshotVersion = snapshotVersion,
            )
        }
    }
}
