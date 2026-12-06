package dk.blitzen.overvaagnav.data.repository

import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import dk.blitzen.overvaagnav.data.remote.apiCall
import dk.blitzen.overvaagnav.data.remote.apiCallUnit
import dk.blitzen.overvaagnav.data.remote.dto.CreateFavoriteRequestDto
import dk.blitzen.overvaagnav.data.remote.toDomain
import dk.blitzen.overvaagnav.domain.model.AppError
import dk.blitzen.overvaagnav.domain.model.AppResult
import dk.blitzen.overvaagnav.domain.model.Favorite
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import dk.blitzen.overvaagnav.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FavoritesRepositoryImpl @Inject constructor(
    private val api: OvervaagNavApi,
    private val deviceId: DeviceIdRepository,
) : FavoritesRepository {

    private val _favorites = MutableStateFlow<List<Favorite>>(emptyList())
    override val favorites: StateFlow<List<Favorite>> = _favorites.asStateFlow()

    override suspend fun refresh(): AppResult<List<Favorite>> {
        val uuid = deviceId.getDeviceId()
        val result = apiCall {
            api.getFavorites(uuid).mapNotNull { it.toDomain() }.sortedBy { it.name.lowercase() }
        }
        if (result is AppResult.Success) _favorites.value = result.value
        return result
    }

    override suspend fun add(name: String, location: LatLng): AppResult<Unit> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return AppResult.Failure(AppError.Invalid(null))
        val uuid = deviceId.getDeviceId()
        val result = apiCallUnit {
            api.addFavorite(
                CreateFavoriteRequestDto(
                    deviceUuid = uuid,
                    name = trimmed,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    avoidPreference = Favorite.AVOID_SURVEILLANCE,
                ),
            )
        }
        // Serverens svar indeholder id'et, men formatet er ikke dokumenteret, så vi henter listen igen.
        if (result is AppResult.Success) refresh()
        return result
    }

    override suspend fun delete(favoriteId: String): AppResult<Unit> {
        val uuid = deviceId.getDeviceId()
        val result = apiCallUnit { api.deleteFavorite(favoriteId, uuid) }
        if (result is AppResult.Success) {
            _favorites.update { list -> list.filterNot { it.id == favoriteId } }
        }
        return result
    }
}
