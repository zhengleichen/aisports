package com.example.aisports

import com.example.aisports.data.CosVideoUploader
import com.example.aisports.data.DefaultMobileSportsRepository
import com.example.aisports.data.MobileApi
import com.example.aisports.data.MobileApiException
import com.example.aisports.data.UploadSignResponse
import com.example.aisports.model.LeaderboardMetric
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.LeaderboardScope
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
    fun schoolLeaderboardSendsRequiredFilters() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "sportCode": "jump_rope",
                  "period": "total",
                  "items": []
                }
                """.trimIndent(),
            ),
        )

        repository.getLeaderboard(
            sportCode = "jump_rope",
            period = LeaderboardPeriod.TOTAL,
            metric = LeaderboardMetric.TOTAL,
            scope = LeaderboardScope.SCHOOL,
            schoolCode = "SCH001",
            classId = null,
        )

        val request = server.takeRequest()
        assertEquals("/api/mobile/leaderboard", request.requestUrl?.encodedPath)
        assertEquals("jump_rope", request.requestUrl?.queryParameter("sportCode"))
        assertEquals("total", request.requestUrl?.queryParameter("period"))
        assertEquals("total", request.requestUrl?.queryParameter("metric"))
        assertEquals("school", request.requestUrl?.queryParameter("scope"))
        assertEquals("SCH001", request.requestUrl?.queryParameter("schoolCode"))
        assertNull(request.requestUrl?.queryParameter("classId"))
        assertEquals("20", request.requestUrl?.queryParameter("limit"))
    }

    @Test
    fun classLeaderboardSendsScopeAndParsesItems() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "sportCode": "squat",
                  "period": "week",
                  "items": [{
                    "rankNo": 1,
                    "studentId": 9,
                    "studentName": "张同学",
                    "classId": 3,
                    "className": "三年级1班",
                    "metricValue": 42,
                    "totalValue": 100,
                    "maxScoreValue": 42,
                    "scoreUnit": "次",
                    "latestSubmittedAt": "2026-07-26T03:20:15.000Z"
                  }]
                }
                """.trimIndent(),
            ),
        )

        val response = repository.getLeaderboard(
            sportCode = "squat",
            period = LeaderboardPeriod.WEEK,
            metric = LeaderboardMetric.COUNT,
            scope = LeaderboardScope.CLASS,
            schoolCode = "SCH001",
            classId = 3,
        )

        val request = server.takeRequest()
        assertEquals("count", request.requestUrl?.queryParameter("metric"))
        assertEquals("class", request.requestUrl?.queryParameter("scope"))
        assertEquals("3", request.requestUrl?.queryParameter("classId"))
        val items = response.items
        assertEquals(1, items.size)
        assertEquals("张同学", items.single().studentName)
        assertEquals(42.0, items.single().metricValue, 0.0)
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
    fun weeklyStarsSendsHistoryWeekAndParsesAwards() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "schoolCode": "SCH001",
                  "classId": 12,
                  "weekStart": "2026-07-20",
                  "weekEnd": "2026-07-26",
                  "classStars": [{
                    "tagCode": "score_star",
                    "tagLabel": "得分之星",
                    "studentId": 18,
                    "studentName": "张同学",
                    "classId": 12,
                    "className": "三年级1班",
                    "value": 180,
                    "slogan": "本周运动个数总和最高",
                    "competitionScore": 12.5
                  }],
                  "campusStars": [{
                    "rankNo": 1,
                    "studentId": 18,
                    "studentName": "张同学",
                    "classId": 12,
                    "className": "三年级1班",
                    "sourceTagCode": "score_star",
                    "sourceTagLabel": "得分之星",
                    "value": 180,
                    "competitionScore": 12.5
                  }]
                }
                """.trimIndent(),
            ),
        )

        val response = repository.getWeeklyStars(
            schoolCode = "  SCH001  ",
            classId = 12,
            weekStart = "2026-07-20",
        )

        val request = server.takeRequest()
        assertEquals("/api/mobile/weekly-stars", request.requestUrl?.encodedPath)
        assertEquals("SCH001", request.requestUrl?.queryParameter("schoolCode"))
        assertEquals("12", request.requestUrl?.queryParameter("classId"))
        assertEquals("2026-07-20", request.requestUrl?.queryParameter("weekStart"))
        assertEquals("2026-07-26", response.weekEnd)
        assertEquals("得分之星", response.classStars.single().tagLabel)
        assertEquals(1, response.campusStars.single().rankNo)
        assertEquals("score_star", response.campusStars.single().sourceTagCode)
    }

    @Test
    fun sportRecordsSendFiltersAndParsePagingResult() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "total": 12,
                  "page": 2,
                  "pageSize": 10,
                  "items": [{
                    "id": 42,
                    "recordNo": "REC202608020001",
                    "sportCode": "jump_rope",
                    "sportName": "跳绳",
                    "categoryCode": "basic",
                    "scoreValue": 128,
                    "scoreUnit": "次",
                    "durationSeconds": 60,
                    "isFreeMode": false,
                    "rankEnabled": true,
                    "aiStatus": "done",
                    "sourceType": "user",
                    "videoUrl": "https://example.com/record.mp4",
                    "submittedAt": "2026-08-02T03:20:15.000Z"
                  }]
                }
                """.trimIndent(),
            ),
        )

        val response = repository.getSportRecords(
            studentNo = "  S2026001  ",
            sportCode = "jump_rope",
            startTime = "2026-08-01",
            endTime = "2026-08-02",
            aiStatus = "done",
            page = 2,
            pageSize = 10,
        )

        val request = server.takeRequest()
        assertEquals("/api/mobile/records", request.requestUrl?.encodedPath)
        assertEquals("S2026001", request.requestUrl?.queryParameter("studentNo"))
        assertEquals("jump_rope", request.requestUrl?.queryParameter("sportCode"))
        assertEquals("2026-08-01", request.requestUrl?.queryParameter("startTime"))
        assertEquals("2026-08-02", request.requestUrl?.queryParameter("endTime"))
        assertEquals("done", request.requestUrl?.queryParameter("aiStatus"))
        assertEquals("2", request.requestUrl?.queryParameter("page"))
        assertEquals("10", request.requestUrl?.queryParameter("pageSize"))
        assertEquals(12, response.total)
        assertEquals(42L, response.items.single().id)
        assertEquals(128.0, response.items.single().scoreValue, 0.0)
    }

    @Test
    fun sportRecordDetailUsesStudentOwnershipAndParsesAiAnalysis() = runTest {
        server.enqueue(
            jsonResponse(
                """
                {
                  "success": true,
                  "data": {
                    "id": 42,
                    "recordNo": "REC202608020001",
                    "studentName": "张同学",
                    "sport": {
                      "sportCode": "jump_rope",
                      "sportName": "跳绳",
                      "categoryCode": "basic",
                      "scoreUnit": "次"
                    },
                    "scoreValue": 128,
                    "scoreUnit": "次",
                    "durationSeconds": 60,
                    "isFreeMode": false,
                    "rankEnabled": true,
                    "aiStatus": "done",
                    "sourceType": "user",
                    "submittedAt": "2026-08-02T03:20:15.000Z",
                    "media": [{
                      "id": 7,
                      "mediaType": "video",
                      "fileUrl": "https://example.com/record.mp4",
                      "fileName": "record.mp4",
                      "fileSize": 1024,
                      "mimeType": "video/mp4"
                    }],
                    "aiAnalysis": {
                      "analysisStatus": "done",
                      "totalScore": 92,
                      "standardMatchRate": 88.5,
                      "improvementCount": 1,
                      "modelName": "qwen-vl",
                      "modelVersion": "v1",
                      "summary": "整体节奏稳定",
                      "analyzedAt": "2026-08-02T03:21:15.000Z",
                      "metrics": [{
                        "metricCode": "rhythm",
                        "metricName": "动作节奏",
                        "userValue": "稳定",
                        "standardValue": "稳定",
                        "scoreValue": 92,
                        "statusCode": "good",
                        "advice": "继续保持"
                      }]
                    }
                  }
                }
                """.trimIndent(),
            ),
        )

        val detail = repository.getSportRecordDetail(
            recordId = 42,
            studentNo = " S2026001 ",
        )

        val request = server.takeRequest()
        assertEquals("/api/mobile/records/42", request.requestUrl?.encodedPath)
        assertEquals("S2026001", request.requestUrl?.queryParameter("studentNo"))
        assertEquals("跳绳", detail.sport.sportName)
        assertEquals("video/mp4", detail.media.single().mimeType)
        assertEquals(88.5, detail.aiAnalysis?.standardMatchRate ?: 0.0, 0.0)
        assertEquals("动作节奏", detail.aiAnalysis?.metrics?.single()?.metricName)
        assertEquals("继续保持", detail.aiAnalysis?.metrics?.single()?.advice)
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
                metric = LeaderboardMetric.TOTAL,
                scope = LeaderboardScope.SCHOOL,
                schoolCode = "SCH001",
                classId = null,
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
