package dk.blitzen.overvaagnav.data.remote

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl

data class ApiConfig(val baseUrl: HttpUrl)

/** Fælles JSON-opsætning. Tolerant over for nye felter og `null` i felter med standardværdi. */
val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
