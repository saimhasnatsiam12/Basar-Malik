package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class HealthResponse(val status: String, val app: String = "Basar Malik", val version: String = "2.0.0")

data class SetupAdminRequest(
    val building_name: String,
    val full_name: String,
    val phone: String,
    val password: String
)

data class JoinBuildingRequest(
    val invite_code: String,
    val full_name: String,
    val phone: String,
    val password: String,
    val flat_number: String,
    val members_count: Int
)

data class LoginRequest(val phone: String, val password: String)

data class BuildingDto(
    val id: Long,
    val name: String,
    val invite_code: String,
    val admin_name: String = "",
    val admin_phone: String = "",
    val bkash_number: String = "",
    val bkash_type: String = "Personal",
    val nagad_number: String = "",
    val nagad_type: String = "Personal",
    val rocket_number: String = "",
    val rocket_type: String = "Personal",
    val bank_details: String = ""
)

data class UserDto(
    val id: Long,
    val full_name: String,
    val phone: String,
    val role: String,
    val is_active: Boolean = true,
    val created_at: Long = 0L
)

data class AuthResponse(
    val access_token: String,
    val refresh_token: String,
    val token_type: String = "bearer",
    val user: UserDto,
    val building: BuildingDto
)

data class TenancyDto(
    val id: Long,
    val user_id: Long,
    val flat_number: String,
    val members_count: Int,
    val move_in_date: String,
    val move_out_date: String? = null,
    val monthly_rent: Long,
    val is_active: Boolean,
    val created_at: Long = 0L
)

data class InvoiceDto(
    val id: Long,
    val tenancy_id: Long,
    val month: String,
    val amount_due: Long,
    val due_date: String,
    val created_at: Long = 0L
)

data class LineItemDto(
    val id: Long,
    val invoice_id: Long,
    val label: String,
    val amount: Long
)

data class PaymentDto(
    val id: Long,
    val invoice_id: Long,
    val amount: Long,
    val method: String,
    val status: String = "VERIFIED",
    val sender_phone: String = "",
    val transaction_ref: String = "",
    val recorded_by_user_id: Long,
    val reversed_payment_id: Long? = null,
    val reversal_reason: String? = null,
    val created_at: Long = 0L
)

data class ChatMessageDto(
    val id: Long,
    val channel_type: String,
    val tenant_user_id: Long? = null,
    val sender_user_id: Long,
    val sender_name: String,
    val sender_flat: String? = null,
    val sender_role: String,
    val content: String,
    val is_pinned: Boolean = false,
    val is_read_by_admin: Boolean = false,
    val is_read_by_tenant: Boolean = false,
    val created_at: Long = 0L
)

data class NoticeDto(
    val id: Long,
    val title: String,
    val body: String,
    val category: String,
    val created_by_user_id: Long = 0L,
    val is_pinned: Boolean = false,
    val created_at: Long = 0L
)

data class SyncStateResponse(
    val current_user_id: Long,
    val building: BuildingDto,
    val users: List<UserDto>,
    val tenancies: List<TenancyDto>,
    val invoices: List<InvoiceDto>,
    val line_items: List<LineItemDto>,
    val payments: List<PaymentDto>,
    val messages: List<ChatMessageDto>,
    val notices: List<NoticeDto>
)

data class PaymentAccountsRequest(
    val building_name: String? = null,
    val bkash_number: String,
    val bkash_type: String,
    val nagad_number: String,
    val nagad_type: String,
    val rocket_number: String,
    val rocket_type: String,
    val bank_details: String
)

data class CreateTenantRequest(
    val full_name: String,
    val phone: String,
    val password: String,
    val flat_number: String,
    val members_count: Int,
    val move_in_date: String,
    val monthly_rent: Long
)

data class UpdateTenantRequest(
    val full_name: String,
    val phone: String,
    val flat_number: String,
    val members_count: Int,
    val move_in_date: String,
    val monthly_rent: Long
)

data class ResetPasswordRequest(val new_password: String)
data class GenerateInvoicesRequest(val month: String)
data class GenerateInvoicesResponse(val created_count: Int)
data class AddLineItemRequest(val label: String, val amount: Long)
data class UpdateInvoiceRequest(val amount_due: Long, val due_date: String?)
data class CreatePaymentRequest(
    val amount: Long,
    val method: String,
    val transaction_ref: String,
    val sender_phone: String = "",
    val client_request_id: String? = null
)
data class SelfPayRequest(
    val month: String,
    val amount: Long,
    val method: String,
    val transaction_ref: String,
    val sender_phone: String = "",
    val client_request_id: String? = null
)
data class ReasonRequest(val reason: String)
data class CreateMessageRequest(val channel_type: String, val tenant_user_id: Long?, val content: String)
data class PinMessageRequest(val pinned: Boolean)
data class CreateNoticeRequest(val title: String, val body: String, val category: String, val is_pinned: Boolean)
data class StatusResponse(val status: String)

interface BackendApiService {
    @GET("health")
    suspend fun health(): HealthResponse

    @POST("auth/setup-admin")
    suspend fun setupAdmin(@Body request: SetupAdminRequest): AuthResponse

    @POST("auth/join-building")
    suspend fun joinBuilding(@Body request: JoinBuildingRequest): AuthResponse

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @GET("sync/state")
    suspend fun getSyncState(@Header("Authorization") bearer: String): SyncStateResponse

    @PUT("building/payment-accounts")
    suspend fun updatePaymentAccounts(
        @Header("Authorization") bearer: String,
        @Body request: PaymentAccountsRequest
    ): BuildingDto

    @POST("tenants")
    suspend fun createTenant(
        @Header("Authorization") bearer: String,
        @Body request: CreateTenantRequest
    ): Map<String, Any>

    @PUT("tenants/{tenancyId}")
    suspend fun updateTenant(
        @Header("Authorization") bearer: String,
        @Path("tenancyId") tenancyId: Long,
        @Body request: UpdateTenantRequest
    ): StatusResponse

    @POST("tenants/{userId}/reset-password")
    suspend fun resetTenantPassword(
        @Header("Authorization") bearer: String,
        @Path("userId") userId: Long,
        @Body request: ResetPasswordRequest
    ): StatusResponse

    @POST("tenants/{tenancyId}/end")
    suspend fun endTenancy(
        @Header("Authorization") bearer: String,
        @Path("tenancyId") tenancyId: Long
    ): StatusResponse

    @POST("rent/generate")
    suspend fun generateInvoices(
        @Header("Authorization") bearer: String,
        @Body request: GenerateInvoicesRequest
    ): GenerateInvoicesResponse

    @POST("rent/invoices/{invoiceId}/line-items")
    suspend fun addLineItem(
        @Header("Authorization") bearer: String,
        @Path("invoiceId") invoiceId: Long,
        @Body request: AddLineItemRequest
    ): StatusResponse

    @PUT("rent/invoices/{invoiceId}")
    suspend fun updateInvoice(
        @Header("Authorization") bearer: String,
        @Path("invoiceId") invoiceId: Long,
        @Body request: UpdateInvoiceRequest
    ): StatusResponse

    @POST("rent/invoices/{invoiceId}/payments")
    suspend fun createPayment(
        @Header("Authorization") bearer: String,
        @Path("invoiceId") invoiceId: Long,
        @Body request: CreatePaymentRequest
    ): StatusResponse

    @POST("rent/self-pay")
    suspend fun selfPay(
        @Header("Authorization") bearer: String,
        @Body request: SelfPayRequest
    ): StatusResponse

    @POST("rent/payments/{paymentId}/approve")
    suspend fun approvePayment(
        @Header("Authorization") bearer: String,
        @Path("paymentId") paymentId: Long
    ): StatusResponse

    @POST("rent/payments/{paymentId}/reject")
    suspend fun rejectPayment(
        @Header("Authorization") bearer: String,
        @Path("paymentId") paymentId: Long,
        @Body request: ReasonRequest
    ): StatusResponse

    @POST("rent/payments/{paymentId}/reverse")
    suspend fun reversePayment(
        @Header("Authorization") bearer: String,
        @Path("paymentId") paymentId: Long,
        @Body request: ReasonRequest
    ): StatusResponse

    @POST("chat/messages")
    suspend fun sendMessage(
        @Header("Authorization") bearer: String,
        @Body request: CreateMessageRequest
    ): StatusResponse

    @POST("chat/messages/{messageId}/pin")
    suspend fun pinMessage(
        @Header("Authorization") bearer: String,
        @Path("messageId") messageId: Long,
        @Body request: PinMessageRequest
    ): StatusResponse

    @POST("chat/private/{tenantUserId}/read")
    suspend fun markPrivateRead(
        @Header("Authorization") bearer: String,
        @Path("tenantUserId") tenantUserId: Long
    ): StatusResponse

    @POST("notices")
    suspend fun createNotice(
        @Header("Authorization") bearer: String,
        @Body request: CreateNoticeRequest
    ): StatusResponse

    @DELETE("notices/{noticeId}")
    suspend fun deleteNotice(
        @Header("Authorization") bearer: String,
        @Path("noticeId") noticeId: Long
    ): StatusResponse

    companion object {
        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        fun extractErrorDetail(err: Throwable): String {
            if (err is HttpException) {
                val raw = err.response()?.errorBody()?.string().orEmpty()
                if (raw.isNotBlank()) {
                    val parsed = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                    if (!parsed.isNullOrBlank()) return parsed
                }
            }
            return err.localizedMessage ?: "Network error"
        }

        fun create(baseUrl: String): BackendApiService {
            val clean = normalizeUrl(baseUrl)
            val normalized = "$clean/"
            val client = OkHttpClient.Builder()
                .connectTimeout(45, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(45, TimeUnit.SECONDS)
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
            val wsBase = normalizeUrl(baseUrl)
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
