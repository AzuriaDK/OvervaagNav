package dk.blitzen.overvaagnav.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OnboardingPage { LANGUAGE, REGION, RULES, LOCATION }

data class OnboardingUiState(
    val page: OnboardingPage = OnboardingPage.LANGUAGE,
    val language: AppLanguage? = null,
    val region: MapRegion = MapRegion.DENMARK,
    val rules: Map<Category, Rule> = UserSettings().rules,
    val saving: Boolean = false,
    val finished: Boolean = false,
) {
    val pageNumber: Int get() = page.ordinal + 1
    val pageCount: Int get() = OnboardingPage.entries.size
    val isFirst: Boolean get() = page.ordinal == 0
    val isLast: Boolean get() = page.ordinal == OnboardingPage.entries.lastIndex
}

/**
 * Holder kladden under onboarding. ViewModel'en overlever, at aktiviteten genskabes ved sprogskift,
 * så brugeren bliver på samme side. Valgene gemmes først samlet ved [finish].
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val languageRepository: LanguageRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState(language = languageRepository.current()))
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    // Hvad brugeren selv har ændret. De indlæste værdier må ikke overskrive disse valg.
    private var regionEdited = false
    private val editedCategories = mutableSetOf<Category>()

    init {
        // Udfyld med nuværende valg, så "Vis introduktion igen" starter fra brugerens indstillinger.
        // Alt tilgås på main-tråden (viewModelScope), så der er ingen samtidighed mellem felterne.
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            _state.update { s ->
                s.copy(
                    region = if (regionEdited) s.region else current.mapRegion,
                    rules = current.rules + s.rules.filterKeys { it in editedCategories },
                )
            }
        }
    }

    fun next() = _state.update { s ->
        if (s.isLast) s else s.copy(page = OnboardingPage.entries[s.page.ordinal + 1])
    }

    fun back() = _state.update { s ->
        if (s.isFirst) s else s.copy(page = OnboardingPage.entries[s.page.ordinal - 1])
    }

    fun selectLanguage(language: AppLanguage?) {
        if (language == _state.value.language) return
        _state.update { it.copy(language = language) }
        languageRepository.set(language)
    }

    fun selectRegion(region: MapRegion) {
        regionEdited = true
        _state.update { it.copy(region = region) }
    }

    fun setRule(category: Category, rule: Rule) {
        editedCategories += category
        _state.update { it.copy(rules = it.rules + (category to rule)) }
    }

    fun finish() {
        val s = _state.value
        if (s.saving || s.finished) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            settingsRepository.completeOnboarding(rules = s.rules, region = s.region)
            _state.update { it.copy(saving = false, finished = true) }
        }
    }
}
