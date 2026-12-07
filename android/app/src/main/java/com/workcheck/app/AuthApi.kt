package com.workcheck.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class OtpResult(val message: String, val devOtp: String?)

data class LoginResult(val accessToken: String)

class AuthApi(
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun requestOtp(email: String, purpose: String): OtpResult = withContext(Dispatchers.IO) {
        val response = post(
            "/auth/request-otp",
            JSONObject()
                .put("email", email)
                .put("purpose", purpose),
        )
        OtpResult(
            message = response.optString("message", "OTP đã được gửi"),
            devOtp = response.optString("dev_otp").takeIf { it.isNotBlank() },
        )
    }

    suspend fun register(email: String, otp: String, password: String): LoginResult =
        withContext(Dispatchers.IO) {
            val response = post(
                "/auth/register",
                JSONObject()
                    .put("email", email)
                    .put("otp", otp)
                    .put("password", password),
            )
            LoginResult(response.getString("access_token"))
        }

    suspend fun login(email: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        val response = post(
            "/auth/login",
            JSONObject()
                .put("email", email)
                .put("password", password),
        )
        LoginResult(response.getString("access_token"))
    }

    private fun post(path: String, payload: JSONObject): JSONObject {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val json = if (body.isBlank()) JSONObject() else JSONObject(body)
            if (!response.isSuccessful) {
                throw IllegalStateException(json.optString("detail", "Yêu cầu thất bại"))
            }
            return json
        }
    }
}
