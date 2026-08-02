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
import com.example.aisports.model.SpaceDodgeResultStats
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

private enum class SpaceDodgeSessionStage {
    PREPARING,
    COUNTDOWN,
    RUNNING,
    FINALIZING,
    RESULT,
    RECORDING_ERROR,
}

private data class SpaceDodgePoseReadiness(
    val ready: Boolean = false,
    val visible: Boolean = false,
)

@Composable
fun SpaceDodgeTrainingScreen(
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

    SpaceDodgeCameraContent(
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
private fun SpaceDodgeCameraContent(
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
    val engine = remember { SpaceDodgeGameEngine() }
    var gameSnapshot by remember { mutableStateOf(SpaceDodgeGameSnapshot()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraBound by remember { mutableStateOf(false) }
    var recordingSupported by remember { mutableStateOf(true) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(SpaceDodgeSessionStage.PREPARING) }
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
        calculateSpaceDodgePoseReadiness(pointsState.value, previewSize)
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
        stats: SpaceDodgeStats,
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
            spaceDodgeStats = SpaceDodgeResultStats(
                hits = stats.hits,
                misses = stats.misses,
                leftDodges = stats.leftDodges,
                rightDodges = stats.rightDodges,
                ducks = stats.ducks,
                jumps = stats.jumps,
                maxCombo = stats.maxCombo,
            ),
        )
    }

    fun beginSession() {
        elapsedSeconds = 0
        gameSnapshot = engine.reset()
        sessionStartedAtMs = SystemClock.elapsedRealtime()
        stage = SpaceDodgeSessionStage.RUNNING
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
                            stage = SpaceDodgeSessionStage.RECORDING_ERROR
                        } else if (stage == SpaceDodgeSessionStage.FINALIZING) {
                            result = createTrainingResult(file, latestSnapshot.stats)
                            stage = SpaceDodgeSessionStage.RESULT
                        }
                    }
                }
            beginSession()
        }.onFailure { error ->
            file.delete()
            recordingError = error.message ?: "无法启动录像，请重新尝试"
            stage = SpaceDodgeSessionStage.RECORDING_ERROR
        }
    }

    fun finishSession() {
        if (stage != SpaceDodgeSessionStage.RUNNING) return
        val sessionElapsedMs = (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
        gameSnapshot = engine.advance(sessionElapsedMs)
        if (!recordingSupported) {
            result = createTrainingResult(null, gameSnapshot.stats)
            stage = SpaceDodgeSessionStage.RESULT
            return
        }
        stage = SpaceDodgeSessionStage.FINALIZING
        val recording = activeRecording
        if (recording == null) {
            recordingError = "录像尚未开始，本次成绩无法提交"
            stage = SpaceDodgeSessionStage.RECORDING_ERROR
        } else {
            recording.stop()
        }
    }

    LaunchedEffect(poseReadiness.ready, cameraBound, restartToken) {
        if (!cameraBound) return@LaunchedEffect
        if (stage == SpaceDodgeSessionStage.COUNTDOWN && !poseReadiness.ready) {
            countdown = 3
            stage = SpaceDodgeSessionStage.PREPARING
            return@LaunchedEffect
        }
        if (stage != SpaceDodgeSessionStage.PREPARING || !poseReadiness.ready) {
            return@LaunchedEffect
        }
        stage = SpaceDodgeSessionStage.COUNTDOWN
        for (number in 3 downTo 1) {
            countdown = number
            delay(1000)
            if (!latestReady) {
                countdown = 3
                stage = SpaceDodgeSessionStage.PREPARING
                return@LaunchedEffect
            }
        }
        startRecordingAndSession()
    }

    LaunchedEffect(pointsState.value, stage, sessionStartedAtMs) {
        if (stage == SpaceDodgeSessionStage.RUNNING) {
            val sessionElapsedMs =
                (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
            gameSnapshot = engine.updatePose(pointsState.value, sessionElapsedMs)
        }
    }

    LaunchedEffect(stage, sessionStartedAtMs) {
        if (stage != SpaceDodgeSessionStage.RUNNING) return@LaunchedEffect
        while (stage == SpaceDodgeSessionStage.RUNNING) {
            withFrameNanos {
                val sessionElapsedMs =
                    (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
                gameSnapshot = engine.advance(sessionElapsedMs)
            }
        }
    }

    LaunchedEffect(stage) {
        if (stage != SpaceDodgeSessionStage.RUNNING) return@LaunchedEffect
        while (stage == SpaceDodgeSessionStage.RUNNING) {
            delay(1000)
            if (stage != SpaceDodgeSessionStage.RUNNING) break
            elapsedSeconds += 1
            if (mode is TrainingMode.Timed && elapsedSeconds >= mode.durationSeconds) {
                finishSession()
            }
        }
    }

    fun requestBack() {
        when (stage) {
            SpaceDodgeSessionStage.PREPARING,
            SpaceDodgeSessionStage.RECORDING_ERROR,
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
        SpaceDodgeGameCanvas(
            snapshot = gameSnapshot,
            points = pointsState.value,
            running = stage == SpaceDodgeSessionStage.RUNNING,
        )
        SpaceDodgeGameHeader(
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
        } else if (stage == SpaceDodgeSessionStage.PREPARING ||
            stage == SpaceDodgeSessionStage.COUNTDOWN
        ) {
            SpaceDodgePreparationOverlay(
                ready = poseReadiness.ready,
                countdown = if (stage == SpaceDodgeSessionStage.COUNTDOWN) countdown else null,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (cameraBound && !recordingSupported && stage != SpaceDodgeSessionStage.RESULT) {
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

        if (stage == SpaceDodgeSessionStage.RUNNING && !gameSnapshot.poseStatus.visible) {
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

        gameSnapshot.feedback?.takeIf { stage == SpaceDodgeSessionStage.RUNNING }?.let { feedback ->
            Text(
                text = feedback,
                color = if (feedback == "发生碰撞") Color(0xFFFF6B6B) else Color(0xFF7CFFB2),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 80.dp),
            )
        }

        if (stage == SpaceDodgeSessionStage.FINALIZING) {
            MessagePanel(
                title = "正在生成运动视频",
                message = "请稍候，不要退出当前页面",
                loading = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (mode is TrainingMode.Free && stage == SpaceDodgeSessionStage.RUNNING) {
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
    if (stage == SpaceDodgeSessionStage.RESULT && completedResult != null) {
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

    if (stage == SpaceDodgeSessionStage.RECORDING_ERROR) {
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
                        stage = SpaceDodgeSessionStage.PREPARING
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
private fun SpaceDodgeGameCanvas(
    snapshot: SpaceDodgeGameSnapshot,
    points: Map<Int, NormalizedPosePoint>,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color(0xFF030714).copy(alpha = 0.54f))
        drawSpaceField(snapshot.elapsedMs)

        if (running) {
            snapshot.targets.forEachIndexed { index, target ->
                drawSpaceDodgeTarget(
                    target = target,
                    isOldest = index == 0,
                    recognized = target.id in snapshot.recognizedTargetIds,
                )
            }
            snapshot.impact?.let(::drawSpaceDodgeImpact)
            drawPlayerTracker(points)
        }
    }
}

private fun DrawScope.drawSpaceField(elapsedMs: Long) {
    val drift = (elapsedMs % 4_000L) / 4_000f
    repeat(46) { index ->
        val x = ((index * 73) % 101) / 100f
        val baseY = ((index * 47) % 97) / 96f
        val y = (baseY + drift * (0.025f + index % 3 * 0.009f)) % 1f
        val radius = (0.7f + index % 3 * 0.55f).dp.toPx()
        drawCircle(
            color = if (index % 7 == 0) Color(0xFF8AD7FF).copy(alpha = 0.70f) else Color.White.copy(alpha = 0.52f),
            radius = radius,
            center = Offset(x * size.width, y * size.height),
        )
    }

    val planetCenter = Offset(size.width * 0.84f, size.height * 0.20f)
    val planetRadius = size.minDimension * 0.075f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD166).copy(alpha = 0.75f), Color(0xFFE75D74).copy(alpha = 0.50f)),
            center = planetCenter - Offset(planetRadius * 0.30f, planetRadius * 0.35f),
            radius = planetRadius * 1.3f,
        ),
        radius = planetRadius,
        center = planetCenter,
    )
    drawOval(
        color = Color(0xFFB8D9FF).copy(alpha = 0.30f),
        topLeft = planetCenter - Offset(planetRadius * 1.45f, planetRadius * 0.27f),
        size = Size(planetRadius * 2.9f, planetRadius * 0.54f),
        style = Stroke(width = 2.dp.toPx()),
    )

    val vanishing = Offset(size.width * 0.5f, size.height * 0.36f)
    listOf(0.04f, 0.24f, 0.76f, 0.96f).forEach { bottomX ->
        drawLine(
            color = Color(0xFF5B8DFF).copy(alpha = 0.16f),
            start = vanishing,
            end = Offset(size.width * bottomX, size.height),
            strokeWidth = 1.dp.toPx(),
        )
    }
    repeat(5) { index ->
        val p = (index + 1) / 6f
        val y = vanishing.y + (size.height - vanishing.y) * p * p
        drawLine(
            color = Color(0xFF5B8DFF).copy(alpha = 0.12f),
            start = Offset(size.width * (0.5f - 0.46f * p), y),
            end = Offset(size.width * (0.5f + 0.46f * p), y),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

private fun DrawScope.drawSpaceDodgeTarget(
    target: SpaceDodgeTarget,
    isOldest: Boolean,
    recognized: Boolean,
) {
    val alpha = if (isOldest) 1f else 0.48f
    when (target.type) {
        SpaceDodgeTargetType.LEFT_ASTEROID -> drawAsteroid(target, fromLeft = true, alpha, recognized)
        SpaceDodgeTargetType.RIGHT_ASTEROID -> drawAsteroid(target, fromLeft = false, alpha, recognized)
        SpaceDodgeTargetType.CEILING_LASER -> drawSpaceLaser(target, fromCeiling = true, alpha, recognized)
        SpaceDodgeTargetType.FLOOR_LASER -> drawSpaceLaser(target, fromCeiling = false, alpha, recognized)
    }
}

private fun DrawScope.drawAsteroid(
    target: SpaceDodgeTarget,
    fromLeft: Boolean,
    alpha: Float,
    recognized: Boolean,
) {
    val progress = target.progress
    val startX = if (fromLeft) -0.12f else 1.12f
    val centerX = startX + (target.x - startX) * progress
    val center = Offset(centerX * size.width, target.y * size.height)
    val radius = size.minDimension * (0.035f + progress * 0.12f)
    val trailDirection = if (fromLeft) -1f else 1f
    repeat(4) { index ->
        drawLine(
            color = Color(0xFFFF8A3D).copy(alpha = alpha * (0.48f - index * 0.09f)),
            start = center + Offset(trailDirection * radius * (1.0f + index * 0.28f), radius * (index - 1.5f) * 0.22f),
            end = center + Offset(trailDirection * radius * (2.2f + index * 0.40f), radius * (index - 1.5f) * 0.32f),
            strokeWidth = radius * (0.22f - index * 0.025f),
            cap = StrokeCap.Round,
        )
    }
    drawCircle(Color(0xFFFF6A2A).copy(alpha = 0.16f * alpha), radius * 1.38f, center)
    val asteroid = Path().apply {
        moveTo(center.x - radius * 0.90f, center.y - radius * 0.24f)
        lineTo(center.x - radius * 0.54f, center.y - radius * 0.86f)
        lineTo(center.x + radius * 0.03f, center.y - radius)
        lineTo(center.x + radius * 0.72f, center.y - radius * 0.62f)
        lineTo(center.x + radius, center.y + radius * 0.02f)
        lineTo(center.x + radius * 0.56f, center.y + radius * 0.79f)
        lineTo(center.x - radius * 0.16f, center.y + radius)
        lineTo(center.x - radius * 0.82f, center.y + radius * 0.52f)
        close()
    }
    drawPath(asteroid, Color(0xFF7A6F78).copy(alpha = alpha))
    drawPath(
        asteroid,
        (if (recognized) Color(0xFF62F7A5) else Color(0xFFFFC56D)).copy(alpha = 0.90f * alpha),
        style = Stroke(width = if (recognized) 5.dp.toPx() else 2.5.dp.toPx()),
    )
    if (recognized) {
        drawCircle(
            color = Color(0xFF62F7A5).copy(alpha = 0.40f * alpha),
            radius = radius * 1.28f,
            center = center,
            style = Stroke(width = 4.dp.toPx()),
        )
    }
    drawCircle(
        color = Color(0xFF403945).copy(alpha = 0.72f * alpha),
        radius = radius * 0.22f,
        center = center + Offset(-radius * 0.30f, -radius * 0.18f),
    )
    drawCircle(
        color = Color(0xFF4C424F).copy(alpha = 0.68f * alpha),
        radius = radius * 0.14f,
        center = center + Offset(radius * 0.37f, radius * 0.32f),
    )
}

private fun DrawScope.drawSpaceLaser(
    target: SpaceDodgeTarget,
    fromCeiling: Boolean,
    alpha: Float,
    recognized: Boolean,
) {
    val progress = target.progress
    val startY = if (fromCeiling) 0.08f else 0.98f
    val centerY = startY + (target.y - startY) * progress
    val center = Offset(size.width * 0.5f, centerY * size.height)
    val width = size.width * (0.40f + progress * 0.52f)
    val height = size.minDimension * (0.018f + progress * 0.030f)
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    val color = when {
        recognized -> Color(0xFF62F7A5)
        fromCeiling -> Color(0xFFFF4FA3)
        else -> Color(0xFF3FE1FF)
    }
    drawRect(color.copy(alpha = 0.12f * alpha), Offset(left, top - height * 1.6f), Size(width, height * 4.2f))
    drawRoundRect(color.copy(alpha = 0.90f * alpha), Offset(left, top), Size(width, height), CornerRadius(height / 2f))
    drawLine(Color.White.copy(alpha = 0.90f * alpha), Offset(left, center.y), Offset(left + width, center.y), 2.dp.toPx())
    repeat(6) { index ->
        val x = left + width * (0.12f + index * 0.15f)
        val direction = if (fromCeiling) 1f else -1f
        val chevron = Path().apply {
            moveTo(x - height * 0.32f, center.y - direction * height * 1.10f)
            lineTo(x, center.y - direction * height * 0.65f)
            lineTo(x + height * 0.32f, center.y - direction * height * 1.10f)
        }
        drawPath(chevron, color.copy(alpha = 0.82f * alpha), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawPlayerTracker(points: Map<Int, NormalizedPosePoint>) {
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return
    if (leftHip.score <= 0.25f || rightHip.score <= 0.25f) return
    val center = Offset((leftHip.x + rightHip.x) * size.width / 2f, (leftHip.y + rightHip.y) * size.height / 2f)
    val radius = size.minDimension * 0.021f
    drawLine(Color(0xFF79E8FF).copy(alpha = 0.76f), center - Offset(radius * 2.2f, 0f), center - Offset(radius * 0.7f, 0f), 2.dp.toPx())
    drawLine(Color(0xFF79E8FF).copy(alpha = 0.76f), center + Offset(radius * 0.7f, 0f), center + Offset(radius * 2.2f, 0f), 2.dp.toPx())
    drawCircle(Color(0xFF79E8FF).copy(alpha = 0.85f), radius, center, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.drawSpaceDodgeImpact(impact: SpaceDodgeImpact) {
    val center = Offset(impact.x * size.width, impact.y * size.height)
    val radius = size.minDimension * (0.08f + (1f - impact.alpha) * 0.12f)
    val color = if (impact.successful) Color(0xFF62F7A5) else Color(0xFFFF4F65)
    if (!impact.successful) drawRect(color.copy(alpha = impact.alpha * 0.14f))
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
private fun SpaceDodgeGameHeader(
    sportName: String,
    timerValue: String,
    snapshot: SpaceDodgeGameSnapshot,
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
            SpaceDodgeHeaderValue("时间", timerValue)
            SpaceDodgeHeaderValue(
                label = "总分",
                value = snapshot.stats.score.toString(),
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SpaceDodgeInlineStat("躲过", snapshot.stats.hits)
            SpaceDodgeInlineStat("碰撞", snapshot.stats.misses)
            SpaceDodgeInlineStat("连击", snapshot.currentCombo)
            SpaceDodgeInlineStat("最高", snapshot.stats.maxCombo)
        }
    }
}

@Composable
private fun SpaceDodgeHeaderValue(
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
private fun SpaceDodgeInlineStat(label: String, value: Int) {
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
private fun SpaceDodgePreparationOverlay(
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
            Text("站稳，准备进入太空航道", color = HomePageInk, fontSize = 20.sp)
        } else {
            Text(
                text = if (ready) "准备完成" else "请将全身移入画面",
                color = HomePageInk,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "保持活动空间，站稳后自动开始",
                color = HomePageMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun calculateSpaceDodgePoseReadiness(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): SpaceDodgePoseReadiness {
    val nose = points[PoseLandmark.NOSE] ?: return SpaceDodgePoseReadiness()
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return SpaceDodgePoseReadiness()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return SpaceDodgePoseReadiness()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return SpaceDodgePoseReadiness()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return SpaceDodgePoseReadiness()
    val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return SpaceDodgePoseReadiness()
    val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return SpaceDodgePoseReadiness()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return SpaceDodgePoseReadiness()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return SpaceDodgePoseReadiness()
    val required = listOf(
        nose,
        leftShoulder,
        rightShoulder,
        leftHip,
        rightHip,
        leftKnee,
        rightKnee,
        leftAnkle,
        rightAnkle,
    )
    val visible = required.all { it.score > 0.25f }
    if (!visible) return SpaceDodgePoseReadiness()

    val centerX = required.map { it.x }.average().toFloat()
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
    return SpaceDodgePoseReadiness(ready = ready, visible = true)
}
