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

    /** Startkurs fra denne position mod [other] i grader 0–360 (0 = nord, 90 = øst). */
    fun bearingTo(other: LatLng): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(other.latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360.0) % 360.0
    }

    /** Kvadrat omkring positionen med "radius" [meters] i hver retning. */
    fun boundsAround(meters: Double): BoundingBox {
        val dLat = meters / METERS_PER_DEGREE_LAT
        val dLon = meters / (METERS_PER_DEGREE_LAT * cos(Math.toRadians(latitude)).coerceAtLeast(0.01))
        return BoundingBox(
            minLat = (latitude - dLat).coerceAtLeast(-90.0),
            minLon = (longitude - dLon).coerceAtLeast(-180.0),
            maxLat = (latitude + dLat).coerceAtMost(90.0),
            maxLon = (longitude + dLon).coerceAtMost(180.0),
        )
    }

    companion object {
        const val EARTH_RADIUS_M = 6_371_008.8
        const val METERS_PER_DEGREE_LAT = 111_320.0
    }
}

/** Mindste vinkelforskel mellem to kurser i grader (0–180). */
fun angleDifference(a: Double, b: Double): Double {
    val d = ((a - b) % 360.0 + 360.0) % 360.0
    return if (d > 180.0) 360.0 - d else d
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
