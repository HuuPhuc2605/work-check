package com.workcheck.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
class LocationFenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                process(context.applicationContext, intent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun process(context: Context, intent: Intent) {
        val store = SessionStore(context)
        val token = store.token ?: return
        val api = AttendanceApi()
        val event = GeofencingEvent.fromIntent(intent)
        if (event == null) {
            store.recordLocalError("GEOFENCE_EVENT_NULL", "No geofencing event")
            return
        }
        if (event.hasError()) {
            reportOrRecord(
                context,
                token,
                api,
                store,
                "GEOFENCE_ERROR_" + event.errorCode,
                event.errorCode.toString(),
            )
            return
        }
        val transition = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> "ENTER"
            Geofence.GEOFENCE_TRANSITION_EXIT -> "EXIT"
            else -> {
                store.recordLocalError("GEOFENCE_TRANSITION_UNKNOWN", "Unknown transition")
                return
            }
        }
        val location = event.triggeringLocation
        val networkAvailable = hasNetwork(context)
        val occurredAt = location?.time
            ?.takeIf { it > 0 }
            ?.let { Instant.ofEpochMilli(it).toString() }
            ?: Instant.now().toString()
        try {
            api.sendGeofenceEvent(
                token = token,
                transition = transition,
                latitude = location?.latitude,
                longitude = location?.longitude,
                accuracyM = location?.accuracy,
                networkAvailable = networkAvailable,
                mockLocation = location?.let { LocationCompat.isMock(it) } ?: false,
                occurredAt = occurredAt,
            )
        } catch (error: Exception) {
            store.queueError(
                "ATTENDANCE_SYNC_FAILED",
                error.message,
                networkAvailable,
                hasFineLocation(context),
            )
            AttendanceSyncScheduler.enqueue(context)
        }
    }

    private suspend fun reportOrRecord(
        context: Context,
        token: String,
        api: AttendanceApi,
        store: SessionStore,
        code: String,
        message: String?,
    ) {
        try {
            api.reportError(token, code, message, hasNetwork(context), hasFineLocation(context))
        } catch (error: Exception) {
            store.queueError(
                code,
                error.message ?: message,
                hasNetwork(context),
                hasFineLocation(context),
            )
            AttendanceSyncScheduler.enqueue(context)
        }
    }

    private fun hasNetwork(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun hasFineLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
}
