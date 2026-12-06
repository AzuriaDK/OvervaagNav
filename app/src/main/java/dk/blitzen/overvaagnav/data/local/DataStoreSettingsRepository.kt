package dk.blitzen.overvaagnav.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<UserSettings> = dataStore.data
        .map { prefs -> prefs.toSettings() }
        .distinctUntilChanged()

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_DONE] = completed }
    }

    override suspend fun setRule(category: Category, rule: Rule) {
        dataStore.edit { it[ruleKey(category)] = rule.name }
    }

    override suspend fun setRules(rules: Map<Category, Rule>) {
        dataStore.edit { prefs -> rules.forEach { (category, rule) -> prefs[ruleKey(category)] = rule.name } }
    }

    override suspend fun setAlertDistanceMeters(meters: Int) {
        val clamped = meters.coerceIn(UserSettings.ALERT_DISTANCE_RANGE_M)
        dataStore.edit { it[KEY_ALERT_DISTANCE] = clamped }
    }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SOUND] = enabled }
    }

    override suspend fun setAlertMode(mode: AlertMode) {
        dataStore.edit { it[KEY_ALERT_MODE] = mode.name }
    }

    override suspend fun setMapRegion(region: MapRegion) {
        dataStore.edit { it[KEY_MAP_REGION] = region.name }
    }

    override suspend fun completeOnboarding(rules: Map<Category, Rule>, region: MapRegion) {
        dataStore.edit { prefs ->
            rules.forEach { (category, rule) -> prefs[ruleKey(category)] = rule.name }
            prefs[KEY_MAP_REGION] = region.name
            prefs[KEY_ONBOARDING_DONE] = true
        }
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            onboardingCompleted = this[KEY_ONBOARDING_DONE] ?: defaults.onboardingCompleted,
            rules = Category.entries.associateWith { category ->
                this[ruleKey(category)]?.let { stored -> Rule.entries.firstOrNull { it.name == stored } }
                    ?: Rule.DEFAULT
            },
            alertDistanceMeters = (this[KEY_ALERT_DISTANCE] ?: defaults.alertDistanceMeters)
                .coerceIn(UserSettings.ALERT_DISTANCE_RANGE_M),
            soundEnabled = this[KEY_SOUND] ?: defaults.soundEnabled,
            alertMode = this[KEY_ALERT_MODE]?.let { stored -> AlertMode.entries.firstOrNull { it.name == stored } }
                ?: defaults.alertMode,
            mapRegion = this[KEY_MAP_REGION]?.let { stored -> MapRegion.entries.firstOrNull { it.name == stored } }
                ?: defaults.mapRegion,
        )
    }

    private companion object {
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val KEY_ALERT_DISTANCE = intPreferencesKey("alert_distance_m")
        val KEY_SOUND = booleanPreferencesKey("sound_enabled")
        val KEY_ALERT_MODE = stringPreferencesKey("alert_mode")
        val KEY_MAP_REGION = stringPreferencesKey("map_region")

        fun ruleKey(category: Category) = stringPreferencesKey("rule_${category.apiValue}")
    }
}
