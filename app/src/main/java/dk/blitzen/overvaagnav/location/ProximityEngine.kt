package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.model.angleDifference

/**
 * Ren beslutningslogik for nærhedsadvarsler, uden Android-afhængigheder.
 *
 * Regler:
 * - Kun kategorier sat til Advar eller Undgå, og ikke punkter med status Bestridt.
 * - Inden for brugerens advarselsafstand.
 * - Når telefonen kender kørselsretningen, kun punkter foran (±[aheadToleranceDeg]), medmindre punktet
 *   er helt tæt på ([alwaysAlertWithinMeters]). Så advares der ikke om udstyr, man lige har passeret.
 * - Samme punkt annonceres højst én gang pr. [cooldownMillis].
 * - Banneret bliver stående til man er [clearFactor] × afstanden væk, så det ikke blinker ved grænsen.
 */
class ProximityEngine(
    private val cooldownMillis: Long = 10 * 60_000L,
    private val aheadToleranceDeg: Double = 70.0,
    private val alwaysAlertWithinMeters: Double = 60.0,
    private val clearFactor: Double = 1.2,
) {
    data class Result(
        /** Det punkt, banneret skal vise (eller null). */
        val current: ProximityAlert?,
        /** Sat, når der skal annonceres en ny advarsel nu. */
        val newAlert: ProximityAlert?,
    )

    private val lastAnnounced = HashMap<String, Long>()
    private var currentId: String? = null

    fun evaluate(
        fix: LocationFix,
        points: List<SurveillancePoint>,
        settings: UserSettings,
        nowMillis: Long,
    ): Result {
        val alertCategories = settings.alertCategories
        val radius = settings.alertDistanceMeters.toDouble()

        val candidates = points
            .filter { it.category in alertCategories && it.status != PointStatus.DISPUTED }
            .map { it to fix.location.distanceTo(it.location) }

        val nearest = candidates
            .filter { (point, distance) -> distance <= radius && isAhead(fix, point, distance) }
            .minByOrNull { it.second }

        val kept = currentId?.let { id ->
            candidates.firstOrNull { it.first.id == id }?.takeIf { it.second <= radius * clearFactor }
        }

        val shown = nearest ?: kept
        currentId = shown?.first?.id

        val announce = nearest?.takeIf { (point, _) ->
            val last = lastAnnounced[point.id]
            last == null || nowMillis - last >= cooldownMillis
        }
        announce?.let { lastAnnounced[it.first.id] = nowMillis }

        // Ryd gamle cooldowns, så kortet ikke vokser i lange ture.
        if (lastAnnounced.size > 500) {
            lastAnnounced.entries.removeAll { nowMillis - it.value >= cooldownMillis }
        }

        return Result(
            current = shown?.let { ProximityAlert(it.first, it.second) },
            newAlert = announce?.let { ProximityAlert(it.first, it.second) },
        )
    }

    fun reset() {
        currentId = null
    }

    private fun isAhead(fix: LocationFix, point: SurveillancePoint, distance: Double): Boolean {
        val heading = fix.bearing ?: return true
        if (distance <= alwaysAlertWithinMeters) return true
        val toPoint = fix.location.bearingTo(point.location)
        return angleDifference(heading.toDouble(), toPoint) <= aheadToleranceDeg
    }
}
