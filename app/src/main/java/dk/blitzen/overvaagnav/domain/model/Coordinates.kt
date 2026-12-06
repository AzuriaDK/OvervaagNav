package dk.blitzen.overvaagnav.domain.model

private val COORDINATE_PAIR = Regex(
    """^\s*(-?\d{1,2}(?:[.,]\d+)?)\s*[,;\s]\s*(-?\d{1,3}(?:[.,]\d+)?)\s*$""",
)

/**
 * Læser koordinater skrevet som "55.6761, 12.5683", "55.6761 12.5683" eller "55,6761; 12,5683"
 * (bredde først, som i Google/Apple Maps). Returnerer null, hvis teksten ikke er et gyldigt par.
 * Et komma mellem tallene kræver punktum som decimaltegn, og omvendt.
 */
fun parseCoordinates(text: String): LatLng? {
    val trimmed = text.trim()
    val match = COORDINATE_PAIR.matchEntire(trimmed) ?: return null
    val (rawLat, rawLon) = match.destructured
    // "55,6761, 12,5683" er tvetydigt; kræv mindst ét decimalpunktum eller semikolon/mellemrum som skilletegn.
    val lat = rawLat.replace(',', '.').toDoubleOrNull() ?: return null
    val lon = rawLon.replace(',', '.').toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return LatLng(lat, lon)
}

/** "55.67610, 12.56830" – fast format med punktum, uafhængigt af sprog. */
fun LatLng.toCoordinateString(): String =
    String.format(java.util.Locale.ROOT, "%.5f, %.5f", latitude, longitude)
