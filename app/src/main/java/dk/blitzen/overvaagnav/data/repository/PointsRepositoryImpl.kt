package dk.blitzen.overvaagnav.data.repository

import dk.blitzen.overvaagnav.data.remote.ApiConfig
import dk.blitzen.overvaagnav.data.remote.ApiJson
import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import dk.blitzen.overvaagnav.data.remote.apiCall
import dk.blitzen.overvaagnav.data.remote.apiCallUnit
import dk.blitzen.overvaagnav.data.remote.toDomain
import dk.blitzen.overvaagnav.data.remote.toMyPoint
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.BoundingBox
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.NewPointReport
import dk.blitzen.overvaagnav.domain.model.StatusFilter
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import dk.blitzen.overvaagnav.domain.model.VoteType
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PointsRepositoryImpl @Inject constructor(
    private val api: OvervaagNavApi,
    private val deviceId: DeviceIdRepository,
    private val config: ApiConfig,
) : PointsRepository {

    override suspend fun getPoints(
        bounds: BoundingBox,
        categories: Set<Category>,
        statusFilter: StatusFilter,
    ): AppResult<List<SurveillancePoint>> {
        // Ingen kategorier valgt = intet at vise. Vi spørger ikke serveren (et tomt filter kunne give alt).
        if (categories.isEmpty()) return AppResult.Success(emptyList())
        val uuid = deviceId.getDeviceId()
        return apiCall {
            api.getPoints(
                minLat = bounds.minLat,
                minLon = bounds.minLon,
                maxLat = bounds.maxLat,
                maxLon = bounds.maxLon,
                categories = categories.sortedBy { it.ordinal }.joinToString(",") { it.apiValue },
                statusFilter = statusFilter.name,
                deviceUuid = uuid,
            ).features.mapNotNull { it.toDomain(config.baseUrl) }
        }
    }

    override suspend fun report(report: NewPointReport): AppResult<Unit> {
        val uuid = deviceId.getDeviceId()
        val photoPart = report.photo?.let { photo ->
            MultipartBody.Part.createFormData(
                name = "photo",
                filename = photo.file.name,
                body = photo.file.asRequestBody(photo.mimeType.toMediaType()),
            )
        }
        return apiCallUnit {
            api.createPoint(
                category = report.category.apiValue.asText(),
                // Double.toString er sprog-uafhængig (altid punktum), så "55.676" sendes korrekt på dansk telefon.
                latitude = report.location.latitude.toString().asText(),
                longitude = report.location.longitude.toString().asText(),
                direction = report.direction?.toString()?.asText(),
                comment = report.comment?.trim()?.takeIf { it.isNotEmpty() }?.asText(),
                deviceUuid = uuid.asText(),
                photo = photoPart,
            )
        }
    }

    override suspend fun vote(pointId: String, vote: VoteType): AppResult<Unit> {
        val uuid = deviceId.getDeviceId()
        return apiCallUnit { api.vote(pointId, vote.name, uuid) }
    }

    override suspend fun getMyPoints(): AppResult<List<SurveillancePoint>> {
        val uuid = deviceId.getDeviceId()
        return apiCall {
            api.getMyPoints(uuid).mapNotNull { it.toMyPoint(ApiJson, config.baseUrl) }
        }
    }

    override suspend fun deleteMyPoint(pointId: String): AppResult<Unit> {
        val uuid = deviceId.getDeviceId()
        return apiCallUnit { api.deleteMyPoint(pointId, uuid) }
    }

    private fun String.asText(): RequestBody = toRequestBody(TEXT_PLAIN)

    private companion object {
        val TEXT_PLAIN = "text/plain; charset=utf-8".toMediaType()
    }
}
