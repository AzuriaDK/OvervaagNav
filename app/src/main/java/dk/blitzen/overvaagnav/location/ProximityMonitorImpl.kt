package dk.blitzen.overvaagnav.location

import dk.blitzen.overvaagnav.di.ApplicationScope
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.model.ProximityState
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Kører nærhedsmotoren, så længe nogen holder den aktiv. Kortet holder den, mens det er synligt;
 * baggrundstjenesten holder den, når brugeren har valgt advarsler i baggrunden.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProximityMonitorImpl @Inject constructor(
    private val locationRepository: LocationRepository,
    private val pointsRepository: PointsRepository,
    private val settingsRepository: SettingsRepository,
    private val alertPlayer: AlertAnnouncer,
    @ApplicationScope private val scope: CoroutineScope,
) : ProximityMonitor {

    private val holders = MutableStateFlow<Set<String>>(emptySet())
    private val _state = MutableStateFlow(ProximityState())
    override val state: StateFlow<ProximityState> = _state.asStateFlow()

    private val _alerts = MutableSharedFlow<ProximityAlert>(extraBufferCapacity = 8)
    override val alerts: SharedFlow<ProximityAlert> = _alerts.asSharedFlow()

    init {
        scope.launch {
            holders.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { active ->
                if (active) run() else _state.value = ProximityState()
            }
        }
    }

    override fun acquire(holder: String) = holders.update { it + holder }

    override fun release(holder: String) = holders.update { it - holder }

    private suspend fun run() {
        val engine = ProximityEngine()
        val tracker = NearbyPointsTracker(pointsRepository)
        _state.value = ProximityState(active = true)
        combine(locationRepository.locationUpdates(), settingsRepository.settings) { fix, settings -> fix to settings }
            .collect { (fix, settings) ->
                val now = System.currentTimeMillis()
                val points = tracker.pointsAround(fix.location, settings.alertCategories, now)
                val result = engine.evaluate(fix, points, settings, now)
                _state.value = ProximityState(active = true, current = result.current)
                result.newAlert?.let { alert ->
                    _alerts.tryEmit(alert)
                    if (settings.soundEnabled) alertPlayer.announce(alert)
                }
            }
    }
}
