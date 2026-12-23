package org.btcmap.nearby

import android.Manifest.permission.*
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.btcmap.App
import org.btcmap.ui.NearbySession
import org.btcmap.ui.NearbyStarter

class NearbyPermissions(private val fragment: Fragment) : NearbyStarter {
    private val request = fragment.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val session = (fragment.requireActivity().application as App).nearby
        start(session, false)
    }

    override fun start(session: NearbySession, requestPermissions: Boolean) {
        fragment.lifecycleScope.launch {
            fragment.lifecycle.withResumed {
                val context = fragment.requireContext()
                val permissions = buildList {
                    if (context.checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                        add(ACCESS_COARSE_LOCATION)
                        add(ACCESS_FINE_LOCATION)
                    }
                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        add(POST_NOTIFICATIONS)
                    }
                }
                when {
                    permissions.isNotEmpty() && requestPermissions -> request.launch(permissions.toTypedArray())
                    permissions.isNotEmpty() || !context.alertsAvailable() -> session.unavailable()
                    else -> try {
                        context.startForegroundService(Intent(context, NearbyService::class.java))
                    } catch (_: IllegalStateException) {
                        session.unavailable()
                    } catch (_: SecurityException) {
                        session.unavailable()
                    }
                }
            }
        }.invokeOnCompletion { error ->
            if (error is CancellationException) session.requestInterrupted()
        }
    }
}

internal const val CHANNEL = "nearby-places"
internal fun Context.alertsAvailable(): Boolean {
    val notifications = getSystemService(NotificationManager::class.java)
    return notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE &&
        getSystemService(LocationManager::class.java).isLocationEnabled
}
