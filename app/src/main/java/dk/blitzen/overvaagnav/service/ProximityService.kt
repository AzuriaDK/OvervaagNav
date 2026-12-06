package dk.blitzen.overvaagnav.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.AndroidEntryPoint
import dk.blitzen.overvaagnav.MainActivity
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.ui.model.labelRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Holder nærhedsadvarsler kørende, når appen ikke er på skærmen (brugervalget "Også i baggrunden").
 *
 * Startes altid, mens appen er synlig. Som foreground service af typen `location` må den så fortsætte
 * med at bruge positionen med den almindelige "mens appen bruges"-tilladelse, så appen ikke behøver
 * ACCESS_BACKGROUND_LOCATION. Brugeren kan stoppe den fra notifikationen; den startes igen næste gang
 * kortet åbnes, så længe tilstanden er "Også i baggrunden".
 */
@AndroidEntryPoint
class ProximityService : Service() {

    @Inject lateinit var monitor: ProximityMonitor

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var alertsJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            return START_NOT_STICKY
        }
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                ONGOING_ID,
                ongoingNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        }.isSuccess
        if (!started) {
            // Fx manglende positionstilladelse: Android 14 afviser så en location-service.
            shutdown()
            return START_NOT_STICKY
        }
        if (alertsJob == null) {
            monitor.acquire(HOLDER)
            alertsJob = scope.launch { monitor.alerts.collect(::onAlert) }
        }
        // Ikke sticky: Android må ikke genstarte en location-service, mens appen ikke er synlig.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        release()
        scope.cancel()
        super.onDestroy()
    }

    private fun shutdown() {
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun release() {
        if (alertsJob != null) {
            alertsJob?.cancel()
            alertsJob = null
            monitor.release(HOLDER)
        }
    }

    /** Når appen er i baggrunden, vises advarslen også som heads-up-notifikation. På skærmen bruges banneret. */
    @SuppressLint("MissingPermission") // areNotificationsEnabled() er false, hvis POST_NOTIFICATIONS mangler
    private fun onAlert(alert: ProximityAlert) {
        val appVisible = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (appVisible || !NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val meters = (alert.distanceMeters / 10).roundToInt() * 10
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(alert.point.category.labelRes))
            .setContentText(getString(R.string.alert_distance, meters))
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(ALERT_ID, notification) }
    }

    private fun ongoingNotification() = NotificationCompat.Builder(this, CHANNEL_SERVICE)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.notif_service_title))
        .setContentText(getString(R.string.notif_service_text))
        .setOngoing(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(openAppIntent())
        .addAction(0, getString(R.string.notif_stop), stopIntent())
        .build()

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this,
        1,
        Intent(this, ProximityService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val HOLDER = "background-service"
        private const val ACTION_STOP = "dk.blitzen.overvaagnav.action.STOP_ALERTS"
        private const val CHANNEL_SERVICE = "background_alerts"
        private const val CHANNEL_ALERTS = "proximity_alerts"
        private const val ONGOING_ID = 1001
        private const val ALERT_ID = 1002

        /** Må kun kaldes, mens appen er synlig. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ProximityService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ProximityService::class.java))
        }

        private fun createChannels(context: Context) {
            val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SERVICE,
                    context.getString(R.string.notif_channel_service),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    context.getString(R.string.notif_channel_alerts),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    // Lyden kommer fra talebeskeden; kanalen selv er lydløs for at undgå dobbelt lyd.
                    setSound(null, null)
                    enableVibration(true)
                },
            )
        }
    }
}
