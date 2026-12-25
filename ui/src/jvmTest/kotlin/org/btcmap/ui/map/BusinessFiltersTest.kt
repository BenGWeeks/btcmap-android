package org.btcmap.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.btcmap.api.BusinessTags
import org.btcmap.db.table.place.Marker
import org.btcmap.i18n.Strings

class BusinessFiltersTest {
    @Test
    fun suggestionsKeepExistingDetailsAndOtherFilterGroups() {
        val strings = Strings.forLocale("en")
        val saved = BusinessFilters(details = setOf(Detail.Saved, Detail.NoApp))
        val restaurants = saved.withSuggestion(requireNotNull(suggestedFilter("restaurant", strings)))
        val pizza = restaurants.withSuggestion(requireNotNull(suggestedFilter("pizza", strings)))
        assertEquals(saved.details, pizza.details)
        assertEquals(setOf(BusinessType.Restaurant), pizza.types)
        assertEquals(setOf(Cuisine.Pizza), pizza.cuisines)
    }

    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private val marker = Marker(1, 52.0, 0.1, "local_pizza", null, null, 2, now, "24/7")
    private val tags = mapOf(
        1L to BusinessTags(listOf("amenity=fast_food"), listOf("italian", "pizza")),
        2L to BusinessTags(listOf("amenity=restaurant"), listOf("italian")),
    )

    @Test
    fun aPlaceWithMultipleTypesIsDiscoverableByEachTag() {
        val bakeryCafe = mapOf(1L to BusinessTags(listOf("amenity=cafe", "shop=bakery"), emptyList()))
        fun matches(type: BusinessType) =
            BusinessMatcher(BusinessFilters(setOf(type)), bakeryCafe, emptySet()).matches(marker)
        assertTrue(matches(BusinessType.Cafe))
        assertTrue(matches(BusinessType.Bakery))
        assertFalse(matches(BusinessType.Restaurant))
    }

    @Test
    fun tagsOverrideIconsAndChoicesCombineAcrossSections() {
        val categories = BusinessFilters(setOf(BusinessType.Restaurant, BusinessType.Cafe))
        val filter = BusinessMatcher(categories, tags, emptySet())
        assertFalse(filter.matches(marker))
        assertTrue(filter.matches(marker.copy(id = 2)))
        assertTrue(filter.matches(marker.copy(id = 3, icon = "local_cafe")))
        val pizza = BusinessMatcher(
            categories.copy(cuisines = setOf(Cuisine.Pizza, Cuisine.Steak)), tags, emptySet(),
        )
        assertFalse(pizza.matches(marker.copy(id = 2)))
        assertFalse(pizza.matches(marker.copy(id = 3)))
        assertTrue(BusinessMatcher(BusinessFilters(cuisines = setOf(Cuisine.Burger, Cuisine.Pizza)), tags, emptySet()).matches(marker))
    }

    @Test
    fun detailsRequireEvidenceAndRespectTheVerificationBoundary() {
        val filter = BusinessMatcher(BusinessFilters(details = Detail.entries.toSet()), tags, setOf(1L), now)
        assertTrue(filter.matches(marker.copy(verifiedAt = now - 365.days)))
        assertFalse(filter.matches(marker.copy(verifiedAt = now - 366.days)))
        assertFalse(filter.matches(marker.copy(verifiedAt = null)))
        assertFalse(filter.matches(marker.copy(id = 2L)))
        assertFalse(filter.matches(marker.copy(comments = 0)))
        assertFalse(filter.matches(marker.copy(requiredAppUrl = "https://example.org")))
        assertFalse(filter.matches(marker.copy(openingHours = "unknown")))
        assertFalse(filter.matches(marker.copy(openingHours = "Mo-Fr 09:00-17:00")))
    }

    @Test
    fun querySuggestionsDoNotNeedANameMatch() {
        val strings = Strings.forLocale("en")
        assertEquals(setOf(BusinessType.Cafe), suggestedFilter(" CAFE ", strings)?.types)
        assertEquals(setOf(BusinessType.Restaurant), suggestedFilter("restaurant", strings)?.types)
        assertEquals(setOf(Cuisine.Pizza), suggestedFilter("pizza", strings)?.cuisines)
        assertNull(suggestedFilter("Cambridge", strings))
        assertNull(suggestedFilter("ca", strings))
    }
}
