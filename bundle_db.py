#!/usr/bin/env python3
"""Builds the prebuilt SQLite snapshot installed by fresh app installs.

Every host can start from this file instead of parsing the bundled JSON
snapshots and inserting every row on the device: the browser streams it into
OPFS with sqlite-wasm's ``importDb()``, and Android and desktop copy it into
their database directory before opening SQLite. The schema matches
``Database.VERSION`` and the four seed markers are set to ``complete`` so the
first sync only pulls the small API deltas.

Run:

    python3 bundle_db.py

The output is ``app/src/main/assets/bundled-<version>.sqlite``, shared by the
Android assets, the desktop resources and the web bundle.
"""

import json
import re
import sys
import urllib.parse
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DATABASE_KT = ROOT / "shared/src/commonMain/kotlin/org/btcmap/db/Database.kt"
JSON_DIR = ROOT / "webApp/src/wasmJsMain/resources/bundles"
OUTPUT_DIR = ROOT / "app/src/main/assets"

BUNDLE_FILES = {
    "places": "bundled-places.json",
    "events": "bundled-events.json",
    "comments": "bundled-comments.json",
    "areas": "bundled-areas.json",
}

INSTANT_RE = re.compile(
    r"^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})"
    r"(?::(\d{2})(?:\.(\d+))?)?"
    r"(?:Z|[+-]\d{2}:?\d{2})$"
)
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")

SCHEMA = """
CREATE TABLE place (
    id INTEGER PRIMARY KEY NOT NULL,
    updated_at TEXT NOT NULL,
    lat REAL NOT NULL,
    lon REAL NOT NULL,
    icon TEXT NOT NULL,
    name TEXT,
    localized_name TEXT,
    verified_at TEXT,
    address TEXT,
    opening_hours TEXT,
    phone TEXT,
    website TEXT,
    email TEXT,
    twitter TEXT,
    facebook TEXT,
    instagram TEXT,
    line TEXT,
    required_app_url TEXT,
    boosted_until TEXT,
    comments INTEGER,
    telegram TEXT,
    osm_id TEXT,
    deleted_at TEXT
);
CREATE TABLE event (
    id INTEGER PRIMARY KEY NOT NULL,
    lat REAL NOT NULL,
    lon REAL NOT NULL,
    name TEXT NOT NULL,
    website TEXT,
    type TEXT NOT NULL DEFAULT 'other',
    description TEXT,
    starts_at TEXT NOT NULL,
    ends_at TEXT,
    place_osm_id TEXT,
    updated_at TEXT NOT NULL,
    deleted_at TEXT,
    submitted_by_id INTEGER,
    submitted_by_name TEXT
);
CREATE TABLE comment (
    id INTEGER PRIMARY KEY NOT NULL,
    place_id INTEGER NOT NULL,
    comment TEXT NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    deleted_at TEXT,
    user_id INTEGER
);
CREATE TABLE area (
    id INTEGER PRIMARY KEY NOT NULL,
    name TEXT NOT NULL,
    type TEXT NOT NULL,
    url_alias TEXT NOT NULL,
    icon TEXT,
    icon_wide TEXT,
    website_url TEXT NOT NULL,
    description TEXT,
    bbox_west REAL,
    bbox_south REAL,
    bbox_east REAL,
    bbox_north REAL,
    geo_json TEXT,
    updated_at TEXT NOT NULL,
    deleted_at TEXT,
    localized_name TEXT,
    localized_description TEXT,
    verified_at TEXT
);
CREATE TABLE note (
    id INTEGER PRIMARY KEY NOT NULL,
    lat REAL NOT NULL,
    lon REAL NOT NULL,
    text TEXT NOT NULL,
    icon TEXT NOT NULL DEFAULT 'notes',
    is_public INTEGER NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    deleted_at TEXT
);
CREATE TABLE pref (
    pref_key TEXT PRIMARY KEY NOT NULL,
    pref_value TEXT NOT NULL
);
CREATE INDEX comment_place_id_created_at ON comment(place_id, julianday(created_at) DESC, id DESC);
CREATE INDEX comment_updated_at ON comment(julianday(updated_at));
CREATE INDEX IF NOT EXISTS place_updated_at ON place(julianday(updated_at));
CREATE INDEX IF NOT EXISTS place_osm_id ON place(osm_id);
CREATE INDEX IF NOT EXISTS place_bounds ON place(lat, lon);
CREATE INDEX event_updated_at ON event(julianday(updated_at));
CREATE INDEX event_bounds ON event(lat, lon);
CREATE INDEX area_updated_at ON area(julianday(updated_at));
CREATE INDEX IF NOT EXISTS note_updated_at ON note(julianday(updated_at));
"""


def database_version() -> int:
    text = DATABASE_KT.read_text()
    match = re.search(r"const\s+val\s+VERSION\s*=\s*(\d+)", text)
    if not match:
        raise RuntimeError(f"Could not find Database.VERSION in {DATABASE_KT}")
    return int(match.group(1))


def non_blank(value) -> str | None:
    return value if isinstance(value, str) and value.strip() else None


def json_object_or_null(value) -> str | None:
    if value is None:
        return None
    if isinstance(value, str):
        return value
    if not isinstance(value, dict):
        raise RuntimeError(f"expected a JSON object, got {type(value).__name__}")
    return json.dumps(value, separators=(",", ":"), ensure_ascii=False)


def normalize_url(value) -> str | None:
    """Matches the web worker's basic HTTP(S) URL filter."""
    if not isinstance(value, str) or not value.strip():
        return None
    scheme_end = value.find("://")
    if scheme_end <= 0:
        return None
    scheme = value[:scheme_end].lower()
    if scheme not in ("http", "https"):
        return None
    try:
        parsed = urllib.parse.urlsplit(value)
        if not parsed.netloc:
            return None
        path = parsed.path or "/"
        return urllib.parse.urlunsplit(
            (scheme, parsed.netloc.lower(), path, parsed.query, parsed.fragment)
        )
    except ValueError:
        return None


def valid_instant(value, field: str) -> str:
    if not isinstance(value, str) or not INSTANT_RE.match(value):
        raise RuntimeError(f"invalid '{field}': {value!r}")
    return value


def instant_or_null(value) -> str | None:
    if value is None or (isinstance(value, str) and not value.strip()):
        return None
    return value if isinstance(value, str) and INSTANT_RE.match(value) else None


def verified_instant_or_null(value) -> str | None:
    value = non_blank(value)
    if value is None:
        return None
    if "T" in value:
        return value if INSTANT_RE.match(value) else None
    if not DATE_RE.match(value):
        return None
    return f"{value}T00:00:00Z"


def verified_date_or_null(value) -> str | None:
    value = non_blank(value)
    if value is None or not DATE_RE.match(value):
        return None
    return value


def geo_json_or_null(value):
    if value is None:
        return None
    if isinstance(value, str):
        if not value.lstrip().startswith(("{", "[")):
            raise RuntimeError(f"invalid geo_json: {value!r}")
        return value
    if isinstance(value, dict):
        return json.dumps(value, separators=(",", ":"), ensure_ascii=False)
    raise RuntimeError(f"invalid geo_json: {value!r}")


def map_place(row: dict) -> tuple:
    comments = row.get("comments")
    if comments is not None and (not isinstance(comments, int) or isinstance(comments, bool)):
        raise RuntimeError(f"invalid place comments: {comments!r}")
    return (
        row["id"],
        valid_instant(row["updated_at"], "updated_at"),
        row["lat"],
        row["lon"],
        row["icon"],
        non_blank(row.get("name")),
        json_object_or_null(row.get("localized_name")),
        verified_instant_or_null(row.get("verified_at")),
        non_blank(row.get("address")),
        non_blank(row.get("opening_hours")),
        non_blank(row.get("phone")),
        normalize_url(row.get("website")),
        non_blank(row.get("email")),
        normalize_url(row.get("twitter")),
        normalize_url(row.get("facebook")),
        normalize_url(row.get("instagram")),
        normalize_url(row.get("line")),
        normalize_url(row.get("required_app_url")),
        instant_or_null(row.get("boosted_until")),
        comments,
        normalize_url(row.get("telegram")),
        non_blank(row.get("osm_id")),
        instant_or_null(row.get("deleted_at")),
    )


def map_comment(row: dict) -> tuple:
    user_id = row.get("user_id")
    if user_id is not None and (not isinstance(user_id, int) or isinstance(user_id, bool)):
        raise RuntimeError(f"invalid comment user_id: {user_id!r}")
    return (
        row["id"],
        row["place_id"],
        row["text"],
        valid_instant(row["created_at"], "created_at"),
        valid_instant(row["updated_at"], "updated_at"),
        instant_or_null(row.get("deleted_at")),
        user_id,
    )


def map_event(row: dict) -> tuple:
    ends_at = row.get("ends_at")
    submitted_by = row.get("submitted_by")
    if submitted_by is None:
        submitted_by_id = None
        submitted_by_name = None
    else:
        if not isinstance(submitted_by, dict):
            raise RuntimeError(f"invalid event submitted_by: {submitted_by!r}")
        submitted_by_id = submitted_by.get("id")
        if not isinstance(submitted_by_id, int) or isinstance(submitted_by_id, bool):
            raise RuntimeError(f"invalid event submitted_by id: {submitted_by_id!r}")
        submitted_by_name = non_blank(submitted_by.get("name"))
        if submitted_by_name is None:
            raise RuntimeError(
                f"invalid event submitted_by name: {submitted_by.get('name')!r}"
            )
    return (
        row["id"],
        row["lat"],
        row["lon"],
        row["name"],
        normalize_url(row.get("website")),
        non_blank(row.get("type")) or "other",
        non_blank(row.get("description")),
        valid_instant(row["starts_at"], "starts_at"),
        None if ends_at is None else valid_instant(ends_at, "ends_at"),
        non_blank(row.get("place_osm_id")),
        valid_instant(row["updated_at"], "updated_at"),
        instant_or_null(row.get("deleted_at")),
        submitted_by_id,
        submitted_by_name,
    )


def map_area(row: dict) -> tuple:
    bbox = row.get("bbox")
    if not (isinstance(bbox, list) and len(bbox) == 4 and all(isinstance(v, (int, float)) and not isinstance(v, bool) for v in bbox)):
        bbox = [None, None, None, None]
    return (
        row["id"],
        row["name"],
        row["type"],
        row["url_alias"],
        non_blank(row.get("icon")),
        non_blank(row.get("icon_wide")),
        row["website_url"],
        non_blank(row.get("description")),
        bbox[0],
        bbox[1],
        bbox[2],
        bbox[3],
        geo_json_or_null(row.get("geo_json")),
        valid_instant(row["updated_at"], "updated_at"),
        instant_or_null(row.get("deleted_at")),
        json_object_or_null(row.get("localized_name")),
        json_object_or_null(row.get("localized_description")),
        verified_date_or_null(row.get("verified_at")),
    )


PLACE_COLUMNS = (
    "id, updated_at, lat, lon, icon, name, localized_name, verified_at, "
    "address, opening_hours, phone, website, email, twitter, facebook, "
    "instagram, line, required_app_url, boosted_until, comments, telegram, "
    "osm_id, deleted_at"
)
EVENT_COLUMNS = (
    "id, lat, lon, name, website, type, description, starts_at, ends_at, "
    "place_osm_id, updated_at, deleted_at, submitted_by_id, submitted_by_name"
)
COMMENT_COLUMNS = (
    "id, place_id, comment, created_at, updated_at, deleted_at, user_id"
)
AREA_COLUMNS = (
    "id, name, type, url_alias, icon, icon_wide, website_url, description, "
    "bbox_west, bbox_south, bbox_east, bbox_north, geo_json, updated_at, "
    "deleted_at, localized_name, localized_description, verified_at"
)


def build_database(version: int, output_path: Path) -> None:
    import sqlite3

    places = json.loads((JSON_DIR / BUNDLE_FILES["places"]).read_text(encoding="utf-8"))
    events = json.loads((JSON_DIR / BUNDLE_FILES["events"]).read_text(encoding="utf-8"))
    comments = json.loads((JSON_DIR / BUNDLE_FILES["comments"]).read_text(encoding="utf-8"))
    areas = json.loads((JSON_DIR / BUNDLE_FILES["areas"]).read_text(encoding="utf-8"))

    output_path.parent.mkdir(parents=True, exist_ok=True)
    tmp_path = output_path.with_name(output_path.name + ".tmp")
    tmp_path.unlink(missing_ok=True)
    db = sqlite3.connect(tmp_path)
    try:
        db.executescript(SCHEMA)
        db.executemany(
            f"INSERT INTO place ({PLACE_COLUMNS}) VALUES ({','.join('?' * 23)})",
            (map_place(row) for row in places),
        )
        db.executemany(
            f"INSERT INTO event ({EVENT_COLUMNS}) VALUES ({','.join('?' * 14)})",
            (map_event(row) for row in events),
        )
        db.executemany(
            f"INSERT INTO comment ({COMMENT_COLUMNS}) VALUES ({','.join('?' * 7)})",
            (map_comment(row) for row in comments),
        )
        db.executemany(
            f"INSERT INTO area ({AREA_COLUMNS}) VALUES ({','.join('?' * 18)})",
            (map_area(row) for row in areas),
        )
        db.executemany(
            "INSERT OR REPLACE INTO pref (pref_key, pref_value) VALUES (?, ?)",
            [
                ("place_seed_state", "complete"),
                ("event_seed_state", "complete"),
                ("comment_seed_state", "complete"),
                ("area_seed_state", "complete"),
            ],
        )
        db.execute(f"PRAGMA user_version={version};")
        db.commit()
        db.execute("VACUUM;")
        db.commit()
    finally:
        db.close()

    tmp_path.replace(output_path)


def main() -> int:
    version = database_version()
    output_path = OUTPUT_DIR / f"bundled-{version}.sqlite"
    build_database(version, output_path)
    for old in OUTPUT_DIR.glob("bundled-*.sqlite"):
        if old != output_path:
            old.unlink()
    size = output_path.stat().st_size
    print(f"Bundled database v{version} ({size / 1024 / 1024:.2f} MiB) into {output_path.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:
        print(f"error: {exc}", file=sys.stderr)
        sys.exit(1)
