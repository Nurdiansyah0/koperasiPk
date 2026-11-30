package id.koperasipk.app.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

@Serializable
data class QrisPaymentDto(
    val id: Int = 0,
    @SerialName("order_code") val orderCode: String = "",
    @SerialName("user_id") val userId: Int = 0,
    val username: String = "",
    @SerialName("nominal_pokok") val nominalPokok: Double = 0.0,
    @SerialName("kode_unik") val kodeUnik: Int = 0,
    @SerialName("total_bayar") val totalBayar: Double = 0.0,
    val status: String = "pending",
    val catatan: String = "",
    @SerialName("expired_at") val expiredAt: String = "",
    @SerialName("paid_at") val paidAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CreateQrisPaymentRequest(
    @SerialName("nominal_pokok") val nominalPokok: Double,
    val catatan: String = "",
)

@Serializable
data class ConfirmQrisPaymentRequest(
    val id: Int = 0,
    @SerialName("total_bayar") val totalBayar: Double = 0.0,
)

@Serializable
data class QrisSingleResponse(
    val success: Boolean = false,
    val message: String = "",
    val data: QrisPaymentDto? = null,
)

@Serializable
data class QrisListResponse(
    val success: Boolean = false,
    val data: List<QrisPaymentDto> = emptyList(),
)

interface QrisApi {
    @POST("qris/create")
    suspend fun createPayment(@Body request: CreateQrisPaymentRequest): QrisSingleResponse

    @GET("qris/pending")
    suspend fun listPending(): QrisListResponse

    @POST("qris/confirm")
    suspend fun confirmPayment(@Body request: ConfirmQrisPaymentRequest): QrisSingleResponse

    @POST("qris/cancel/{id}")
    suspend fun cancelPayment(@Path("id") id: Int): QrisSingleResponse
}
