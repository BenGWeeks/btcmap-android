import unittest

import app_pages

EVENT = {
    "id": 154,
    "name": "Bitcoin Day Naples",
    "starts_at": "2027-01-16T09:00:00-05:00",
    "ends_at": "2027-01-17T06:00:00-05:00",
}

PLACE = {
    "id": 20423,
    "name": "Chit Hole Phuket Brewery",
    "description": "Craft brewery and bar accepting bitcoin.",
}

AREA = {
    "id": 671,
    "name": "Phuket Bitcoin",
    "type": "community",
    "url_alias": "bitcoin-powerhouse",
    "description": "Bitcoin meetups and merchants in Phuket.",
}

SHELL = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <title>BTC Map</title>
</head>
<body></body>
</html>
"""


class EventTitleTest(unittest.TestCase):
    def test_names_the_event_and_the_app(self):
        self.assertEqual(
            "Bitcoin Day Naples - BTC Map",
            app_pages.event_title(EVENT),
        )

    def test_falls_back_when_the_name_is_blank(self):
        self.assertEqual("Bitcoin event - BTC Map", app_pages.event_title({"name": "  "}))


class PlaceTitleTest(unittest.TestCase):
    def test_names_the_place_and_the_app(self):
        self.assertEqual(
            "Chit Hole Phuket Brewery - BTC Map",
            app_pages.place_title(PLACE),
        )

    def test_falls_back_when_the_name_is_blank(self):
        self.assertEqual("Bitcoin place - BTC Map", app_pages.place_title({"name": "  "}))


class AreaTitleTest(unittest.TestCase):
    def test_names_the_area_and_the_app(self):
        self.assertEqual(
            "Phuket Bitcoin - BTC Map",
            app_pages.area_title(AREA),
        )

    def test_falls_back_when_the_name_is_blank(self):
        self.assertEqual("Bitcoin area - BTC Map", app_pages.area_title({"name": "  "}))


class PageHeadTest(unittest.TestCase):
    def test_describes_the_event_and_points_at_its_image(self):
        head = app_pages.page_head(EVENT, 154)

        self.assertIn('<meta property="og:title" content="Bitcoin Day Naples - BTC Map">', head)
        self.assertIn(
            '<meta property="og:image" content="https://api.btcmap.org/v4/events/154/og">',
            head,
        )
        self.assertIn(
            '<link rel="canonical" href="https://app.btcmap.org/events/154">',
            head,
        )
        self.assertIn('<meta name="twitter:card" content="summary_large_image">', head)
        self.assertIn('<meta property="og:site_name" content="BTC Map">', head)

    def test_does_not_include_dates_in_the_description(self):
        head = app_pages.page_head({**EVENT, "description": "Talks and workshops."}, 154)

        self.assertIn(
            '<meta name="description" content="Talks and workshops.">',
            head,
        )
        self.assertNotIn("Jan 16, 2027", head)

    def test_escapes_the_name(self):
        head = app_pages.page_head({"name": 'Kiosk "87" <Berlin>'}, 7)

        self.assertIn(
            '<meta property="og:title" content="Kiosk &quot;87&quot; &lt;Berlin&gt; - BTC Map">',
            head,
        )

    def test_falls_back_when_the_api_has_no_description(self):
        head = app_pages.page_head({"name": "Meetup"}, 8)

        self.assertIn(
            '<meta name="description" content="Find places to spend sats wherever you are.">',
            head,
        )

    def test_uses_the_event_description_on_one_line(self):
        head = app_pages.page_head(
            {**EVENT, "description": "Talks and\nworkshops, all welcome."},
            154,
        )

        self.assertIn(
            '<meta name="description" content="Talks and workshops, all welcome.">',
            head,
        )

    def test_reduces_markdown_links_to_their_labels(self):
        self.assertEqual(
            "Meet at Taste Bar & Restaurant in Bangtao",
            app_pages.plain_description(
                "Meet at [Taste Bar & Restaurant](https://example.com/taste) in Bangtao"
            ),
        )

    def test_reduces_markdown_links_in_the_head(self):
        head = app_pages.page_head(
            {**EVENT, "description": "Meet at [Taste Bar](https://example.com/t) tonight"},
            154,
        )

        self.assertIn("Meet at Taste Bar tonight", head)
        self.assertNotIn("](https://example.com/t)", head)

    def test_place_head_describes_the_place_and_points_at_its_image(self):
        head = app_pages.place_head(PLACE, 20423)

        self.assertIn(
            '<meta property="og:title" content="Chit Hole Phuket Brewery - BTC Map">',
            head,
        )
        self.assertIn(
            '<meta name="description" content="Craft brewery and bar accepting bitcoin.">',
            head,
        )
        self.assertIn(
            '<meta property="og:image" content="https://api.btcmap.org/v4/places/20423/og">',
            head,
        )
        self.assertIn(
            '<link rel="canonical" href="https://app.btcmap.org/merchant/20423">',
            head,
        )
        self.assertIn(
            '<meta property="og:url" content="https://app.btcmap.org/merchant/20423">',
            head,
        )

    def test_place_head_falls_back_when_the_api_has_no_description(self):
        head = app_pages.place_head({"name": "Corner Cafe"}, 42)

        self.assertIn(
            '<meta name="description" content="Find places to spend sats wherever you are.">',
            head,
        )

    def test_escapes_the_place_name(self):
        head = app_pages.place_head({"name": 'Kiosk "87" <Berlin>'}, 7)

        self.assertIn(
            '<meta property="og:title" content="Kiosk &quot;87&quot; &lt;Berlin&gt; - BTC Map">',
            head,
        )

    def test_area_head_describes_the_area_and_points_at_its_image(self):
        head = app_pages.area_head(AREA, "bitcoin-powerhouse")

        self.assertIn(
            '<meta property="og:title" content="Phuket Bitcoin - BTC Map">',
            head,
        )
        self.assertIn(
            '<meta name="description" content="Bitcoin meetups and merchants in Phuket.">',
            head,
        )
        self.assertIn(
            '<meta property="og:image" content="https://api.btcmap.org/v4/areas/bitcoin-powerhouse/image?type=wide&amp;w=600&amp;h=315">',
            head,
        )
        self.assertIn(
            '<link rel="canonical" href="https://app.btcmap.org/areas/bitcoin-powerhouse">',
            head,
        )
        self.assertIn(
            '<meta property="og:url" content="https://app.btcmap.org/areas/bitcoin-powerhouse">',
            head,
        )

    def test_area_head_falls_back_when_the_api_has_no_description(self):
        head = app_pages.area_head({"name": "Prague", "url_alias": "prague"}, 42)

        self.assertIn(
            '<meta name="description" content="Find places to spend sats wherever you are.">',
            head,
        )


class RenderTest(unittest.TestCase):
    def test_replaces_the_title_and_inserts_the_tags(self):
        page = app_pages.render(
            SHELL,
            '<meta property="og:title" content="Bitcoin Day Naples - BTC Map">',
            "Bitcoin Day Naples - BTC Map",
        )

        self.assertIn("<title>Bitcoin Day Naples - BTC Map</title>", page)
        self.assertNotIn("<title>BTC Map</title>", page)
        self.assertEqual(1, page.count("og:title"))
        self.assertLess(page.index("og:title"), page.index("</head>"))

    def test_inserts_the_tags_when_the_shell_has_no_title(self):
        page = app_pages.render("<html><head></head></html>", "<meta name=description>", "X")

        self.assertIn("<head><meta name=description>\n</head>", page)


class EventPathTest(unittest.TestCase):
    def test_matches_both_spellings_and_a_trailing_slash(self):
        self.assertEqual("154", app_pages.EVENT_PATH.match("/events/154").group(1))
        self.assertEqual("154", app_pages.EVENT_PATH.match("/events/154/").group(1))
        self.assertEqual("154", app_pages.EVENT_PATH.match("/event/154").group(1))

    def test_does_not_match_other_paths(self):
        for path in ("/", "/events", "/events/abc", "/events/1/extra", "/merchant/1"):
            self.assertIsNone(app_pages.EVENT_PATH.match(path), path)


class PlacePathTest(unittest.TestCase):
    def test_matches_a_trailing_slash(self):
        self.assertEqual("20423", app_pages.PLACE_PATH.match("/merchant/20423").group(1))
        self.assertEqual("20423", app_pages.PLACE_PATH.match("/merchant/20423/").group(1))

    def test_does_not_match_other_paths(self):
        for path in ("/", "/merchant", "/merchant/abc", "/merchant/1/extra", "/events/1"):
            self.assertIsNone(app_pages.PLACE_PATH.match(path), path)


class AreaPathTest(unittest.TestCase):
    def test_matches_area_paths_and_a_trailing_slash(self):
        self.assertEqual("671", app_pages.AREA_PATH.match("/area/671").group(1))
        self.assertEqual("671", app_pages.AREA_PATH.match("/area/671/").group(1))
        self.assertEqual(
            "bitcoin-powerhouse",
            app_pages.AREA_PATH.match("/areas/bitcoin-powerhouse").group(1),
        )
        self.assertEqual(
            "bitcoin-powerhouse",
            app_pages.AREA_PATH.match("/areas/bitcoin-powerhouse/").group(1),
        )

    def test_does_not_match_other_paths(self):
        for path in (
            "/",
            "/area",
            "/areas",
            "/area/671/extra",
            "/areas/bitcoin-powerhouse/extra",
            "/community/prague",
            "/merchant/1",
            "/events/1",
        ):
            self.assertIsNone(app_pages.AREA_PATH.match(path), path)


if __name__ == "__main__":
    unittest.main()
