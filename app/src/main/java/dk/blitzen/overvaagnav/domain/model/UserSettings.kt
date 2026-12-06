package dk.blitzen.overvaagnav.domain.model

/** Alle lokale brugerindstillinger. Forlader aldrig telefonen. */
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val rules: Map<Category, Rule> = Category.entries.associateWith { Rule.DEFAULT },
    val alertDistanceMeters: Int = DEFAULT_ALERT_DISTANCE_M,
    val soundEnabled: Boolean = true,
    /** Hvornår nærhedsadvarsler er aktive. Brugeren vælger selv (se [AlertMode]). */
    val alertMode: AlertMode = AlertMode.FOREGROUND_ONLY,
    val mapRegion: MapRegion = MapRegion.DENMARK,
) {
    fun ruleFor(category: Category): Rule = rules[category] ?: Rule.DEFAULT

    val alertCategories: Set<Category> get() = Category.entries.filter { ruleFor(it).alerts }.toSet()
    val avoidCategories: Set<Category> get() = Category.entries.filter { ruleFor(it).avoids }.toSet()

    companion object {
        const val DEFAULT_ALERT_DISTANCE_M = 300
        val ALERT_DISTANCE_RANGE_M = 100..1000
        const val ALERT_DISTANCE_STEP_M = 50
    }
}

enum class AlertMode {
    /** Kun mens appen er åben på skærmen. Kræver ingen baggrundstilladelse. */
    FOREGROUND_ONLY,

    /** Også med skærmen slukket, via en foreground service med synlig notifikation. */
    BACKGROUND,
}
