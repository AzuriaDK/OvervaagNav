package dk.blitzen.overvaagnav.location

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dk.blitzen.overvaagnav.domain.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Læser, hvilken vej telefonens bagside (kameraet) peger, som kompaskurs 0–359° i forhold til
 * geografisk nord. Bruges til at angive udstyrets retning ved indberetning: peg telefonen samme vej
 * som udstyret.
 */
@Singleton
class CompassReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val sensorManager = ContextCompat.getSystemService(context, SensorManager::class.java)

    val isAvailable: Boolean
        get() = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null

    /** Én aflæsning. Null, hvis telefonen ikke har sensoren, eller der ikke kom data inden 2 sekunder. */
    suspend fun readHeading(at: LatLng?): Int? {
        val manager = sensorManager ?: return null
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return null
        val magnetic = withTimeoutOrNull(2_000) {
            callbackFlow {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        trySend(azimuth(event.values))
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                awaitClose { manager.unregisterListener(listener) }
            }.drop(3).first() // de første målinger er ofte ustabile
        } ?: return null

        // Magnetisk nord → geografisk nord (misvisning i Danmark er ca. 3-5° øst).
        val declination = at?.let {
            GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        } ?: 0f
        return (((magnetic + declination) % 360f + 360f) % 360f).roundToInt() % 360
    }

    /** Kurs for telefonens bagside, uanset om den holdes lodret (som ved fotografering) eller fladt. */
    private fun azimuth(rotationVector: FloatArray): Float {
        val r = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(r, rotationVector)
        // Bagsidens retning er -Z i telefonens koordinater; i verdenskoordinater er det (-r[2], -r[5]).
        val east = -r[2]
        val north = -r[5]
        val degrees = Math.toDegrees(kotlin.math.atan2(east.toDouble(), north.toDouble())).toFloat()
        return (degrees + 360f) % 360f
    }
}
