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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.aisports.model.BoxingResultStats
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

private enum class BoxingSessionStage {
    PREPARING,
    COUNTDOWN,
    RUNNING,
    FINALIZING,
    RESULT,
    RECORDING_ERROR,
}

private data class BoxingPoseReadiness(
    val ready: Boolean = false,
    val visible: Boolean = false,
)

@Composable
fun BoxingTrainingScreen(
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

    BoxingCameraContent(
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
private fun BoxingCameraContent(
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
    val engine = remember { BoxingGameEngine() }
    var gameSnapshot by remember { mutableStateOf(BoxingGameSnapshot()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraBound by remember { mutableStateOf(false) }
    var recordingSupported by remember { mutableStateOf(true) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(BoxingSessionStage.PREPARING) }
    var countdown by remember { mutableIntStateOf(3) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var sessionStartedAtMs by remember { mutableLongStateOf(0L) }
    var restartToken by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var currentVideoFile by remember { mutableStateOf<File?>(null) }
    var result by remember { mutableStateOf<TrainingResult?>(null) }
    var recordingError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val poseReadiness = remember(pointsState.value, previewSize) {
        calculateBoxingPoseReadiness(pointsState.value, previewSize)
    }
    val latestReady by rememberUpdatedState(poseReadiness.ready)
    val latestSnapshot by rememberUpdatedState(gameSnapshot)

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

    fun createTrainingResult(
        videoFile: File?,
        stats: BoxingStats,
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
            boxingStats = BoxingResultStats(
                hits = stats.hits,
                misses = stats.misses,
                leftPunches = stats.leftPunches,
                rightPunches = stats.rightPunches,
                guards = stats.guards,
                ducks = stats.ducks,
                maxCombo = stats.maxCombo,
            ),
        )
    }

    fun beginSession() {
        elapsedSeconds = 0
        gameSnapshot = engine.reset()
        sessionStartedAtMs = SystemClock.elapsedRealtime()
        stage = BoxingSessionStage.RUNNING
    }

    fun startRecordingAndSession() {
        if (!recordingSupported) {
            currentVideoFile = null
            beginSession()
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
                            stage = BoxingSessionStage.RECORDING_ERROR
                        } else if (stage == BoxingSessionStage.FINALIZING) {
                            result = createTrainingResult(file, latestSnapshot.stats)
                            stage = BoxingSessionStage.RESULT
                        }
                    }
                }
            beginSession()
        }.onFailure { error ->
            file.delete()
            recordingError = error.message ?: "无法启动录像，请重新尝试"
            stage = BoxingSessionStage.RECORDING_ERROR
        }
    }

    fun finishSession() {
        if (stage != BoxingSessionStage.RUNNING) return
        val sessionElapsedMs = (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
        gameSnapshot = engine.advance(sessionElapsedMs)
        if (!recordingSupported) {
            result = createTrainingResult(null, gameSnapshot.stats)
            stage = BoxingSessionStage.RESULT
            return
        }
        stage = BoxingSessionStage.FINALIZING
        val recording = activeRecording
        if (recording == null) {
            recordingError = "录像尚未开始，本次成绩无法提交"
            stage = BoxingSessionStage.RECORDING_ERROR
        } else {
            recording.stop()
        }
    }

    LaunchedEffect(poseReadiness.ready, cameraBound, restartToken) {
        if (!cameraBound) return@LaunchedEffect
        if (stage == BoxingSessionStage.COUNTDOWN && !poseReadiness.ready) {
            countdown = 3
            stage = BoxingSessionStage.PREPARING
            return@LaunchedEffect
        }
        if (stage != BoxingSessionStage.PREPARING || !poseReadiness.ready) {
            return@LaunchedEffect
        }
        stage = BoxingSessionStage.COUNTDOWN
        for (number in 3 downTo 1) {
            countdown = number
            delay(1000)
            if (!latestReady) {
                countdown = 3
                stage = BoxingSessionStage.PREPARING
                return@LaunchedEffect
            }
        }
        startRecordingAndSession()
    }

    LaunchedEffect(pointsState.value, stage, sessionStartedAtMs) {
        if (stage == BoxingSessionStage.RUNNING) {
            val sessionElapsedMs =
                (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
            gameSnapshot = engine.updatePose(pointsState.value, sessionElapsedMs)
        }
    }

    LaunchedEffect(stage, sessionStartedAtMs) {
        if (stage != BoxingSessionStage.RUNNING) return@LaunchedEffect
        while (stage == BoxingSessionStage.RUNNING) {
            withFrameNanos {
                val sessionElapsedMs =
                    (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
                gameSnapshot = engine.advance(sessionElapsedMs)
            }
        }
    }

    LaunchedEffect(stage) {
        if (stage != BoxingSessionStage.RUNNING) return@LaunchedEffect
        while (stage == BoxingSessionStage.RUNNING) {
            delay(1000)
            if (stage != BoxingSessionStage.RUNNING) break
            elapsedSeconds += 1
            if (mode is TrainingMode.Timed && elapsedSeconds >= mode.durationSeconds) {
                finishSession()
            }
        }
    }

    fun requestBack() {
        when (stage) {
            BoxingSessionStage.PREPARING,
            BoxingSessionStage.RECORDING_ERROR,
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
        BoxingGameCanvas(
            snapshot = gameSnapshot,
            points = pointsState.value,
            running = stage == BoxingSessionStage.RUNNING,
        )
        BoxingGameHeader(
            sportName = sport.name,
            timerValue = when (mode) {
                is TrainingMode.Timed ->
                    formatDuration((mode.durationSeconds - elapsedSeconds).coerceAtLeast(0))
                TrainingMode.Free -> formatDuration(elapsedSeconds)
            },
            snapshot = gameSnapshot,
            onBack = ::requestBack,
        )

        if (cameraError != null) {
            MessagePanel(
                title = "摄像头启动失败",
                message = cameraError.orEmpty(),
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (stage == BoxingSessionStage.PREPARING ||
            stage == BoxingSessionStage.COUNTDOWN
        ) {
            BoxingPreparationOverlay(
                ready = poseReadiness.ready,
                countdown = if (stage == BoxingSessionStage.COUNTDOWN) countdown else null,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (cameraBound && !recordingSupported && stage != BoxingSessionStage.RESULT) {
            Text(
                text = "兼容模式：不录像，成绩仅在本机显示",
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 96.dp)
                    .background(HomePageOrange.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (stage == BoxingSessionStage.RUNNING && !gameSnapshot.poseStatus.visible) {
            Text(
                text = "请保持全身在画面内",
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

        gameSnapshot.feedback?.takeIf { stage == BoxingSessionStage.RUNNING }?.let { feedback ->
            Text(
                text = feedback,
                color = if (feedback == "漏掉") Color(0xFFFF6B6B) else Color(0xFFFFE66D),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 80.dp),
            )
        }

        if (stage == BoxingSessionStage.FINALIZING) {
            MessagePanel(
                title = "正在生成运动视频",
                message = "请稍候，不要退出当前页面",
                loading = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (mode is TrainingMode.Free && stage == BoxingSessionStage.RUNNING) {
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
    if (stage == BoxingSessionStage.RESULT && completedResult != null) {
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

    if (stage == BoxingSessionStage.RECORDING_ERROR) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("本次运动无法开始") },
            text = { Text(recordingError ?: "设备准备失败，请重新尝试") },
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
                        stage = BoxingSessionStage.PREPARING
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
            text = { Text("退出后本次得分、命中记录和录像不会上传。") },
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
private fun BoxingGameCanvas(
    snapshot: BoxingGameSnapshot,
    points: Map<Int, NormalizedPosePoint>,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color.Black.copy(alpha = 0.24f))

        if (running) {
            snapshot.targets.forEachIndexed { index, target ->
                drawBoxingTarget(
                    target = target,
                    isOldest = index == 0,
                )
            }
            snapshot.impact?.let(::drawBoxingImpact)
            drawTrackedGlove(points[PoseLandmark.LEFT_WRIST], Color(0xFF16D7F4))
            drawTrackedGlove(points[PoseLandmark.RIGHT_WRIST], Color(0xFFFF5F6D))
        }
    }
}

private fun DrawScope.drawBoxingTarget(
    target: BoxingTarget,
    isOldest: Boolean,
) {
    val center = Offset(target.x * size.width, target.y * size.height)
    val scale = 0.55f + target.progress * 0.75f
    val alpha = if (isOldest) 1f else 0.48f
    when (target.type) {
        BoxingTargetType.LEFT_PUNCH -> drawPunchTarget(
            center = center,
            radius = size.minDimension * 0.105f * scale,
            color = Color(0xFF16D7F4),
            letter = 'L',
            alpha = alpha,
            emphasized = isOldest,
        )
        BoxingTargetType.RIGHT_PUNCH -> drawPunchTarget(
            center = center,
            radius = size.minDimension * 0.105f * scale,
            color = Color(0xFFFF5F6D),
            letter = 'R',
            alpha = alpha,
            emphasized = isOldest,
        )
        BoxingTargetType.GUARD -> drawGuardTarget(center, scale, alpha, isOldest)
        BoxingTargetType.DUCK -> drawDuckTarget(center, scale, alpha, isOldest)
    }
}

private fun DrawScope.drawPunchTarget(
    center: Offset,
    radius: Float,
    color: Color,
    letter: Char,
    alpha: Float,
    emphasized: Boolean,
) {
    drawCircle(color.copy(alpha = 0.12f * alpha), radius = radius * 1.38f, center = center)
    drawCircle(color.copy(alpha = 0.24f * alpha), radius = radius * 1.18f, center = center)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f * alpha), color.copy(alpha = 0.95f * alpha)),
            center = center - Offset(radius * 0.25f, radius * 0.30f),
            radius = radius * 1.45f,
        ),
        radius = radius,
        center = center,
    )
    drawCircle(
        color = Color.White.copy(alpha = if (emphasized) 0.96f else 0.42f),
        radius = radius,
        center = center,
        style = Stroke(width = if (emphasized) 4.dp.toPx() else 2.dp.toPx()),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.38f * alpha),
        radius = radius * 0.72f,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    drawTargetLetter(center, radius, letter, Color.White.copy(alpha = alpha))
}

private fun DrawScope.drawTargetLetter(
    center: Offset,
    radius: Float,
    letter: Char,
    color: Color,
) {
    val stroke = radius * 0.12f
    val left = center.x - radius * 0.22f
    val top = center.y - radius * 0.42f
    val bottom = center.y + radius * 0.42f
    drawLine(color, Offset(left, top), Offset(left, bottom), stroke, StrokeCap.Round)
    if (letter == 'L') {
        drawLine(color, Offset(left, bottom), Offset(center.x + radius * 0.30f, bottom), stroke, StrokeCap.Round)
    } else {
        val loop = Path().apply {
            moveTo(left, top)
            cubicTo(center.x + radius * 0.40f, top, center.x + radius * 0.40f, center.y, left, center.y)
        }
        drawPath(loop, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawLine(color, Offset(left, center.y), Offset(center.x + radius * 0.38f, bottom), stroke, StrokeCap.Round)
    }
}

private fun DrawScope.drawGuardTarget(
    center: Offset,
    scale: Float,
    alpha: Float,
    emphasized: Boolean,
) {
    val width = size.minDimension * 0.23f * scale
    val height = width * 1.05f
    val shield = Path().apply {
        moveTo(center.x, center.y - height * 0.52f)
        lineTo(center.x + width * 0.52f, center.y - height * 0.30f)
        lineTo(center.x + width * 0.43f, center.y + height * 0.22f)
        quadraticTo(center.x, center.y + height * 0.61f, center.x, center.y + height * 0.61f)
        quadraticTo(center.x, center.y + height * 0.61f, center.x - width * 0.43f, center.y + height * 0.22f)
        lineTo(center.x - width * 0.52f, center.y - height * 0.30f)
        close()
    }
    drawPath(shield, Color(0xFF5CE1A3).copy(alpha = 0.24f * alpha))
    drawPath(
        shield,
        Color.White.copy(alpha = if (emphasized) 0.96f else 0.45f),
        style = Stroke(width = if (emphasized) 4.dp.toPx() else 2.dp.toPx()),
    )
    val gloveRadius = width * 0.17f
    listOf(-1f, 1f).forEach { direction ->
        val gloveCenter = center + Offset(direction * width * 0.20f, -height * 0.03f)
        drawCircle(Color(0xFF5CE1A3).copy(alpha = alpha), gloveRadius, gloveCenter)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.88f * alpha),
            topLeft = gloveCenter + Offset(-gloveRadius * 0.62f, gloveRadius * 0.55f),
            size = Size(gloveRadius * 1.24f, gloveRadius * 0.58f),
            cornerRadius = CornerRadius(gloveRadius * 0.18f),
        )
    }
    drawLine(
        color = Color.White.copy(alpha = 0.88f * alpha),
        start = center + Offset(0f, height * 0.30f),
        end = center + Offset(0f, height * 0.08f),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawDuckTarget(
    center: Offset,
    scale: Float,
    alpha: Float,
    emphasized: Boolean,
) {
    val width = size.width * 0.84f
    val height = size.minDimension * 0.095f * scale
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFFFF3D38).copy(alpha = 0.92f * alpha), Color(0xFFFFB02E).copy(alpha = 0.92f * alpha)),
            start = Offset(left, center.y),
            end = Offset(left + width, center.y),
        ),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.18f),
    )
    drawRoundRect(
        color = Color.White.copy(alpha = if (emphasized) 0.96f else 0.40f),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(height * 0.18f),
        style = Stroke(width = if (emphasized) 4.dp.toPx() else 2.dp.toPx()),
    )
    repeat(5) { index ->
        val x = left + width * (0.18f + index * 0.16f)
        val chevron = Path().apply {
            moveTo(x - height * 0.20f, center.y - height * 0.13f)
            lineTo(x, center.y + height * 0.16f)
            lineTo(x + height * 0.20f, center.y - height * 0.13f)
        }
        drawPath(
            chevron,
            Color.White.copy(alpha = 0.88f * alpha),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawTrackedGlove(point: NormalizedPosePoint?, color: Color) {
    if (point == null || point.score <= 0.25f) return
    val center = Offset(point.x * size.width, point.y * size.height)
    val radius = size.minDimension * 0.027f
    drawCircle(color.copy(alpha = 0.20f), radius * 2f, center)
    drawCircle(color.copy(alpha = 0.94f), radius, center)
    drawCircle(Color.White.copy(alpha = 0.92f), radius, center, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.drawBoxingImpact(impact: BoxingImpact) {
    val center = Offset(impact.x * size.width, impact.y * size.height)
    val radius = size.minDimension * (0.08f + (1f - impact.alpha) * 0.12f)
    val color = when (impact.type) {
        BoxingTargetType.LEFT_PUNCH -> Color(0xFF16D7F4)
        BoxingTargetType.RIGHT_PUNCH -> Color(0xFFFF5F6D)
        BoxingTargetType.GUARD -> Color(0xFF5CE1A3)
        BoxingTargetType.DUCK -> Color(0xFFFFB02E)
    }
    drawCircle(color.copy(alpha = impact.alpha * 0.58f), radius, center, style = Stroke(5.dp.toPx()))
    repeat(12) { index ->
        val angle = Math.PI * 2.0 * index / 12.0
        val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
        drawLine(
            color = color.copy(alpha = impact.alpha),
            start = center + direction * radius * 1.10f,
            end = center + direction * radius * 1.48f,
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun BoxingGameHeader(
    sportName: String,
    timerValue: String,
    snapshot: BoxingGameSnapshot,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomePageBlue.copy(alpha = 0.84f))
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("‹ 返回", color = Color.White)
            }
            Text(
                text = sportName,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            BoxingHeaderValue("时间", timerValue)
            BoxingHeaderValue(
                label = "总分",
                value = snapshot.stats.score.toString(),
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BoxingInlineStat("命中", snapshot.stats.hits)
            BoxingInlineStat("漏掉", snapshot.stats.misses)
            BoxingInlineStat("连击", snapshot.currentCombo)
            BoxingInlineStat("最高", snapshot.stats.maxCombo)
        }
    }
}

@Composable
private fun BoxingHeaderValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        Text(label, color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BoxingInlineStat(label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(alpha = 0.66f), fontSize = 11.sp)
        Text(
            value.toString(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
private fun BoxingPreparationOverlay(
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
            Text("举拳站稳，准备迎击", color = HomePageInk, fontSize = 20.sp)
        } else {
            Text(
                text = if (ready) "准备完成" else "请将全身移入画面",
                color = HomePageInk,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "双手放在胸前，站稳后自动开始",
                color = HomePageMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun calculateBoxingPoseReadiness(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): BoxingPoseReadiness {
    val nose = points[PoseLandmark.NOSE] ?: return BoxingPoseReadiness()
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return BoxingPoseReadiness()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return BoxingPoseReadiness()
    val leftElbow = points[PoseLandmark.LEFT_ELBOW] ?: return BoxingPoseReadiness()
    val rightElbow = points[PoseLandmark.RIGHT_ELBOW] ?: return BoxingPoseReadiness()
    val leftWrist = points[PoseLandmark.LEFT_WRIST] ?: return BoxingPoseReadiness()
    val rightWrist = points[PoseLandmark.RIGHT_WRIST] ?: return BoxingPoseReadiness()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return BoxingPoseReadiness()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return BoxingPoseReadiness()
    val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return BoxingPoseReadiness()
    val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return BoxingPoseReadiness()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return BoxingPoseReadiness()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return BoxingPoseReadiness()
    val required = listOf(
        nose,
        leftShoulder,
        rightShoulder,
        leftElbow,
        rightElbow,
        leftWrist,
        rightWrist,
        leftHip,
        rightHip,
        leftKnee,
        rightKnee,
        leftAnkle,
        rightAnkle,
    )
    val visible = required.all { it.score > 0.25f }
    if (!visible) return BoxingPoseReadiness()

    val centerX = required.map { it.x }.average().toFloat()
    val shoulderY = (leftShoulder.y + rightShoulder.y) / 2f
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - nose.y
    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x)
    val ready = previewSize.width > 0 &&
        previewSize.height > 0 &&
        centerX in 0.20f..0.80f &&
        shoulderWidth in 0.10f..0.50f &&
        bodyHeight in 0.40f..0.92f &&
        nose.y > 0.03f &&
        bottomY < 0.98f
    return BoxingPoseReadiness(ready = ready, visible = true)
}
