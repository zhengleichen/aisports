package com.example.aisports.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.aisports.JumpRopeCounter
import com.example.aisports.JumpRopeMetrics
import com.example.aisports.JumpingJackMetrics
import com.example.aisports.NormalizedPosePoint
import com.example.aisports.SquatCounter
import com.example.aisports.SquatMetrics
import com.example.aisports.calculateAngleDegrees
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.TrainingMode
import com.example.aisports.model.TrainingResult
import com.example.aisports.model.formatDuration
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private enum class SessionStage {
    PREPARING,
    COUNTDOWN,
    RUNNING,
    FINALIZING,
    RESULT,
    RECORDING_ERROR,
}

private sealed interface ActionMetrics {
    val readyInZone: Boolean
    val poseVisible: Boolean

    data class Squat(val value: SquatMetrics) : ActionMetrics {
        override val readyInZone = value.readyInZone
        override val poseVisible = value.poseVisible
    }

    data class JumpRope(val value: JumpRopeMetrics) : ActionMetrics {
        override val readyInZone = value.readyInZone
        override val poseVisible = value.poseVisible
    }

    data class JumpingJack(val value: JumpingJackMetrics) : ActionMetrics {
        override val readyInZone = value.readyInZone
        override val poseVisible = value.poseVisible
    }
}

private class BasicJumpingJackCounter {
    private var isOpen = false

    fun update(metrics: JumpingJackMetrics): Int {
        if (!metrics.poseVisible) return 0
        val openNow = metrics.armsRaised && metrics.legsApart
        val closedNow = !metrics.armsRaised && !metrics.legsApart
        return when {
            openNow && !isOpen -> {
                isOpen = true
                0
            }
            closedNow && isOpen -> {
                isOpen = false
                1
            }
            else -> 0
        }
    }
}

private class ActionCounters {
    private val squat = SquatCounter()
    private val jumpRope = JumpRopeCounter()
    private val jumpingJack = BasicJumpingJackCounter()

    fun update(metrics: ActionMetrics): Int = when (metrics) {
        is ActionMetrics.Squat -> squat.update(metrics.value)
        is ActionMetrics.JumpRope -> jumpRope.update(metrics.value)
        is ActionMetrics.JumpingJack -> jumpingJack.update(metrics.value)
    }
}

sealed interface SubmissionUiState {
    data object Idle : SubmissionUiState
    data class Working(val message: String) : SubmissionUiState
    data class Failed(val message: String) : SubmissionUiState
    data class Success(val recordNo: String?) : SubmissionUiState
}

class SubmissionViewModel(
    private val repository: MobileSportsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<SubmissionUiState>(SubmissionUiState.Idle)
    val uiState: StateFlow<SubmissionUiState> = _uiState.asStateFlow()
    private var uploadedFileUrl: String? = null
    private var submitJob: Job? = null

    fun submit(result: TrainingResult, studentNo: String) {
        if (submitJob?.isActive == true || studentNo.trim().isEmpty()) return
        submitJob = viewModelScope.launch {
            try {
                var fileUrl = uploadedFileUrl
                if (fileUrl == null) {
                    val videoFile = result.videoFile
                        ?: throw IllegalStateException("当前设备未生成运动录像")
                    _uiState.value = SubmissionUiState.Working("正在获取上传凭证…")
                    val sign = repository.requestUploadSign(result)
                    _uiState.value = SubmissionUiState.Working("正在上传运动视频…")
                    repository.uploadVideo(sign, videoFile)
                    fileUrl = sign.fileUrl
                    uploadedFileUrl = fileUrl
                }
                _uiState.value = SubmissionUiState.Working("正在提交运动成绩…")
                val response = repository.submitRecord(result, studentNo, fileUrl)
                _uiState.value = SubmissionUiState.Success(response.recordNo)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = SubmissionUiState.Failed(
                    error.message ?: "成绩上传失败，请稍后重试",
                )
            }
        }
    }

    fun submitScoreOnly(result: TrainingResult, studentNo: String) {
        if (submitJob?.isActive == true || studentNo.trim().isEmpty()) return
        submitJob = viewModelScope.launch {
            try {
                _uiState.value = SubmissionUiState.Working("正在提交运动成绩…")
                val response = repository.submitRecord(result, studentNo, null)
                _uiState.value = SubmissionUiState.Success(response.recordNo)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = SubmissionUiState.Failed(
                    error.message ?: "成绩上传失败，请稍后重试",
                )
            }
        }
    }

    class Factory(
        private val repository: MobileSportsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SubmissionViewModel(repository) as T
        }
    }
}

@Composable
fun BasicTrainingScreen(
    sport: SportDefinition,
    mode: TrainingMode,
    repository: MobileSportsRepository,
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        CameraPermissionScreen(
            onBack = onBack,
            onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            modifier = modifier,
        )
        return
    }

    BasicTrainingCameraContent(
        sport = sport,
        mode = mode,
        repository = repository,
        onBack = onBack,
        onSubmitted = onSubmitted,
        modifier = modifier,
    )
}

@SuppressLint("MissingPermission")
@Composable
private fun BasicTrainingCameraContent(
    sport: SportDefinition,
    mode: TrainingMode,
    repository: MobileSportsRepository,
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val useFrontCamera = LocalUseFrontCamera.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val poseDetector = remember {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    val recorder = remember {
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD))
            .build()
    }
    val videoCapture = remember { VideoCapture.withOutput(recorder) }
    val pointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraBound by remember { mutableStateOf(false) }
    var recordingSupported by remember { mutableStateOf(true) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(SessionStage.PREPARING) }
    var countdown by remember { mutableIntStateOf(3) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var restartToken by remember { mutableIntStateOf(0) }
    var actionCounters by remember { mutableStateOf(ActionCounters()) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var currentVideoFile by remember { mutableStateOf<File?>(null) }
    var result by remember { mutableStateOf<TrainingResult?>(null) }
    var recordingError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val actionMetrics = remember(pointsState.value, previewSize, sport.code) {
        calculateActionMetrics(
            sportCode = sport.code,
            points = pointsState.value,
            previewSize = previewSize,
        )
    }
    val latestReady by rememberUpdatedState(actionMetrics.readyInZone)

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            currentVideoFile?.delete()
            poseDetector.close()
            cameraExecutor.shutdown()
        }
    }

    LaunchedEffect(previewView, videoCapture, restartToken, useFrontCamera) {
        cameraBound = false
        cameraError = null
        bindTrainingCamera(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            cameraExecutor = cameraExecutor,
            poseDetector = poseDetector,
            pointsState = pointsState,
            videoCapture = videoCapture,
            useFrontCamera = useFrontCamera,
            onBound = { supportsRecording ->
                recordingSupported = supportsRecording
                cameraBound = true
            },
            onError = {
                cameraBound = false
                cameraError = it
            },
        )
    }

    fun startRecordingAndSession() {
        if (!recordingSupported) {
            currentVideoFile = null
            elapsedSeconds = 0
            score = 0
            stage = SessionStage.RUNNING
            return
        }
        val file = File(
            context.cacheDir,
            "ai-sports-${sport.code}-${System.currentTimeMillis()}.mp4",
        )
        runCatching {
            val outputOptions = FileOutputOptions.Builder(file).build()
            currentVideoFile = file
            activeRecording = videoCapture.output
                .prepareRecording(context, outputOptions)
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    if (event is VideoRecordEvent.Finalize) {
                        activeRecording = null
                        if (event.hasError() || !file.exists() || file.length() <= 0L) {
                            file.delete()
                            recordingError = "录像失败（错误码 ${event.error}），本次成绩无法提交"
                            stage = SessionStage.RECORDING_ERROR
                        } else if (stage == SessionStage.FINALIZING) {
                            val duration = when (mode) {
                                is TrainingMode.Timed -> mode.durationSeconds
                                TrainingMode.Free -> elapsedSeconds.coerceAtLeast(1)
                            }
                            result = TrainingResult(
                                sport = sport,
                                score = score,
                                durationSeconds = duration,
                                isFreeMode = mode is TrainingMode.Free,
                                videoFile = file,
                            )
                            stage = SessionStage.RESULT
                        }
                    }
                }
            elapsedSeconds = 0
            score = 0
            stage = SessionStage.RUNNING
        }.onFailure { error ->
            file.delete()
            recordingError = error.message ?: "无法启动录像，请重新尝试"
            stage = SessionStage.RECORDING_ERROR
        }
    }

    fun finishSession() {
        if (stage != SessionStage.RUNNING) return
        if (!recordingSupported) {
            val duration = when (mode) {
                is TrainingMode.Timed -> mode.durationSeconds
                TrainingMode.Free -> elapsedSeconds.coerceAtLeast(1)
            }
            result = TrainingResult(
                sport = sport,
                score = score,
                durationSeconds = duration,
                isFreeMode = mode is TrainingMode.Free,
                videoFile = null,
            )
            stage = SessionStage.RESULT
            return
        }
        stage = SessionStage.FINALIZING
        val recording = activeRecording
        if (recording == null) {
            recordingError = "录像尚未开始，本次成绩无法提交"
            stage = SessionStage.RECORDING_ERROR
        } else {
            recording.stop()
        }
    }

    LaunchedEffect(actionMetrics.readyInZone, cameraBound, restartToken) {
        if (!cameraBound) {
            return@LaunchedEffect
        }
        if (stage == SessionStage.COUNTDOWN && !actionMetrics.readyInZone) {
            countdown = 3
            stage = SessionStage.PREPARING
            return@LaunchedEffect
        }
        if (stage != SessionStage.PREPARING || !actionMetrics.readyInZone) {
            return@LaunchedEffect
        }
        stage = SessionStage.COUNTDOWN
        for (number in 3 downTo 1) {
            countdown = number
            delay(1000)
            if (!latestReady) {
                countdown = 3
                stage = SessionStage.PREPARING
                return@LaunchedEffect
            }
        }
        startRecordingAndSession()
    }

    LaunchedEffect(actionMetrics, stage) {
        if (stage == SessionStage.RUNNING) {
            score += actionCounters.update(actionMetrics)
        }
    }

    LaunchedEffect(stage) {
        if (stage != SessionStage.RUNNING) return@LaunchedEffect
        while (stage == SessionStage.RUNNING) {
            delay(1000)
            if (stage != SessionStage.RUNNING) break
            elapsedSeconds += 1
            if (mode is TrainingMode.Timed && elapsedSeconds >= mode.durationSeconds) {
                finishSession()
            }
        }
    }

    fun requestBack() {
        when (stage) {
            SessionStage.PREPARING,
            SessionStage.RECORDING_ERROR,
            -> {
                currentVideoFile?.delete()
                onBack()
            }
            else -> showDiscardDialog = true
        }
    }

    BackHandler(onBack = ::requestBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { previewSize = it },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { previewView },
        )
        PoseSkeletonOverlay(points = pointsState.value)

        TrainingHeader(
            title = sport.name,
            timerLabel = if (mode is TrainingMode.Free) "已运动" else "倒计时",
            timerValue = when (mode) {
                is TrainingMode.Timed ->
                    formatDuration((mode.durationSeconds - elapsedSeconds).coerceAtLeast(0))
                TrainingMode.Free -> formatDuration(elapsedSeconds)
            },
            score = "$score ${sport.scoreUnit}",
            onBack = ::requestBack,
        )

        if (cameraError != null) {
            MessagePanel(
                title = "摄像头启动失败",
                message = cameraError.orEmpty(),
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (stage == SessionStage.PREPARING || stage == SessionStage.COUNTDOWN) {
            PreparationOverlay(
                ready = actionMetrics.readyInZone,
                countdown = if (stage == SessionStage.COUNTDOWN) countdown else null,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (cameraBound && !recordingSupported && stage != SessionStage.RESULT) {
            Text(
                text = "兼容模式：不录像，成绩仅在本机显示",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 112.dp)
                    .background(HomePageOrange.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }

        if (stage == SessionStage.FINALIZING) {
            MessagePanel(
                title = "正在生成运动视频",
                message = "请稍候，不要退出当前页面",
                loading = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (mode is TrainingMode.Free && stage == SessionStage.RUNNING) {
            Button(
                onClick = ::finishSession,
                enabled = elapsedSeconds >= 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("结束运动")
            }
        }

        Text(
            text = when {
                stage == SessionStage.RUNNING && !actionMetrics.poseVisible -> "请保持全身在画面内"
                stage == SessionStage.RUNNING -> actionHint(sport.code, actionMetrics)
                else -> ""
            },
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
        )
    }

    val completedResult = result
    if (stage == SessionStage.RESULT && completedResult != null) {
        ResultSubmissionDialog(
            result = completedResult,
            repository = repository,
            onDiscard = {
                completedResult.videoFile?.delete()
                result = null
                onBack()
            },
            onSubmitted = {
                completedResult.videoFile?.delete()
                result = null
                onSubmitted()
            },
            showTwoButtons = recordingSupported && completedResult.videoFile != null,
        )
    }

    if (stage == SessionStage.RECORDING_ERROR) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("本次运动无法提交") },
            text = { Text(recordingError ?: "录像失败，请重新尝试") },
            confirmButton = {
                TextButton(
                    onClick = {
                        currentVideoFile?.delete()
                        currentVideoFile = null
                        recordingError = null
                        result = null
                        elapsedSeconds = 0
                        score = 0
                        countdown = 3
                        actionCounters = ActionCounters()
                        restartToken += 1
                        stage = SessionStage.PREPARING
                    },
                ) {
                    Text("重新开始")
                }
            },
            dismissButton = {
                TextButton(onClick = onBack) {
                    Text("返回")
                }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃本次运动？") },
            text = { Text("退出后本次计数和录像不会上传。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        runCatching { activeRecording?.stop() }
                        currentVideoFile?.delete()
                        onBack()
                    },
                ) {
                    Text("放弃并退出")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("继续运动")
                }
            },
        )
    }
}

@Composable
internal fun ResultSubmissionDialog(
    result: TrainingResult,
    repository: MobileSportsRepository,
    onDiscard: () -> Unit,
    onSubmitted: () -> Unit,
    showTwoButtons: Boolean = false,
) {
    val videoFile = result.videoFile
    val viewModel: SubmissionViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "submission-${result.sport.code}-${videoFile?.name ?: "score-only"}",
        factory = SubmissionViewModel.Factory(repository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedStudent = LocalSelectedStudent.current
    var manualStudentNo by remember(videoFile?.name) { mutableStateOf("") }
    val submissionStudentNo = selectedStudent?.studentNo ?: manualStudentNo
    val working = state is SubmissionUiState.Working

    AlertDialog(
        onDismissRequest = {
            if (!working) onDiscard()
        },
        title = {
            Text(if (state is SubmissionUiState.Success) "成绩上传成功" else "确认运动成绩")
        },
        text = {
            Column {
                TrainingResultSummary(result)

                if (state !is SubmissionUiState.Success && selectedStudent != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp)
                            .background(HomePageBlue.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                    ) {
                        Text("当前学生", color = Color(0xFF65748B))
                        Text(
                            text = "${selectedStudent.studentName}（${selectedStudent.studentNo}）",
                            color = HomePageBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                } else if (state !is SubmissionUiState.Success) {
                    OutlinedTextField(
                        value = manualStudentNo,
                        onValueChange = { manualStudentNo = it },
                        enabled = !working,
                        singleLine = true,
                        label = { Text("学生学号") },
                        placeholder = { Text("尚未选择学生，请输入学号") },
                        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    )
                }

                when (val current = state) {
                    is SubmissionUiState.Working -> Row(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(current.message, modifier = Modifier.padding(start = 10.dp))
                    }
                    is SubmissionUiState.Failed -> Text(
                        text = current.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    is SubmissionUiState.Success -> Text(
                        text = buildString {
                            append("成绩已上传")
                            current.recordNo?.let { append("，记录编号：").append(it) }
                        },
                        color = HomePageGreen,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    SubmissionUiState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            if (state is SubmissionUiState.Success) {
                Button(
                    onClick = onSubmitted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("完成")
                }
            } else if (showTwoButtons) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.submit(result, submissionStudentNo) },
                        enabled = submissionStudentNo.trim().isNotEmpty() && !working,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            if (state is SubmissionUiState.Failed) {
                                "重新提交成绩和视频"
                            } else {
                                "提交成绩和视频"
                            },
                        )
                    }
                    Text(
                        text = "视频用于 AI 动作评分",
                        color = Color(0xFF7A8797),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 12.dp),
                    )
                    OutlinedButton(
                        onClick = { viewModel.submitScoreOnly(result, submissionStudentNo) },
                        enabled = submissionStudentNo.trim().isNotEmpty() && !working,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("仅提交成绩")
                    }
                    TextButton(
                        onClick = onDiscard,
                        enabled = !working,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = Color(0xFF7A8797),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("放弃本次成绩")
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.submitScoreOnly(result, submissionStudentNo) },
                        enabled = submissionStudentNo.trim().isNotEmpty() && !working,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (state is SubmissionUiState.Failed) "重新提交成绩" else "提交成绩")
                    }
                    TextButton(
                        onClick = onDiscard,
                        enabled = !working,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = Color(0xFF7A8797),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("放弃成绩")
                    }
                }
            }
        },
        dismissButton = {},
    )
}

@Composable
private fun TrainingResultSummary(result: TrainingResult) {
    Text(
        text = "${result.sport.name}  ${result.score} ${result.sport.scoreUnit}",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = "运动时长：${formatDuration(result.durationSeconds)}" +
            if (result.isFreeMode) "（自由运动）" else "",
        modifier = Modifier.padding(top = 8.dp),
    )
    result.fruitCutStats?.let { stats ->
        Text(
            text = "左手 ${stats.leftHandHits}  右手 ${stats.rightHandHits}" +
                "  最高连击 ${stats.maxCombo}",
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            text = "横向 ${stats.horizontalSwipes}  竖向 ${stats.verticalSwipes}" +
                "  斜向 ${stats.diagonalSwipes}",
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    result.rhythmDanceStats?.let { stats ->
        Text(
            text = "命中 ${stats.hits}  漏掉 ${stats.misses}  最高连击 ${stats.maxCombo}",
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
internal fun CameraPermissionScreen(
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeStyleBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Card(
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.95f),
                ),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "需要摄像头权限",
                        color = HomePageInk,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "动作识别和运动录像需要使用摄像头。权限只会在运动时使用。",
                        color = HomePageMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
                    )
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = HomePageOrange),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("授权摄像头", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.padding(top = 10.dp)) {
                        Text("返回", color = HomePageBlue)
                    }
                }
            }
        }
    }
}
@Composable
internal fun TrainingHeader(
    title: String,
    timerLabel: String,
    timerValue: String,
    score: String,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            TrainingMetric(label = timerLabel, value = timerValue)
            TrainingMetric(label = "分数", value = score)
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("‹ 返回", color = Color.White)
            }
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TrainingMetric(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(HomePageBlue.copy(alpha = 0.88f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 35.sp,
            lineHeight = 38.sp,
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 56.sp,
            lineHeight = 60.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun PreparationOverlay(
    ready: Boolean,
    countdown: Int?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.90f))
            .border(1.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (countdown != null) {
            Text(
                text = countdown.toString(),
                color = HomePageOrange,
                fontSize = 72.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "保持站稳，准备开始",
                color = HomePageInk,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Text(
                text = if (ready) "已进入准备区域" else "请将全身移入画面中央",
                color = HomePageInk,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "站稳后自动进行 3 秒倒计时",
                color = HomePageMuted,
                fontSize = 24.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
@Composable
internal fun MessagePanel(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    Column(
        modifier = modifier
            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(22.dp))
            .border(1.dp, HomePageBlue.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(30.dp)
                    .padding(bottom = 8.dp),
                color = HomePageBlue,
            )
        }
        Text(title, color = HomePageInk, fontWeight = FontWeight.Bold)
        Text(
            text = message,
            color = HomePageMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
@Composable
internal fun PoseSkeletonOverlay(points: Map<Int, NormalizedPosePoint>) {
    val connections = remember {
        listOf(
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
            PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
            PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
            PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
            PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
            PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
            PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
            PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
            PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
            PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
        )
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        fun point(value: NormalizedPosePoint) =
            Offset(value.x * size.width, value.y * size.height)

        connections.forEach { (startType, endType) ->
            val start = points[startType] ?: return@forEach
            val end = points[endType] ?: return@forEach
            drawLine(
                color = Color.White.copy(alpha = 0.50f),
                start = point(start),
                end = point(end),
                strokeWidth = 6.dp.toPx(),
            )
        }
        points.values.forEach {
            if (it.score > 0.25f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.70f),
                    radius = 5.dp.toPx(),
                    center = point(it),
                )
            }
        }
    }
}

private fun actionHint(sportCode: String, metrics: ActionMetrics): String = when {
    sportCode == "squat" && metrics is ActionMetrics.Squat && metrics.value.isSquatting ->
        "很好，重新站直完成一次"
    sportCode == "squat" -> "屈膝下蹲，再稳定站起"
    sportCode == "jump_rope" -> "双脚同时起跳并稳定落地"
    sportCode == "jumping_jack" -> "手臂与双腿打开后回到闭合站姿"
    else -> "继续运动"
}

private fun calculateActionMetrics(
    sportCode: String,
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): ActionMetrics = when (sportCode) {
    "squat" -> ActionMetrics.Squat(calculateSquatMetrics(points, previewSize))
    "jump_rope" -> ActionMetrics.JumpRope(calculateJumpRopeMetrics(points, previewSize))
    else -> ActionMetrics.JumpingJack(calculateJumpingJackMetrics(points, previewSize))
}

private fun calculateJumpingJackMetrics(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): JumpingJackMetrics {
    if (points.isEmpty()) return JumpingJackMetrics()
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return JumpingJackMetrics()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return JumpingJackMetrics()
    val leftWrist = points[PoseLandmark.LEFT_WRIST] ?: return JumpingJackMetrics()
    val rightWrist = points[PoseLandmark.RIGHT_WRIST] ?: return JumpingJackMetrics()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return JumpingJackMetrics()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return JumpingJackMetrics()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return JumpingJackMetrics()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return JumpingJackMetrics()
    val nose = points[PoseLandmark.NOSE]

    val poseVisible = listOf(
        leftShoulder,
        rightShoulder,
        leftWrist,
        rightWrist,
        leftAnkle,
        rightAnkle,
        leftHip,
        rightHip,
    ).all { it.score > 0.25f }
    if (!poseVisible) return JumpingJackMetrics(poseVisible = false)

    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull()
        ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY
    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - 0.5f) < 0.72f * 0.38f &&
        topY > 0.08f &&
        bottomY < 0.94f &&
        previewSize.width > 0 &&
        previewSize.height > 0
    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.08f)
    val ankleDistance = abs(leftAnkle.x - rightAnkle.x)
    val raisedMargin = bodyHeight * 0.04f
    val armsRaised = leftWrist.y < leftShoulder.y - raisedMargin &&
        rightWrist.y < rightShoulder.y - raisedMargin
    val legsApart = ankleDistance > maxOf(shoulderWidth * 1.05f, bodyHeight * 0.20f)
    return JumpingJackMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        armsRaised = armsRaised,
        legsApart = legsApart,
    )
}

private fun calculateSquatMetrics(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): SquatMetrics {
    if (points.isEmpty()) return SquatMetrics()
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return SquatMetrics()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return SquatMetrics()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return SquatMetrics()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return SquatMetrics()
    val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return SquatMetrics()
    val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return SquatMetrics()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return SquatMetrics()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return SquatMetrics()
    val nose = points[PoseLandmark.NOSE]
    val poseVisible = listOf(
        leftShoulder,
        rightShoulder,
        leftHip,
        rightHip,
        leftKnee,
        rightKnee,
        leftAnkle,
        rightAnkle,
    ).all { it.score > 0.25f }
    if (!poseVisible) return SquatMetrics(poseVisible = false)

    val kneeAngle = (
        calculateAngleDegrees(leftHip, leftKnee, leftAnkle) +
            calculateAngleDegrees(rightHip, rightKnee, rightAnkle)
        ) / 2f
    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull()
        ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY
    val isStanding = kneeAngle >= 155f
    val isSquatting = kneeAngle <= 110f
    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - 0.5f) < 0.72f * 0.38f &&
        topY > 0.08f &&
        bottomY < 0.94f &&
        isStanding &&
        previewSize.width > 0 &&
        previewSize.height > 0
    return SquatMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        kneeAngle = kneeAngle,
        isSquatting = isSquatting,
        isStanding = isStanding,
    )
}

private fun calculateJumpRopeMetrics(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): JumpRopeMetrics {
    if (points.isEmpty()) return JumpRopeMetrics()
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return JumpRopeMetrics()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return JumpRopeMetrics()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return JumpRopeMetrics()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return JumpRopeMetrics()
    val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return JumpRopeMetrics()
    val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return JumpRopeMetrics()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return JumpRopeMetrics()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return JumpRopeMetrics()
    val nose = points[PoseLandmark.NOSE]
    val poseVisible = listOf(
        leftShoulder,
        rightShoulder,
        leftHip,
        rightHip,
        leftKnee,
        rightKnee,
        leftAnkle,
        rightAnkle,
    ).all { it.score > 0.25f }
    if (!poseVisible) return JumpRopeMetrics(poseVisible = false)

    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull()
        ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY
    val kneeAngle = (
        calculateAngleDegrees(leftHip, leftKnee, leftAnkle) +
            calculateAngleDegrees(rightHip, rightKnee, rightAnkle)
        ) / 2f
    val feetAligned = abs(leftAnkle.y - rightAnkle.y) <=
        maxOf(bodyHeight * 0.06f, 0.02f)
    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - 0.5f) < 0.72f * 0.38f &&
        topY > 0.08f &&
        bottomY < 0.94f &&
        kneeAngle >= 145f &&
        feetAligned &&
        previewSize.width > 0 &&
        previewSize.height > 0
    return JumpRopeMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        leftFootY = leftAnkle.y,
        rightFootY = rightAnkle.y,
        bodyHeight = bodyHeight,
        feetAligned = feetAligned,
    )
}

internal fun bindTrainingCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    cameraExecutor: ExecutorService,
    poseDetector: PoseDetector,
    pointsState: MutableState<Map<Int, NormalizedPosePoint>>,
    videoCapture: VideoCapture<Recorder>,
    useFrontCamera: Boolean,
    onBound: (recordingSupported: Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    val detectBusy = AtomicBoolean(false)
    val cameraSelector = if (useFrontCamera) {
        CameraSelector.DEFAULT_FRONT_CAMERA
    } else {
        CameraSelector.DEFAULT_BACK_CAMERA
    }
    providerFuture.addListener(
        {
            val provider = runCatching { providerFuture.get() }.getOrElse { error ->
                Log.e("TrainingCamera", "Unable to obtain camera provider", error)
                onError("无法连接摄像头，请关闭其他使用摄像头的应用后重试")
                return@addListener
            }
            runCatching {
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    if (!detectBusy.compareAndSet(false, true)) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        detectBusy.set(false)
                        return@setAnalyzer
                    }
                    val rotation = imageProxy.imageInfo.rotationDegrees
                    val imageWidth =
                        if (rotation % 180 == 0) imageProxy.width else imageProxy.height
                    val imageHeight =
                        if (rotation % 180 == 0) imageProxy.height else imageProxy.width
                    runCatching {
                        InputImage.fromMediaImage(mediaImage, rotation)
                    }.onSuccess { input ->
                        poseDetector.process(input)
                            .addOnSuccessListener { pose ->
                                pointsState.value = poseToPreviewPoints(
                                    pose = pose,
                                    width = imageWidth,
                                    height = imageHeight,
                                    mirrorX = useFrontCamera,
                                )
                            }
                            .addOnFailureListener {
                                Log.w("TrainingCamera", "Pose detection failed", it)
                                pointsState.value = emptyMap()
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                                detectBusy.set(false)
                            }
                    }.onFailure {
                        imageProxy.close()
                        detectBusy.set(false)
                    }
                }
                provider.unbindAll()
                try {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        analysis,
                        videoCapture,
                    )
                    onBound(true)
                } catch (recordingError: Exception) {
                    Log.w(
                        "TrainingCamera",
                        "Preview, analysis and recording are not supported together; " +
                            "falling back to preview and analysis",
                        recordingError,
                    )
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        analysis,
                    )
                    onBound(false)
                }
            }.onFailure { error ->
                Log.e("TrainingCamera", "Unable to bind camera use cases", error)
                onError("摄像头启动失败，请关闭其他使用摄像头的应用后重试")
            }
        },
        ContextCompat.getMainExecutor(context),
    )
}

private fun poseToPreviewPoints(
    pose: Pose,
    width: Int,
    height: Int,
    mirrorX: Boolean,
): Map<Int, NormalizedPosePoint> {
    if (width <= 0 || height <= 0) return emptyMap()
    return pose.allPoseLandmarks.associate { landmark ->
        val normalizedX = (landmark.position.x / width).coerceIn(0f, 1f)
        landmark.landmarkType to NormalizedPosePoint(
            x = if (mirrorX) 1f - normalizedX else normalizedX,
            y = (landmark.position.y / height).coerceIn(0f, 1f),
            score = landmark.inFrameLikelihood,
        )
    }
}
