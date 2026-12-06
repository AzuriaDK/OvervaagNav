package dk.blitzen.overvaagnav.domain.model

/**
 * De 8 understøttede sprog. [nativeName] vises altid på sproget selv, så brugeren kan finde sit sprog
 * uanset hvilket sprog appen står på lige nu. Engelsk er fallback via `values/strings.xml`.
 */
enum class AppLanguage(val tag: String, val nativeName: String, val valhallaLanguage: String) {
    EN("en", "English", "en-US"),
    DA("da", "Dansk", "da-DK"),
    DE("de", "Deutsch", "de-DE"),
    SV("sv", "Svenska", "sv-SE"),
    NB("nb", "Norsk bokmål", "nb-NO"),
    NL("nl", "Nederlands", "nl-NL"),
    FR("fr", "Français", "fr-FR"),
    ES("es", "Español", "es-ES");

    companion object {
        fun fromTag(tag: String?): AppLanguage? {
            if (tag.isNullOrBlank()) return null
            val language = tag.substringBefore('-').substringBefore('_').lowercase()
            // Ældre Android-versioner rapporterer norsk bokmål som "no".
            val normalized = if (language == "no") "nb" else language
            return entries.firstOrNull { it.tag == normalized }
        }
    }
}
