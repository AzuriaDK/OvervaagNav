package dk.blitzen.overvaagnav.data.remote

import dk.blitzen.overvaagnav.data.remote.dto.EncounteredDto
import dk.blitzen.overvaagnav.data.remote.dto.FavoriteDto
import dk.blitzen.overvaagnav.data.remote.dto.FeatureDto
import dk.blitzen.overvaagnav.data.remote.dto.GeocodeResultDto
import dk.blitzen.overvaagnav.domain.model.AddressSuggestion
import dk.blitzen.overvaagnav.data.remote.dto.ManeuverDto
import dk.blitzen.overvaagnav.data.remote.dto.PointPropertiesDto
import dk.blitzen.overvaagnav.data.remote.dto.RouteDto
import dk.blitzen.overvaagnav.data.remote.dto.RouteResponseDto
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.EncounteredPoint
import dk.blitzen.overvaagnav.domain.model.Favorite
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.Maneuver
import dk.blitzen.overvaagnav.domain.model.PointStatus
import dk.blitzen.overvaagnav.domain.model.Route
import dk.blitzen.overvaagnav.domain.model.RoutePlan
import dk.blitzen.overvaagnav.domain.model.SurveillancePoint
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl

// Mapning fra DTO til domæne. Ugyldige elementer (ukendt kategori, manglende koordinater) springes
// over i stedet for at vælte hele svaret.

internal fun safeLatLng(lat: Double?, lon: Double?): LatLng? {
    if (lat == null || lon == null) return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return LatLng(lat, lon)
}

internal fun FeatureDto.toDomain(baseUrl: HttpUrl): SurveillancePoint? {
    // GeoJSON: [lon, lat]
    val coords = geometry?.coordinates
    val location = safeLatLng(coords?.getOrNull(1), coords?.getOrNull(0))
        ?: safeLatLng(properties.latitude, properties.longitude)
        ?: return null
    return properties.toDomain(location, baseUrl)
}

internal fun PointPropertiesDto.toDomain(location: LatLng, baseUrl: HttpUrl): SurveillancePoint? {
    val category = Category.fromApi(category) ?: return null
    return SurveillancePoint(
        id = id,
        category = category,
        status = PointStatus.fromApi(status),
        location = location,
        direction = direction?.toInt()?.let { ((it % 360) + 360) % 360 },
        comment = comment?.takeIf { it.isNotBlank() },
        photoUrl = resolvePhotoUrl(photoUrl, baseUrl),
        isOwn = isOwn,
        verifiedCount = verifiedCount,
        disputedCount = disputedCount,
        createdAt = createdAt,
    )
}

/** Tom streng → null; relativ sti (fx `/uploads/x.jpg`) → absolut URL mod backendens base-URL. */
internal fun resolvePhotoUrl(raw: String?, baseUrl: HttpUrl): String? {
    if (raw.isNullOrBlank()) return null
    return baseUrl.resolve(raw)?.toString()
}

/** `/points/my` er en almindelig liste. Hvert element kan være en GeoJSON-feature eller et fladt objekt. */
internal fun JsonObject.toMyPoint(json: Json, baseUrl: HttpUrl): SurveillancePoint? = runCatching {
    if ("properties" in this) {
        json.decodeFromJsonElement(FeatureDto.serializer(), this).toDomain(baseUrl)
    } else {
        val dto = json.decodeFromJsonElement(PointPropertiesDto.serializer(), this)
        safeLatLng(dto.latitude, dto.longitude)?.let { dto.toDomain(it, baseUrl) }
    }
}.getOrNull()

internal fun RouteResponseDto.toDomain() = RoutePlan(
    normalRoute = normalRoute.toDomain(),
    avoidedRoute = avoidedRoute.toDomain(),
    encounteredCount = encounteredCount,
    encountered = encountered.mapNotNull { it.toDomain() },
    distanceDifferenceKm = distanceDifferenceKm,
    timeDifferenceSeconds = timeDifferenceSeconds,
)

internal fun RouteDto.toDomain() = Route(
    distanceKm = distanceKm,
    timeSeconds = timeSeconds,
    // Ruten bruger [lat, lon] – modsat GeoJSON.
    coordinates = coordinates.mapNotNull { safeLatLng(it.getOrNull(0), it.getOrNull(1)) },
    maneuvers = maneuvers.map { it.toDomain() },
)

internal fun ManeuverDto.toDomain() = Maneuver(
    instruction = instruction,
    lengthKm = length,
    timeSeconds = time,
    type = type?.intOrNull ?: type?.content?.toIntOrNull(),
)

internal fun EncounteredDto.toDomain(): EncounteredPoint? {
    val category = Category.fromApi(category) ?: return null
    val location = safeLatLng(lat, lon) ?: return null
    return EncounteredPoint(
        id = id,
        category = category,
        location = location,
        comment = comment?.takeIf { it.isNotBlank() },
        status = PointStatus.fromApi(status),
    )
}

internal fun GeocodeResultDto.toDomain(): AddressSuggestion? {
    val location = safeLatLng(latitude, longitude) ?: return null
    val streetLine = listOfNotNull(street, houseNumber).joinToString(" ").ifBlank { null }
    val cityLine = listOfNotNull(postcode, city).joinToString(" ").ifBlank { null }
    val fallbackLabel = listOfNotNull(streetLine, cityLine).joinToString(", ")
    return AddressSuggestion(
        label = label.ifBlank { fallbackLabel }.ifBlank { return null },
        street = street,
        houseNumber = houseNumber,
        postcode = postcode,
        city = city,
        location = location,
    )
}

internal fun FavoriteDto.toDomain(): Favorite? {
    val location = safeLatLng(latitude, longitude) ?: return null
    return Favorite(
        id = id,
        name = name,
        location = location,
        avoidPreference = avoidPreference ?: Favorite.AVOID_SURVEILLANCE,
    )
}
