package dk.blitzen.overvaagnav.domain.model

/**
 * De 8 understøttede sprog. [nativeName] vises altid på sproget selv, så brugeren kan finde sit sprog
 * uanset hvilket sprog appen står på lige nu. Engelsk er fallback via `values/strings.xml`.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    EN("en", "English"),
    DA("da", "Dansk"),
    DE("de", "Deutsch"),
    SV("sv", "Svenska"),
    NB("nb", "Norsk bokmål"),
    NL("nl", "Nederlands"),
    FR("fr", "Français"),
    ES("es", "Español");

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
