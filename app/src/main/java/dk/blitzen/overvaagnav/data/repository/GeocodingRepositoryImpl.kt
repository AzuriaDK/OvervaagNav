package dk.blitzen.overvaagnav.data.repository

import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import dk.blitzen.overvaagnav.data.remote.apiCall
import dk.blitzen.overvaagnav.data.remote.toDomain
import dk.blitzen.overvaagnav.domain.model.AddressSuggestion
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.repository.GeocodingRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.round

@Singleton
class GeocodingRepositoryImpl @Inject constructor(
    private val api: OvervaagNavApi,
) : GeocodingRepository {

    override suspend fun search(query: String, near: LatLng?): AppResult<List<AddressSuggestion>> {
        val q = query.trim().replace(Regex("\\s+"), " ")
        if (q.length < GeocodingRepository.MIN_QUERY_LENGTH) return AppResult.Success(emptyList())
        // Bevidst ingen device_uuid her: en adressesøgning skal ikke kunne kobles til enheden.
        return apiCall {
            api.geocode(
                query = q,
                limit = LIMIT,
                lat = near?.latitude?.roundTo2(),
                lon = near?.longitude?.roundTo2(),
            ).mapNotNull { it.toDomain() }
        }
    }

    /** To decimaler ≈ 1 km: nok til at sortere nære adresser først uden at afsløre præcis position. */
    private fun Double.roundTo2(): Double = round(this * 100) / 100

    private companion object {
        const val LIMIT = 8
    }
}
