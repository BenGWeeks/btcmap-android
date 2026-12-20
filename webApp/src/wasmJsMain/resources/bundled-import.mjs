/**
 * Imports a bundled snapshot directly inside the SQLite worker.
 *
 * The Kotlin/Wasm seed path has to decode every JSON object, normalize fields
 * and marshal thousands of bound values across postMessage; on mobile that
 * dominated the cold sync. Here the worker fetches the snapshot, parses it
 * with the JS engine's native JSON parser, maps rows to their storage columns
 * and inserts them with prepared statements, keeping the UI thread free.
 */

const PLACES = {
    table: 'place',
    marker: 'place_seed_state',
    batchSize: 500,
    columns: 23,
    insertPrefix:
        'INSERT OR REPLACE INTO place (id, updated_at, lat, lon, icon, name, ' +
        'localized_name, verified_at, address, opening_hours, phone, website, ' +
        'email, twitter, facebook, instagram, line, required_app_url, ' +
        'boosted_until, comments, telegram, osm_id, deleted_at)',
    map: mapPlace,
    before: (db) => {
        db.exec('DROP INDEX IF EXISTS place_updated_at;');
        db.exec('DROP INDEX IF EXISTS place_osm_id;');
        db.exec('DROP INDEX IF EXISTS place_bounds;');
    },
    after: (db) => {
        db.exec('CREATE INDEX IF NOT EXISTS place_updated_at ON place(julianday(updated_at));');
        db.exec('CREATE INDEX IF NOT EXISTS place_osm_id ON place(osm_id);');
        db.exec('CREATE INDEX IF NOT EXISTS place_bounds ON place(lat, lon);');
    },
};

const EVENTS = {
    table: 'event',
    marker: 'event_seed_state',
    batchSize: 200,
    columns: 12,
    insertPrefix:
        'INSERT OR REPLACE INTO event (id, lat, lon, name, website, type, ' +
        'description, starts_at, ends_at, place_osm_id, updated_at, deleted_at)',
    map: mapEvent,
};

const COMMENTS = {
    table: 'comment',
    marker: 'comment_seed_state',
    batchSize: 200,
    columns: 7,
    insertPrefix:
        'INSERT OR REPLACE INTO comment (id, place_id, comment, created_at, ' +
        'updated_at, deleted_at, user_id)',
    map: mapComment,
};

const AREAS = {
    table: 'area',
    marker: 'area_seed_state',
    batchSize: 25,
    columns: 18,
    insertPrefix:
        'INSERT OR REPLACE INTO area (id, name, type, url_alias, icon, ' +
        'icon_wide, website_url, description, bbox_west, bbox_south, bbox_east, ' +
        'bbox_north, geo_json, updated_at, deleted_at, localized_name, ' +
        'localized_description, verified_at)',
    map: mapArea,
};

export const BUNDLES = {
    places: PLACES,
    events: EVENTS,
    comments: COMMENTS,
    areas: AREAS,
};

const INSTANT_RE = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.(\d+))?)?(Z|[+-]\d{2}:?\d{2})$/;
const DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

function requiredString(row, field) {
    const value = row[field];
    if (typeof value !== 'string') throw new Error(`Invalid '${field}' in ${row && row.id}`);
    return value;
}

function requiredNumber(row, field) {
    const value = row[field];
    if (typeof value !== 'number' || !Number.isFinite(value)) {
        throw new Error(`Invalid '${field}' in ${row && row.id}`);
    }
    return value;
}

function requiredLong(row, field) {
    const value = row[field];
    if (typeof value !== 'number' || !Number.isInteger(value)) {
        throw new Error(`Invalid '${field}' in ${row && row.id}`);
    }
    return value;
}

function nonBlank(value) {
    return typeof value === 'string' && value.trim() !== '' ? value : null;
}

function jsonObjectOrNull(value) {
    if (value === null || value === undefined) return null;
    if (typeof value === 'string') return value;
    if (typeof value !== 'object' || Array.isArray(value)) {
        throw new Error('Expected a JSON object');
    }
    return JSON.stringify(value);
}

function normalizeUrl(value) {
    if (typeof value !== 'string' || value.trim() === '') return null;
    const schemeEnd = value.indexOf('://');
    if (schemeEnd <= 0) return null;
    const scheme = value.slice(0, schemeEnd).toLowerCase();
    if (scheme !== 'http' && scheme !== 'https') return null;
    try {
        return new URL(value).toString();
    } catch {
        return null;
    }
}

function pad2(value) {
    return String(value).padStart(2, '0');
}

function normalizeInstant(value, field) {
    if (typeof value !== 'string') {
        throw new Error(`Invalid '${field}' in bundle`);
    }
    const match = INSTANT_RE.exec(value);
    if (!match) throw new Error(`Invalid '${field}' in bundle: ${value}`);
    const year = Number(match[1]);
    const month = Number(match[2]);
    const day = Number(match[3]);
    const hour = Number(match[4]);
    const minute = Number(match[5]);
    const second = match[6] === undefined ? 0 : Number(match[6]);
    let epoch = Date.UTC(year, month - 1, day, hour, minute, second);
    if (!Number.isFinite(epoch)) throw new Error(`Invalid '${field}' in bundle`);
    const zone = match[8];
    if (zone !== 'Z') {
        const sign = zone[0] === '-' ? -1 : 1;
        const digits = zone.slice(1).replace(':', '');
        const offsetMinutes =
            Number(digits.slice(0, 2)) * 60 + Number(digits.slice(2, 4));
        epoch -= sign * offsetMinutes * 60000;
    }
    const date = new Date(epoch);
    const base =
        `${date.getUTCFullYear()}-${pad2(date.getUTCMonth() + 1)}-${pad2(date.getUTCDate())}` +
        `T${pad2(date.getUTCHours())}:${pad2(date.getUTCMinutes())}:${pad2(date.getUTCSeconds())}`;
    const fraction = (match[7] || '').replace(/0+$/, '');
    return base + (fraction ? '.' + fraction : '') + 'Z';
}

function normalizeInstantOrNull(value) {
    if (typeof value !== 'string' || value.trim() === '') return null;
    try {
        return normalizeInstant(value, 'timestamp');
    } catch {
        return null;
    }
}

function normalizeVerifiedInstant(value) {
    if (typeof value !== 'string' || value.trim() === '') return null;
    if (value.includes('T')) return normalizeInstantOrNull(value);
    if (!DATE_RE.test(value)) return null;
    const epoch = Date.parse(value + 'T00:00:00Z');
    if (Number.isNaN(epoch)) return null;
    return value + 'T00:00:00Z';
}

function normalizeVerifiedDate(value) {
    if (typeof value !== 'string' || !DATE_RE.test(value)) return null;
    return Number.isNaN(Date.parse(value + 'T00:00:00Z')) ? null : value;
}

function geoJsonOrNull(value) {
    if (value === null || value === undefined) return null;
    if (typeof value === 'string') {
        const trimmed = value.trimStart();
        if (!trimmed.startsWith('{') && !trimmed.startsWith('[')) {
            throw new Error('Invalid geo_json in area');
        }
        return value;
    }
    if (typeof value === 'object') return JSON.stringify(value);
    throw new Error('Invalid geo_json in area');
}

export function mapPlace(row) {
    return [
        requiredLong(row, 'id'),
        normalizeInstant(row.updated_at, 'updated_at'),
        requiredNumber(row, 'lat'),
        requiredNumber(row, 'lon'),
        requiredString(row, 'icon'),
        nonBlank(row.name),
        jsonObjectOrNull(row.localized_name),
        normalizeVerifiedInstant(row.verified_at),
        nonBlank(row.address),
        nonBlank(row.opening_hours),
        nonBlank(row.phone),
        normalizeUrl(row.website),
        nonBlank(row.email),
        normalizeUrl(row.twitter),
        normalizeUrl(row.facebook),
        normalizeUrl(row.instagram),
        normalizeUrl(row.line),
        normalizeUrl(row.required_app_url),
        normalizeInstantOrNull(row.boosted_until),
        row.comments === null || row.comments === undefined
            ? null
            : requiredLong(row, 'comments'),
        normalizeUrl(row.telegram),
        nonBlank(row.osm_id),
        normalizeInstantOrNull(row.deleted_at),
    ];
}

export function mapComment(row) {
    return [
        requiredLong(row, 'id'),
        requiredLong(row, 'place_id'),
        requiredString(row, 'text'),
        normalizeInstant(row.created_at, 'created_at'),
        normalizeInstant(row.updated_at, 'updated_at'),
        normalizeInstantOrNull(row.deleted_at),
        row.user_id === null || row.user_id === undefined
            ? null
            : requiredLong(row, 'user_id'),
    ];
}

export function mapEvent(row) {
    return [
        requiredLong(row, 'id'),
        requiredNumber(row, 'lat'),
        requiredNumber(row, 'lon'),
        requiredString(row, 'name'),
        normalizeUrl(row.website),
        nonBlank(row.type) || 'other',
        nonBlank(row.description),
        normalizeInstant(row.starts_at, 'starts_at'),
        row.ends_at === null || row.ends_at === undefined
            ? null
            : normalizeInstant(row.ends_at, 'ends_at'),
        nonBlank(row.place_osm_id),
        normalizeInstant(row.updated_at, 'updated_at'),
        normalizeInstantOrNull(row.deleted_at),
    ];
}

export function mapArea(row) {
    let bbox = [null, null, null, null];
    if (Array.isArray(row.bbox) && row.bbox.length === 4) {
        if (row.bbox.every((value) => typeof value === 'number' && Number.isFinite(value))) {
            bbox = row.bbox;
        }
    }
    return [
        requiredLong(row, 'id'),
        requiredString(row, 'name'),
        requiredString(row, 'type'),
        requiredString(row, 'url_alias'),
        nonBlank(row.icon),
        nonBlank(row.icon_wide),
        requiredString(row, 'website_url'),
        nonBlank(row.description),
        bbox[0],
        bbox[1],
        bbox[2],
        bbox[3],
        geoJsonOrNull(row.geo_json),
        normalizeInstant(row.updated_at, 'updated_at'),
        normalizeInstantOrNull(row.deleted_at),
        jsonObjectOrNull(row.localized_name),
        jsonObjectOrNull(row.localized_description),
        normalizeVerifiedDate(row.verified_at),
    ];
}

function queryValue(db, sql, bindings = []) {
    const stmt = db.prepare(sql);
    try {
        if (bindings.length > 0) stmt.bind(bindings);
        if (!stmt.step()) return null;
        return stmt.get([])[0];
    } finally {
        stmt.finalize();
    }
}

function execute(db, sql, bindings = []) {
    const stmt = db.prepare(sql);
    try {
        if (bindings.length > 0) stmt.bind(bindings);
        stmt.step();
    } finally {
        stmt.finalize();
    }
}

function setMarker(db, key, value) {
    execute(
        db,
        'INSERT OR REPLACE INTO pref (pref_key, pref_value) VALUES (?, ?)',
        [key, value],
    );
}

function deleteMarker(db, key) {
    execute(db, 'DELETE FROM pref WHERE pref_key = ?', [key]);
}

function batchInsertSql(config, rowCount) {
    const row = '(' + Array(config.columns).fill('?').join(',') + ')';
    return `${config.insertPrefix} VALUES ${Array(rowCount).fill(row).join(',')}`;
}

function insertBatch(stmt, rows) {
    if (rows.length === 0) return;
    // One multi-row statement per batch instead of one step per row; the whole
    // snapshot commits once at the end to avoid a slow OPFS commit per batch.
    stmt.bind(rows.flat());
    stmt.step();
    stmt.reset();
}

function yieldToWorker() {
    return new Promise((resolve) => setTimeout(resolve, 0));
}

export async function importBundle({
    db,
    bundle,
    url,
    onProgress = () => {},
    fetchImpl = fetch,
    yieldImpl = yieldToWorker,
}) {
    const config = BUNDLES[bundle];
    if (!config) throw new Error(`Unknown bundle '${bundle}'`);

    const marker = queryValue(
        db,
        'SELECT pref_value FROM pref WHERE pref_key = ?',
        [config.marker],
    );
    if (marker === 'complete') return 0;
    if (marker === 'in_progress') {
        db.exec(`DELETE FROM ${config.table};`);
    } else {
        const count = queryValue(db, `SELECT count(*) FROM ${config.table};`);
        if (Number(count) > 0) {
            setMarker(db, config.marker, 'complete');
            return 0;
        }
    }

    setMarker(db, config.marker, 'in_progress');
    let fullStmt = null;
    let remainderStmt = null;
    let imported = 0;
    let transactionOpen = false;
    try {
        const response = await fetchImpl(url);
        if (!response.ok) {
            throw new Error(`Could not fetch ${url}: ${response.status}`);
        }
        const rows = await response.json();
        if (!Array.isArray(rows)) throw new Error(`Snapshot ${url} is not an array`);

        db.exec('BEGIN TRANSACTION;');
        transactionOpen = true;
        if (config.before) config.before(db);

        let batch = [];
        for (const row of rows) {
            batch.push(config.map(row));
            if (batch.length >= config.batchSize) {
                if (!fullStmt) {
                    fullStmt = db.prepare(batchInsertSql(config, config.batchSize));
                }
                insertBatch(fullStmt, batch);
                imported += batch.length;
                batch = [];
                onProgress(imported);
                await yieldImpl();
            }
        }
        if (batch.length > 0) {
            remainderStmt = db.prepare(batchInsertSql(config, batch.length));
            insertBatch(remainderStmt, batch);
            imported += batch.length;
            onProgress(imported);
            await yieldImpl();
        }
        if (fullStmt) fullStmt.finalize();
        fullStmt = null;
        if (remainderStmt) remainderStmt.finalize();
        remainderStmt = null;

        if (imported > 0) {
            setMarker(db, config.marker, 'complete');
        } else {
            deleteMarker(db, config.marker);
        }
        db.exec('COMMIT;');
        transactionOpen = false;
        return imported;
    } catch (error) {
        for (const stmt of [fullStmt, remainderStmt]) {
            if (stmt) {
                try {
                    stmt.finalize();
                } catch {
                    // Ignore cleanup failures.
                }
            }
        }
        if (transactionOpen) {
            try {
                db.exec('ROLLBACK;');
            } catch {
                // Ignore cleanup failures.
            }
        }
        try {
            db.exec(`DELETE FROM ${config.table};`);
            deleteMarker(db, config.marker);
        } catch {
            // Best effort: a failed seed is retried on the next launch.
        }
        throw error;
    } finally {
        if (config.after) {
            try {
                config.after(db);
            } catch (error) {
                console.error('btcmap: could not recreate indexes after seed', error);
            }
        }
    }
}
