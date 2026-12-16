#!/usr/bin/env python3
"""Serves the wasm app's event, place and area pages with OpenGraph tags in their HTML.

The app is a client-side program: Caddy serves one static `index.html` for every
path and the browser builds the screen from the URL. Social scrapers do not run
that program, so a shared event, place or area link only previews properly when
the tags are in the HTML they fetch. Caddy sends `/events/<id>` (and
`/event/<id>`), `/merchant/<id>` and `/area(s)/<id-or-alias>` here, everything
else stays a static file.

The service reads the shell from disk on every request, so replacing it on a
deploy needs no restart. It keeps no state but a short cache of the pages it
has fetched, and an unknown or deleted area is answered with the plain shell,
which is the same screen the app shows for it.
"""

import html
import json
import logging
import os
import re
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

WEB_ROOT = os.environ.get("BTCMAP_WEB_ROOT", "/srv/http/app.btcmap.org")
SHELL_FILE = "index.html"
API_URL = os.environ.get("BTCMAP_API_URL", "https://api.btcmap.org").rstrip("/")
APP_URL = os.environ.get("BTCMAP_APP_URL", "https://app.btcmap.org").rstrip("/")
PORT = int(os.environ.get("BTCMAP_PAGES_PORT", "8765"))

# How long an event or place is kept in memory before it is fetched again. The
# API is cheap and cached, but a preview request should not wait on it twice.
PAGE_CACHE_SECONDS = 60
API_TIMEOUT_SECONDS = 3

EVENT_PATH = re.compile(r"^/events?/(\d+)/?$")
PLACE_PATH = re.compile(r"^/merchant/(\d+)/?$")
AREA_PATH = re.compile(r"^/areas?/([^/]+)/?$")
SHELL_TITLE = "<title>BTC Map</title>"
FALLBACK_DESCRIPTION = "Find places to spend sats wherever you are."

# An inline markdown link, as the API's event descriptions carry them. Scrapers
# show the tag's text verbatim, so a preview of `[Taste Bar](https://…)` would
# read as the raw syntax instead of the label.
MARKDOWN_LINK = re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)")

log = logging.getLogger("btcmap-app-pages")

_events = {}
_places = {}
_areas = {}
_pages_lock = threading.Lock()


def event_title(event):
    name = (event.get("name") or "").strip() or "Bitcoin event"
    return f"{name} - BTC Map"


def place_title(place):
    name = (place.get("name") or "").strip() or "Bitcoin place"
    return f"{name} - BTC Map"


def area_title(area):
    name = (area.get("name") or "").strip() or "Bitcoin area"
    return f"{name} - BTC Map"


def plain_description(text):
    """[text] with markdown link syntax reduced to its label."""
    return MARKDOWN_LINK.sub(r"\1", text)


def page_tags(title, description, url, image):
    """The tags that make a shared page preview as HTML, one per line."""

    def tag(attribute, key, value):
        return f'<meta {attribute}="{key}" content="{html.escape(value, quote=True)}">'

    tags = [
        tag("name", "description", description),
        '<link rel="canonical" href="%s">' % html.escape(url, quote=True),
        tag("property", "og:type", "website"),
        tag("property", "og:site_name", "BTC Map"),
        tag("property", "og:title", title),
        tag("property", "og:description", description),
        tag("property", "og:url", url),
        tag("property", "og:image", image),
        tag("property", "og:image:width", "600"),
        tag("property", "og:image:height", "315"),
        tag("name", "twitter:card", "summary_large_image"),
        tag("name", "twitter:site", "@btcmap"),
        tag("name", "twitter:title", title),
        tag("name", "twitter:description", description),
        tag("name", "twitter:image", image),
    ]
    return "\n".join(tags)


def page_head(event, event_id):
    """The tags that make a shared event link preview, one per line."""
    title = event_title(event)
    # The submitter's own text makes a better preview than the generic tagline;
    # its markdown links are reduced to their labels (scrapers show the tag's
    # text as-is) and its line breaks collapsed, because a meta description is
    # one line. Dates are deliberately left out: social apps keep a single
    # cached copy of the preview, so a date formatted for one time zone would
    # confuse everyone else.
    description = " ".join(plain_description(event.get("description") or "").split())
    if not description:
        description = FALLBACK_DESCRIPTION

    url = f"{APP_URL}/events/{event_id}"
    image = f"{API_URL}/v4/events/{event_id}/og"
    return page_tags(title, description, url, image)


def place_head(place, place_id):
    """The tags that make a shared place link preview, one per line."""
    title = place_title(place)
    description = " ".join(plain_description(place.get("description") or "").split())
    if not description:
        description = FALLBACK_DESCRIPTION

    url = f"{APP_URL}/merchant/{place_id}"
    image = f"{API_URL}/v4/places/{place_id}/og"
    return page_tags(title, description, url, image)


def area_head(area, area_key):
    """The tags that make a shared area link preview, one per line."""
    title = area_title(area)
    description = " ".join(plain_description(area.get("description") or "").split())
    if not description:
        description = FALLBACK_DESCRIPTION

    alias = str(area.get("url_alias") or area_key)
    encoded_alias = urllib.parse.quote(alias, safe="")
    encoded_key = urllib.parse.quote(str(area_key), safe="")
    url = f"{APP_URL}/areas/{encoded_alias}"
    image = f"{API_URL}/v4/areas/{encoded_key}/image?type=wide&w=600&h=315"
    return page_tags(title, description, url, image)


def render(shell, head, title):
    """Returns [shell] with the title and tags filled in."""
    title_tag = f"<title>{html.escape(title, quote=False)}</title>"
    if SHELL_TITLE in shell:
        shell = shell.replace(SHELL_TITLE, title_tag, 1)
    if "</head>" in shell:
        shell = shell.replace("</head>", head + "\n</head>", 1)
    return shell


def _fetch_cached(cache, key, url, label):
    """Fetches [url] as JSON through [cache], or None when it has no record."""
    now = time.monotonic()
    with _pages_lock:
        cached = cache.get(key)
        if cached and cached[0] > now:
            return cached[1]

    value = None
    request = urllib.request.Request(
        url,
        headers={"Accept": "application/json", "User-Agent": "btcmap-app-pages"},
    )
    try:
        with urllib.request.urlopen(request, timeout=API_TIMEOUT_SECONDS) as response:
            value = json.load(response)
    except (urllib.error.URLError, OSError, ValueError) as error:
        # A deleted record, or the API being unreachable, is not an error for
        # the page: it falls back to the plain shell, exactly like the app would.
        log.info("%s %s: %s", label, key, error)

    with _pages_lock:
        cache[key] = (now + PAGE_CACHE_SECONDS, value)
    return value


def fetch_event(event_id):
    """The event's JSON, or None when the API has no live record for [event_id]."""
    return _fetch_cached(
        _events,
        event_id,
        f"{API_URL}/v4/events/{event_id}",
        "event",
    )


def fetch_place(place_id):
    """The place's JSON, or None when the API has no record for [place_id]."""
    fields = "id,name,description"
    return _fetch_cached(
        _places,
        place_id,
        f"{API_URL}/v4/places/{place_id}?fields={fields}",
        "place",
    )


def fetch_area(area_key):
    """The area's JSON, or None when the API has no record for [area_key]."""
    encoded_key = urllib.parse.quote(str(area_key), safe="")
    return _fetch_cached(
        _areas,
        area_key,
        f"{API_URL}/v4/areas/{encoded_key}",
        "area",
    )


def _read_shell():
    with open(os.path.join(WEB_ROOT, SHELL_FILE), encoding="utf-8") as file:
        return file.read()


def event_page(event_id):
    shell = _read_shell()
    event = fetch_event(event_id)
    if not event:
        return shell
    return render(shell, page_head(event, event_id), event_title(event))


def place_page(place_id):
    shell = _read_shell()
    place = fetch_place(place_id)
    if not place:
        return shell
    return render(shell, place_head(place, place_id), place_title(place))


def area_page(area_key):
    shell = _read_shell()
    area = fetch_area(area_key)
    if not area:
        return shell
    return render(shell, area_head(area, area_key), area_title(area))


class Handler(BaseHTTPRequestHandler):
    server_version = "btcmap-app-pages"
    protocol_version = "HTTP/1.1"

    def do_GET(self):
        self.respond(head=False)

    def do_HEAD(self):
        self.respond(head=True)

    def respond(self, head):
        path = self.path.split("?", 1)[0]

        if path == "/healthz":
            self.send_body(200, "ok\n", "text/plain; charset=utf-8", head)
            return

        event_match = EVENT_PATH.match(path)
        place_match = PLACE_PATH.match(path)
        area_match = AREA_PATH.match(path)
        if not event_match and not place_match and not area_match:
            self.send_body(404, "Not found\n", "text/plain; charset=utf-8", head)
            return

        try:
            if event_match:
                event_id = int(event_match.group(1))
                body = event_page(event_id)
                log.info("event %s", event_id)
            elif place_match:
                place_id = int(place_match.group(1))
                body = place_page(place_id)
                log.info("place %s", place_id)
            else:
                area_key = urllib.parse.unquote(area_match.group(1))
                body = area_page(area_key)
                log.info("area %s", area_key)
        except OSError as error:
            log.error("could not read the shell: %s", error)
            self.send_body(500, "Internal error\n", "text/plain; charset=utf-8", head)
            return

        self.send_body(200, body, "text/html; charset=utf-8", head)

    def send_body(self, status, body, content_type, head):
        payload = body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        if not head:
            self.wfile.write(payload)

    def log_message(self, fmt, *args):
        log.info("%s %s", self.address_string(), fmt % args)


def main():
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    server.daemon_threads = True
    log.info("serving %s on 127.0.0.1:%s", WEB_ROOT, PORT)
    server.serve_forever()


if __name__ == "__main__":
    main()
