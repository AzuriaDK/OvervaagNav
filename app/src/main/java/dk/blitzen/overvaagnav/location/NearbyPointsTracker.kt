package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.repository.PointsRepository

/**
 * Holder en lokal cache af punkter omkring brugeren, uafhængigt af hvad kortet viser. Henter igen, når
 * brugeren har flyttet sig en tredjedel af radius, kategorierne ændres, eller cachen er gammel.
 * Ved netværksfejl beholdes de gamle punkter, og der prøves igen efter [retryMillis].
 */
class NearbyPointsTracker(
    private val repository: PointsRepository,
    private val radiusMeters: Double = 5_000.0,
    private val maxAgeMillis: Long = 5 * 60_000L,
    private val retryMillis: Long = 30_000L,
) {
    private var center: LatLng? = null
    private var categories: Set<Category> = emptySet()
    private var fetchedAt = Long.MIN_VALUE / 2
    private var nextAttemptAt = Long.MIN_VALUE / 2
    private var cached: List<SurveillancePoint> = emptyList()

    suspend fun pointsAround(location: LatLng, wanted: Set<Category>, nowMillis: Long): List<SurveillancePoint> {
        if (wanted.isEmpty()) return emptyList()
        val c = center
        val needsFetch = c == null ||
            wanted != categories ||
            c.distanceTo(location) > radiusMeters / 3 ||
            nowMillis - fetchedAt > maxAgeMillis
        if (needsFetch && nowMillis >= nextAttemptAt) {
            when (val result = repository.getPoints(location.boundsAround(radiusMeters), wanted)) {
                is AppResult.Success -> {
                    cached = result.value
                    center = location
                    categories = wanted
                    fetchedAt = nowMillis
                    nextAttemptAt = nowMillis
                }
                is AppResult.Failure -> nextAttemptAt = nowMillis + retryMillis
            }
        }
        return cached.filter { it.category in wanted }
    }
}
