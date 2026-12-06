package dk.blitzen.overvaagnav.domain.model

/** Svar fra `/api/v1/route`: en normal rute og en rute uden om de valgte kategorier. */
data class RoutePlan(
    val normalRoute: Route,
    val avoidedRoute: Route,
    /** Antal punkter på den normale rute (det, brugeren undgår ved at vælge den anden). */
    val encounteredCount: Int,
    val encountered: List<EncounteredPoint>,
    val distanceDifferenceKm: Double,
    val timeDifferenceSeconds: Double,
)

data class Route(
    val distanceKm: Double,
    val timeSeconds: Double,
    val coordinates: List<LatLng>,
    val maneuvers: List<Maneuver>,
)

data class Maneuver(
    val instruction: String,
    /** Valhalla angiver længden i km. */
    val lengthKm: Double,
    val timeSeconds: Double,
    /** Valhallas manøvretype (fx 10 = højresving). Null hvis ukendt. */
    val type: Int?,
)

data class EncounteredPoint(
    val id: String,
    val category: Category,
    val location: LatLng,
    val comment: String?,
    val status: PointStatus,
)
