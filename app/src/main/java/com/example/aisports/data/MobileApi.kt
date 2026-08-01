package com.example.aisports.data

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Path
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
data class SportRecordListItemDto(
    val id: Long,
    val recordNo: String,
    val sportCode: String,
    val sportName: String,
    val categoryCode: String = "",
    val scoreValue: Double = 0.0,
    val scoreUnit: String = "",
    val durationSeconds: Int = 0,
    val isFreeMode: Boolean = false,
    val rankEnabled: Boolean = true,
    val aiStatus: String = "none",
    val sourceType: String = "",
    val videoUrl: String? = null,
    val submittedAt: String = "",
)

@Serializable
data class SportRecordListResponse(
    val success: Boolean,
    val total: Int = 0,
    val page: Int = 1,
    val pageSize: Int = 10,
    val items: List<SportRecordListItemDto> = emptyList(),
    val message: String? = null,
)

@Serializable
data class SportRecordSportDto(
    val sportCode: String,
    val sportName: String,
    val categoryCode: String = "",
    val scoreUnit: String = "",
)

@Serializable
data class SportRecordMediaDto(
    val id: Long,
    val mediaType: String,
    val fileUrl: String,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val mimeType: String? = null,
)

@Serializable
data class AiAnalysisMetricDto(
    val metricCode: String,
    val metricName: String,
    val userValue: String? = null,
    val standardValue: String? = null,
    val scoreValue: Double? = null,
    val statusCode: String? = null,
    val advice: String? = null,
)

@Serializable
data class AiAnalysisDto(
    val analysisStatus: String,
    val totalScore: Double? = null,
    val standardMatchRate: Double? = null,
    val improvementCount: Int? = null,
    val modelName: String? = null,
    val modelVersion: String? = null,
    val summary: String? = null,
    val analyzedAt: String? = null,
    val metrics: List<AiAnalysisMetricDto> = emptyList(),
)

@Serializable
data class SportRecordDetailDto(
    val id: Long,
    val recordNo: String,
    val studentName: String = "",
    val sport: SportRecordSportDto,
    val scoreValue: Double = 0.0,
    val scoreUnit: String = "",
    val durationSeconds: Int = 0,
    val isFreeMode: Boolean = false,
    val rankEnabled: Boolean = true,
    val aiStatus: String = "none",
    val sourceType: String = "",
    val submittedAt: String = "",
    val media: List<SportRecordMediaDto> = emptyList(),
    val aiAnalysis: AiAnalysisDto? = null,
)

@Serializable
data class SportRecordDetailResponse(
    val success: Boolean,
    val data: SportRecordDetailDto? = null,
    val message: String? = null,
)

@Serializable
data class LeaderboardItemDto(
    val rankNo: Int,
    val studentId: Long,
    val studentName: String,
    val classId: Long? = null,
    val className: String = "",
    val metric: String = "",
    val metricLabel: String = "",
    val metricValue: Double = 0.0,
    val totalValue: Double = 0.0,
    val maxScoreValue: Double = 0.0,
    val recordCount: Int = 0,
    val scoreUnit: String,
    val latestSubmittedAt: String = "",
)

@Serializable
data class LeaderboardResponse(
    val success: Boolean,
    val sportCode: String = "",
    val sportName: String = "",
    val period: String = "",
    val metric: String = "",
    val scope: String = "",
    val schoolCode: String = "",
    val classId: Long? = null,
    val items: List<LeaderboardItemDto> = emptyList(),
    val message: String? = null,
)

@Serializable
data class ClassStarDto(
    val tagCode: String,
    val tagLabel: String = "",
    val studentId: Long,
    val studentName: String,
    val classId: Long? = null,
    val className: String = "",
    val value: Double = 0.0,
    val slogan: String = "",
    val competitionScore: Double = 0.0,
)

@Serializable
data class CampusStarDto(
    val rankNo: Int,
    val studentId: Long,
    val studentName: String,
    val classId: Long? = null,
    val className: String = "",
    val sourceTagCode: String = "",
    val sourceTagLabel: String = "",
    val value: Double = 0.0,
    val competitionScore: Double = 0.0,
)

@Serializable
data class WeeklyStarsResponse(
    val success: Boolean,
    val schoolCode: String = "",
    val classId: Long? = null,
    val weekStart: String = "",
    val weekEnd: String = "",
    val classStars: List<ClassStarDto> = emptyList(),
    val campusStars: List<CampusStarDto> = emptyList(),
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

    @GET("api/mobile/records")
    suspend fun getSportRecords(
        @Query("studentNo") studentNo: String,
        @Query("sportCode") sportCode: String?,
        @Query("startTime") startTime: String?,
        @Query("endTime") endTime: String?,
        @Query("aiStatus") aiStatus: String?,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 10,
    ): Response<SportRecordListResponse>

    @GET("api/mobile/records/{id}")
    suspend fun getSportRecordDetail(
        @Path("id") recordId: Long,
        @Query("studentNo") studentNo: String,
    ): Response<SportRecordDetailResponse>

    @GET("api/mobile/leaderboard")
    suspend fun getLeaderboard(
        @Query("sportCode") sportCode: String,
        @Query("period") period: String,
        @Query("metric") metric: String,
        @Query("scope") scope: String,
        @Query("schoolCode") schoolCode: String,
        @Query("classId") classId: Long?,
        @Query("limit") limit: Int = 20,
    ): Response<LeaderboardResponse>

    @GET("api/mobile/weekly-stars")
    suspend fun getWeeklyStars(
        @Query("schoolCode") schoolCode: String,
        @Query("classId") classId: Long?,
        @Query("weekStart") weekStart: String?,
    ): Response<WeeklyStarsResponse>

    @GET("api/mobile/students")
    suspend fun getStudents(
        @Query("schoolCode") schoolCode: String,
    ): Response<StudentListResponse>
}
