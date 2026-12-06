package dk.blitzen.overvaagnav.domain.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "longitude out of range: $longitude" }
    }

    /** Storcirkelafstand i meter (haversine). Præcis nok til nærhedsadvarsler og EXIF-tjek. */
    fun distanceTo(other: LatLng): Double {
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a))
    }

    companion object {
        const val EARTH_RADIUS_M = 6_371_008.8
    }
}

data class BoundingBox(
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
) {
    init {
        require(minLat <= maxLat) { "minLat > maxLat" }
        require(minLon <= maxLon) { "minLon > maxLon" }
    }

    operator fun contains(point: LatLng): Boolean =
        point.latitude in minLat..maxLat && point.longitude in minLon..maxLon

    companion object {
        /** Hele Danmark inkl. Bornholm. Standardområde for kortet. */
        val DENMARK = BoundingBox(minLat = 54.5, minLon = 8.0, maxLat = 57.8, maxLon = 15.2)
    }
}
