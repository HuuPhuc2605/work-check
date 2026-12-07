package com.workcheck.app

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

class GeofenceController(context: Context) {
    private val appContext = context.applicationContext
    private val client = LocationServices.getGeofencingClient(appContext)
    private val pendingIntent: PendingIntent by lazy {
        val intent = Intent(appContext, LocationFenceReceiver::class.java)
        PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun register(store: StoreData, onResult: (Boolean, String) -> Unit) {
        if (!hasFineLocation()) {
            onResult(false, "Foreground location permission is required")
            return
        }
        val geofence = Geofence.Builder()
            .setRequestId("store-" + store.id)
            .setCircularRegion(
                store.latitude.toDouble(),
                store.longitude.toDouble(),
                store.radiusM.toFloat(),
            )
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
            .build()
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        client.removeGeofences(pendingIntent).addOnCompleteListener {
            client.addGeofences(request, pendingIntent)
                .addOnSuccessListener { onResult(true, "Auto attendance is enabled") }
                .addOnFailureListener { error ->
                    onResult(false, error.message ?: "Cannot register geofence")
                }
        }
    }

    fun unregister(onResult: (Boolean) -> Unit = {}) {
        client.removeGeofences(pendingIntent)
            .addOnCompleteListener { onResult(true) }
    }

    private fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val REQUEST_CODE = 417
    }
}
