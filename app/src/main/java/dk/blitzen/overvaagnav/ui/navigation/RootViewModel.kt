package dk.blitzen.overvaagnav.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Afgør én gang pr. aktivitet, om appen starter i onboarding. Værdien låses, så NavHost'ens
 * startdestination ikke skifter undervejs (fx når onboarding gemmes).
 */
@HiltViewModel
class RootViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _startInOnboarding = MutableStateFlow<Boolean?>(null)
    val startInOnboarding: StateFlow<Boolean?> = _startInOnboarding.asStateFlow()

    init {
        viewModelScope.launch {
            _startInOnboarding.value = !settingsRepository.settings.first().onboardingCompleted
        }
    }
}
