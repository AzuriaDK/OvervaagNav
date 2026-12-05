package dk.blitzen.overvaagnav.ui.settings

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class SettingsUiState(
    /** `null` = systemets sprog. */
    val selectedLanguage: AppLanguage? = null,
    val languages: List<AppLanguage> = AppLanguage.entries,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val languageRepository: LanguageRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState(selectedLanguage = languageRepository.current()))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    fun selectLanguage(language: AppLanguage?) {
        if (language == _state.value.selectedLanguage) return
        _state.value = _state.value.copy(selectedLanguage = language)
        // Aktiviteten genskabes af AppCompat, og UI'et skifter sprog med det samme.
        languageRepository.set(language)
    }
}
