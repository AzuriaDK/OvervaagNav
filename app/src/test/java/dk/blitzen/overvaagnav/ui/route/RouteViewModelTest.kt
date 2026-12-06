package dk.blitzen.overvaagnav.ui.route

import androidx.lifecycle.SavedStateHandle
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AddressSuggestion
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.Favorite
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.Maneuver
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.model.ProximityState
import dk.blitzen.overvaagnav.domain.model.Route
import dk.blitzen.overvaagnav.domain.model.RoutePlan
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.repository.FavoritesRepository
import dk.blitzen.overvaagnav.domain.repository.GeocodingRepository
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.domain.repository.RouteRepository
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
class RouteViewModelTest {

    private val origin = LatLng(55.0, 12.0)
    private val dest = LatLng(55.0 + 1000 / 111_320.0, 12.0)
    private val straight = Route(1.0, 100.0, listOf(origin, dest), listOf(Maneuver("Kør mod nord.", 1.0, 100.0, 1), Maneuver("Du er fremme.", 0.0, 0.0, 4)))
    private val plan = RoutePlan(straight, straight.copy(distanceKm = 1.2), 2, emptyList(), 0.2, 30.0)

    private class FakeRoutes(val plan: RoutePlan) : RouteRepository {
        var lastAvoid: Set<Category>? = null
        var lastLanguage: String? = null
        var calls = 0
        override suspend fun planRoute(origin: LatLng, destination: LatLng, avoidCategories: Set<Category>, language: String?): AppResult<RoutePlan> {
            calls++
            lastAvoid = avoidCategories
            lastLanguage = language
            return AppResult.Success(plan)
        }
    }

    private class FakeGeo : GeocodingRepository {
        var calls = 0
        override suspend fun search(query: String, near: LatLng?): AppResult<List<AddressSuggestion>> {
            calls++
            return AppResult.Success(listOf(AddressSuggestion("Vesterbrogade 1, 1620 København V", "Vesterbrogade", "1", "1620", "København V", LatLng(55.675, 12.567))))
        }
    }

    private class FakeFavorites : FavoritesRepository {
        override val favorites = MutableStateFlow<List<Favorite>>(emptyList())
        var added: String? = null
        override suspend fun refresh() = AppResult.Success(favorites.value)
        override suspend fun add(name: String, location: LatLng): AppResult<Unit> {
            added = name
            favorites.value = favorites.value + Favorite("1", name, location)
            return AppResult.Success(Unit)
        }
        override suspend fun delete(favoriteId: String) = AppResult.Success(Unit)
    }

    private class FakeSettings : SettingsRepository {
        override val settings = MutableStateFlow(UserSettings(rules = mapOf(Category.ANPR to Rule.AVOID), mapRegion = MapRegion.DENMARK))
        override suspend fun setOnboardingCompleted(completed: Boolean) {}
        override suspend fun setRule(category: Category, rule: Rule) {}
        override suspend fun setRules(rules: Map<Category, Rule>) {}
        override suspend fun setAlertDistanceMeters(meters: Int) {}
        override suspend fun setSoundEnabled(enabled: Boolean) {}
        override suspend fun setAlertMode(mode: AlertMode) {}
        override suspend fun setMapRegion(region: MapRegion) {}
        override suspend fun completeOnboarding(rules: Map<Category, Rule>, region: MapRegion) {}
    }

    private class FakeLanguage : LanguageRepository {
        override fun current() = AppLanguage.DA
        override fun set(language: AppLanguage?) {}
    }

    private inner class FakeLocation(val granted: Boolean = true) : LocationRepository {
        override fun hasPermission() = granted
        override fun locationUpdates(intervalMillis: Long): Flow<LocationFix> = flowOf(LocationFix(origin))
    }

    private class FakeMonitor : ProximityMonitor {
        val holders = mutableSetOf<String>()
        override val state = MutableStateFlow(ProximityState())
        override val alerts = MutableSharedFlow<ProximityAlert>()
        override fun acquire(holder: String) { holders += holder }
        override fun release(holder: String) { holders -= holder }
    }

    private val routes = FakeRoutes(plan)
    private val geo = FakeGeo()
    private val favorites = FakeFavorites()
    private val monitor = FakeMonitor()

    private fun TestScope.vm(location: LocationRepository = FakeLocation()): RouteViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return RouteViewModel(SavedStateHandle(), routes, geo, favorites, FakeSettings(), FakeLanguage(), location, monitor)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `typing searches after debounce and coordinates are recognised`() = runTest {
        val vm = vm()
        vm.onQueryChange("Ves")
        vm.onQueryChange("Vester")
        vm.onQueryChange("Vesterbrogade 1")
        advanceUntilIdle()
        assertEquals(1, geo.calls)
        assertEquals(1, vm.state.value.suggestions.size)

        vm.onQueryChange("55.68, 12.57")
        advanceUntilIdle()
        assertEquals(LatLng(55.68, 12.57), vm.state.value.coordinateSuggestion)
        assertEquals(1, geo.calls) // koordinater søges ikke som adresse
    }

    @Test
    fun `selecting a destination plans with avoid categories and app language`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.selectSuggestion(geo.search("x", null).let { (it as AppResult.Success).value.first() })
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals(RouteStage.RESULT, s.stage)
        assertEquals(plan, s.plan)
        assertEquals(RouteChoice.AVOIDED, s.choice)
        assertEquals(setOf(Category.ANPR), routes.lastAvoid)
        assertEquals("da-DK", routes.lastLanguage)
    }

    @Test
    fun `without location permission the user is told and nothing is planned`() = runTest {
        val vm = vm(FakeLocation(granted = false))
        vm.selectCoordinates(dest)
        advanceUntilIdle()
        assertEquals(RouteStage.PICK, vm.state.value.stage)
        assertEquals(0, routes.calls)
        assertEquals(R.string.route_need_location, vm.messages.first().text)
    }

    @Test
    fun `navigation tracks progress, detects off route and releases monitor`() = runTest {
        val vm = vm()
        vm.selectCoordinates(dest)
        advanceUntilIdle()
        vm.startNavigation()
        assertEquals(RouteStage.NAVIGATING, vm.state.value.stage)
        assertTrue("route-navigation" in monitor.holders)

        vm.onLocationFix(LocationFix(LatLng(55.0 + 300 / 111_320.0, 12.0)))
        val nav = vm.state.value.navigation!!
        assertEquals(700.0, nav.distanceToNextMeters, 10.0)
        assertEquals("Du er fremme.", nav.nextInstruction)
        assertFalse(nav.offRoute)

        val far = LocationFix(LatLng(55.002, 12.01)) // ca. 600 m øst for ruten
        repeat(2) { vm.onLocationFix(far) }
        assertFalse("kræver 3 positioner i træk", vm.state.value.navigation!!.offRoute)
        vm.onLocationFix(far)
        assertTrue(vm.state.value.navigation!!.offRoute)

        vm.stopNavigation()
        assertEquals(RouteStage.RESULT, vm.state.value.stage)
        assertNull(vm.state.value.navigation)
        assertTrue(monitor.holders.isEmpty())
    }

    @Test
    fun `saving a favourite uses the given name or the destination label`() = runTest {
        val vm = vm()
        vm.selectCoordinates(dest)
        advanceUntilIdle()
        vm.saveFavorite("")
        advanceUntilIdle()
        assertEquals(vm.state.value.destination!!.label, favorites.added)
        assertEquals(R.string.route_favorite_saved, vm.messages.first().text)
    }

    @Test
    fun `bounds of route points`() {
        val b = RouteViewModel.boundsOf(listOf(LatLng(55.0, 12.0), LatLng(56.0, 10.0)))!!
        assertEquals(55.0, b.minLat, 0.0)
        assertEquals(10.0, b.minLon, 0.0)
        assertNull(RouteViewModel.boundsOf(emptyList()))
    }
}
