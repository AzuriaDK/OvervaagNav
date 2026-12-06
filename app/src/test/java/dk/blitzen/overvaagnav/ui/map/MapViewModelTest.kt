package dk.blitzen.overvaagnav.ui.map

import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.StatusFilter
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.model.ProximityState
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import kotlinx.coroutines.flow.MutableSharedFlow
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {

    private val copenhagen = BoundingBox(55.60, 12.45, 55.75, 12.65)
    private val point = SurveillancePoint(
        id = "p1", category = Category.ANPR, status = PointStatus.VERIFIED, location = LatLng(55.676, 12.568),
        direction = 90, comment = null, photoUrl = null, isOwn = false, verifiedCount = 1, disputedCount = 0, createdAt = null,
    )

    private class FakePoints(var points: List<SurveillancePoint>) : PointsRepository {
        var getCalls = 0
        var lastBounds: BoundingBox? = null
        var voteResult: AppResult<Unit> = AppResult.Success(Unit)
        var deleteResult: AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getPoints(bounds: BoundingBox, categories: Set<Category>, statusFilter: StatusFilter): AppResult<List<SurveillancePoint>> {
            getCalls++
            lastBounds = bounds
            return AppResult.Success(points)
        }
        override suspend fun report(report: NewPointReport) = AppResult.Success(Unit)
        override suspend fun vote(pointId: String, vote: VoteType) = voteResult
        override suspend fun getMyPoints() = AppResult.Success(points.filter { it.isOwn })
        override suspend fun deleteMyPoint(pointId: String) = deleteResult
    }

    private class FakeLocation(var granted: Boolean) : LocationRepository {
        override fun hasPermission() = granted
        override fun locationUpdates(intervalMillis: Long): Flow<LocationFix> = emptyFlow()
    }

    private class FakeSettings : SettingsRepository {
        override val settings = MutableStateFlow(UserSettings(mapRegion = MapRegion.NORDIC))
        override suspend fun setOnboardingCompleted(completed: Boolean) {}
        override suspend fun setRule(category: Category, rule: Rule) {}
        override suspend fun setRules(rules: Map<Category, Rule>) {}
        override suspend fun setAlertDistanceMeters(meters: Int) {}
        override suspend fun setSoundEnabled(enabled: Boolean) {}
        override suspend fun setAlertMode(mode: AlertMode) {}
        override suspend fun setMapRegion(region: MapRegion) {}
        override suspend fun completeOnboarding(rules: Map<Category, Rule>, region: MapRegion) {}
    }

    private class FakeMonitor : ProximityMonitor {
        val holders = mutableSetOf<String>()
        override val state = MutableStateFlow(ProximityState())
        override val alerts = MutableSharedFlow<ProximityAlert>()
        override fun acquire(holder: String) { holders += holder }
        override fun release(holder: String) { holders -= holder }
    }

    private val monitor = FakeMonitor()

    private fun TestScope.vm(points: FakePoints, location: FakeLocation = FakeLocation(true)): MapViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return MapViewModel(points, location, FakeSettings(), monitor)
    }

    @Test
    fun `map holds proximity monitor while visible`() = runTest {
        val vm = vm(FakePoints(emptyList()))
        vm.startMonitoring()
        assertEquals(setOf("map-screen"), monitor.holders)
        vm.stopMonitoring()
        assertTrue(monitor.holders.isEmpty())
    }

    @Test
    fun `alert mode follows settings`() = runTest {
        val vm = vm(FakePoints(emptyList()))
        advanceUntilIdle()
        assertEquals(AlertMode.FOREGROUND_ONLY, vm.state.value.alertMode)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `initial region comes from settings`() = runTest {
        val vm = vm(FakePoints(emptyList()))
        advanceUntilIdle()
        assertEquals(MapRegion.NORDIC, vm.state.value.initialRegion)
    }

    @Test
    fun `viewport loads points with margin and caches small pans`() = runTest {
        val repo = FakePoints(listOf(point))
        val vm = vm(repo)

        vm.onViewportIdle(copenhagen, 13.0)
        advanceUntilIdle()
        assertEquals(1, repo.getCalls)
        assertEquals(listOf(point), vm.state.value.points)
        val fetched = repo.lastBounds!!
        assertTrue("henter mere end det synlige", fetched.minLat < copenhagen.minLat && fetched.maxLon > copenhagen.maxLon)

        // Lille panorering inden for det hentede område: intet nyt kald.
        vm.onViewportIdle(BoundingBox(55.61, 12.46, 55.74, 12.64), 13.2)
        advanceUntilIdle()
        assertEquals(1, repo.getCalls)
    }

    @Test
    fun `rapid viewport changes are debounced into one request`() = runTest {
        val repo = FakePoints(emptyList())
        val vm = vm(repo)
        repeat(5) { i -> vm.onViewportIdle(BoundingBox(55.0 + i, 12.0, 55.5 + i, 12.5), 12.0) }
        advanceUntilIdle()
        assertEquals(1, repo.getCalls)
    }

    @Test
    fun `zoomed far out shows hint and does not fetch`() = runTest {
        val repo = FakePoints(listOf(point))
        val vm = vm(repo)
        vm.onViewportIdle(BoundingBox(35.0, -10.0, 71.0, 31.0), 3.5)
        advanceUntilIdle()
        assertEquals(0, repo.getCalls)
        assertTrue(vm.state.value.zoomTooLow)
    }

    @Test
    fun `409 on vote shows already voted message`() = runTest {
        val repo = FakePoints(listOf(point)).apply { voteResult = AppResult.Failure(AppError.Conflict) }
        val vm = vm(repo)
        vm.onViewportIdle(copenhagen, 13.0)
        advanceUntilIdle()
        vm.selectPoint("p1")
        vm.vote(VoteType.VERIFY)
        advanceUntilIdle()
        assertEquals(R.string.point_already_voted, vm.messages.first().text)
        assertEquals(1, repo.getCalls) // ingen genindlæsning ved fejl
        assertFalse(vm.state.value.actionInProgress)
    }

    @Test
    fun `successful vote thanks the user and reloads points`() = runTest {
        val repo = FakePoints(listOf(point))
        val vm = vm(repo)
        vm.onViewportIdle(copenhagen, 13.0)
        advanceUntilIdle()
        vm.selectPoint("p1")
        vm.vote(VoteType.DISPUTE)
        advanceUntilIdle()
        assertEquals(R.string.point_vote_thanks, vm.messages.first().text)
        assertEquals(2, repo.getCalls)
    }

    @Test
    fun `deleting own point removes it and closes the sheet`() = runTest {
        val own = point.copy(id = "mine", isOwn = true)
        val repo = FakePoints(listOf(point, own))
        val vm = vm(repo)
        vm.onViewportIdle(copenhagen, 13.0)
        advanceUntilIdle()
        vm.selectPoint("mine")
        repo.points = listOf(point)
        vm.deleteOwn()
        advanceUntilIdle()
        assertNull(vm.state.value.selectedPointId)
        assertEquals(listOf("p1"), vm.state.value.points.map { it.id })
        assertEquals(R.string.point_deleted, vm.messages.first().text)
    }

    @Test
    fun `center without permission asks to open settings`() = runTest {
        val vm = vm(FakePoints(emptyList()), FakeLocation(granted = false))
        vm.centerOnMe()
        val msg = vm.messages.first()
        assertEquals(R.string.map_location_needed, msg.text)
        assertTrue(msg.openSettings)
    }

    @Test
    fun `first location fix centers once and gestures stop following`() = runTest {
        val vm = vm(FakePoints(emptyList()))
        val fix = LocationFix(LatLng(55.7, 12.5))
        vm.onLocationFix(fix)
        vm.onLocationFix(fix.copy(location = LatLng(55.8, 12.6)))
        val first = vm.cameraCommands.first()
        assertEquals(CameraCommand.CenterOn(LatLng(55.7, 12.5), MapViewModel.USER_ZOOM), first)

        vm.onUserGesture()
        assertFalse(vm.state.value.followUser)
    }

    @Test
    fun `after a report the map thanks the user and reloads`() = runTest {
        val repo = FakePoints(listOf(point))
        val vm = vm(repo)
        vm.onViewportIdle(copenhagen, 13.0)
        advanceUntilIdle()
        vm.onPointReported()
        advanceUntilIdle()
        assertEquals(R.string.report_thanks, vm.messages.first().text)
        assertEquals(2, repo.getCalls)
    }

    @Test
    fun `bounding box expansion stays within valid coordinates`() {
        val e = BoundingBox(-89.0, -179.0, 89.0, 179.0).expanded(0.5)
        assertEquals(-90.0, e.minLat, 0.0)
        assertEquals(180.0, e.maxLon, 0.0)
    }

    @Test
    fun `date formatting tolerates server format and garbage`() {
        assertTrue(formatDate("2026-11-30T19:18:30.808563+00:00")!!.contains("2026"))
        assertNull(formatDate("not a date"))
        assertNull(formatDate(null))
    }
}
