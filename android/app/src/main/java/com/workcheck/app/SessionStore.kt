package com.workcheck.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

class SessionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "work_check_session",
        Context.MODE_PRIVATE,
    )

    var token: String?
        get() = preferences.getString("access_token", null)
        set(value) {
            preferences.edit().putString("access_token", value).apply()
        }

    var backgroundUri: String?
        get() = preferences.getString("background_uri", null)
        set(value) {
            preferences.edit().apply {
                if (value.isNullOrBlank()) remove("background_uri") else putString("background_uri", value)
            }.apply()
        }

    fun clear() {
        preferences.edit()
            .remove("access_token")
            .remove("store_id")
            .remove("store_name")
            .remove("store_latitude")
            .remove("store_longitude")
            .remove("store_radius_m")
            .apply()
    }

    fun saveStore(store: StoreData) {
        preferences.edit()
            .putInt("store_id", store.id)
            .putString("store_name", store.name)
            .putString("store_latitude", store.latitude)
            .putString("store_longitude", store.longitude)
            .putInt("store_radius_m", store.radiusM)
            .apply()
    }

    fun savedStore(): StoreData? {
        if (!preferences.contains("store_id")) return null
        return StoreData(
            id = preferences.getInt("store_id", 0),
            name = preferences.getString("store_name", "").orEmpty(),
            latitude = preferences.getString("store_latitude", "").orEmpty(),
            longitude = preferences.getString("store_longitude", "").orEmpty(),
            radiusM = preferences.getInt("store_radius_m", 50),
        )
    }

    fun recordLocalError(code: String, message: String?) {
        preferences.edit()
            .putString("last_location_error_code", code)
            .putString("last_location_error_message", message ?: "")
            .apply()
    }

    fun queueError(
        code: String,
        message: String?,
        networkAvailable: Boolean,
        locationPermission: Boolean,
        occurredAt: String = Instant.now().toString(),
    ) {
        val errors = pendingErrors()
        errors.put(
            JSONObject()
                .put("event_id", UUID.randomUUID().toString())
                .put("error_code", code)
                .put("error_message", message)
                .put("occurred_at", occurredAt)
                .put("network_available", networkAvailable)
                .put("location_permission", locationPermission),
        )
        preferences.edit()
            .putString("pending_errors", errors.toString())
            .putString("last_location_error_code", code)
            .putString("last_location_error_message", message ?: "")
            .apply()
    }

    fun pendingErrors(): JSONArray =
        JSONArray(preferences.getString("pending_errors", "[]"))

    fun removeQueuedError(eventId: String) {
        val current = pendingErrors()
        val remaining = JSONArray()
        for (index in 0 until current.length()) {
            val item = current.getJSONObject(index)
            if (item.optString("event_id") != eventId) {
                remaining.put(item)
            }
        }
        preferences.edit().putString("pending_errors", remaining.toString()).apply()
    }

    fun lastError(): String? {
        val code = preferences.getString("last_location_error_code", null) ?: return null
        val message = preferences.getString("last_location_error_message", "").orEmpty()
        return if (message.isBlank()) code else "$code: $message"
    }
}
