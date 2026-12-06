package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.Route
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Følger brugerens fremdrift langs en rute til simpel turn-by-turn. Ren logik uden Android, så den
 * kan genbruges i Android Auto (Fase 2).
 *
 * Valhalla-manøvrer: manøvre i beskriver handlingen ved sin start og har længden frem til manøvre i+1.
 * Den næste instruktion, der skal vises, er derfor manøvre i+1, med afstanden til slutningen af manøvre i.
 */
class RouteProgress(private val route: Route) {

    data class Snapshot(
        /** Indeks på den manøvre, brugeren er i gang med. */
        val currentManeuver: Int,
        /** Indeks på den næste instruktion, der skal vises (null ved sidste strækning). */
        val nextManeuver: Int?,
        /** Meter til næste instruktion (eller til målet ved sidste strækning). */
        val distanceToNextMeters: Double,
        val remainingMeters: Double,
        val remainingSeconds: Double,
        val distanceFromRouteMeters: Double,
        val arrived: Boolean,
    )

    private val points = route.coordinates
    private val cumulative: DoubleArray = DoubleArray(points.size).also { cum ->
        for (i in 1 until points.size) cum[i] = cum[i - 1] + points[i - 1].distanceTo(points[i])
    }
    val totalMeters: Double = cumulative.lastOrNull() ?: 0.0

    /** Kumulativ slutafstand for hver manøvre, skaleret så summen passer med polylinjens længde. */
    private val maneuverEnds: DoubleArray = run {
        val lengthsKm = route.maneuvers.map { it.lengthKm.coerceAtLeast(0.0) }
        val sum = lengthsKm.sum()
        val scale = if (sum > 0) totalMeters / (sum * 1000.0) else 0.0
        var acc = 0.0
        DoubleArray(lengthsKm.size) { i ->
            acc += lengthsKm[i] * 1000.0 * scale
            acc
        }
    }

    fun update(location: LatLng): Snapshot {
        if (points.size < 2) {
            return Snapshot(0, null, 0.0, 0.0, 0.0, 0.0, arrived = true)
        }
        val (progress, offRoute) = project(location)
        val remaining = (totalMeters - progress).coerceAtLeast(0.0)

        val current = maneuverEnds.indexOfFirst { it > progress + 1.0 }
            .let { if (it == -1) (maneuverEnds.size - 1).coerceAtLeast(0) else it }
        val hasNext = current + 1 < route.maneuvers.size
        val distanceToNext = if (maneuverEnds.isNotEmpty()) (maneuverEnds[current] - progress).coerceAtLeast(0.0) else remaining

        val remainingSeconds = if (totalMeters > 0) route.timeSeconds * remaining / totalMeters else 0.0
        return Snapshot(
            currentManeuver = current,
            nextManeuver = if (hasNext) current + 1 else null,
            distanceToNextMeters = distanceToNext,
            remainingMeters = remaining,
            remainingSeconds = remainingSeconds,
            distanceFromRouteMeters = offRoute,
            arrived = remaining < ARRIVAL_METERS && offRoute < ARRIVAL_METERS * 2,
        )
    }

    /** Nærmeste punkt på ruten: (afstand langs ruten, afstand fra ruten), begge i meter. */
    private fun project(location: LatLng): Pair<Double, Double> {
        // Lokal flad projektion omkring brugeren; præcis nok på de korte afstande, der betyder noget.
        val kx = METERS_PER_DEGREE * cos(Math.toRadians(location.latitude))
        val ky = METERS_PER_DEGREE
        var bestDist = Double.MAX_VALUE
        var bestProgress = 0.0
        for (i in 0 until points.size - 1) {
            val ax = (points[i].longitude - location.longitude) * kx
            val ay = (points[i].latitude - location.latitude) * ky
            val bx = (points[i + 1].longitude - location.longitude) * kx
            val by = (points[i + 1].latitude - location.latitude) * ky
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val px = ax + t * dx
            val py = ay + t * dy
            val d = hypot(px, py)
            if (d < bestDist) {
                bestDist = d
                bestProgress = cumulative[i] + t * (cumulative[i + 1] - cumulative[i])
            }
        }
        return bestProgress to bestDist
    }

    companion object {
        const val ARRIVAL_METERS = 30.0
        const val OFF_ROUTE_METERS = 60.0
        private const val METERS_PER_DEGREE = 111_320.0
    }
}
