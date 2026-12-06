package dk.blitzen.overvaagnav.ui.report

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.data.local.LocalPhoto
import dk.blitzen.overvaagnav.data.local.PhotoStore
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.PhotoCheck
import dk.blitzen.overvaagnav.domain.model.PhotoUpload
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import dk.blitzen.overvaagnav.location.CompassReader
import dk.blitzen.overvaagnav.ui.map.CameraCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ReportUiState(
    /** Punktets placering = kortets midte (sigtekornet). */
    val location: LatLng? = null,
    val category: Category? = null,
    val directionEnabled: Boolean = false,
    val direction: Int = 0,
    val readingCompass: Boolean = false,
    val comment: String = "",
    val photo: LocalPhoto? = null,
    val photoCheck: PhotoCheck? = null,
    val processingPhoto: Boolean = false,
    /** Eksisterende punkter i nærheden, så man kan se, om udstyret allerede er indberettet. */
    val nearbyPoints: List<SurveillancePoint> = emptyList(),
    val submitting: Boolean = false,
    val submitted: Boolean = false,
    val compassAvailable: Boolean = true,
) {
    val canSubmit: Boolean get() = location != null && category != null && !submitting && !processingPhoto
}

data class ReportMessage(@StringRes val text: Int, val detail: String? = null)

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val pointsRepository: PointsRepository,
    private val locationRepository: LocationRepository,
    private val photoStore: PhotoStore,
    private val compass: CompassReader,
) : ViewModel() {

    private val _state = MutableStateFlow(ReportUiState(compassAvailable = compass.isAvailable))
    val state: StateFlow<ReportUiState> = _state.asStateFlow()

    private val _messages = Channel<ReportMessage>(Channel.BUFFERED)
    val messages: Flow<ReportMessage> = _messages.receiveAsFlow()

    private val _camera = Channel<CameraCommand>(Channel.BUFFERED)
    val cameraCommands: Flow<CameraCommand> = _camera.receiveAsFlow()

    val userLocation: StateFlow<LocationFix?> =
        (if (locationRepository.hasPermission()) locationRepository.locationUpdates() else emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var centeredOnUser = false
    private var nearbyJob: Job? = null
    private var pendingCameraFile: File? = null

    // --- Placering ---

    fun onLocationFix(fix: LocationFix) {
        if (!centeredOnUser) {
            centeredOnUser = true
            _camera.trySend(CameraCommand.CenterOn(fix.location, PICK_ZOOM))
        }
    }

    fun centerOnMe() {
        userLocation.value?.let { _camera.trySend(CameraCommand.CenterOn(it.location, PICK_ZOOM)) }
            ?: _messages.trySend(ReportMessage(R.string.map_waiting_for_location))
    }

    fun onViewportIdle(bounds: BoundingBox, zoom: Double) {
        val center = LatLng((bounds.minLat + bounds.maxLat) / 2, (bounds.minLon + bounds.maxLon) / 2)
        _state.update { s -> s.copy(location = center, photoCheck = s.photo?.let { PhotoCheck.of(it.exifLocation, center) }) }
        nearbyJob?.cancel()
        if (zoom < NEARBY_MIN_ZOOM) return
        nearbyJob = viewModelScope.launch {
            delay(400)
            val result = pointsRepository.getPoints(bounds)
            if (result is AppResult.Success) _state.update { it.copy(nearbyPoints = result.value) }
        }
    }

    // --- Felter ---

    fun selectCategory(category: Category) = _state.update { it.copy(category = category) }

    fun setDirectionEnabled(enabled: Boolean) = _state.update { it.copy(directionEnabled = enabled) }

    fun setDirection(degrees: Int) = _state.update { it.copy(direction = ((degrees % 360) + 360) % 360, directionEnabled = true) }

    fun readCompass() {
        if (_state.value.readingCompass) return
        _state.update { it.copy(readingCompass = true) }
        viewModelScope.launch {
            val heading = compass.readHeading(_state.value.location ?: userLocation.value?.location)
            _state.update { it.copy(readingCompass = false) }
            if (heading != null) setDirection(heading) else _messages.send(ReportMessage(R.string.report_compass_failed))
        }
    }

    fun setComment(text: String) = _state.update { it.copy(comment = text.take(MAX_COMMENT)) }

    // --- Foto ---

    /** Fil og URI, som kameraappen skal gemme fotoet i. */
    fun cameraTarget(): android.net.Uri {
        val (file, uri) = photoStore.newCameraTarget()
        pendingCameraFile = file
        return uri
    }

    fun onCameraResult(success: Boolean) {
        val file = pendingCameraFile ?: return
        pendingCameraFile = null
        if (!success) {
            file.delete()
            return
        }
        processPhoto { photoStore.fromCameraFile(file) }
    }

    fun onGalleryResult(uri: android.net.Uri?) {
        uri ?: return
        processPhoto { photoStore.fromUri(uri) }
    }

    private fun processPhoto(load: suspend () -> LocalPhoto?) {
        _state.update { it.copy(processingPhoto = true) }
        viewModelScope.launch {
            val photo = load()
            photoStore.delete(_state.value.photo)
            _state.update { s ->
                s.copy(
                    processingPhoto = false,
                    photo = photo,
                    // Uden kendt placering endnu beregnes tjekket, når kortet har fundet sin midte.
                    photoCheck = photo?.let { p -> s.location?.let { PhotoCheck.of(p.exifLocation, it) } },
                )
            }
            if (photo == null) _messages.send(ReportMessage(R.string.report_photo_failed))
        }
    }

    fun removePhoto() {
        photoStore.delete(_state.value.photo)
        _state.update { it.copy(photo = null, photoCheck = null) }
    }

    // --- Indsend ---

    fun submit() {
        val s = _state.value
        val location = s.location ?: return
        val category = s.category ?: run {
            _messages.trySend(ReportMessage(R.string.report_choose_category))
            return
        }
        if (!s.canSubmit) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            val upload = s.photo?.let { photoStore.prepareForUpload(it) }
            val result = pointsRepository.report(
                NewPointReport(
                    category = category,
                    location = location,
                    direction = if (s.directionEnabled) s.direction else null,
                    comment = s.comment.trim().ifEmpty { null },
                    photo = upload?.let { PhotoUpload(it.file, it.mimeType) },
                ),
            )
            if (upload != null && upload.file != s.photo?.file) photoStore.delete(upload)
            when (result) {
                is AppResult.Success -> {
                    photoStore.delete(s.photo)
                    _state.update { it.copy(submitting = false, submitted = true, photo = null) }
                }
                is AppResult.Failure -> {
                    _state.update { it.copy(submitting = false) }
                    _messages.send(errorMessage(result.error))
                }
            }
        }
    }

    override fun onCleared() {
        if (!_state.value.submitted) photoStore.delete(_state.value.photo)
        pendingCameraFile?.delete()
        super.onCleared()
    }

    companion object {
        const val PICK_ZOOM = 17.0
        const val NEARBY_MIN_ZOOM = 13.0
        const val MAX_COMMENT = 500

        fun errorMessage(error: AppError): ReportMessage = when (error) {
            AppError.Network -> ReportMessage(R.string.error_network)
            AppError.Forbidden -> ReportMessage(R.string.error_forbidden)
            is AppError.Invalid -> ReportMessage(R.string.report_rejected, error.message)
            else -> ReportMessage(R.string.error_generic)
        }
    }
}
