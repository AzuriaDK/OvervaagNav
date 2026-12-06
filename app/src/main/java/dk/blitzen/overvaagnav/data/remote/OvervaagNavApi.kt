package dk.blitzen.overvaagnav.data.remote

import dk.blitzen.overvaagnav.data.remote.dto.CreateFavoriteRequestDto
import dk.blitzen.overvaagnav.data.remote.dto.FavoriteDto
import dk.blitzen.overvaagnav.data.remote.dto.FeatureCollectionDto
import dk.blitzen.overvaagnav.data.remote.dto.GeocodeResultDto
import dk.blitzen.overvaagnav.data.remote.dto.RouteRequestDto
import dk.blitzen.overvaagnav.data.remote.dto.RouteResponseDto
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/** Retrofit-beskrivelse af `https://nav.blitzen.dk/api/v1`. Bruges kun af repositories i data/. */
interface OvervaagNavApi {

    @GET("api/v1/points")
    suspend fun getPoints(
        @Query("min_lat") minLat: Double,
        @Query("min_lon") minLon: Double,
        @Query("max_lat") maxLat: Double,
        @Query("max_lon") maxLon: Double,
        @Query("categories") categories: String,
        @Query("status_filter") statusFilter: String,
        @Query("device_uuid") deviceUuid: String,
    ): FeatureCollectionDto

    /** Retrofit udelader dele, der er `null`. */
    @Multipart
    @POST("api/v1/points")
    suspend fun createPoint(
        @Part("category") category: RequestBody,
        @Part("latitude") latitude: RequestBody,
        @Part("longitude") longitude: RequestBody,
        @Part("direction") direction: RequestBody?,
        @Part("comment") comment: RequestBody?,
        @Part("device_uuid") deviceUuid: RequestBody,
        @Part photo: MultipartBody.Part?,
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/v1/points/{id}/verify")
    suspend fun vote(
        @Path("id") pointId: String,
        @Field("vote_type") voteType: String,
        @Field("device_uuid") deviceUuid: String,
    ): Response<ResponseBody>

    /** Svarer med en almindelig JSON-liste (ikke GeoJSON). Elementerne læses fleksibelt i mapperen. */
    @GET("api/v1/points/my")
    suspend fun getMyPoints(@Query("device_uuid") deviceUuid: String): List<JsonObject>

    @DELETE("api/v1/points/my/{id}")
    suspend fun deleteMyPoint(
        @Path("id") pointId: String,
        @Query("device_uuid") deviceUuid: String,
    ): Response<ResponseBody>

    @POST("api/v1/route")
    suspend fun planRoute(@Body body: RouteRequestDto): RouteResponseDto

    /** Proxy i backenden foran en geokoder (Photon). Telefonen taler aldrig direkte med tredjeparten. */
    @GET("api/v1/geocode")
    suspend fun geocode(
        @Query("q") query: String,
        @Query("limit") limit: Int,
        @Query("lat") lat: Double?,
        @Query("lon") lon: Double?,
    ): List<GeocodeResultDto>

    @GET("api/v1/favorites")
    suspend fun getFavorites(@Query("device_uuid") deviceUuid: String): List<FavoriteDto>

    @POST("api/v1/favorites")
    suspend fun addFavorite(@Body body: CreateFavoriteRequestDto): Response<ResponseBody>

    @DELETE("api/v1/favorites/{id}")
    suspend fun deleteFavorite(
        @Path("id") favoriteId: String,
        @Query("device_uuid") deviceUuid: String,
    ): Response<ResponseBody>
}
