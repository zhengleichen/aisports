package com.example.aisports.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.MediaPlayer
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
import com.example.aisports.R
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.model.RhythmDanceResultStats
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

private enum class RhythmSessionStage {
    PREPARING,
    COUNTDOWN,
    RUNNING,
    FINALIZING,
    RESULT,
    RECORDING_ERROR,
}

private data class RhythmPoseReadiness(
    val ready: Boolean = false,
    val visible: Boolean = false,
)

@Composable
fun RhythmDanceTrainingScreen(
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

    RhythmDanceCameraContent(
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
private fun RhythmDanceCameraContent(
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
    val mediaPlayer = remember(context) {
        MediaPlayer.create(context, R.raw.rhythm_dance_extended).apply {
            isLooping = true
            setVolume(0.82f, 0.82f)
        }
    }
    val pointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    val engine = remember { RhythmDanceGameEngine() }
    var gameSnapshot by remember { mutableStateOf(RhythmDanceGameSnapshot()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraBound by remember { mutableStateOf(false) }
    var recordingSupported by remember { mutableStateOf(true) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(RhythmSessionStage.PREPARING) }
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
        calculateRhythmPoseReadiness(pointsState.value, previewSize)
    }
    val latestReady by rememberUpdatedState(poseReadiness.ready)
    val latestSnapshot by rememberUpdatedState(gameSnapshot)

    fun stopMusic() {
        runCatching {
            if (mediaPlayer.isPlaying) mediaPlayer.pause()
            mediaPlayer.seekTo(0)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            currentVideoFile?.delete()
            runCatching { mediaPlayer.release() }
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
        stats: RhythmDanceStats,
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
            rhythmDanceStats = RhythmDanceResultStats(
                hits = stats.hits,
                misses = stats.misses,
                maxCombo = stats.maxCombo,
            ),
        )
    }

    fun beginSession() {
        elapsedSeconds = 0
        gameSnapshot = engine.reset()
        sessionStartedAtMs = SystemClock.elapsedRealtime()
        runCatching {
            mediaPlayer.seekTo(0)
            mediaPlayer.start()
        }.onFailure {
            recordingError = "音乐播放失败，请重新尝试"
            runCatching { activeRecording?.stop() }
            stage = RhythmSessionStage.RECORDING_ERROR
            return
        }
        stage = RhythmSessionStage.RUNNING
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
                            stopMusic()
                            recordingError = "录像失败（错误码 ${event.error}），本次成绩无法提交"
                            stage = RhythmSessionStage.RECORDING_ERROR
                        } else if (stage == RhythmSessionStage.FINALIZING) {
                            result = createTrainingResult(file, latestSnapshot.stats)
                            stage = RhythmSessionStage.RESULT
                        }
                    }
                }
            beginSession()
        }.onFailure { error ->
            file.delete()
            stopMusic()
            recordingError = error.message ?: "无法启动录像，请重新尝试"
            stage = RhythmSessionStage.RECORDING_ERROR
        }
    }

    fun finishSession() {
        if (stage != RhythmSessionStage.RUNNING) return
        val sessionElapsedMs = (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
        gameSnapshot = engine.advance(sessionElapsedMs)
        stopMusic()
        if (!recordingSupported) {
            result = createTrainingResult(null, gameSnapshot.stats)
            stage = RhythmSessionStage.RESULT
            return
        }
        stage = RhythmSessionStage.FINALIZING
        val recording = activeRecording
        if (recording == null) {
            recordingError = "录像尚未开始，本次成绩无法提交"
            stage = RhythmSessionStage.RECORDING_ERROR
        } else {
            recording.stop()
        }
    }

    LaunchedEffect(poseReadiness.ready, cameraBound, restartToken) {
        if (!cameraBound) return@LaunchedEffect
        if (stage == RhythmSessionStage.COUNTDOWN && !poseReadiness.ready) {
            countdown = 3
            stage = RhythmSessionStage.PREPARING
            return@LaunchedEffect
        }
        if (stage != RhythmSessionStage.PREPARING || !poseReadiness.ready) {
            return@LaunchedEffect
        }
        stage = RhythmSessionStage.COUNTDOWN
        for (number in 3 downTo 1) {
            countdown = number
            delay(1000)
            if (!latestReady) {
                countdown = 3
                stage = RhythmSessionStage.PREPARING
                return@LaunchedEffect
            }
        }
        startRecordingAndSession()
    }

    LaunchedEffect(pointsState.value, stage, sessionStartedAtMs) {
        if (stage == RhythmSessionStage.RUNNING) {
            val sessionElapsedMs =
                (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
            gameSnapshot = engine.updatePose(pointsState.value, sessionElapsedMs)
        }
    }

    LaunchedEffect(stage, sessionStartedAtMs) {
        if (stage != RhythmSessionStage.RUNNING) return@LaunchedEffect
        while (stage == RhythmSessionStage.RUNNING) {
            withFrameNanos {
                val sessionElapsedMs =
                    (SystemClock.elapsedRealtime() - sessionStartedAtMs).coerceAtLeast(0L)
                gameSnapshot = engine.advance(sessionElapsedMs)
            }
        }
    }

    LaunchedEffect(stage) {
        if (stage != RhythmSessionStage.RUNNING) return@LaunchedEffect
        while (stage == RhythmSessionStage.RUNNING) {
            delay(1000)
            if (stage != RhythmSessionStage.RUNNING) break
            elapsedSeconds += 1
            if (mode is TrainingMode.Timed && elapsedSeconds >= mode.durationSeconds) {
                finishSession()
            }
        }
    }

    fun requestBack() {
        when (stage) {
            RhythmSessionStage.PREPARING,
            RhythmSessionStage.RECORDING_ERROR,
            -> {
                stopMusic()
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
        RhythmGameCanvas(
            snapshot = gameSnapshot,
            running = stage == RhythmSessionStage.RUNNING,
        )
        RhythmGameHeader(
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
        } else if (stage == RhythmSessionStage.PREPARING ||
            stage == RhythmSessionStage.COUNTDOWN
        ) {
            RhythmPreparationOverlay(
                ready = poseReadiness.ready,
                countdown = if (stage == RhythmSessionStage.COUNTDOWN) countdown else null,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (cameraBound && !recordingSupported && stage != RhythmSessionStage.RESULT) {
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

        if (stage == RhythmSessionStage.RUNNING && !gameSnapshot.poseStatus.visible) {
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

        gameSnapshot.feedback?.takeIf { stage == RhythmSessionStage.RUNNING }?.let { feedback ->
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

        if (stage == RhythmSessionStage.FINALIZING) {
            MessagePanel(
                title = "正在生成运动视频",
                message = "请稍候，不要退出当前页面",
                loading = true,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (mode is TrainingMode.Free && stage == RhythmSessionStage.RUNNING) {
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
    if (stage == RhythmSessionStage.RESULT && completedResult != null) {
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

    if (stage == RhythmSessionStage.RECORDING_ERROR) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("本次运动无法开始") },
            text = { Text(recordingError ?: "设备准备失败，请重新尝试") },
            confirmButton = {
                TextButton(
                    onClick = {
                        stopMusic()
                        currentVideoFile?.delete()
                        currentVideoFile = null
                        recordingError = null
                        result = null
                        elapsedSeconds = 0
                        countdown = 3
                        gameSnapshot = engine.reset()
                        restartToken += 1
                        stage = RhythmSessionStage.PREPARING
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
                        stopMusic()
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
private fun RhythmGameCanvas(
    snapshot: RhythmDanceGameSnapshot,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color.Black.copy(alpha = 0.30f))

        val laneTop = size.height * 0.135f
        val targetY = size.height * 0.785f
        val laneBottom = size.height * 0.825f
        val laneWidth = size.width * 0.27f
        listOf(0.18f, 0.50f, 0.82f).forEachIndexed { index, xFraction ->
            val x = size.width * xFraction
            drawRoundRect(
                color = when (index) {
                    0 -> Color(0xFF19D3F3).copy(alpha = 0.08f)
                    1 -> Color(0xFFFFD166).copy(alpha = 0.08f)
                    else -> Color(0xFFFF6B6B).copy(alpha = 0.08f)
                },
                topLeft = Offset(x - laneWidth / 2f, laneTop),
                size = Size(laneWidth, laneBottom - laneTop),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.14f),
                start = Offset(x, laneTop),
                end = Offset(x, laneBottom),
                strokeWidth = 1.dp.toPx(),
            )
        }
        drawLine(
            color = Color.White.copy(alpha = if (running) 0.82f else 0.35f),
            start = Offset(size.width * 0.045f, targetY),
            end = Offset(size.width * 0.955f, targetY),
            strokeWidth = 2.dp.toPx(),
        )

        if (running) {
            snapshot.notes.forEachIndexed { index, note ->
                val centerX = when (note.lane) {
                    RhythmDanceLane.LEFT -> size.width * 0.18f
                    RhythmDanceLane.CENTER -> size.width * 0.50f
                    RhythmDanceLane.RIGHT -> size.width * 0.82f
                }
                val centerY = laneTop + (targetY - laneTop) * note.progress
                drawRhythmNote(
                    action = note.action,
                    center = Offset(centerX, centerY),
                    isOldest = index == 0,
                )
            }
        }

        val padY = size.height * 0.89f
        val padColors = listOf(
            Color(0xFF28C7FA),
            Color(0xFF24D18D),
            Color(0xFFFFC857),
            Color(0xFFFF6178),
        )
        val pressed = listOf(
            snapshot.poseStatus.pads.leftOuter,
            snapshot.poseStatus.pads.leftInner,
            snapshot.poseStatus.pads.rightInner,
            snapshot.poseStatus.pads.rightOuter,
        )
        listOf(0.14f, 0.38f, 0.62f, 0.86f).forEachIndexed { index, xFraction ->
            drawMusicPad(
                center = Offset(size.width * xFraction, padY),
                plateColor = padColors[index],
                pressed = pressed[index],
            )
        }
    }
}

private fun DrawScope.drawRhythmNote(
    action: RhythmDanceAction,
    center: Offset,
    isOldest: Boolean,
) {
    val wide = action == RhythmDanceAction.FEET_APART ||
        action == RhythmDanceAction.FEET_TOGETHER ||
        action == RhythmDanceAction.JUMP
    val width = if (wide) size.width * 0.265f else size.width * 0.175f
    val height = size.height * 0.078f
    val color = when (action) {
        RhythmDanceAction.LEFT_STEP,
        RhythmDanceAction.LEFT_KNEE_LIFT,
        -> Color(0xFF16C8F4)
        RhythmDanceAction.RIGHT_STEP,
        RhythmDanceAction.RIGHT_KNEE_LIFT,
        -> Color(0xFFFF5D73)
        RhythmDanceAction.FEET_APART -> Color(0xFF24D18D)
        RhythmDanceAction.FEET_TOGETHER -> Color(0xFF6EA8FE)
        RhythmDanceAction.JUMP -> Color(0xFFFFC857)
    }
    val topLeft = Offset(center.x - width / 2f, center.y - height / 2f)
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.32f),
        topLeft = topLeft + Offset(0f, 4.dp.toPx()),
        size = Size(width, height),
        cornerRadius = CornerRadius(8.dp.toPx()),
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(color.copy(alpha = if (isOldest) 0.98f else 0.76f), color.copy(alpha = 0.58f)),
            start = topLeft,
            end = Offset(topLeft.x + width, topLeft.y + height),
        ),
        topLeft = topLeft,
        size = Size(width, height),
        cornerRadius = CornerRadius(8.dp.toPx()),
    )
    drawRoundRect(
        color = Color.White.copy(alpha = if (isOldest) 0.95f else 0.30f),
        topLeft = topLeft,
        size = Size(width, height),
        cornerRadius = CornerRadius(8.dp.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = if (isOldest) 3.dp.toPx() else 1.dp.toPx(),
        ),
    )

    when (action) {
        RhythmDanceAction.LEFT_STEP -> drawSole(center, height * 0.66f, mirror = false)
        RhythmDanceAction.RIGHT_STEP -> drawSole(center, height * 0.66f, mirror = true)
        RhythmDanceAction.LEFT_KNEE_LIFT -> drawBentLeg(center, height, mirror = false)
        RhythmDanceAction.RIGHT_KNEE_LIFT -> drawBentLeg(center, height, mirror = true)
        RhythmDanceAction.FEET_APART -> {
            drawSole(center + Offset(-width * 0.26f, 0f), height * 0.58f, mirror = false)
            drawSole(center + Offset(width * 0.26f, 0f), height * 0.58f, mirror = true)
        }
        RhythmDanceAction.FEET_TOGETHER -> {
            drawSole(center + Offset(-width * 0.085f, 0f), height * 0.58f, mirror = false)
            drawSole(center + Offset(width * 0.085f, 0f), height * 0.58f, mirror = true)
        }
        RhythmDanceAction.JUMP -> {
            drawSole(center + Offset(-width * 0.12f, -height * 0.08f), height * 0.54f, false)
            drawSole(center + Offset(width * 0.12f, -height * 0.08f), height * 0.54f, true)
            repeat(3) { index ->
                val lineWidth = width * (0.26f - index * 0.05f)
                val y = center.y + height * (0.19f + index * 0.10f)
                drawLine(
                    color = Color.White.copy(alpha = 0.82f - index * 0.18f),
                    start = Offset(center.x - lineWidth / 2f, y),
                    end = Offset(center.x + lineWidth / 2f, y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawSole(
    center: Offset,
    height: Float,
    mirror: Boolean,
) {
    val direction = if (mirror) -1f else 1f
    val width = height * 0.42f
    fun x(value: Float) = center.x + value * width * direction
    val path = Path().apply {
        moveTo(x(-0.44f), center.y + height * 0.45f)
        cubicTo(
            x(-0.70f),
            center.y + height * 0.12f,
            x(-0.48f),
            center.y - height * 0.38f,
            x(0.12f),
            center.y - height * 0.48f,
        )
        cubicTo(
            x(0.72f),
            center.y - height * 0.40f,
            x(0.58f),
            center.y + height * 0.05f,
            x(0.38f),
            center.y + height * 0.42f,
        )
        cubicTo(
            x(0.12f),
            center.y + height * 0.55f,
            x(-0.20f),
            center.y + height * 0.54f,
            x(-0.44f),
            center.y + height * 0.45f,
        )
        close()
    }
    drawPath(path, Color.White.copy(alpha = 0.96f))
    repeat(3) { index ->
        val y = center.y - height * 0.18f + index * height * 0.18f
        drawLine(
            color = Color.Black.copy(alpha = 0.22f),
            start = Offset(x(-0.22f), y),
            end = Offset(x(0.25f), y),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawBentLeg(
    center: Offset,
    height: Float,
    mirror: Boolean,
) {
    val direction = if (mirror) 1f else -1f
    val hip = Offset(center.x - direction * height * 0.10f, center.y - height * 0.34f)
    val bentKnee = Offset(center.x + direction * height * 0.25f, center.y - height * 0.02f)
    val ankle = Offset(center.x + direction * height * 0.02f, center.y + height * 0.30f)
    drawLine(
        color = Color.White,
        start = hip,
        end = bentKnee,
        strokeWidth = 8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White,
        start = bentKnee,
        end = ankle,
        strokeWidth = 7.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White,
        start = ankle,
        end = ankle + Offset(direction * height * 0.18f, height * 0.02f),
        strokeWidth = 6.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawMusicPad(
    center: Offset,
    plateColor: Color,
    pressed: Boolean,
) {
    val width = size.width * 0.195f
    val height = size.height * 0.105f
    val depression = if (pressed) 6.dp.toPx() else 0f
    val topLeft = Offset(center.x - width / 2f, center.y - height / 2f + depression)
    if (!pressed) {
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.58f),
            topLeft = topLeft + Offset(0f, 8.dp.toPx()),
            size = Size(width, height),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
    }
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFFE8EDF2), Color(0xFF6C7681), Color(0xFFD7DEE5)),
            start = topLeft,
            end = Offset(topLeft.x + width, topLeft.y + height),
        ),
        topLeft = topLeft,
        size = Size(width, height),
        cornerRadius = CornerRadius(8.dp.toPx()),
    )
    val inset = 6.dp.toPx()
    drawRoundRect(
        color = Color(0xFF161B22),
        topLeft = topLeft + Offset(inset, inset),
        size = Size(width - inset * 2f, height - inset * 2f),
        cornerRadius = CornerRadius(5.dp.toPx()),
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = if (pressed) {
                listOf(plateColor.copy(alpha = 0.70f), plateColor.copy(alpha = 0.98f))
            } else {
                listOf(plateColor.copy(alpha = 0.92f), plateColor.copy(alpha = 0.52f))
            },
            start = topLeft + Offset(inset, inset),
            end = topLeft + Offset(width - inset, height - inset),
        ),
        topLeft = topLeft + Offset(inset * 1.55f, inset * 1.55f),
        size = Size(width - inset * 3.1f, height - inset * 3.1f),
        cornerRadius = CornerRadius(4.dp.toPx()),
    )
    val boltRadius = 2.2.dp.toPx()
    listOf(
        Offset(topLeft.x + inset, topLeft.y + inset),
        Offset(topLeft.x + width - inset, topLeft.y + inset),
        Offset(topLeft.x + inset, topLeft.y + height - inset),
        Offset(topLeft.x + width - inset, topLeft.y + height - inset),
    ).forEach { bolt ->
        drawCircle(Color(0xFF30363D), boltRadius, bolt)
        drawCircle(Color.White.copy(alpha = 0.48f), boltRadius * 0.42f, bolt - Offset(0.5f, 0.5f))
    }
    drawLine(
        color = Color.White.copy(alpha = if (pressed) 0.50f else 0.30f),
        start = Offset(topLeft.x + width * 0.28f, topLeft.y + height * 0.43f),
        end = Offset(topLeft.x + width * 0.72f, topLeft.y + height * 0.43f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color.White.copy(alpha = if (pressed) 0.50f else 0.30f),
        start = Offset(topLeft.x + width * 0.33f, topLeft.y + height * 0.58f),
        end = Offset(topLeft.x + width * 0.67f, topLeft.y + height * 0.58f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

@Composable
private fun RhythmGameHeader(
    sportName: String,
    timerValue: String,
    snapshot: RhythmDanceGameSnapshot,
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
            RhythmHeaderValue("时间", timerValue)
            RhythmHeaderValue(
                label = "总分",
                value = snapshot.stats.score.toString(),
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            RhythmInlineStat("命中", snapshot.stats.hits)
            RhythmInlineStat("漏掉", snapshot.stats.misses)
            RhythmInlineStat("连击", snapshot.currentCombo)
            RhythmInlineStat("最高", snapshot.stats.maxCombo)
        }
    }
}

@Composable
private fun RhythmHeaderValue(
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
private fun RhythmInlineStat(label: String, value: Int) {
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
private fun RhythmPreparationOverlay(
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
            Text("准备跟随节拍", color = HomePageInk, fontSize = 20.sp)
        } else {
            Text(
                text = if (ready) "准备完成" else "请将全身移入画面",
                color = HomePageInk,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "站稳后自动开始",
                color = HomePageMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private fun calculateRhythmPoseReadiness(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): RhythmPoseReadiness {
    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return RhythmPoseReadiness()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return RhythmPoseReadiness()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return RhythmPoseReadiness()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return RhythmPoseReadiness()
    val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return RhythmPoseReadiness()
    val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return RhythmPoseReadiness()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return RhythmPoseReadiness()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return RhythmPoseReadiness()
    val required = listOf(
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
    if (!visible) return RhythmPoseReadiness()

    val centerX = required.map { it.x }.average().toFloat()
    val shoulderY = (leftShoulder.y + rightShoulder.y) / 2f
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - shoulderY
    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x)
    val ready = previewSize.width > 0 &&
        previewSize.height > 0 &&
        centerX in 0.20f..0.80f &&
        shoulderWidth in 0.10f..0.50f &&
        bodyHeight in 0.34f..0.84f &&
        shoulderY > 0.05f &&
        bottomY < 0.98f
    return RhythmPoseReadiness(ready = ready, visible = true)
}
