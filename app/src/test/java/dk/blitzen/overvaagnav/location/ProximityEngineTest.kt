package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.StatusFilter
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.model.angleDifference
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProximityEngineTest {

    // Punkt på Rådhuspladsen; positioner nord/syd for det langs samme længdegrad.
    private val origin = LatLng(55.6761, 12.5683)
    private fun north(meters: Double) = LatLng(origin.latitude + meters / 111_320.0, origin.longitude)

    private fun point(id: String = "p", category: Category = Category.ANPR, status: PointStatus = PointStatus.VERIFIED) =
        SurveillancePoint(id, category, status, origin, null, null, null, false, 0, 0, null)

    private val settings = UserSettings(alertDistanceMeters = 300)

    @Test
    fun `alerts within distance and not outside`() {
        val engine = ProximityEngine()
        assertNull(engine.evaluate(LocationFix(north(400.0)), listOf(point()), settings, 0).current)
        val r = engine.evaluate(LocationFix(north(250.0)), listOf(point()), settings, 1_000)
        assertNotNull(r.newAlert)
        assertEquals(250.0, r.current!!.distanceMeters, 2.0)
    }

    @Test
    fun `show only and disputed points never alert`() {
        val engine = ProximityEngine()
        val s = settings.copy(rules = mapOf(Category.CCTV to Rule.SHOW_ONLY))
        val points = listOf(point("a", Category.CCTV), point("b", status = PointStatus.DISPUTED))
        assertNull(engine.evaluate(LocationFix(north(50.0)), points, s, 0).current)
    }

    @Test
    fun `same point is announced once per cooldown but banner stays`() {
        val engine = ProximityEngine(cooldownMillis = 60_000)
        assertNotNull(engine.evaluate(LocationFix(north(200.0)), listOf(point()), settings, 0).newAlert)
        val again = engine.evaluate(LocationFix(north(150.0)), listOf(point()), settings, 5_000)
        assertNull(again.newAlert)
        assertNotNull(again.current)
        assertNotNull(engine.evaluate(LocationFix(north(100.0)), listOf(point()), settings, 61_000).newAlert)
    }

    @Test
    fun `banner clears only after hysteresis`() {
        val engine = ProximityEngine(clearFactor = 1.2)
        engine.evaluate(LocationFix(north(280.0)), listOf(point()), settings, 0)
        assertNotNull("lige over grænsen: stadig vist", engine.evaluate(LocationFix(north(330.0)), listOf(point()), settings, 1).current)
        assertNull("over 1.2 x afstand: ryddet", engine.evaluate(LocationFix(north(380.0)), listOf(point()), settings, 2).current)
    }

    @Test
    fun `when moving, only points ahead are announced`() {
        val engine = ProximityEngine()
        // Brugeren er nord for punktet. Kører mod nord (væk) = punktet er bagved.
        val away = engine.evaluate(LocationFix(north(200.0), bearing = 0f), listOf(point()), settings, 0)
        assertNull(away.newAlert)
        // Kører mod syd (mod punktet).
        val toward = engine.evaluate(LocationFix(north(200.0), bearing = 180f), listOf(point()), settings, 1)
        assertNotNull(toward.newAlert)
    }

    @Test
    fun `very close points alert regardless of heading`() {
        val engine = ProximityEngine(alwaysAlertWithinMeters = 60.0)
        assertNotNull(engine.evaluate(LocationFix(north(40.0), bearing = 0f), listOf(point()), settings, 0).newAlert)
    }

    @Test
    fun `nearest of several points is shown`() {
        val engine = ProximityEngine()
        val far = point("far").copy(location = LatLng(origin.latitude - 200 / 111_320.0, origin.longitude))
        val near = point("near")
        val r = engine.evaluate(LocationFix(north(50.0)), listOf(far, near), settings, 0)
        assertEquals("near", r.current!!.point.id)
    }

    @Test
    fun `bearing and angle helpers`() {
        assertEquals(0.0, origin.bearingTo(north(100.0)), 0.5)
        assertEquals(180.0, north(100.0).bearingTo(origin), 0.5)
        assertEquals(20.0, angleDifference(350.0, 10.0), 1e-9)
        assertEquals(180.0, angleDifference(0.0, 180.0), 1e-9)
        val box = origin.boundsAround(1_000.0)
        assertEquals(1_000.0, origin.distanceTo(LatLng(box.maxLat, origin.longitude)), 5.0)
    }

    // --- NearbyPointsTracker ---

    private class CountingRepo(var fail: Boolean = false) : PointsRepository {
        var calls = 0
        override suspend fun getPoints(bounds: BoundingBox, categories: Set<Category>, statusFilter: StatusFilter): AppResult<List<SurveillancePoint>> {
            calls++
            return if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(listOf(
                SurveillancePoint("x", Category.ANPR, PointStatus.VERIFIED, LatLng(55.0, 12.0), null, null, null, false, 0, 0, null),
            ))
        }
        override suspend fun report(report: NewPointReport) = AppResult.Success(Unit)
        override suspend fun vote(pointId: String, vote: VoteType) = AppResult.Success(Unit)
        override suspend fun getMyPoints() = AppResult.Success(emptyList<SurveillancePoint>())
        override suspend fun deleteMyPoint(pointId: String) = AppResult.Success(Unit)
    }

    @Test
    fun `tracker refetches only after moving, category change or age`() = runTest {
        val repo = CountingRepo()
        val tracker = NearbyPointsTracker(repo, radiusMeters = 3_000.0, maxAgeMillis = 60_000)
        val cats = setOf(Category.ANPR)
        tracker.pointsAround(origin, cats, 0)
        tracker.pointsAround(north(500.0), cats, 1_000) // under 1/3 radius
        assertEquals(1, repo.calls)
        tracker.pointsAround(north(1_200.0), cats, 2_000) // over 1/3 radius
        assertEquals(2, repo.calls)
        tracker.pointsAround(north(1_200.0), cats + Category.CCTV, 3_000)
        assertEquals(3, repo.calls)
        tracker.pointsAround(north(1_200.0), cats + Category.CCTV, 70_000)
        assertEquals(4, repo.calls)
    }

    @Test
    fun `tracker keeps old points on failure and waits before retrying`() = runTest {
        val repo = CountingRepo()
        val tracker = NearbyPointsTracker(repo, radiusMeters = 3_000.0, retryMillis = 30_000)
        val cats = setOf(Category.ANPR)
        assertEquals(1, tracker.pointsAround(origin, cats, 0).size)
        repo.fail = true
        assertEquals(1, tracker.pointsAround(north(2_000.0), cats, 1_000).size) // gamle punkter beholdes
        tracker.pointsAround(north(2_000.0), cats, 5_000)
        assertEquals(2, repo.calls) // venter med nyt forsøg
        tracker.pointsAround(north(2_000.0), cats, 32_000)
        assertEquals(3, repo.calls)
    }
}
