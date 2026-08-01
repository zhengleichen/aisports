package com.example.aisports.data

import android.content.Context
import com.example.aisports.BuildConfig
import com.example.aisports.data.LeaderboardResponse
import com.example.aisports.model.LeaderboardMetric
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.LeaderboardScope
import com.example.aisports.model.TrainingResult
import com.tencent.cos.xml.CosXmlService
import com.tencent.cos.xml.CosXmlServiceConfig
import com.tencent.cos.xml.exception.CosXmlClientException
import com.tencent.cos.xml.exception.CosXmlServiceException
import com.tencent.cos.xml.listener.CosXmlResultListener
import com.tencent.cos.xml.model.CosXmlRequest
import com.tencent.cos.xml.model.CosXmlResult
import com.tencent.cos.xml.model.`object`.PutObjectRequest
import com.tencent.qcloud.core.auth.SessionQCloudCredentials
import java.io.File
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MobileApiException(
    override val message: String,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

interface CosVideoUploader {
    suspend fun upload(sign: UploadSignResponse, videoFile: File)
}

interface MobileSportsRepository {
    suspend fun requestUploadSign(result: TrainingResult): UploadSignResponse

    suspend fun uploadVideo(sign: UploadSignResponse, videoFile: File)

    suspend fun submitRecord(
        result: TrainingResult,
        studentNo: String,
        fileUrl: String?,
    ): SubmitRecordResponse

    suspend fun getSportRecords(
        studentNo: String,
        sportCode: String? = null,
        startTime: String? = null,
        endTime: String? = null,
        aiStatus: String? = null,
        page: Int = 1,
        pageSize: Int = 10,
    ): SportRecordListResponse

    suspend fun getSportRecordDetail(
        recordId: Long,
        studentNo: String,
    ): SportRecordDetailDto

    suspend fun getLeaderboard(
        sportCode: String,
        period: LeaderboardPeriod,
        metric: LeaderboardMetric,
        scope: LeaderboardScope,
        schoolCode: String,
        classId: Long?,
        limit: Int = 20,
    ): LeaderboardResponse

    suspend fun getWeeklyStars(
        schoolCode: String,
        classId: Long?,
        weekStart: String? = null,
    ): WeeklyStarsResponse

    suspend fun getStudents(schoolCode: String): StudentListResponse
}

class TencentCosVideoUploader(
    private val context: Context,
) : CosVideoUploader {
    override suspend fun upload(sign: UploadSignResponse, videoFile: File) {
        val credentials = sign.credentials
            ?: throw MobileApiException("上传签名缺少临时密钥")
        if (!videoFile.exists() || videoFile.length() <= 0L) {
            throw MobileApiException("本地运动视频不存在，请重新运动")
        }

        val serviceConfig = CosXmlServiceConfig.Builder()
            .setRegion(sign.region)
            .isHttps(true)
            .builder()
        val cosService = CosXmlService(context.applicationContext, serviceConfig)
        val request = PutObjectRequest(sign.bucket, sign.key, videoFile.absolutePath)
        request.setCredential(
            SessionQCloudCredentials(
                credentials.tmpSecretId,
                credentials.tmpSecretKey,
                credentials.sessionToken,
                sign.startTime,
                sign.expiredTime,
            ),
        )

        suspendCancellableCoroutine { continuation ->
            cosService.putObjectAsync(
                request,
                object : CosXmlResultListener {
                    override fun onSuccess(
                        request: CosXmlRequest?,
                        result: CosXmlResult?,
                    ) {
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    }

                    override fun onFail(
                        request: CosXmlRequest?,
                        clientException: CosXmlClientException?,
                        serviceException: CosXmlServiceException?,
                    ) {
                        if (continuation.isActive) {
                            val cause = clientException ?: serviceException
                            continuation.resumeWithException(
                                MobileApiException(
                                    message = cause?.message ?: "视频上传失败，请检查网络后重试",
                                    cause = cause,
                                ),
                            )
                        }
                    }
                },
            )
        }
    }
}

class DefaultMobileSportsRepository(
    private val api: MobileApi,
    private val uploader: CosVideoUploader,
    private val json: Json,
) : MobileSportsRepository {
    override suspend fun requestUploadSign(result: TrainingResult): UploadSignResponse {
        val response = api.requestUploadSign(
            UploadSignRequest(
                fileName = "${result.sport.code}-${System.currentTimeMillis()}.mp4",
                sportCode = result.sport.code,
            ),
        )
        val body = response.requireBody()
        if (!body.success || body.credentials == null || body.fileUrl.isBlank()) {
            throw MobileApiException(body.message ?: "获取视频上传凭证失败")
        }
        return body
    }

    override suspend fun uploadVideo(sign: UploadSignResponse, videoFile: File) {
        uploader.upload(sign, videoFile)
    }

    override suspend fun submitRecord(
        result: TrainingResult,
        studentNo: String,
        fileUrl: String?,
    ): SubmitRecordResponse {
        val response = api.submitRecord(
            SubmitRecordRequest(
                studentNo = studentNo.trim(),
                sportCode = result.sport.code,
                scoreValue = result.score,
                durationSeconds = result.durationSeconds,
                fileUrl = fileUrl,
                isFreeMode = result.isFreeMode,
            ),
        )
        val body = response.requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "成绩提交失败")
        }
        return body
    }

    override suspend fun getSportRecords(
        studentNo: String,
        sportCode: String?,
        startTime: String?,
        endTime: String?,
        aiStatus: String?,
        page: Int,
        pageSize: Int,
    ): SportRecordListResponse {
        val normalizedStudentNo = studentNo.trim()
        if (normalizedStudentNo.isEmpty()) {
            throw MobileApiException("请先选择学生")
        }
        val body = api.getSportRecords(
            studentNo = normalizedStudentNo,
            sportCode = sportCode?.trim()?.takeIf { it.isNotEmpty() },
            startTime = startTime?.trim()?.takeIf { it.isNotEmpty() },
            endTime = endTime?.trim()?.takeIf { it.isNotEmpty() },
            aiStatus = aiStatus?.trim()?.takeIf { it.isNotEmpty() },
            page = page.coerceAtLeast(1),
            pageSize = pageSize.coerceIn(1, 50),
        ).requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "运动记录加载失败")
        }
        return body
    }

    override suspend fun getSportRecordDetail(
        recordId: Long,
        studentNo: String,
    ): SportRecordDetailDto {
        val normalizedStudentNo = studentNo.trim()
        if (normalizedStudentNo.isEmpty()) {
            throw MobileApiException("请先选择学生")
        }
        val body = api.getSportRecordDetail(
            recordId = recordId,
            studentNo = normalizedStudentNo,
        ).requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "运动记录详情加载失败")
        }
        return body.data
            ?: throw MobileApiException("服务器返回了空的运动记录详情")
    }

    override suspend fun getLeaderboard(
        sportCode: String,
        period: LeaderboardPeriod,
        metric: LeaderboardMetric,
        scope: LeaderboardScope,
        schoolCode: String,
        classId: Long?,
        limit: Int,
    ): LeaderboardResponse {
        val response = api.getLeaderboard(
            sportCode = sportCode,
            period = period.apiValue,
            metric = metric.apiValue,
            scope = scope.apiValue,
            schoolCode = schoolCode.trim(),
            classId = classId,
            limit = limit,
        )
        val body = response.requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "排行榜加载失败")
        }
        return body
    }

    override suspend fun getWeeklyStars(
        schoolCode: String,
        classId: Long?,
        weekStart: String?,
    ): WeeklyStarsResponse {
        val normalizedSchoolCode = schoolCode.trim()
        if (normalizedSchoolCode.isEmpty()) {
            throw MobileApiException("请先配置学校编号")
        }
        val body = api.getWeeklyStars(
            schoolCode = normalizedSchoolCode,
            classId = classId,
            weekStart = weekStart,
        ).requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "每周运动之星加载失败")
        }
        return body
    }

    override suspend fun getStudents(schoolCode: String): StudentListResponse {
        val normalizedSchoolCode = schoolCode.trim()
        if (normalizedSchoolCode.isEmpty()) {
            throw MobileApiException("请先配置学校编号")
        }
        val body = api.getStudents(normalizedSchoolCode).requireBody()
        if (!body.success) {
            throw MobileApiException(body.message ?: "学生列表加载失败")
        }
        return body
    }

    private fun <T> Response<T>.requireBody(): T {
        if (isSuccessful) {
            return body() ?: throw MobileApiException("服务器返回了空响应", code())
        }
        val message = runCatching {
            errorBody()?.string()?.let {
                json.decodeFromString(ApiErrorResponse.serializer(), it).message
            }
        }.getOrNull()
        throw MobileApiException(
            message = message ?: "请求失败（HTTP ${code()}）",
            statusCode = code(),
        )
    }

    companion object {
        fun create(context: Context): DefaultMobileSportsRepository {
            val json = Json {
                ignoreUnknownKeys = true
                explicitNulls = false
            }
            val api = Retrofit.Builder()
                .baseUrl(BuildConfig.MOBILE_API_BASE_URL)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(MobileApi::class.java)
            return DefaultMobileSportsRepository(
                api = api,
                uploader = TencentCosVideoUploader(context),
                json = json,
            )
        }
    }
}
