package com.workcheck.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

class AttendanceApi(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendGeofenceEvent(
        token: String,
        transition: String,
        latitude: Double?,
        longitude: Double?,
        accuracyM: Float?,
        networkAvailable: Boolean,
        mockLocation: Boolean,
        occurredAt: String = Instant.now().toString(),
    ): JSONObject = withContext(Dispatchers.IO) {
        post(
            "/attendance/events",
            token,
            JSONObject()
                .put("event_id", UUID.randomUUID().toString())
                .put("event_type", transition)
                .put("occurred_at", occurredAt)
                .put("latitude", latitude)
                .put("longitude", longitude)
                .put("accuracy_m", accuracyM)
                .put("network_available", networkAvailable)
                .put("location_permission", true)
                .put("is_mock_location", mockLocation),
        )
    }

    suspend fun reportError(
        token: String,
        code: String,
        message: String?,
        networkAvailable: Boolean,
        locationPermission: Boolean,
        eventId: String = UUID.randomUUID().toString(),
        occurredAt: String = Instant.now().toString(),
    ): JSONObject = withContext(Dispatchers.IO) {
        post(
            "/attendance/errors",
            token,
            JSONObject()
                .put("event_id", eventId)
                .put("error_code", code)
                .put("error_message", message)
                .put("occurred_at", occurredAt)
                .put("network_available", networkAvailable)
                .put("location_permission", locationPermission),
        )
    }

    private fun post(path: String, token: String, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val json = if (body.isBlank()) JSONObject() else JSONObject(body)
            if (!response.isSuccessful) {
                throw IllegalStateException(json.optString("detail", "Attendance request failed"))
            }
            return json
        }
    }
}
