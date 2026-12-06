package dk.blitzen.overvaagnav.domain.model

/** Kortets standardområde ved opstart. Brugeren kan altid flytte kortet frit. */
enum class MapRegion(val bounds: BoundingBox) {
    DENMARK(BoundingBox.DENMARK),
    NORDIC(BoundingBox(minLat = 54.5, minLon = 4.5, maxLat = 71.2, maxLon = 31.6)),
    EUROPE(BoundingBox(minLat = 35.0, minLon = -10.5, maxLat = 71.2, maxLon = 31.6)),
}
