package dk.blitzen.overvaagnav.ui.route

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dk.blitzen.overvaagnav.R
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt

/** "350 m" under 1 km (rundet til 10 m), ellers "12,4 km" med sprogets decimaltegn. */
@Composable
fun formatDistance(meters: Double): String {
    val m = abs(meters)
    return if (m < 1000) {
        stringResource(R.string.distance_meters, ((m / 10).roundToInt() * 10))
    } else {
        val nf = NumberFormat.getNumberInstance().apply {
            maximumFractionDigits = if (m < 100_000) 1 else 0
            minimumFractionDigits = 0
        }
        stringResource(R.string.distance_km, nf.format(m / 1000))
    }
}

/** "18 min" eller "1 t 12 min". Mindst 1 minut. */
@Composable
fun formatDuration(seconds: Double): String {
    val totalMinutes = (abs(seconds) / 60).roundToInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0) {
        stringResource(R.string.time_minutes, minutes)
    } else {
        stringResource(R.string.time_hours_minutes, hours, minutes)
    }
}
