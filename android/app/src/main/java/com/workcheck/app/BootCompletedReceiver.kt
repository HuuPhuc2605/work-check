package com.workcheck.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (
            intent.action != Intent.ACTION_BOOT_COMPLETED
            && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val appContext = context.applicationContext
        val session = SessionStore(appContext)
        val token = session.token ?: return
        val store = session.savedStore() ?: return
        GeofenceController(appContext).register(store) { success, detail ->
            if (!success) {
                session.queueError(
                    "GEOFENCE_RESTORE_FAILED",
                    detail,
                    networkAvailable = true,
                    locationPermission = true,
                )
                AttendanceSyncScheduler.enqueue(appContext)
            }
        }
    }
}
