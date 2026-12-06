package dk.blitzen.overvaagnav.ui.map

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.ProximityState
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    val initialRegion: MapRegion? = null,
    val points: List<SurveillancePoint> = emptyList(),
    val loading: Boolean = false,
    val loadError: AppError? = null,
    /** Kortet er zoomet så langt ud, at punkter ikke hentes. */
    val zoomTooLow: Boolean = false,
    val selectedPointId: String? = null,
    val actionInProgress: Boolean = false,
    val followUser: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val alertMode: AlertMode = AlertMode.FOREGROUND_ONLY,
) {
    val selectedPoint: SurveillancePoint? get() = points.firstOrNull { it.id == selectedPointId }
}

/** Engangsbeskeder til en snackbar. */
data class MapMessage(@StringRes val text: Int, val openSettings: Boolean = false)

private data class Viewport(val bounds: BoundingBox, val zoom: Double)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel @Inject constructor(
    private val pointsRepository: PointsRepository,
    private val locationRepository: LocationRepository,
    settingsRepository: SettingsRepository,
    private val proximityMonitor: ProximityMonitor,
) : ViewModel() {

    /** Aktuel nærhedsadvarsel til banneret. */
    val proximity: StateFlow<ProximityState> = proximityMonitor.state

    private val _state = MutableStateFlow(MapUiState(hasLocationPermission = locationRepository.hasPermission()))
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private val _messages = Channel<MapMessage>(Channel.BUFFERED)
    val messages: Flow<MapMessage> = _messages.receiveAsFlow()

    private val _camera = Channel<CameraCommand>(Channel.BUFFERED)
    val cameraCommands: Flow<CameraCommand> = _camera.receiveAsFlow()

    /**
     * Brugerens position, kun mens skærmen er synlig (WhileSubscribed). Genstartes, når tilladelsen
     * ændres.
     */
    val userLocation: StateFlow<LocationFix?> = _state
        .map { it.hasLocationPermission }
        .distinctUntilChanged()
        .flatMapLatest { granted -> if (granted) locationRepository.locationUpdates() else emptyFlow() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val viewport = MutableStateFlow<Viewport?>(null)
    private var lastFetch: Fetch? = null
    private var centeredOnFirstFix = false

    init {
        viewModelScope.launch {
            val region = settingsRepository.settings.first().mapRegion
            _state.update { it.copy(initialRegion = region) }
        }
        viewModelScope.launch {
            settingsRepository.settings.map { it.alertMode }.distinctUntilChanged().collect { mode ->
                _state.update { it.copy(alertMode = mode) }
            }
        }
        viewModelScope.launch {
            viewport.filterNotNull().debounce(VIEWPORT_DEBOUNCE_MS).collectLatest { load(it, force = false) }
        }
    }

    // --- Kort og hentning ---

    fun onViewportIdle(bounds: BoundingBox, zoom: Double) {
        viewport.value = Viewport(bounds, zoom)
    }

    fun retry() {
        viewport.value?.let { vp -> viewModelScope.launch { load(vp, force = true) } }
    }

    private suspend fun load(vp: Viewport, force: Boolean) {
        if (vp.zoom < MIN_FETCH_ZOOM) {
            _state.update { it.copy(zoomTooLow = true, loading = false, loadError = null) }
            return
        }
        _state.update { it.copy(zoomTooLow = false) }

        val previous = lastFetch
        val now = System.currentTimeMillis()
        if (!force && previous != null && previous.covers(vp.bounds) && now - previous.timeMillis < CACHE_MS) return

        // Hent lidt mere end det synlige, så små panoreringer ikke giver nye kald.
        val fetchBounds = vp.bounds.expanded(FETCH_MARGIN)
        _state.update { it.copy(loading = true, loadError = null) }
        when (val result = pointsRepository.getPoints(fetchBounds)) {
            is AppResult.Success -> {
                lastFetch = Fetch(fetchBounds, now)
                _state.update { it.copy(points = result.value, loading = false) }
            }
            is AppResult.Failure -> _state.update { it.copy(loading = false, loadError = result.error) }
        }
    }

    private fun refreshAfterChange() {
        lastFetch = null
        retry()
    }

    // --- Nærhedsadvarsler ---

    /** Kortet holder nærhedsovervågningen kørende, mens det er synligt. */
    fun startMonitoring() = proximityMonitor.acquire(MONITOR_HOLDER)

    fun stopMonitoring() = proximityMonitor.release(MONITOR_HOLDER)

    /** Åbner detaljearket for den aktuelle advarsel. */
    fun openAlert(point: SurveillancePoint) {
        if (_state.value.points.none { it.id == point.id }) {
            _state.update { it.copy(points = it.points + point) }
        }
        selectPoint(point.id)
    }

    // --- Position ---

    /** Kaldes, når skærmen vises igen, så en ny tilladelse fra systemindstillinger opdages. */
    fun refreshPermission() {
        _state.update { it.copy(hasLocationPermission = locationRepository.hasPermission()) }
    }

    /**
     * Kaldes af skærmen for hver ny position. Positionen indsamles kun af UI'et (ikke her i init),
     * så GPS'en slukkes, når appen ikke er på skærmen.
     */
    fun onLocationFix(fix: LocationFix) {
        if (!centeredOnFirstFix) {
            centeredOnFirstFix = true
            _camera.trySend(CameraCommand.CenterOn(fix.location, USER_ZOOM))
        }
    }

    fun centerOnMe() {
        if (!_state.value.hasLocationPermission) {
            _messages.trySend(MapMessage(R.string.map_location_needed, openSettings = true))
            return
        }
        val fix = userLocation.value
        if (fix == null) {
            _messages.trySend(MapMessage(R.string.map_waiting_for_location))
            return
        }
        _state.update { it.copy(followUser = true) }
        _camera.trySend(CameraCommand.CenterOn(fix.location, USER_ZOOM))
    }

    fun onUserGesture() {
        if (_state.value.followUser) _state.update { it.copy(followUser = false) }
    }

    // --- Detaljer, stemmer og sletning ---

    fun selectPoint(id: String) = _state.update { it.copy(selectedPointId = id) }

    fun dismissPoint() = _state.update { it.copy(selectedPointId = null) }

    fun vote(type: VoteType) {
        val point = _state.value.selectedPoint ?: return
        if (_state.value.actionInProgress) return
        _state.update { it.copy(actionInProgress = true) }
        viewModelScope.launch {
            val result = pointsRepository.vote(point.id, type)
            _state.update { it.copy(actionInProgress = false) }
            when (result) {
                is AppResult.Success -> {
                    _messages.send(MapMessage(R.string.point_vote_thanks))
                    refreshAfterChange()
                }
                is AppResult.Failure -> _messages.send(MapMessage(voteErrorText(result.error)))
            }
        }
    }

    fun deleteOwn() {
        val point = _state.value.selectedPoint ?: return
        if (!point.isOwn || _state.value.actionInProgress) return
        _state.update { it.copy(actionInProgress = true) }
        viewModelScope.launch {
            val result = pointsRepository.deleteMyPoint(point.id)
            _state.update { it.copy(actionInProgress = false) }
            when (result) {
                is AppResult.Success -> {
                    _state.update { s -> s.copy(selectedPointId = null, points = s.points.filterNot { it.id == point.id }) }
                    _messages.send(MapMessage(R.string.point_deleted))
                    refreshAfterChange()
                }
                is AppResult.Failure -> _messages.send(MapMessage(errorText(result.error)))
            }
        }
    }

    /** Efter en indberetning: tak, og genindlæs, så det nye punkt vises. */
    fun onPointReported() {
        _messages.trySend(MapMessage(R.string.report_thanks))
        refreshAfterChange()
    }

    private data class Fetch(val bounds: BoundingBox, val timeMillis: Long) {
        fun covers(b: BoundingBox) =
            b.minLat >= bounds.minLat && b.maxLat <= bounds.maxLat && b.minLon >= bounds.minLon && b.maxLon <= bounds.maxLon
    }

    override fun onCleared() {
        proximityMonitor.release(MONITOR_HOLDER)
        super.onCleared()
    }

    companion object {
        private const val MONITOR_HOLDER = "map-screen"
        const val MIN_FETCH_ZOOM = 6.0
        const val USER_ZOOM = 14.5
        const val VIEWPORT_DEBOUNCE_MS = 350L
        const val CACHE_MS = 60_000L
        const val FETCH_MARGIN = 0.25

        @StringRes
        fun voteErrorText(error: AppError): Int = when (error) {
            AppError.Conflict -> R.string.point_already_voted
            else -> errorText(error)
        }

        @StringRes
        fun errorText(error: AppError): Int = when (error) {
            AppError.Network -> R.string.error_network
            AppError.Forbidden -> R.string.error_forbidden
            AppError.NotFound -> R.string.error_not_found
            else -> R.string.error_generic
        }
    }
}

/** Udvider med en brøkdel af højde/bredde i hver retning, holdt inden for gyldige koordinater. */
internal fun BoundingBox.expanded(fraction: Double): BoundingBox {
    val dLat = (maxLat - minLat) * fraction
    val dLon = (maxLon - minLon) * fraction
    return BoundingBox(
        minLat = (minLat - dLat).coerceAtLeast(-90.0),
        minLon = (minLon - dLon).coerceAtLeast(-180.0),
        maxLat = (maxLat + dLat).coerceAtMost(90.0),
        maxLon = (maxLon + dLon).coerceAtMost(180.0),
    )
}

