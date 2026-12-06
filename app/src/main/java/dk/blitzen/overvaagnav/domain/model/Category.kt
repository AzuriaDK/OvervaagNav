package dk.blitzen.overvaagnav.domain.model

/**
 * De fem overvågningskategorier. [apiValue] er den faste enum-streng, backenden bruger.
 */
enum class Category(val apiValue: String) {
    ANPR("ANPR"),
    CCTV("CCTV"),
    WIFI_BT("WIFI_BT"),
    BIOMETRIC("BIOMETRIC"),
    ACOUSTIC("ACOUSTIC");

    companion object {
        /** Returnerer null for ukendte værdier, så en ny kategori på serveren ikke får appen til at crashe. */
        fun fromApi(value: String?): Category? = entries.firstOrNull { it.apiValue == value }
    }
}

/** Brugerens regel for en kategori. Gemmes kun lokalt. */
enum class Rule {
    SHOW_ONLY,
    ALERT,
    AVOID;

    /** ALERT og AVOID giver nærhedsadvarsler. */
    val alerts: Boolean get() = this != SHOW_ONLY

    /** Kun AVOID sendes med som `avoid_categories` til ruteplanlægningen. */
    val avoids: Boolean get() = this == AVOID

    companion object {
        val DEFAULT = ALERT
    }
}

enum class PointStatus {
    PENDING,
    VERIFIED,
    DISPUTED;

    companion object {
        fun fromApi(value: String?): PointStatus = entries.firstOrNull { it.name == value } ?: PENDING
    }
}
