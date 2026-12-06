package dk.blitzen.overvaagnav.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    /** `null` = systemets sprog. */
    val selectedLanguage: AppLanguage? = null,
    val settings: UserSettings = UserSettings(),
    val deviceIdPreview: String? = null,
    val loaded: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val languageRepository: LanguageRepository,
    private val settingsRepository: SettingsRepository,
    private val deviceIdRepository: DeviceIdRepository,
) : ViewModel() {

    private val language = MutableStateFlow(languageRepository.current())
    private val deviceIdPreview = MutableStateFlow<String?>(null)

    val state: StateFlow<SettingsUiState> =
        combine(settingsRepository.settings, language, deviceIdPreview) { settings, lang, id ->
            SettingsUiState(selectedLanguage = lang, settings = settings, deviceIdPreview = id, loaded = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(selectedLanguage = language.value))

    init {
        viewModelScope.launch { deviceIdPreview.value = deviceIdRepository.getDeviceId().take(8) + "…" }
    }

    fun selectLanguage(lang: AppLanguage?) {
        if (lang == language.value) return
        language.value = lang
        // Aktiviteten genskabes af AppCompat, og UI'et skifter sprog med det samme.
        languageRepository.set(lang)
    }

    fun setRule(category: Category, rule: Rule) {
        viewModelScope.launch { settingsRepository.setRule(category, rule) }
    }

    fun setAlertDistance(meters: Int) {
        viewModelScope.launch { settingsRepository.setAlertDistanceMeters(meters) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEnabled(enabled) }
    }

    fun setAlertMode(mode: AlertMode) {
        viewModelScope.launch { settingsRepository.setAlertMode(mode) }
    }

    fun setMapRegion(region: MapRegion) {
        viewModelScope.launch { settingsRepository.setMapRegion(region) }
    }
}
