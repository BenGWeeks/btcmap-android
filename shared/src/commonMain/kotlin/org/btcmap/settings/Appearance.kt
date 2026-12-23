package org.btcmap.settings

enum class Appearance(val key: String) {
    System("system"), Light("light"), Dark("dark"), Bitcoin("bitcoin");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark, Bitcoin -> true
    }
}

var Settings.appearance: Appearance
    get() {
        val key = getString("appearance", Appearance.System.key)
        return Appearance.entries.firstOrNull { it.key == key } ?: Appearance.System
    }
    set(value) = putString("appearance", value.key)
