package dk.blitzen.overvaagnav.domain.model

/** En position fra telefonens GPS/netværk. Forlader aldrig telefonen af sig selv. */
data class LocationFix(
    val location: LatLng,
    val accuracyMeters: Float? = null,
    /** Kørselsretning 0–360°, kun når telefonen bevæger sig. */
    val bearing: Float? = null,
    val speedMps: Float? = null,
    val timeMillis: Long = System.currentTimeMillis(),
)
