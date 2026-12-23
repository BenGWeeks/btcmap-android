package org.btcmap.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.btcmap.api.BusinessTags
import org.btcmap.db.table.place.Marker
import org.btcmap.db.table.place.SearchPlace
import org.btcmap.i18n.Strings
import org.btcmap.openinghours.toOpeningHours

/** The map icon is a fallback. A pizza icon, for instance, can stand for a restaurant or a takeaway. */
internal enum class BusinessType(val key: String, val glyph: String, val tags: String, val icons: String = "") {
    Restaurant("restaurants", "restaurant", "amenity=restaurant amenity=food_court", "local_pizza"),
    Cafe("cafes", "local_cafe", "amenity=cafe", "coffee"),
    Pub("pubs", "sports_bar", "amenity=bar amenity=pub amenity=biergarten amenity=nightclub", "local_bar wine_bar nightlife"),
    Takeaway("takeaways", "lunch_dining", "amenity=fast_food"),
    Grocery("groceries", "local_grocery_store", "shop=supermarket shop=convenience shop=greengrocer shop=farm shop=general"),
    Hotel("stays", "hotel", "tourism=hotel tourism=hostel tourism=motel tourism=apartment tourism=guest_house tourism=chalet tourism=camp_site", "chalet camping"),
    Bakery("bakeries", "bakery_dining", "shop=bakery shop=pastry", "cake"),
    Dessert("desserts", "icecream", "amenity=ice_cream shop=ice_cream shop=confectionery"),
    Retail("shops", "storefront", "shop=mall shop=department_store shop=clothes shop=shoes shop=gift shop=yes", "local_mall checkroom diamond card_giftcard"),
    Fuel("fuel", "local_gas_station", "amenity=fuel amenity=charging_station", "electric_bolt"),
    Auto("automotive", "car_repair", "shop=car shop=car_repair shop=car_parts amenity=car_wash amenity=car_rental shop=bicycle", "directions_car local_car_wash pedal_bike"),
    Beauty("beauty", "content_cut", "shop=hairdresser shop=beauty shop=barber shop=massage leisure=spa", "spa"),
    Health("health", "medical_services", "amenity=clinic amenity=doctors amenity=hospital amenity=dentist amenity=pharmacy", "dentistry local_hospital local_pharmacy"),
    Fitness("fitness", "fitness_center", "leisure=fitness_centre leisure=sports_centre leisure=swimming_pool", "sports sports_martial_arts pool"),
    Tech("tech", "computer", "shop=computer shop=electronics shop=mobile_phone shop=telecommunication", "smartphone"),
    Pets("pets", "pets", "shop=pet shop=pet_grooming amenity=veterinary"),
    Arts("arts", "palette", "tourism=gallery tourism=museum amenity=cinema amenity=theatre shop=art", "local_movies museum music_note"),
    Travel("travel", "tour", "tourism=attraction tourism=information shop=travel_agency amenity=taxi", "attractions local_taxi luggage"),
    Education("education", "school", "amenity=school amenity=college amenity=university amenity=language_school"),
    Services("services", "business", "amenity=coworking_space shop=laundry shop=copyshop", "build construction local_laundry_service engineering balance"),
    Other("other", "category", "");

    fun label(strings: Strings) = strings["filter_" + key]

    companion object {
        private val byTag = entries.flatMap { type -> type.tags.split(' ').map { it to type } }.toMap()
        private val byIcon = entries.flatMap { type ->
            (type.icons.split(' ') + type.glyph).filter { it.isNotBlank() }.map { it to type }
        }.toMap()

        fun matches(selected: Set<BusinessType>, tags: BusinessTags?, icon: String): Boolean {
            // A café inside a bakery can be discoverable under either business type.
            val types = tags?.types.orEmpty()
            var classified = false
            for (tag in types) {
                val type = byTag[tag] ?: when {
                    tag.startsWith("healthcare=") -> Health
                    tag.startsWith("office=") || tag.startsWith("craft=") -> Services
                    else -> continue
                }
                if (type in selected) return true
                classified = true
            }
            if (classified) return false
            val fallback = byIcon[icon] ?: if (types.any { it.startsWith("shop=") }) Retail else Other
            return fallback in selected
        }
    }
}

internal enum class Cuisine(val key: String, val tokens: Set<String> = setOf(key)) {
    Pizza("pizza"), Burger("burgers", setOf("burger", "burgers")), Italian("italian"),
    Mexican("mexican"), Steak("steak", setOf("steak", "steak_house", "steakhouse")),
    Coffee("coffee", setOf("coffee_shop", "coffee")), Indian("indian"), Chinese("chinese"),
    Japanese("japanese", setOf("japanese", "sushi", "ramen")), Thai("thai"), Chicken("chicken"),
    Seafood("seafood", setOf("seafood", "fish", "fish_and_chips")), Sandwich("sandwiches", setOf("sandwich", "sandwiches")),
    BBQ("bbq", setOf("bbq", "barbecue", "grill")), Regional("regional"), IceCream("ice_cream");

    fun label(strings: Strings) = strings["filter_" + key]
}

internal enum class Detail(val key: String, val glyph: String) {
    Recent("recent", "verified"), AllDay("always_open", "schedule"), Saved("saved", "bookmark"),
    NoApp("no_app", "smartphone"), Comments("comments", "chat_bubble");
}

internal data class BusinessFilters(
    val types: Set<BusinessType> = emptySet(),
    val cuisines: Set<Cuisine> = emptySet(),
    val details: Set<Detail> = emptySet(),
) {
    val size get() = types.size + cuisines.size + details.size

    fun labels(strings: Strings) = types.map { it.label(strings) } + cuisines.map { it.label(strings) } +
        details.map { strings["filter_" + it.key] }
}

/** Shared predicate for map pins, counts, clusters and local name search before its result limit. */
internal class BusinessMatcher(
    private val filters: BusinessFilters,
    private val directory: Map<Long, BusinessTags>,
    private val saved: Set<Long>,
    now: Instant = Clock.System.now(),
    private val minVerifiedAt: Instant? = null,
) {
    private val cutoff = now - 365.days
    private val cuisines = filters.cuisines.flatMap { it.tokens }.toSet()

    fun matches(row: Marker) = matches(
        row.id, row.icon, row.verifiedAt, row.openingHours, row.requiredAppUrl, row.comments,
    )

    fun matches(row: SearchPlace) = matches(
        row.id, row.icon, row.verifiedAt, row.openingHours, row.requiredAppUrl, row.comments,
    )

    private fun matches(id: Long, icon: String, verified: Instant?, hours: String?, app: String?, comments: Long): Boolean {
        if (icon == "local_atm" || icon == "currency_exchange") return false
        if (minVerifiedAt != null && (verified == null || verified < minVerifiedAt)) return false
        val tags = directory[id]
        if (filters.types.isNotEmpty() && !BusinessType.matches(filters.types, tags, icon)) return false
        if (cuisines.isNotEmpty() && tags?.cuisines?.any { it in cuisines } != true) return false
        if (Detail.Recent in filters.details && (verified == null || verified < cutoff)) return false
        if (Detail.Saved in filters.details && id !in saved) return false
        if (Detail.NoApp in filters.details && !app.isNullOrBlank()) return false
        if (Detail.Comments in filters.details && comments == 0L) return false
        if (Detail.AllDay in filters.details && hours?.toOpeningHours()?.isOpenAroundTheClock != true) return false
        return true
    }
}

/** Session state shared across tabs. The public tag index is loaded on demand, never on a map pan. */
internal class BusinessFilterState {
    var applied by mutableStateOf(BusinessFilters())
    var directory by mutableStateOf<Map<Long, BusinessTags>?>(null)
    var saved by mutableStateOf<Set<Long>?>(null)
    var requested by mutableStateOf(false)
    var failed by mutableStateOf(false)

    fun requestTags() {
        if (directory == null) {
            failed = false
            requested = true
        }
    }
}

internal fun <T> Set<T>.toggleChoice(choice: T): Set<T> = if (choice in this) this - choice else this + choice
