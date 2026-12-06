package dk.blitzen.overvaagnav.ui.onboarding

import dk.blitzen.overvaagnav.data.local.DataStoreSettingsRepository
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule as JUnitRule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    @get:JUnitRule
    val tmp = TemporaryFolder()

    private lateinit var storeScope: CoroutineScope
    private lateinit var settings: DataStoreSettingsRepository
    private val language = object : LanguageRepository {
        var value: AppLanguage? = null
        override fun current() = value
        override fun set(language: AppLanguage?) { value = language }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = storeScope) { java.io.File(tmp.root, "test.preferences_pb") }
        settings = DataStoreSettingsRepository(store)
    }

    @After
    fun tearDown() {
        storeScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `pages are bounded and finish saves everything in one go`() = runTest {
        val vm = OnboardingViewModel(settings, language)
        assertTrue(vm.state.value.isFirst)
        vm.back()
        assertEquals(OnboardingPage.LANGUAGE, vm.state.value.page)

        vm.selectLanguage(AppLanguage.DA)
        assertEquals(AppLanguage.DA, language.value)

        repeat(10) { vm.next() }
        assertEquals(OnboardingPage.LOCATION, vm.state.value.page)
        assertTrue(vm.state.value.isLast)

        vm.selectRegion(MapRegion.NORDIC)
        vm.setRule(Category.ANPR, Rule.AVOID)
        vm.setRule(Category.ACOUSTIC, Rule.SHOW_ONLY)
        assertFalse(settings.settings.first().onboardingCompleted) // intet gemt før finish

        vm.finish()
        // DataStore skriver på IO-tråde; vent på at flaget er sat.
        val saved = settings.settings.first { it.onboardingCompleted }
        assertTrue(vm.state.value.finished || saved.onboardingCompleted)
        assertEquals(MapRegion.NORDIC, saved.mapRegion)
        assertEquals(Rule.AVOID, saved.ruleFor(Category.ANPR))
        assertEquals(Rule.SHOW_ONLY, saved.ruleFor(Category.ACOUSTIC))
        assertEquals(Rule.ALERT, saved.ruleFor(Category.CCTV))
        assertEquals(setOf(Category.ANPR), saved.avoidCategories)
    }

    @Test
    fun `rerun prefills stored choices without overwriting new edits`() = runTest {
        settings.completeOnboarding(
            rules = mapOf(Category.CCTV to Rule.AVOID, Category.WIFI_BT to Rule.SHOW_ONLY),
            region = MapRegion.EUROPE,
        )
        val vm = OnboardingViewModel(settings, language)
        vm.setRule(Category.CCTV, Rule.ALERT) // brugeren når at ændre, før indlæsningen er færdig

        val loaded = vm.state.first { it.region == MapRegion.EUROPE }
        assertEquals(Rule.ALERT, loaded.rules[Category.CCTV]) // brugerens valg bevaret
        assertEquals(Rule.SHOW_ONLY, loaded.rules[Category.WIFI_BT]) // gemt valg indlæst
    }

    @Test
    fun `alert distance is clamped to the allowed range`() = runTest {
        settings.setAlertDistanceMeters(5_000)
        assertEquals(1_000, settings.settings.first().alertDistanceMeters)
        settings.setAlertDistanceMeters(10)
        assertEquals(100, settings.settings.first().alertDistanceMeters)
    }
}
