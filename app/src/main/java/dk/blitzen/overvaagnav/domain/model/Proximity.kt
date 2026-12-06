package dk.blitzen.overvaagnav.domain.model

/** Et punkt i en kategori sat til Advar/Undgå, som brugeren er tæt på. */
data class ProximityAlert(
    val point: SurveillancePoint,
    val distanceMeters: Double,
)

data class ProximityState(
    /** Om nærhedsovervågningen kører lige nu (kort åbent eller baggrundstjeneste). */
    val active: Boolean = false,
    /** Nærmeste aktuelle advarsel, vises som banner. */
    val current: ProximityAlert? = null,
)
