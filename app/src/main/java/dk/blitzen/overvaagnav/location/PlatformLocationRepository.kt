package dk.blitzen.overvaagnav.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dk.blitzen.overvaagnav.domain.model.LatLng
import dk.blitzen.overvaagnav.domain.model.LocationFix
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Position via Androids egen LocationManager (GPS + netværk). Bruger bevidst ikke Google Play
 * Services, så appen virker på telefoner uden Google og ikke deler positionsdata med Google.
 */
@Singleton
class PlatformLocationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocationRepository {

    private val locationManager: LocationManager? =
        ContextCompat.getSystemService(context, LocationManager::class.java)

    override fun hasPermission(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // tjekkes via hasPermission() før registrering
    override fun locationUpdates(intervalMillis: Long): Flow<LocationFix> = callbackFlow {
        val manager = locationManager
        if (manager == null || !hasPermission()) {
            close()
            return@callbackFlow
        }

        val filter = FixFilter()
        val listener = LocationListenerCompat { location ->
            filter.accept(location)?.let { trySend(it) }
        }

        val providers = buildList {
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            ) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        // Seneste kendte position giver et hurtigt første punkt, hvis den er frisk (under 2 min).
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 120_000 }
            .maxByOrNull { it.time }
            ?.let { last -> filter.accept(last)?.let { fix -> trySend(fix) } }

        val request = LocationRequestCompat.Builder(intervalMillis)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(intervalMillis / 2)
            .build()
        providers.forEach { provider ->
            runCatching {
                LocationManagerCompat.requestLocationUpdates(manager, provider, request, listener, Looper.getMainLooper())
            }
        }

        awaitClose { LocationManagerCompat.removeUpdates(manager, listener) }
    }.conflate()

    /**
     * Foretrækker GPS: en netværksposition bruges kun, hvis der ikke er kommet en GPS-position i
     * de sidste 10 sekunder, eller hvis den er markant mere præcis.
     */
    private class FixFilter {
        private var lastGpsTime = 0L
        private var last: Location? = null

        fun accept(location: Location): LocationFix? {
            val isGps = location.provider == LocationManager.GPS_PROVIDER
            if (isGps) {
                lastGpsTime = location.time
            } else {
                val gpsFresh = location.time - lastGpsTime < 10_000
                val muchBetter = last?.let { location.hasAccuracy() && it.hasAccuracy() && location.accuracy < it.accuracy / 2 } ?: true
                if (gpsFresh && !muchBetter) return null
            }
            last = location
            return location.toFix()
        }
    }
}

internal fun Location.toFix(): LocationFix? {
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return LocationFix(
        location = LatLng(latitude, longitude),
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        bearing = if (hasBearing() && hasSpeed() && speed > 1.5f) bearing else null,
        speedMps = if (hasSpeed()) speed else null,
        timeMillis = time,
    )
}
