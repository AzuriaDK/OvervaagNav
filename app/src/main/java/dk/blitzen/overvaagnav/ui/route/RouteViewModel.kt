package dk.blitzen.overvaagnav.ui.route

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.AddressSuggestion
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.Favorite
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.Route
import dk.blitzen.overvaagnav.domain.model.RoutePlan
import dk.blitzen.overvaagnav.domain.model.parseCoordinates
import dk.blitzen.overvaagnav.domain.model.toCoordinateString
import dk.blitzen.overvaagnav.domain.repository.FavoritesRepository
import dk.blitzen.overvaagnav.domain.repository.GeocodingRepository
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.domain.repository.RouteRepository
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import dk.blitzen.overvaagnav.location.RouteProgress
import dk.blitzen.overvaagnav.ui.map.CameraCommand
import dk.blitzen.overvaagnav.ui.navigation.PlanRouteRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class RouteStage { PICK, MAP_PICK, PLANNING, RESULT, NAVIGATING }

enum class RouteChoice { NORMAL, AVOIDED }

data class Place(val label: String, val location: LatLng)

data class NavigationState(
    val route: Route,
    val nextInstruction: String?,
    val currentInstruction: String,
    val distanceToNextMeters: Double,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    val offRoute: Boolean,
    val arrived: Boolean,
)

data class RouteUiState(
    val stage: RouteStage = RouteStage.PICK,
    val query: String = "",
    val suggestions: List<AddressSuggestion> = emptyList(),
    /** Fortolkning af søgefeltet som koordinater, hvis det er gyldigt. */
    val coordinateSuggestion: LatLng? = null,
    val searching: Boolean = false,
    val searchError: AppError? = null,
    val favorites: List<Favorite> = emptyList(),
    val destination: Place? = null,
    val plan: RoutePlan? = null,
    val planError: AppError? = null,
    val choice: RouteChoice = RouteChoice.AVOIDED,
    val avoidCategories: Set<Category> = emptySet(),
    val navigation: NavigationState? = null,
    val savingFavorite: Boolean = false,
) {
    val selectedRoute: Route?
        get() = plan?.let { if (choice == RouteChoice.AVOIDED) it.avoidedRoute else it.normalRoute }
}

data class RouteMessage(@StringRes val text: Int)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class RouteViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val routeRepository: RouteRepository,
    private val geocodingRepository: GeocodingRepository,
    private val favoritesRepository: FavoritesRepository,
    private val settingsRepository: SettingsRepository,
    private val languageRepository: LanguageRepository,
    private val locationRepository: LocationRepository,
    private val proximityMonitor: ProximityMonitor,
) : ViewModel() {

    private val _state = MutableStateFlow(RouteUiState())
    val state: StateFlow<RouteUiState> = _state.asStateFlow()

    private val _messages = Channel<RouteMessage>(Channel.BUFFERED)
    val messages: Flow<RouteMessage> = _messages.receiveAsFlow()

    private val _camera = Channel<CameraCommand>(Channel.BUFFERED)
    val cameraCommands: Flow<CameraCommand> = _camera.receiveAsFlow()

    /** Positionen, kun mens skærmen er synlig. */
    val userLocation: StateFlow<LocationFix?> =
        (if (locationRepository.hasPermission()) locationRepository.locationUpdates() else kotlinx.coroutines.flow.emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var searchJob: Job? = null
    private var progress: RouteProgress? = null
    private var offRouteCount = 0

    init {
        viewModelScope.launch {
            val avoid = settingsRepository.settings.first().avoidCategories
            _state.update { it.copy(avoidCategories = avoid) }
        }
        viewModelScope.launch {
            favoritesRepository.favorites.collect { favs -> _state.update { it.copy(favorites = favs) } }
        }
        viewModelScope.launch { favoritesRepository.refresh() }

        // Åbnet fra en favorit: planlæg straks.
        val args = runCatching { savedStateHandle.toRoute<PlanRouteRoute>() }.getOrNull()
        if (args?.lat != null && args.lon != null) {
            selectDestination(Place(args.name ?: LatLng(args.lat, args.lon).toCoordinateString(), LatLng(args.lat, args.lon)))
        }
    }

    // --- Destination ---

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query, coordinateSuggestion = parseCoordinates(query), searchError = null) }
        searchJob?.cancel()
        if (query.trim().length < GeocodingRepository.MIN_QUERY_LENGTH || parseCoordinates(query) != null) {
            _state.update { it.copy(suggestions = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _state.update { it.copy(searching = true) }
            val near = userLocation.value?.location
            when (val result = geocodingRepository.search(query, near)) {
                is AppResult.Success -> _state.update { it.copy(suggestions = result.value, searching = false) }
                is AppResult.Failure -> _state.update { it.copy(suggestions = emptyList(), searching = false, searchError = result.error) }
            }
        }
    }

    fun selectSuggestion(suggestion: AddressSuggestion) = selectDestination(Place(suggestion.label, suggestion.location))

    fun selectCoordinates(location: LatLng) = selectDestination(Place(location.toCoordinateString(), location))

    fun selectFavorite(favorite: Favorite) = selectDestination(Place(favorite.name, favorite.location))

    fun startMapPick() = _state.update { it.copy(stage = RouteStage.MAP_PICK) }

    fun confirmMapPick(center: LatLng, label: String) = selectDestination(Place(label, center))

    fun backToPick() {
        stopNavigationInternal()
        _state.update { it.copy(stage = RouteStage.PICK, plan = null, planError = null, navigation = null) }
    }

    private fun selectDestination(place: Place) {
        _state.update { it.copy(destination = place, stage = RouteStage.PLANNING, planError = null, plan = null) }
        plan()
    }

    // --- Planlægning ---

    fun plan() {
        val destination = _state.value.destination ?: return
        _state.update { it.copy(stage = RouteStage.PLANNING, planError = null) }
        viewModelScope.launch {
            val origin = awaitOrigin()
            if (origin == null) {
                _state.update { it.copy(stage = RouteStage.PICK) }
                _messages.send(RouteMessage(R.string.route_need_location))
                return@launch
            }
            val avoid = settingsRepository.settings.first().avoidCategories
            when (val result = routeRepository.planRoute(origin, destination.location, avoid, valhallaLanguage())) {
                is AppResult.Success -> {
                    val plan = result.value
                    _state.update {
                        it.copy(stage = RouteStage.RESULT, plan = plan, avoidCategories = avoid, choice = RouteChoice.AVOIDED)
                    }
                    boundsOf(plan.normalRoute.coordinates + plan.avoidedRoute.coordinates)?.let {
                        _camera.send(CameraCommand.FitBounds(it))
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(stage = RouteStage.RESULT, planError = result.error) }
            }
        }
    }

    /** Venter op til 10 sekunder på en GPS-position, hvis der ikke allerede er en. */
    private suspend fun awaitOrigin(): LatLng? {
        userLocation.value?.let { return it.location }
        if (!locationRepository.hasPermission()) return null
        return kotlinx.coroutines.withTimeoutOrNull(10_000) {
            locationRepository.locationUpdates().first().location
        }
    }

    private fun valhallaLanguage(): String {
        val lang = languageRepository.current() ?: AppLanguage.fromTag(Locale.getDefault().toLanguageTag()) ?: AppLanguage.EN
        return lang.valhallaLanguage
    }

    fun choose(choice: RouteChoice) = _state.update { it.copy(choice = choice) }

    // --- Favoritter ---

    fun saveFavorite(name: String) {
        val destination = _state.value.destination ?: return
        if (_state.value.savingFavorite) return
        _state.update { it.copy(savingFavorite = true) }
        viewModelScope.launch {
            val result = favoritesRepository.add(name.ifBlank { destination.label }, destination.location)
            _state.update { it.copy(savingFavorite = false) }
            _messages.send(
                RouteMessage(
                    when (result) {
                        is AppResult.Success -> R.string.route_favorite_saved
                        is AppResult.Failure -> if (result.error == AppError.Network) R.string.error_network else R.string.error_generic
                    },
                ),
            )
        }
    }

    // --- Navigation ---

    fun startNavigation() {
        val route = _state.value.selectedRoute ?: return
        progress = RouteProgress(route)
        offRouteCount = 0
        proximityMonitor.acquire(MONITOR_HOLDER)
        val first = route.maneuvers.firstOrNull()?.instruction.orEmpty()
        _state.update {
            it.copy(
                stage = RouteStage.NAVIGATING,
                navigation = NavigationState(
                    route = route,
                    nextInstruction = route.maneuvers.getOrNull(1)?.instruction,
                    currentInstruction = first,
                    distanceToNextMeters = route.maneuvers.firstOrNull()?.lengthKm?.times(1000) ?: 0.0,
                    remainingMeters = route.distanceKm * 1000,
                    remainingSeconds = route.timeSeconds,
                    offRoute = false,
                    arrived = false,
                ),
            )
        }
    }

    /** Kaldes af skærmen for hver ny position under navigation. */
    fun onLocationFix(fix: LocationFix) {
        val tracker = progress ?: return
        val nav = _state.value.navigation ?: return
        val snap = tracker.update(fix.location)
        offRouteCount = if (snap.distanceFromRouteMeters > RouteProgress.OFF_ROUTE_METERS) offRouteCount + 1 else 0
        val maneuvers = nav.route.maneuvers
        _state.update {
            it.copy(
                navigation = nav.copy(
                    currentInstruction = maneuvers.getOrNull(snap.currentManeuver)?.instruction.orEmpty(),
                    nextInstruction = snap.nextManeuver?.let { i -> maneuvers.getOrNull(i)?.instruction },
                    distanceToNextMeters = snap.distanceToNextMeters,
                    remainingMeters = snap.remainingMeters,
                    remainingSeconds = snap.remainingSeconds,
                    offRoute = offRouteCount >= OFF_ROUTE_FIXES,
                    arrived = snap.arrived,
                ),
            )
        }
    }

    /** Ny rute fra nuværende position, med samme valg (normal/uden om). */
    fun recalculate() {
        val choice = _state.value.choice
        stopNavigationInternal()
        _state.update { it.copy(navigation = null) }
        viewModelScope.launch {
            plan()
            // Vent på, at planlægningen er færdig, og start igen med samme valg.
            val done = _state.first { s -> s.stage == RouteStage.RESULT || s.stage == RouteStage.PICK }
            if (done.plan != null) {
                choose(choice)
                startNavigation()
            }
        }
    }

    fun stopNavigation() {
        stopNavigationInternal()
        _state.update { it.copy(stage = RouteStage.RESULT, navigation = null) }
    }

    private fun stopNavigationInternal() {
        if (progress != null) proximityMonitor.release(MONITOR_HOLDER)
        progress = null
        offRouteCount = 0
    }

    override fun onCleared() {
        stopNavigationInternal()
        super.onCleared()
    }

    companion object {
        private const val MONITOR_HOLDER = "route-navigation"
        const val SEARCH_DEBOUNCE_MS = 350L
        const val OFF_ROUTE_FIXES = 3

        fun boundsOf(points: List<LatLng>): BoundingBox? {
            if (points.isEmpty()) return null
            return BoundingBox(
                minLat = points.minOf { it.latitude },
                minLon = points.minOf { it.longitude },
                maxLat = points.maxOf { it.latitude },
                maxLon = points.maxOf { it.longitude },
            )
        }
    }
}
