package com.voicall.voicecall.data

import com.voicall.voicecall.BuildConfig
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.DELETE
import okhttp3.MultipartBody
import retrofit2.http.Multipart
import retrofit2.http.Part
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit



data class RequestOtpBody(val phone: String)
data class VerifyOtpBody(val phone: String, val pin: String)
data class RequestOtpResponse(val ok: Boolean)
data class VerifyOtpResponse(
    val token: String? = null,
    val userId: String? = null,
)

data class MatchContactsBody(val phones: List<String>)

data class ProfileBody(val name: String)
data class ProfileUser(
    val id: String,
    val phone: String,
    val name: String?,
    val photoUrl: String? = null,
)
data class ProfileResponse(val ok: Boolean, val user: ProfileUser)

data class DeviceBody(
    val fcmToken: String,
    val isLogin: Boolean = false,
    val previousFcmToken: String? = null,
)

data class DeviceResponse(
    val ok: Boolean,
    val loggedOut: Boolean = false,
)

data class UserSummary(
    val id: String,
    val name: String,
    val phone: String,
    val photoUrl: String? = null,
)

data class InviteBody(val calleeUserId: String)
data class SignalBody(val type: String, val payload: String)
data class SignalMessage(val type: String, val payload: String, val createdAt: Long)
data class InviteResponse(
    val ok: Boolean,
    val callId: String,
    val calleeName: String,
    val calleeUserId: String,
    val calleePhotoUrl: String? = null,
)
data class HistoryItem(
    val id: String,
    val callerId: String,
    val calleeId: String,
    val state: String,
    val startedAt: String,
    val endedAt: String?,
    val durationSeconds: Int = 0,
    val isOutgoing: Boolean,
    val otherName: String,
    val otherId: String,
    val otherPhotoUrl: String? = null,
)
data class CallStateResponse(
    val ok: Boolean,
    val callId: String,
    val state: String,
    val callerId: String,
    val calleeId: String,
    val endReason: String? = null,
)

data class HeartbeatResponse(
    val ok: Boolean,
    val callId: String,
    val state: String,
    val endReason: String? = null,
)

data class SimpleOk(val ok: Boolean)
data class MeResponse(val ok: Boolean, val user: ProfileUser)
data class BlockedUser(
    val id: String,
    val name: String,
    val phone: String,
    val blockedAt: String,
)

data class ReportBody(val reason: String)
data class AvatarResponse(val ok: Boolean, val photoUrl: String)

interface ApiService {
    @DELETE("auth/devices")
    suspend fun deleteDevice(
        @Header("Authorization") bearer: String,
        @Body body: DeviceBody,
    ): Response<SimpleOk>
    @Multipart
    @POST("auth/avatar")
    suspend fun uploadAvatar(
        @Header("Authorization") bearer: String,
        @Part file: MultipartBody.Part,
    ): Response<AvatarResponse>
    @POST("users/{id}/block")
    suspend fun blockUser(
        @Header("Authorization") bearer: String,
        @Path("id") userId: String,
    ): Response<SimpleOk>

    @DELETE("users/{id}/block")
    suspend fun unblockUser(
        @Header("Authorization") bearer: String,
        @Path("id") userId: String,
    ): Response<SimpleOk>

    @GET("users/blocked")
    suspend fun listBlocked(
        @Header("Authorization") bearer: String,
    ): Response<List<BlockedUser>>

    @POST("users/{id}/report")
    suspend fun reportUser(
        @Header("Authorization") bearer: String,
        @Path("id") userId: String,
        @Body body: ReportBody,
    ): Response<SimpleOk>

    @DELETE("users/me")
    suspend fun deleteAccount(
        @Header("Authorization") bearer: String,
    ): Response<SimpleOk>
    @GET("auth/me")
    suspend fun getMe(
        @Header("Authorization") bearer: String,
    ): Response<MeResponse>
    @POST("auth/contacts/match")
    suspend fun matchContacts(
        @Header("Authorization") bearer: String,
        @Body body: MatchContactsBody,
    ): Response<List<UserSummary>>
    @POST("calls/{id}/signal")
    suspend fun sendSignal(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
        @Body body: SignalBody,
    ): Response<SimpleOk>
    @GET("calls/history")
    suspend fun callHistory(
        @Header("Authorization") bearer: String,
    ): Response<List<HistoryItem>>
    @GET("calls/{id}/signal")
    suspend fun getSignals(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
        @Query("since") since: Long? = null,
    ): Response<List<SignalMessage>>
    @POST("auth/request-otp")
    suspend fun requestOtp(@Body body: RequestOtpBody): Response<RequestOtpResponse>

    @POST("auth/verify-otp")
    suspend fun verifyOtp(@Body body: VerifyOtpBody): Response<VerifyOtpResponse>

    @POST("auth/profile")
    suspend fun updateProfile(
        @Header("Authorization") bearer: String,
        @Body body: ProfileBody,
    ): Response<ProfileResponse>

    @POST("auth/devices")
    suspend fun registerDevice(
        @Header("Authorization") bearer: String,
        @Body body: DeviceBody,
    ): Response<DeviceResponse>

    @GET("auth/users")
    suspend fun listUsers(
        @Header("Authorization") bearer: String,
    ): Response<List<UserSummary>>

    @POST("calls/invite")
    suspend fun invite(
        @Header("Authorization") bearer: String,
        @Body body: InviteBody,
    ): Response<InviteResponse>

    @POST("calls/{id}/accept")
    suspend fun accept(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
    ): Response<SimpleOk>

    @POST("calls/{id}/decline")
    suspend fun decline(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
    ): Response<SimpleOk>

    @POST("calls/{id}/end")
    suspend fun end(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
    ): Response<SimpleOk>

    @POST("calls/{id}/heartbeat")
    suspend fun heartbeat(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
    ): Response<HeartbeatResponse>

    @GET("calls/{id}")
    suspend fun callState(
        @Header("Authorization") bearer: String,
        @Path("id") callId: String,
    ): Response<CallStateResponse>
}

object ApiClient {
    val api: ApiService by lazy {
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}