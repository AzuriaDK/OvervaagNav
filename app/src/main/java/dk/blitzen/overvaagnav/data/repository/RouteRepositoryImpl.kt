package dk.blitzen.overvaagnav.data.repository

import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import dk.blitzen.overvaagnav.data.remote.apiCall
import dk.blitzen.overvaagnav.data.remote.dto.RouteRequestDto
import dk.blitzen.overvaagnav.data.remote.toDomain
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.RoutePlan
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import dk.blitzen.overvaagnav.domain.repository.RouteRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RouteRepositoryImpl @Inject constructor(
    private val api: OvervaagNavApi,
    private val deviceId: DeviceIdRepository,
) : RouteRepository {

    override suspend fun planRoute(
        origin: LatLng,
        destination: LatLng,
        avoidCategories: Set<Category>,
        language: String?,
    ): AppResult<RoutePlan> {
        val uuid = deviceId.getDeviceId()
        // avoid_categories sendes altid eksplicit: udelades feltet, undgår backenden alle fem kategorier.
        val body = RouteRequestDto(
            origin = listOf(origin.latitude, origin.longitude),
            destination = listOf(destination.latitude, destination.longitude),
            avoidCategories = avoidCategories.sortedBy { it.ordinal }.map { it.apiValue },
            deviceUuid = uuid,
            language = language,
        )
        return apiCall { api.planRoute(body).toDomain() }
    }
}
