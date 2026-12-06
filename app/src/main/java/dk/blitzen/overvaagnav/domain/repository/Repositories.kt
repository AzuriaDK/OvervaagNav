package dk.blitzen.overvaagnav.domain.repository

import dk.blitzen.overvaagnav.domain.model.AddressSuggestion
import dk.blitzen.overvaagnav.domain.model.AlertMode
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.Favorite
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.model.MapRegion
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.RoutePlan
import dk.blitzen.overvaagnav.domain.model.Rule
import dk.blitzen.overvaagnav.domain.model.StatusFilter
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.UserSettings
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.model.ProximityState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

// Interfaces, som UI'et (og senere Android Auto) afhænger af. Implementationerne ligger i data/.

interface PointsRepository {
    suspend fun getPoints(
        bounds: BoundingBox,
        categories: Set<Category> = Category.entries.toSet(),
        statusFilter: StatusFilter = StatusFilter.ALL,
    ): AppResult<List<SurveillancePoint>>

    suspend fun report(report: NewPointReport): AppResult<Unit>

    /** Fejler med [dk.blitzen.overvaagnav.domain.model.AppError.Conflict], hvis enheden allerede har stemt. */
    suspend fun vote(pointId: String, vote: VoteType): AppResult<Unit>

    suspend fun getMyPoints(): AppResult<List<SurveillancePoint>>

    suspend fun deleteMyPoint(pointId: String): AppResult<Unit>
}

interface RouteRepository {
    suspend fun planRoute(
        origin: LatLng,
        destination: LatLng,
        avoidCategories: Set<Category>,
        /** Valhalla-sprogkode til instruktionerne, fx "da-DK". */
        language: String? = null,
    ): AppResult<RoutePlan>
}

interface GeocodingRepository {
    /**
     * Søger efter adresser ("vejnavn nummer, by"). Under [MIN_QUERY_LENGTH] tegn returneres en tom liste
     * uden netværkskald. [near] bruges kun til at sortere nære resultater først og afrundes til ca. 1 km.
     */
    suspend fun search(query: String, near: LatLng? = null): AppResult<List<AddressSuggestion>>

    companion object {
        const val MIN_QUERY_LENGTH = 3
    }
}

interface FavoritesRepository {
    /** Senest kendte favoritter. Opdateres af [refresh], [add] og [delete]. */
    val favorites: StateFlow<List<Favorite>>

    suspend fun refresh(): AppResult<List<Favorite>>
    suspend fun add(name: String, location: LatLng): AppResult<Unit>
    suspend fun delete(favoriteId: String): AppResult<Unit>
}

interface LocationRepository {
    /** Om appen har mindst omtrentlig positionstilladelse lige nu. */
    fun hasPermission(): Boolean

    /**
     * Løbende positioner, så længe flowet indsamles. Uden tilladelse afsluttes flowet straks uden
     * værdier. Bruges af kortet nu og af nærhedsmotoren (trin 1.5) og Android Auto (Fase 2).
     */
    fun locationUpdates(intervalMillis: Long = 1_000): Flow<LocationFix>
}

/**
 * Nærhedsovervågning. Kører, så længe mindst én "holder" (kortskærmen eller baggrundstjenesten) har
 * kaldt [acquire] uden [release]. Uafhængig af UI, så Android Auto kan bruge den i Fase 2.
 */
interface ProximityMonitor {
    val state: StateFlow<ProximityState>

    /** Udsendes én gang pr. ny advarsel (efter cooldown). Lyd afspilles af monitoren selv. */
    val alerts: SharedFlow<ProximityAlert>

    fun acquire(holder: String)
    fun release(holder: String)
}

interface SettingsRepository {
    val settings: Flow<UserSettings>

    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setRule(category: Category, rule: Rule)
    suspend fun setRules(rules: Map<Category, Rule>)
    suspend fun setAlertDistanceMeters(meters: Int)
    suspend fun setSoundEnabled(enabled: Boolean)
    suspend fun setAlertMode(mode: AlertMode)
    suspend fun setMapRegion(region: MapRegion)

    /** Gemmer alle valg fra onboarding i én skrivning og markerer onboarding som færdig. */
    suspend fun completeOnboarding(rules: Map<Category, Rule>, region: MapRegion)
}
