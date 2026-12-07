package com.workcheck.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ProfileData(
    val id: Int,
    val email: String,
    val role: String,
    val hourlyRate: String?,
)

data class RateData(
    val id: Int,
    val hourlyRate: String,
    val effectiveFrom: String,
    val effectiveTo: String?,
)

data class StoreData(
    val id: Int,
    val name: String,
    val latitude: String,
    val longitude: String,
    val radiusM: Int,
)

class ProfileApi(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun getProfile(token: String): ProfileData = withContext(Dispatchers.IO) {
        val json = request("GET", "/profile/me", token)
        ProfileData(
            id = json.getInt("id"),
            email = json.getString("email"),
            role = json.getString("role"),
            hourlyRate = json.optString("current_hourly_rate").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    suspend fun getRates(token: String): List<RateData> = withContext(Dispatchers.IO) {
        val json = requestArray("GET", "/profile/me/hourly-rates", token)
        (0 until json.length()).map { index ->
            val item = json.getJSONObject(index)
            RateData(
                id = item.getInt("id"),
                hourlyRate = item.getString("hourly_rate"),
                effectiveFrom = item.getString("effective_from"),
                effectiveTo = item.optString("effective_to").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }

    suspend fun setMyRate(token: String, hourlyRate: String, effectiveFrom: String): RateData =
        withContext(Dispatchers.IO) {
            val json = request(
                method = "POST",
                path = "/profile/me/hourly-rates",
                token = token,
                payload = JSONObject()
                    .put("hourly_rate", hourlyRate)
                    .put("effective_from", effectiveFrom),
            )
            RateData(
                id = json.getInt("id"),
                hourlyRate = json.getString("hourly_rate"),
                effectiveFrom = json.getString("effective_from"),
                effectiveTo = json.optString("effective_to").takeIf { it.isNotBlank() && it != "null" },
            )
        }

    suspend fun getStore(token: String): StoreData = withContext(Dispatchers.IO) {
        val json = request("GET", "/store", token)
        StoreData(
            id = json.getInt("id"),
            name = json.getString("name"),
            latitude = json.getString("latitude"),
            longitude = json.getString("longitude"),
            radiusM = json.getInt("radius_m"),
        )
    }

    suspend fun updateStore(
        token: String,
        name: String,
        latitude: String,
        longitude: String,
        radiusM: Int,
    ): StoreData = withContext(Dispatchers.IO) {
        val json = request(
            method = "PUT",
            path = "/store",
            token = token,
            payload = JSONObject()
                .put("name", name)
                .put("latitude", latitude.toDouble())
                .put("longitude", longitude.toDouble())
                .put("radius_m", radiusM),
        )
        StoreData(
            id = json.getInt("id"),
            name = json.getString("name"),
            latitude = json.getString("latitude"),
            longitude = json.getString("longitude"),
            radiusM = json.getInt("radius_m"),
        )
    }

    private fun request(
        method: String,
        path: String,
        token: String,
        payload: JSONObject? = null,
    ): JSONObject {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
        if (payload != null) {
            builder.method(method, payload.toString().toRequestBody(jsonType))
        } else {
            builder.method(method, null)
        }

        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val json = if (body.isBlank()) JSONObject() else JSONObject(body)
            if (!response.isSuccessful) {
                throw IllegalStateException(json.optString("detail", "Request failed"))
            }
            return json
        }
    }

    private fun requestArray(
        method: String,
        path: String,
        token: String,
    ): JSONArray {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .method(method, null)
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val error = if (body.isBlank()) JSONObject() else JSONObject(body)
                throw IllegalStateException(error.optString("detail", "Request failed"))
            }
            return JSONArray(body)
        }
    }
}
