package com.example.aisports.data

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

@Serializable
data class UploadSignRequest(
    val fileName: String,
    val fileType: String = "video/mp4",
    val sportCode: String,
    val mediaType: String = "video",
)

@Serializable
data class UploadCredentials(
    val tmpSecretId: String,
    val tmpSecretKey: String,
    val sessionToken: String,
)

@Serializable
data class UploadSignResponse(
    val success: Boolean,
    val bucket: String = "",
    val region: String = "",
    val key: String = "",
    val fileUrl: String = "",
    val startTime: Long = 0,
    val expiredTime: Long = 0,
    val credentials: UploadCredentials? = null,
    val message: String? = null,
)

@Serializable
data class SubmitRecordRequest(
    val studentNo: String,
    val sportCode: String,
    val scoreValue: Int,
    val durationSeconds: Int,
    val fileUrl: String?,
    val rankEnabled: Boolean = true,
    val isFreeMode: Boolean,
)

@Serializable
data class SubmitRecordResponse(
    val success: Boolean,
    val recordId: Long? = null,
    val recordNo: String? = null,
    val aiStatus: String? = null,
    val message: String? = null,
)

@Serializable
data class LeaderboardItemDto(
    val rankNo: Int,
    val recordId: Long,
    val studentName: String,
    val sportCode: String,
    val sportName: String,
    val scoreValue: Double,
    val scoreUnit: String,
    val durationSeconds: Int,
    val isFreeMode: Boolean,
    val submittedAt: String,
)

@Serializable
data class LeaderboardResponse(
    val success: Boolean,
    val sportCode: String = "",
    val period: String = "",
    val durationSeconds: Int? = null,
    val items: List<LeaderboardItemDto> = emptyList(),
    val message: String? = null,
)

@Serializable
data class StudentListItemDto(
    val id: Long,
    val studentNo: String,
    val studentName: String,
    val gender: String? = null,
    val classId: Long? = null,
    val className: String = "",
    val gradeName: String? = null,
)

@Serializable
data class StudentListResponse(
    val success: Boolean,
    val schoolCode: String = "",
    val schoolName: String = "",
    val total: Int = 0,
    val items: List<StudentListItemDto> = emptyList(),
    val message: String? = null,
)

@Serializable
internal data class ApiErrorResponse(
    val success: Boolean = false,
    val message: String = "请求失败，请稍后重试",
)

interface MobileApi {
    @POST("api/mobile/upload/sign")
    suspend fun requestUploadSign(
        @Body request: UploadSignRequest,
    ): Response<UploadSignResponse>

    @POST("api/mobile/records")
    suspend fun submitRecord(
        @Body request: SubmitRecordRequest,
    ): Response<SubmitRecordResponse>

    @GET("api/mobile/leaderboard")
    suspend fun getLeaderboard(
        @Query("sportCode") sportCode: String,
        @Query("period") period: String,
        @Query("durationSeconds") durationSeconds: Int?,
        @Query("limit") limit: Int = 20,
    ): Response<LeaderboardResponse>

    @GET("api/mobile/students")
    suspend fun getStudents(
        @Query("schoolCode") schoolCode: String,
    ): Response<StudentListResponse>
}
