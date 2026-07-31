package com.example.aisports

import com.example.aisports.data.CosVideoUploader
import com.example.aisports.data.DefaultMobileSportsRepository
import com.example.aisports.data.MobileApi
import com.example.aisports.data.MobileApiException
import com.example.aisports.data.UploadSignResponse
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.TrainingResult
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class MobileSportsRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var uploader: FakeUploader
    private lateinit var repository: DefaultMobileSportsRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        uploader = FakeUploader()
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MobileApi::class.java)
        repository = DefaultMobileSportsRepository(api, uploader, json)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun allDurationLeaderboardOmitsDurationQueryParameter() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "sportCode": "jump_rope",
                  "period": "total",
                  "durationSeconds": null,
                  "items": []
                }
                """.trimIndent(),
            ),
        )

        repository.getLeaderboard(
            sportCode = "jump_rope",
            period = LeaderboardPeriod.TOTAL,
            durationSeconds = null,
        )

        val request = server.takeRequest()
        assertEquals("/api/mobile/leaderboard", request.requestUrl?.encodedPath)
        assertEquals("jump_rope", request.requestUrl?.queryParameter("sportCode"))
        assertEquals("total", request.requestUrl?.queryParameter("period"))
        assertNull(request.requestUrl?.queryParameter("durationSeconds"))
        assertEquals("20", request.requestUrl?.queryParameter("limit"))
    }

    @Test
    fun presetLeaderboardSendsDurationAndParsesItems() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "sportCode": "squat",
                  "period": "week",
                  "durationSeconds": 240,
                  "items": [{
                    "rankNo": 1,
                    "recordId": 9,
                    "studentName": "张同学",
                    "sportCode": "squat",
                    "sportName": "深蹲",
                    "scoreValue": 42,
                    "scoreUnit": "次",
                    "durationSeconds": 240,
                    "isFreeMode": false,
                    "submittedAt": "2026-07-26T03:20:15.000Z"
                  }]
                }
                """.trimIndent(),
            ),
        )

        val items = repository.getLeaderboard(
            sportCode = "squat",
            period = LeaderboardPeriod.WEEK,
            durationSeconds = 240,
        )

        val request = server.takeRequest()
        assertEquals("240", request.requestUrl?.queryParameter("durationSeconds"))
        assertEquals(1, items.size)
        assertEquals("张同学", items.single().studentName)
        assertEquals(42.0, items.single().scoreValue, 0.0)
    }

    @Test
    fun uploadAndRecordRequestsFollowDocumentedContract() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "bucket": "ai-sports-media-1300559934",
                  "region": "ap-shanghai",
                  "key": "sports/jump_rope/test.mp4",
                  "fileUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/test.mp4",
                  "startTime": 100,
                  "expiredTime": 200,
                  "credentials": {
                    "tmpSecretId": "id",
                    "tmpSecretKey": "key",
                    "sessionToken": "token"
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "recordId": 12,
                  "recordNo": "REC12",
                  "aiStatus": "pending"
                }
                """.trimIndent(),
            ),
        )
        val videoFile = File.createTempFile("sports-test", ".mp4").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }
        val result = TrainingResult(
            sport = SportCatalog.find("jump_rope")!!,
            score = 88,
            durationSeconds = 77,
            isFreeMode = true,
            videoFile = videoFile,
        )

        val sign = repository.requestUploadSign(result)
        repository.uploadVideo(sign, videoFile)
        val response = repository.submitRecord(
            result = result,
            studentNo = "  S2026001  ",
            fileUrl = sign.fileUrl,
        )

        val signRequest = server.takeRequest()
        val recordRequest = server.takeRequest()
        assertTrue(signRequest.body.readUtf8().contains("\"sportCode\":\"jump_rope\""))
        val recordJson = recordRequest.body.readUtf8()
        assertTrue(recordJson.contains("\"studentNo\":\"S2026001\""))
        assertTrue(recordJson.contains("\"durationSeconds\":77"))
        assertTrue(recordJson.contains("\"isFreeMode\":true"))
        assertEquals(videoFile, uploader.uploadedFile)
        assertEquals("REC12", response.recordNo)
    }

    @Test
    fun scoreOnlyRecordOmitsFileUrl() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "recordId": 13,
                  "recordNo": "REC13"
                }
                """.trimIndent(),
            ),
        )
        val result = TrainingResult(
            sport = SportCatalog.find("squat")!!,
            score = 25,
            durationSeconds = 70,
            isFreeMode = true,
            videoFile = null,
        )

        repository.submitRecord(
            result = result,
            studentNo = "S2026002",
            fileUrl = null,
        )

        val requestJson = server.takeRequest().body.readUtf8()
        assertTrue(requestJson.contains("\"studentNo\":\"S2026002\""))
        assertTrue(requestJson.contains("\"isFreeMode\":true"))
        assertFalse(requestJson.contains("\"fileUrl\""))
    }

    @Test
    fun studentDirectoryUsesTrimmedSchoolCodeAndParsesStudents() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "schoolCode": "SCH001",
                  "schoolName": "示范学校",
                  "total": 1,
                  "items": [{
                    "id": 7,
                    "studentNo": "S2026007",
                    "studentName": "李同学",
                    "gender": "女",
                    "classId": 3,
                    "className": "一班",
                    "gradeName": "三年级"
                  }]
                }
                """.trimIndent(),
            ),
        )

        val response = repository.getStudents("  SCH001  ")

        val request = server.takeRequest()
        assertEquals("/api/mobile/students", request.requestUrl?.encodedPath)
        assertEquals("SCH001", request.requestUrl?.queryParameter("schoolCode"))
        assertEquals("示范学校", response.schoolName)
        assertEquals("S2026007", response.items.single().studentNo)
        assertEquals("李同学", response.items.single().studentName)
    }

    @Test
    fun blankSchoolCodeIsRejectedBeforeRequest() = runTest {
        val error = runCatching { repository.getStudents("   ") }.exceptionOrNull()

        assertTrue(error is MobileApiException)
        assertEquals("请先配置学校编号", error?.message)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun backendChineseErrorMessageIsPreserved() = runTest {
        server.enqueue(
            jsonResponse(
                body = """{"success":false,"message":"运动项目不存在或已停用"}""",
                status = 404,
            ),
        )

        val error = runCatching {
            repository.getLeaderboard(
                sportCode = "fruit_cut",
                period = LeaderboardPeriod.TOTAL,
                durationSeconds = null,
            )
        }.exceptionOrNull()

        assertTrue(error is MobileApiException)
        assertEquals("运动项目不存在或已停用", error?.message)
        assertEquals(404, (error as MobileApiException).statusCode)
    }

    private fun jsonResponse(body: String, status: Int = 200): MockResponse =
        MockResponse()
            .setResponseCode(status)
            .setHeader("Content-Type", "application/json; charset=utf-8")
            .setBody(body)

    private class FakeUploader : CosVideoUploader {
        var uploadedFile: File? = null

        override suspend fun upload(sign: UploadSignResponse, videoFile: File) {
            assertFalse(sign.fileUrl.isBlank())
            uploadedFile = videoFile
        }
    }
}
