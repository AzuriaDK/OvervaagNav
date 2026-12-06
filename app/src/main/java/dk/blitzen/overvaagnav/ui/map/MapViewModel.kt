package dk.blitzen.overvaagnav.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    /** Kun de første tegn vises, som bekræftelse på at ID'et er oprettet. */
    val deviceIdPreview: String? = null,
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val deviceIdRepository: DeviceIdRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val id = deviceIdRepository.getDeviceId()
            _state.value = MapUiState(deviceIdPreview = id.take(8) + "…")
        }
    }
}
