package com.example.aisports.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.aisports.NormalizedPosePoint
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.model.FruitCutResultStats
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.TrainingMode
import com.example.aisports.model.TrainingResult
import com.example.aisports.model.formatDuration
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlinx.coroutines.delay

private enum class FruitSessionStage {
    PREPARING,
    COUNTDOWN,
    RUNNING,
    FINALIZING,
    RESULT,
    RECORDING_ERROR,
}

private data class FruitPoseStatus(
    val ready: Boolean = false,
    val visible: Boolean = false,
)

@Composable
fun FruitCutTrainingScreen(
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
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        CameraPermissionScreen(
            onBack = onBack,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            modifier = modifier,
        )
        return
    }

    FruitCutCameraContent(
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
private fun FruitCutCameraContent(
    sport: SportDefinition,
    mode: TrainingMode,
    repository: MobileSportsRepository,
    onBack: () -> Unit,
    onSubmitted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sliceSoundPlayer = remember(context) { FruitSliceSoundPlayer(context.applicationContext) }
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
    val engine = remember { FruitCutGameEngine() }
    var gameSnapshot by remember { mutableStateOf(FruitCutGameSnapshot()) }
    var playedSliceEventCount by remember { mutableIntStateOf(0) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraBound by remember { mutableStateOf(false) }
    var recordingSupported by remember { mutableStateOf(true) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(FruitSessionStage.PREPARING) }
    var countdown by remember { mutableIntStateOf(3) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var restartToken by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var currentVideoFile by remember { mutableStateOf<File?>(null) }
    var result by remember { mutableStateOf<TrainingResult?>(null) }
    var recordingError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val poseStatus = remember(pointsState.value, previewSize) {
        calculateFruitPoseStatus(pointsState.value, previewSize)
    }
    val latestReady by rememberUpdatedState(poseStatus.ready)
    val latestSnapshot by rememberUpdatedState(gameSnapshot)

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            currentVideoFile?.delete()
            poseDetector.close()
            sliceSoundPlayer.release()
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

    fun createTrainingResult(
        videoFile: File?,
        stats: FruitCutStats,
    ): TrainingResult {
        val duration = when (mode) {
            is TrainingMode.Timed -> mode.durationSeconds
            TrainingMode.Free -> elapsedSeconds.coerceAtLeast(1)
        }
        return TrainingResult(
            sport = sport,
            score = stats.score,
            durationSeconds = duration,
            isFreeMode = mode is TrainingMode.Free,
            videoFile = videoFile,
            fruitCutStats = FruitCutResultStats(
                leftHandHits = stats.leftHandHits,
                rightHandHits = stats.rightHandHits,
                horizontalSwipes = stats.horizontalSwipes,
                verticalSwipes = stats.verticalSwipes,
                diagonalSwipes = stats.diagonalSwipes,
                maxCombo = stats.maxCombo,
            ),
        )
    }

    fun startRecordingAndSession() {
        if (!recordingSupported) {
            currentVideoFile = null
            elapsedSeconds = 0
            gameSnapshot = engine.reset()
            stage = FruitSessionStage.RUNNING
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
                            stage = FruitSessionStage.RECORDING_ERROR
                        } else if (stage == FruitSessionStage.FINALIZING) {
                            result = createTrainingResult(file, latestSnapshot.stats)
                            stage = FruitSessionStage.RESULT
                        }
                    }
                }
            elapsedSeconds = 0
            gameSnapshot = engine.reset()
            stage = FruitSessionStage.RUNNING
        }.onFailure { error ->
            file.delete()
            recordingError = error.message ?: "无法启动录像，请重新尝试"
            stage = FruitSessionStage.RECORDING_ERROR
        }
    }

    fun finishSession() {
        if (stage != FruitSessionStage.RUNNING) return
        val completedSnapshot = engine.finishPendingGestures()
        gameSnapshot = completedSnapshot
        if (!recordingSupported) {
            result = createTrainingResult(null, completedSnapshot.stats)
            stage = FruitSessionStage.RESULT
            return
        }
        stage = FruitSessionStage.FINALIZING
        val recording = activeRecording
        if (recording == null) {
            recordingError = "录像尚未开始，本次成绩无法提交"
            stage = FruitSessionStage.RECORDING_ERROR
        } else {
            recording.stop()
        }
    }

    LaunchedEffect(poseStatus.ready, cameraBound, restartToken) {
        if (!cameraBound) return@LaunchedEffect
        if (stage == FruitSessionStage.COUNTDOWN && !poseStatus.ready) {
            countdown = 3
            stage = FruitSessionStage.PREPARING
            return@LaunchedEffect
        }
        if (stage != FruitSessionStage.PREPARING || !poseStatus.ready) {
            return@LaunchedEffect
        }
        stage = FruitSessionStage.COUNTDOWN
        for (number in 3 downTo 1) {
            countdown = number
            delay(1000)
            if (!latestReady) {
                countdown = 3
                stage = FruitSessionStage.PREPARING
                return@LaunchedEffect
            }
        }
        startRecordingAndSession()
    }

    LaunchedEffect(pointsState.value, stage) {
        if (stage == FruitSessionStage.RUNNING) {
            gameSnapshot = engine.updatePose(
                points = pointsState.value,
                timestampMs = SystemClock.elapsedRealtime(),
            )
        }
    }

    LaunchedEffect(gameSnapshot.sliceSoundEventCount) {
        val currentCount = gameSnapshot.sliceSoundEventCount
        if (currentCount == 0) {
            playedSliceEventCount = 0
        } else if (currentCount > playedSliceEventCount) {
            sliceSoundPlayer.play(currentCount - playedSliceEventCount)
            playedSliceEventCount = currentCount
        }
    }

    LaunchedEffect(stage) {
        if (stage != FruitSessionStage.RUNNING) return@LaunchedEffect
        var previousFrameNanos = withFrameNanos { it }
        while (stage == FruitSessionStage.RUNNING) {
            withFrameNanos { frameNanos ->
                val deltaSeconds = (frameNanos - previousFrameNanos) / 1_000_000_000f
                previousFrameNanos = frameNanos
                gameSnapshot = engine.advance(
                    deltaSeconds = deltaSeconds,
                    timestampMs = SystemClock.elapsedRealtime(),
                )
            }
        }
    }

    LaunchedEffect(stage) {
        if (stage != FruitSessionStage.RUNNING) return@LaunchedEffect
        while (stage == FruitSessionStage.RUNNING) {
            delay(1000)
            if (stage != FruitSessionStage.RUNNING) break
            elapsedSeconds += 1
            if (mode is TrainingMode.Timed && elapsedSeconds >= mode.durationSeconds) {
                finishSession()
            }
        }
    }

    fun requestBack() {
        when (stage) {
            FruitSessionStage.PREPARING,
            FruitSessionStage.RECORDING_ERROR,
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
        if (stage == FruitSessionStage.RUNNING) {
            FruitGameCanvas(snapshot = gameSnapshot)
        }
        PoseSkeletonOverlay(points = pointsState.value)
        FruitGameOverlay(
            sportName = sport.name,
            timerValue = when (mode) {
                is TrainingMode.Timed ->
                    formatDuration((mode.durationSeconds - elapsedSeconds).coerceAtLeast(0))
                TrainingMode.Free -> formatDuration(elapsedSeconds)
            },
            snapshot = gameSnapshot,
            running = stage == FruitSessionStage.RUNNING,
            onBack = ::requestBack,
        )

        if (cameraError != null) {
            MessagePanel(
                title = "摄像头启动失败",
                message = cameraError.orEmpty(),
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (stage == FruitSessionStage.PREPARING ||
            stage == FruitSessionStage.COUNTDOWN
        ) {
            FruitPreparationOverlay(
                ready = poseStatus.ready,
                countdown = if (stage == FruitSessionStage.COUNTDOWN) countdown else null,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (cameraBound && !recordingSupported && stage != FruitSessionStage.RESULT) {
            Text(
                text = "兼容模式：不录像，成绩仅在本机显示",
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 68.dp)
                    .background(HomePageOrange.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (stage == FruitSessionStage.RUNNING && !poseStatus.visible) {
            Text(
                text = "请保持上半身和双手在画面内",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(HomePageBlue.copy(alpha = 0.84f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }

        if (stage == FruitSessionStage.FINALIZING) {
            MessagePanel(
                title = "正在生成运动视频",
                message = "请稍候，不要退出当前页面",
                loading = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (mode is TrainingMode.Free && stage == FruitSessionStage.RUNNING) {
            Button(
                onClick = ::finishSession,
                enabled = elapsedSeconds >= 1,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(18.dp)
                    .height(48.dp),
            ) {
                Text("结束")
            }
        }
    }

    val completedResult = result
    if (stage == FruitSessionStage.RESULT && completedResult != null) {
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
        )
    }

    if (stage == FruitSessionStage.RECORDING_ERROR) {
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
                        countdown = 3
                        gameSnapshot = engine.reset()
                        restartToken += 1
                        stage = FruitSessionStage.PREPARING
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
            title = { Text("放弃本次游戏？") },
            text = { Text("退出后本次得分、动作记录和录像不会上传。") },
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
                    Text("继续游戏")
                }
            },
        )
    }
}

@Composable
private fun FruitGameCanvas(
    snapshot: FruitCutGameSnapshot,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        snapshot.objects.forEach { item ->
            drawFlyingFruit(item)
        }
        snapshot.cutHalves.forEach { half ->
            drawCutFruitHalf(half)
        }
        snapshot.juiceParticles.forEach { particle ->
            drawCircle(
                color = juiceColor(particle.type).copy(alpha = particle.alpha),
                radius = particle.radius * size.minDimension,
                center = Offset(particle.x * size.width, particle.y * size.height),
            )
        }
        drawTrail(snapshot.leftTrail, Color(0xFF7CF7FF))
        drawTrail(snapshot.rightTrail, Color(0xFFFFD166))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlyingFruit(item: FlyingFruit) {
    val center = Offset(item.x * size.width, item.y * size.height)
    val radius = item.radius * size.minDimension * 1.2f
    if (item.type != FruitObjectType.BANANA) {
        drawCircle(
            color = if (item.type == FruitObjectType.BOMB) Color(0x66FF3B30) else Color.Black.copy(0.24f),
            radius = radius * 0.92f,
            center = center + Offset(0f, radius * 0.13f),
        )
    }
    rotate(item.rotationDegrees, pivot = center) {
        drawCanvasFruit(item.type, center, radius)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCutFruitHalf(half: CutFruitHalf) {
    val center = Offset(half.x * size.width, half.y * size.height)
    val radius = half.radius * size.minDimension * 1.2f
    val alpha = (1f - half.ageSeconds / 1.05f).coerceIn(0f, 1f)
    rotate(half.rotationDegrees + half.cutAngleDegrees, pivot = center) {
        if (half.side < 0) {
            clipRect(center.x - radius * 1.5f, center.y - radius * 1.5f, center.x, center.y + radius * 1.5f) {
                drawCanvasFruit(half.type, center, radius, alpha)
            }
        } else {
            clipRect(center.x, center.y - radius * 1.5f, center.x + radius * 1.5f, center.y + radius * 1.5f) {
                drawCanvasFruit(half.type, center, radius, alpha)
            }
        }
        val cutExtent = if (half.type == FruitObjectType.BANANA) 0.34f else 0.78f
        drawLine(
            color = fleshColor(half.type).copy(alpha = alpha),
            start = center - Offset(0f, radius * cutExtent),
            end = center + Offset(0f, radius * cutExtent),
            strokeWidth = radius * if (half.type == FruitObjectType.BANANA) 0.18f else 0.12f,
            cap = StrokeCap.Round,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCanvasFruit(
    type: FruitObjectType,
    center: Offset,
    radius: Float,
    alpha: Float = 1f,
) {
    when (type) {
        FruitObjectType.APPLE -> {
            drawCircle(Color(0xFF8E1820).copy(alpha = alpha), radius, center)
            drawCircle(Color(0xFFE53935).copy(alpha = alpha), radius * 0.88f, center + Offset(0f, radius * 0.08f))
            drawCircle(Color.White.copy(alpha = alpha * 0.48f), radius * 0.17f, center - Offset(radius * 0.34f, radius * 0.32f))
            drawLine(Color(0xFF5D3A1A).copy(alpha = alpha), center - Offset(0f, radius * 0.84f), center + Offset(radius * 0.10f, -radius * 1.25f), radius * 0.13f, cap = StrokeCap.Round)
            rotate(-25f, pivot = center) {
                drawOval(Color(0xFF5AB34F).copy(alpha = alpha), center + Offset(radius * 0.03f, -radius * 1.18f), Size(radius * 0.64f, radius * 0.30f))
            }
        }
        FruitObjectType.TANGERINE -> {
            drawCircle(Color(0xFFE56B08).copy(alpha = alpha), radius, center)
            drawCircle(Color(0xFFFFA726).copy(alpha = alpha), radius * 0.90f, center)
            drawCircle(Color.White.copy(alpha = alpha * 0.45f), radius * 0.16f, center - Offset(radius * 0.32f, radius * 0.34f))
            repeat(6) { index ->
                rotate(index * 60f, pivot = center) {
                    drawLine(Color(0xFFFFCC80).copy(alpha = alpha * 0.42f), center, center - Offset(0f, radius * 0.80f), radius * 0.035f)
                }
            }
            drawCircle(Color(0xFF4F9A3D).copy(alpha = alpha), radius * 0.13f, center - Offset(0f, radius * 0.88f))
        }
        FruitObjectType.WATERMELON -> {
            drawCircle(Color(0xFF174E2B).copy(alpha = alpha), radius, center)
            drawCircle(Color(0xFF4CAF50).copy(alpha = alpha), radius * 0.91f, center)
            drawArc(Color(0xFF1F7A3B).copy(alpha = alpha), 65f, 230f, false, center - Offset(radius * 0.72f, radius * 0.92f), Size(radius * 1.44f, radius * 1.84f), style = Stroke(radius * 0.10f))
            drawArc(Color(0xFF8BCF62).copy(alpha = alpha), 245f, 230f, false, center - Offset(radius * 0.48f, radius * 0.92f), Size(radius * 0.96f, radius * 1.84f), style = Stroke(radius * 0.08f))
            drawCircle(Color.White.copy(alpha = alpha * 0.34f), radius * 0.14f, center - Offset(radius * 0.34f, radius * 0.34f))
        }
        FruitObjectType.BANANA -> {
            val arcTopLeft = center - Offset(radius, radius * 0.68f)
            val arcSize = Size(radius * 2f, radius * 1.36f)
            drawArc(
                color = Color(0xFF8A5A00).copy(alpha = alpha),
                startAngle = 22f,
                sweepAngle = 136f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = radius * 0.58f, cap = StrokeCap.Round),
            )
            drawArc(
                color = Color(0xFFFFD42A).copy(alpha = alpha),
                startAngle = 22f,
                sweepAngle = 136f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = radius * 0.43f, cap = StrokeCap.Round),
            )
            drawArc(Color(0xFFFFF39A).copy(alpha = alpha * 0.80f), 30f, 112f, false, arcTopLeft, arcSize, style = Stroke(radius * 0.075f, cap = StrokeCap.Round))
        }
        FruitObjectType.BOMB -> {
            drawCircle(Color(0xFF101217).copy(alpha = alpha), radius, center)
            drawCircle(Color(0xFF343A44).copy(alpha = alpha), radius * 0.84f, center)
            drawCircle(Color.White.copy(alpha = alpha * 0.36f), radius * 0.17f, center - Offset(radius * 0.30f, radius * 0.34f))
            drawLine(Color(0xFF795548).copy(alpha = alpha), center - Offset(0f, radius * 0.90f), center + Offset(radius * 0.36f, -radius * 1.26f), radius * 0.12f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFFFC107).copy(alpha = alpha), radius * 0.18f, center + Offset(radius * 0.42f, -radius * 1.30f))
            drawCircle(Color(0xFFFF5722).copy(alpha = alpha), radius * 0.09f, center + Offset(radius * 0.42f, -radius * 1.30f))
        }
    }
}

private fun juiceColor(type: FruitObjectType): Color = when (type) {
    FruitObjectType.APPLE -> Color(0xFFFF5252)
    FruitObjectType.TANGERINE -> Color(0xFFFFA726)
    FruitObjectType.WATERMELON -> Color(0xFFFF4562)
    FruitObjectType.BANANA -> Color(0xFFFFE66D)
    FruitObjectType.BOMB -> Color(0xFFFFC107)
}

private fun fleshColor(type: FruitObjectType): Color = when (type) {
    FruitObjectType.APPLE -> Color(0xFFFFF3D0)
    FruitObjectType.TANGERINE -> Color(0xFFFFD180)
    FruitObjectType.WATERMELON -> Color(0xFFFF5470)
    FruitObjectType.BANANA -> Color(0xFFFFF1B8)
    FruitObjectType.BOMB -> Color(0xFF616771)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTrail(
    trail: List<FruitCutPoint>,
    color: Color,
) {
    if (trail.size < 2) return
    trail.zipWithNext().forEachIndexed { index, (start, end) ->
        val progress = (index + 1f) / (trail.size - 1f)
        drawLine(
            color = color.copy(alpha = 0.20f + progress * 0.80f),
            start = Offset(start.x * size.width, start.y * size.height),
            end = Offset(end.x * size.width, end.y * size.height),
            strokeWidth = 4.dp.toPx() + progress * 7.dp.toPx(),
        )
    }
}

@Composable
private fun FruitGameOverlay(
    sportName: String,
    timerValue: String,
    snapshot: FruitCutGameSnapshot,
    running: Boolean,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HomePageBlue.copy(alpha = 0.84f))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("‹ 返回", color = Color.White)
            }
            Text(
                text = sportName,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            HeaderValue(label = "时间", value = timerValue)
            HeaderValue(
                label = "得分",
                value = snapshot.stats.score.toString(),
                modifier = Modifier.padding(start = 18.dp),
            )
        }

        if (running && snapshot.feedback != null) {
            Text(
                text = snapshot.feedback,
                color = if (snapshot.feedback.startsWith("炸弹")) {
                    Color(0xFFFF6B5E)
                } else {
                    Color(0xFFFFE082)
                },
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (running) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(HomePageBlue.copy(alpha = 0.84f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    GameStat("左手", snapshot.stats.leftHandHits, Modifier.weight(1f))
                    GameStat("右手", snapshot.stats.rightHandHits, Modifier.weight(1f))
                    GameStat("最高连击", snapshot.stats.maxCombo, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    GameStat("横向", snapshot.stats.horizontalSwipes, Modifier.weight(1f))
                    GameStat("竖向", snapshot.stats.verticalSwipes, Modifier.weight(1f))
                    GameStat("斜向", snapshot.stats.diagonalSwipes, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeaderValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GameStat(label: String, value: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
        Text(
            value.toString(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun FruitPreparationOverlay(
    ready: Boolean,
    countdown: Int?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Color.White.copy(alpha = 0.90f), RoundedCornerShape(24.dp)).border(1.dp, Color.White.copy(alpha = 0.70f), RoundedCornerShape(24.dp))
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (countdown != null) {
            Text(
                text = countdown.toString(),
                color = HomePageOrange,
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("双手准备，游戏即将开始", color = HomePageInk, fontSize = 20.sp)
        } else {
            Text(
                text = if (ready) "准备完成" else "请将上半身和双手移入画面",
                color = HomePageInk,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "站稳后自动进行 3 秒倒计时",
                color = HomePageMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun calculateFruitPoseStatus(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): FruitPoseStatus {
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return FruitPoseStatus()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return FruitPoseStatus()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return FruitPoseStatus()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return FruitPoseStatus()
    val leftWrist = points[PoseLandmark.LEFT_WRIST] ?: return FruitPoseStatus()
    val rightWrist = points[PoseLandmark.RIGHT_WRIST] ?: return FruitPoseStatus()
    val required = listOf(
        leftShoulder,
        rightShoulder,
        leftHip,
        rightHip,
        leftWrist,
        rightWrist,
    )
    val visible = required.all { it.score > 0.25f }
    if (!visible) return FruitPoseStatus()

    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x)
    val torsoHeight = (
        (leftHip.y + rightHip.y) / 2f -
            (leftShoulder.y + rightShoulder.y) / 2f
        )
    val ready = previewSize.width > 0 &&
        previewSize.height > 0 &&
        centerX in 0.28f..0.72f &&
        shoulderWidth in 0.12f..0.48f &&
        torsoHeight in 0.10f..0.46f &&
        leftShoulder.y > 0.08f &&
        rightShoulder.y > 0.08f &&
        leftHip.y < 0.90f &&
        rightHip.y < 0.90f
    return FruitPoseStatus(ready = ready, visible = true)
}
