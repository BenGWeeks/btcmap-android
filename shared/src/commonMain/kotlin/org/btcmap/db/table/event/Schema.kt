package org.btcmap.db.table.event

const val TABLE = "event"

const val ID = "id"
const val LAT = "lat"
const val LON = "lon"
const val NAME = "name"
const val WEBSITE = "website"
const val TYPE = "type"
const val DESCRIPTION = "description"

/** The event categories the app offers in its selector and on the map. */
const val TYPE_MEETUP = "meetup"
const val TYPE_CONFERENCE = "conference"

/** The API's category for events submitted without one. */
const val DEFAULT_TYPE = "other"
const val STARTS_AT = "starts_at"
const val ENDS_AT = "ends_at"
const val PLACE_OSM_ID = "place_osm_id"
const val UPDATED_AT = "updated_at"
const val DELETED_AT = "deleted_at"
const val SUBMITTED_BY_ID = "submitted_by_id"
const val SUBMITTED_BY_NAME = "submitted_by_name"

const val CREATE = """
    CREATE TABLE $TABLE (
        $ID INTEGER PRIMARY KEY NOT NULL,
        $LAT REAL NOT NULL,
        $LON REAL NOT NULL,
        $NAME TEXT NOT NULL,
        $WEBSITE TEXT,
        $TYPE TEXT NOT NULL DEFAULT '$DEFAULT_TYPE',
        $DESCRIPTION TEXT,
        $STARTS_AT TEXT NOT NULL,
        $ENDS_AT TEXT,
        $PLACE_OSM_ID TEXT,
        $UPDATED_AT TEXT NOT NULL,
        $DELETED_AT TEXT,
        $SUBMITTED_BY_ID INTEGER,
        $SUBMITTED_BY_NAME TEXT
    );
 """

// See place.CREATE_INDEX_UPDATED_AT: same cursor read, same expression index.
const val CREATE_INDEX_UPDATED_AT =
    "CREATE INDEX event_updated_at ON $TABLE(julianday($UPDATED_AT));"

// Serves selectByBounds.
const val CREATE_INDEX_BOUNDS = "CREATE INDEX event_bounds ON $TABLE($LAT, $LON);"