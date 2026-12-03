package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class HealthResponse(val status: String, val app: String = "Basar Malik")
data class LoginRequest(val phone: String, val password: String)
data class TokenResponse(val access_token: String, val refresh_token: String, val token_type: String = "bearer")
data class RemoteNoticeDto(val id: Long, val title: String, val body: String, val category: String, val created_at: String)
data class RemoteInvoiceDto(
    val id: Long,
    val tenancy_id: Long,
    val month: String,
    val amount_due: Long,
    val due_date: String,
    val computed_status: String
)

interface BackendApiService {
    @GET("health")
    suspend fun health(): HealthResponse

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): TokenResponse

    @GET("notices")
    suspend fun getNotices(@Header("Authorization") bearer: String): List<RemoteNoticeDto>

    @GET("rent/invoices")
    suspend fun getInvoices(
        @Header("Authorization") bearer: String,
        @Query("month") month: String
    ): List<RemoteInvoiceDto>

    companion object {
        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        fun create(baseUrl: String): BackendApiService {
            val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val client = OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(BackendApiService::class.java)
        }

        fun connectChatWebSocket(
            baseUrl: String,
            accessToken: String,
            listener: WebSocketListener
        ): WebSocket {
            val wsBase = baseUrl
                .replace("https://", "wss://")
                .replace("http://", "ws://")
                .trimEnd('/')
            val request = Request.Builder()
                .url("$wsBase/ws/chat?token=$accessToken")
                .build()
            val client = OkHttpClient.Builder()
                .pingInterval(20, TimeUnit.SECONDS)
                .build()
            return client.newWebSocket(request, listener)
        }
    }
}
