#!/usr/bin/env python3
"""Unit tests for the prebuilt web SQLite snapshot builder."""

import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

import bundle_web_db


class BuildDatabaseTest(unittest.TestCase):
    def test_builds_current_schema_with_seed_markers(self):
        version = bundle_web_db.database_version()
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp) / f"bundled-{version}.sqlite"
            bundle_web_db.build_database(version, output)

            db = sqlite3.connect(output)
            try:
                self.assertEqual(version, db.execute("PRAGMA user_version").fetchone()[0])
                self.assertEqual("ok", db.execute("PRAGMA integrity_check").fetchone()[0])
                self.assertEqual(
                    {
                        "place_seed_state": "complete",
                        "event_seed_state": "complete",
                        "comment_seed_state": "complete",
                        "area_seed_state": "complete",
                    },
                    dict(db.execute("SELECT pref_key, pref_value FROM pref")),
                )
                for table, file_name in (
                    ("place", "bundled-places.json"),
                    ("event", "bundled-events.json"),
                    ("comment", "bundled-comments.json"),
                    ("area", "bundled-areas.json"),
                ):
                    expected = len(
                        json.loads(
                            (bundle_web_db.ASSETS_DIR / file_name).read_text(encoding="utf-8")
                        )
                    )
                    actual = db.execute(f"SELECT count(*) FROM {table}").fetchone()[0]
                    self.assertEqual(expected, actual, table)
            finally:
                db.close()

    def test_normalizes_urls_timestamps_and_geo_json(self):
        self.assertIsNone(bundle_web_db.normalize_url("www.example.com"))
        self.assertEqual(
            "https://example.com/",
            bundle_web_db.normalize_url("https://example.com"),
        )
        self.assertEqual(
            "2026-03-01T00:00:00Z",
            bundle_web_db.verified_instant_or_null("2026-03-01"),
        )
        self.assertEqual(
            '{"type":"Polygon"}',
            bundle_web_db.geo_json_or_null({"type": "Polygon"}),
        )


if __name__ == "__main__":
    unittest.main()
