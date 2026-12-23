package org.btcmap.nearby

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import androidx.core.net.toUri
import org.btcmap.Activity
import org.btcmap.App
import org.btcmap.R
import org.btcmap.i18n.Strings
import org.btcmap.ui.NearbyTracker
import org.btcmap.ui.NearbyReceipt

private const val MONITOR = "nearby-monitor"
private const val STOP = "org.btcmap.nearby.STOP"
private const val MONITOR_ID = 8401
private const val ALERT_ID = 8402
private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

/** No Play Services, boot receiver or permission to silently start in the background. */
class NearbyService : Service(), NearbyTracker, LocationListener {
    private val session get() = (application as App).nearby
    private val location by lazy { getSystemService(LocationManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var active = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            session.disable()
            stopSelf()
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        val strings = Strings.current()
        notifications.createNotificationChannel(NotificationChannel(MONITOR, strings["nearby_title"], NotificationManager.IMPORTANCE_LOW))
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, strings["nearby_channel"], NotificationManager.IMPORTANCE_DEFAULT))
        val stop = PendingIntent.getService(this, 0, Intent(this, NearbyService::class.java).setAction(STOP), FLAGS)
        val indicator = Notification.Builder(this, MONITOR)
            .setSmallIcon(R.drawable.ic_nearby)
            .setOngoing(true)
            .setContentTitle(strings["nearby_monitor"])
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, Activity::class.java), FLAGS))
            .addAction(Notification.Action.Builder(null, strings["nearby_stop"], stop).build())
            .build()
        try {
            startForeground(MONITOR_ID, indicator)
            if (!alertsAvailable() || checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                session.unavailable()
                stopSelf()
                return START_NOT_STICKY
            }
            active = session.activate(this)
            if (!active) {
                stopSelf()
                return START_NOT_STICKY
            }
        } catch (_: IllegalStateException) {
            session.unavailable()
            stopSelf()
        } catch (_: SecurityException) {
            session.unavailable()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun setIdle(idle: Boolean) {
        location.removeUpdates(this)
        if (!active || idle) return
        if (!alertsAvailable() || checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return session.unavailable()
        }
        try {
            val sources = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { location.isProviderEnabled(it) }
            if (sources.isEmpty()) return session.unavailable()
            for (provider in sources) location.requestLocationUpdates(provider, 30_000L, 40f, this)
        } catch (_: SecurityException) {
            session.unavailable()
        }
    }

    override fun onLocationChanged(fix: Location) {
        if (!active || !fix.hasAccuracy()) return
        if (!alertsAvailable()) return session.unavailable()
        val age = SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos
        if (age !in 0L..60_000_000_000L) return
        session.update(fix.latitude, fix.longitude, fix.accuracy.toDouble(),
            if (fix.hasSpeed()) fix.speed.toDouble() else -1.0, System.currentTimeMillis() - age / 1_000_000L)
    }

    override fun onProviderDisabled(provider: String) {
        if (active && !location.isLocationEnabled) session.unavailable()
    }

    override fun onProviderEnabled(provider: String) = Unit
    @Deprecated("Required by Android 10")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    @SuppressLint("MissingPermission")
    override fun post(placeId: Long, title: String, body: String, latitude: Double, longitude: Double, receipt: NearbyReceipt) {
        if (!active || !alertsAvailable()) return session.unavailable()
        val view = Intent(this, Activity::class.java).setData("https://btcmap.org/merchant/$placeId".toUri())
        val directions = Intent(Intent.ACTION_VIEW, "geo:$latitude,$longitude?q=$latitude,$longitude".toUri())
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nearby)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .setContentIntent(PendingIntent.getActivity(this, 1, view, FLAGS))
            .addAction(Notification.Action.Builder(null, Strings.current()["directions"],
                PendingIntent.getActivity(this, 2, Intent.createChooser(directions, null), FLAGS)).build())
            .build()
        notifications.notify(ALERT_ID, notification)
        receipt.finish(true)
    }

    override fun stopTracking() {
        active = false
        location.removeUpdates(this)
        notifications.cancel(ALERT_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        location.removeUpdates(this)
        if (active) session.unavailable()
        super.onDestroy()
    }
}
