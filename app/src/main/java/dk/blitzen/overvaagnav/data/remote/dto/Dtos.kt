@file:OptIn(ExperimentalSerializationApi::class)

package dk.blitzen.overvaagnav.data.remote.dto

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonPrimitive

// DTO'er spejler backendens JSON. Felter har standardværdier, så et manglende felt ikke vælter parsingen.
// Formaterne er tjekket mod produktions-API'et 2026-12-06 (punkter er UUID-strenge, photo_url kan være "").

/** Accepterer både `"abc"` og `123` som id, så appen tåler, hvis et id-format ændres på serveren. */
object FlexibleIdSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("dk.blitzen.overvaagnav.FlexibleId", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = jsonDecoder.decodeJsonElement()
        return (element as? JsonPrimitive)?.content
            ?: throw SerializationException("Expected a string or number id, got $element")
    }

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}

// --- Punkter ---

@Serializable
data class FeatureCollectionDto(
    val type: String = "FeatureCollection",
    val features: List<FeatureDto> = emptyList(),
)

@Serializable
data class FeatureDto(
    val geometry: GeometryDto? = null,
    val properties: PointPropertiesDto,
)

@Serializable
data class GeometryDto(
    val type: String = "Point",
    /** GeoJSON-rækkefølge: `[lon, lat]`. */
    val coordinates: List<Double> = emptyList(),
)

@Serializable
data class PointPropertiesDto(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String,
    val category: String = "",
    val status: String? = null,
    val direction: Double? = null,
    val comment: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("is_own") val isOwn: Boolean = false,
    @SerialName("verified_count") val verifiedCount: Int = 0,
    @SerialName("disputed_count") val disputedCount: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    // Bruges kun, hvis et punkt kommer som fladt objekt i stedet for GeoJSON (fx fra /points/my).
    @JsonNames("lat") val latitude: Double? = null,
    @JsonNames("lon", "lng") val longitude: Double? = null,
)

// --- Rute ---

@Serializable
data class RouteRequestDto(
    /** `[lat, lon]` – bemærk: modsat GeoJSON. */
    val origin: List<Double>,
    val destination: List<Double>,
    @SerialName("avoid_categories") val avoidCategories: List<String>,
    @SerialName("device_uuid") val deviceUuid: String,
    /** Sprog til Valhallas instruktioner, fx "da-DK". Ignoreres af backenden indtil B8 er lavet. */
    val language: String? = null,
)

@Serializable
data class RouteResponseDto(
    @SerialName("normal_route") val normalRoute: RouteDto,
    @SerialName("avoided_route") val avoidedRoute: RouteDto,
    @SerialName("encountered_surveillance_count") val encounteredCount: Int = 0,
    @SerialName("encountered_surveillance") val encountered: List<EncounteredDto> = emptyList(),
    @SerialName("distance_difference_km") val distanceDifferenceKm: Double = 0.0,
    @SerialName("time_difference_seconds") val timeDifferenceSeconds: Double = 0.0,
)

@Serializable
data class RouteDto(
    @SerialName("distance_km") val distanceKm: Double = 0.0,
    @SerialName("time_seconds") val timeSeconds: Double = 0.0,
    /** `[[lat, lon], …]`. */
    val coordinates: List<List<Double>> = emptyList(),
    val maneuvers: List<ManeuverDto> = emptyList(),
)

@Serializable
data class ManeuverDto(
    val instruction: String = "",
    val length: Double = 0.0,
    val time: Double = 0.0,
    /** Valhalla bruger heltal, men vi tåler også en streng. */
    val type: JsonPrimitive? = null,
)

@Serializable
data class EncounteredDto(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String,
    val category: String,
    val lat: Double,
    val lon: Double,
    val comment: String? = null,
    val status: String? = null,
)

// --- Adressesøgning (backend-proxy, se docs/backend/geocode.md) ---

@Serializable
data class GeocodeResultDto(
    val label: String = "",
    val street: String? = null,
    @SerialName("housenumber") val houseNumber: String? = null,
    val postcode: String? = null,
    val city: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

// --- Favoritter ---

@Serializable
data class FavoriteDto(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("avoid_preference") val avoidPreference: String? = null,
)

@Serializable
data class CreateFavoriteRequestDto(
    @SerialName("device_uuid") val deviceUuid: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("avoid_preference") val avoidPreference: String,
)
