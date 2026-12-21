package org.btcmap.util

import org.btcmap.util.toUrl
import org.junit.Assert
import org.junit.Test

class DeepLinkTest {
    @Test
    fun merchantUrl_returnsPlaceDeepLink() {
        Assert.assertEquals(
            DeepLink.Place(6556L),
            "https://btcmap.org/merchant/6556".toUrl().deepLink(),
        )
    }

    @Test
    fun merchantUrlWithTrailingSlash_returnsPlaceDeepLink() {
        Assert.assertEquals(
            DeepLink.Place(6556L),
            "https://btcmap.org/merchant/6556/".toUrl().deepLink(),
        )
    }

    @Test
    fun httpScheme_returnsPlaceDeepLink() {
        Assert.assertEquals(
            DeepLink.Place(6556L),
            "http://btcmap.org/merchant/6556".toUrl().deepLink(),
        )
    }

    @Test
    fun eventUrl_returnsEventDeepLink() {
        Assert.assertEquals(
            DeepLink.Event(42L),
            "https://btcmap.org/event/42".toUrl().deepLink(),
        )
    }

    @Test
    fun eventUrlWithTrailingSlash_returnsEventDeepLink() {
        Assert.assertEquals(
            DeepLink.Event(42L),
            "https://btcmap.org/event/42/".toUrl().deepLink(),
        )
    }

    @Test
    fun pluralEventsSegment_returnsEventDeepLink() {
        Assert.assertEquals(
            DeepLink.Event(5L),
            "https://btcmap.org/events/5".toUrl().deepLink(),
        )
    }

    @Test
    fun appHostEventUrl_returnsEventDeepLink() {
        Assert.assertEquals(
            DeepLink.Event(5L),
            "https://app.btcmap.org/events/5".toUrl().deepLink(),
        )
    }

    @Test
    fun appHostMerchantUrl_returnsPlaceDeepLink() {
        Assert.assertEquals(
            DeepLink.Place(6556L),
            "https://app.btcmap.org/merchant/6556".toUrl().deepLink(),
        )
    }

    @Test
    fun areaUrl_returnsAreaDeepLink() {
        Assert.assertEquals(
            DeepLink.Area(42L),
            "https://btcmap.org/area/42".toUrl().deepLink(),
        )
    }

    @Test
    fun areaUrlWithTrailingSlash_returnsAreaDeepLink() {
        Assert.assertEquals(
            DeepLink.Area(42L),
            "https://btcmap.org/area/42/".toUrl().deepLink(),
        )
    }

    @Test
    fun appHostAreaUrl_returnsAreaDeepLink() {
        Assert.assertEquals(
            DeepLink.Area(42L),
            "https://app.btcmap.org/area/42".toUrl().deepLink(),
        )
    }

    @Test
    fun areasAliasUrl_returnsAreaDeepLink() {
        Assert.assertEquals(
            DeepLink.Area(alias = "bitcoin-powerhouse"),
            "https://app.btcmap.org/areas/bitcoin-powerhouse".toUrl().deepLink(),
        )
    }

    @Test
    fun nonDeepLinkPath_returnsNull() {
        Assert.assertNull(
            "https://btcmap.org/community/prague".toUrl().deepLink(),
        )
    }

    @Test
    fun nonNumericMerchantId_returnsNull() {
        Assert.assertNull(
            "https://btcmap.org/merchant/abc".toUrl().deepLink(),
        )
    }

    @Test
    fun nonNumericEventId_returnsNull() {
        Assert.assertNull(
            "https://btcmap.org/event/abc".toUrl().deepLink(),
        )
    }

    @Test
    fun otherHost_returnsNull() {
        Assert.assertNull(
            "https://example.com/merchant/6556".toUrl().deepLink(),
        )
    }

    @Test
    fun nestedPath_returnsNull() {
        Assert.assertNull(
            "https://btcmap.org/merchant/6556/extra".toUrl().deepLink(),
        )
    }

    @Test
    fun pathEvent_returnsEventDeepLink() {
        Assert.assertEquals(DeepLink.Event(5L), deepLinkForPath("/events/5"))
    }

    @Test
    fun pathEventWithTrailingSlash_returnsEventDeepLink() {
        Assert.assertEquals(DeepLink.Event(5L), deepLinkForPath("/events/5/"))
    }

    @Test
    fun pathMerchant_returnsPlaceDeepLink() {
        Assert.assertEquals(DeepLink.Place(6556L), deepLinkForPath("/merchant/6556"))
    }

    @Test
    fun pathRoot_returnsNull() {
        Assert.assertNull(deepLinkForPath("/"))
    }

    @Test
    fun pathWithoutId_returnsNull() {
        Assert.assertNull(deepLinkForPath("/events"))
    }

    @Test
    fun pathNonNumericEventId_returnsNull() {
        Assert.assertNull(deepLinkForPath("/events/abc"))
    }

    @Test
    fun pathArea_returnsAreaDeepLink() {
        Assert.assertEquals(DeepLink.Area(5L), deepLinkForPath("/area/5"))
    }

    @Test
    fun pathAreaWithTrailingSlash_returnsAreaDeepLink() {
        Assert.assertEquals(DeepLink.Area(5L), deepLinkForPath("/area/5/"))
    }

    @Test
    fun pathAreaAlias_returnsAreaDeepLink() {
        Assert.assertEquals(
            DeepLink.Area(alias = "bitcoin-powerhouse"),
            deepLinkForPath("/areas/bitcoin-powerhouse"),
        )
        Assert.assertEquals(
            DeepLink.Area(alias = "bitcoin-powerhouse"),
            deepLinkForPath("/area/bitcoin-powerhouse"),
        )
    }

    @Test
    fun pathAreaWithoutId_returnsNull() {
        Assert.assertNull(deepLinkForPath("/area"))
        Assert.assertNull(deepLinkForPath("/areas"))
    }

    @Test
    fun pathNestedArea_returnsNull() {
        Assert.assertNull(deepLinkForPath("/area/5/extra"))
        Assert.assertNull(deepLinkForPath("/areas/bitcoin-powerhouse/extra"))
    }

    @Test
    fun osmCallbackUrl_returnsOsmCallbackDeepLink() {
        Assert.assertEquals(
            DeepLink.OsmCallback(code = "abc", state = "xyz", error = null),
            "https://app.btcmap.org/osm/callback?code=abc&state=xyz".toUrl().deepLink(),
        )
    }

    @Test
    fun osmCallbackErrorUrl_returnsErrorFields() {
        Assert.assertEquals(
            DeepLink.OsmCallback(
                code = null,
                state = null,
                error = "access_denied",
                errorDescription = "User denied access",
            ),
            "https://app.btcmap.org/osm/callback?error=access_denied&error_description=User%20denied%20access"
                .toUrl()
                .deepLink(),
        )
    }

    @Test
    fun pathOsmCallback_parsesQueryWithoutLeadingQuestionMark() {
        Assert.assertEquals(
            DeepLink.OsmCallback(code = "abc", state = "xyz", error = null),
            deepLinkForPath("/osm/callback", "code=abc&state=xyz"),
        )
        Assert.assertEquals(
            DeepLink.OsmCallback(code = "abc", state = "xyz", error = null),
            deepLinkForPath("/osm/callback/", "?code=abc&state=xyz"),
        )
    }
}
