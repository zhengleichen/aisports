package com.example.aisports

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.random.Random
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint

data class NormalizedPosePoint(
    val x: Float,
    val y: Float,
    val score: Float,
)

data class CameraSettings(
    val useFrontCamera: Boolean = false,
    val rotationDegrees: Int = 0,
    val mirrorPreview: Boolean = false,
)

data class JumpingJackMetrics(
    val readyInZone: Boolean = false,
    val poseVisible: Boolean = false,
    val armsRaised: Boolean = false,
    val legsApart: Boolean = false,
)

// 节奏跳跃的步伐模式，对应掉落方块要求的落脚方式。
private enum class RhythmStepPattern {
    LEFT,
    RIGHT,
    TOGETHER,
    APART,
}

// 节奏跳跃当前帧的人体指标。
private data class RhythmJumpMetrics(
    val readyInZone: Boolean = false,
    val poseVisible: Boolean = false,
    val averageFootY: Float = 0f,
    val leftFootX: Float = 0f,
    val rightFootX: Float = 0f,
    val currentPattern: RhythmStepPattern? = null,
)

// 单个掉落方块音符。
private data class RhythmNote(
    val id: Long,
    val pattern: RhythmStepPattern,
    val y: Float,
)

private const val RHYTHM_LANE_LEFT_X = 0.28f
private const val RHYTHM_LANE_CENTER_X = 0.50f
private const val RHYTHM_LANE_RIGHT_X = 0.72f
private const val RHYTHM_BLOCK_HALF_WIDTH = 0.065f

enum class ScreenRoute {
    HOME,
    JUMPING_JACK,
    RHYTHM_JUMP,
}

private enum class JumpingJackPhase {
    CLOSED,
    OPEN,
}

private enum class TrainingStage {
    WAITING,
    COUNTING_DOWN,
    COUNTING,
}

// 完整的 33 个人体关键点类型，供页面绘制和导出时统一复用。
private val ALL_POSE_LANDMARK_TYPES = listOf(
    PoseLandmark.NOSE,
    PoseLandmark.LEFT_EYE_INNER,
    PoseLandmark.LEFT_EYE,
    PoseLandmark.LEFT_EYE_OUTER,
    PoseLandmark.RIGHT_EYE_INNER,
    PoseLandmark.RIGHT_EYE,
    PoseLandmark.RIGHT_EYE_OUTER,
    PoseLandmark.LEFT_EAR,
    PoseLandmark.RIGHT_EAR,
    PoseLandmark.LEFT_MOUTH,
    PoseLandmark.RIGHT_MOUTH,
    PoseLandmark.LEFT_SHOULDER,
    PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_ELBOW,
    PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.LEFT_WRIST,
    PoseLandmark.RIGHT_WRIST,
    PoseLandmark.LEFT_PINKY,
    PoseLandmark.RIGHT_PINKY,
    PoseLandmark.LEFT_INDEX,
    PoseLandmark.RIGHT_INDEX,
    PoseLandmark.LEFT_THUMB,
    PoseLandmark.RIGHT_THUMB,
    PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_KNEE,
    PoseLandmark.RIGHT_KNEE,
    PoseLandmark.LEFT_ANKLE,
    PoseLandmark.RIGHT_ANKLE,
    PoseLandmark.LEFT_HEEL,
    PoseLandmark.RIGHT_HEEL,
    PoseLandmark.LEFT_FOOT_INDEX,
    PoseLandmark.RIGHT_FOOT_INDEX,
)

// 完整骨架连线关系，用于把 33 个关键点按人体结构连成骨架。
private val ALL_POSE_CONNECTIONS = listOf(
    PoseLandmark.NOSE to PoseLandmark.LEFT_EYE_INNER,
    PoseLandmark.LEFT_EYE_INNER to PoseLandmark.LEFT_EYE,
    PoseLandmark.LEFT_EYE to PoseLandmark.LEFT_EYE_OUTER,
    PoseLandmark.LEFT_EYE_OUTER to PoseLandmark.LEFT_EAR,
    PoseLandmark.NOSE to PoseLandmark.RIGHT_EYE_INNER,
    PoseLandmark.RIGHT_EYE_INNER to PoseLandmark.RIGHT_EYE,
    PoseLandmark.RIGHT_EYE to PoseLandmark.RIGHT_EYE_OUTER,
    PoseLandmark.RIGHT_EYE_OUTER to PoseLandmark.RIGHT_EAR,
    PoseLandmark.LEFT_MOUTH to PoseLandmark.RIGHT_MOUTH,
    PoseLandmark.NOSE to PoseLandmark.LEFT_MOUTH,
    PoseLandmark.NOSE to PoseLandmark.RIGHT_MOUTH,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
    PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
    PoseLandmark.LEFT_WRIST to PoseLandmark.LEFT_THUMB,
    PoseLandmark.LEFT_WRIST to PoseLandmark.LEFT_INDEX,
    PoseLandmark.LEFT_WRIST to PoseLandmark.LEFT_PINKY,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
    PoseLandmark.RIGHT_WRIST to PoseLandmark.RIGHT_THUMB,
    PoseLandmark.RIGHT_WRIST to PoseLandmark.RIGHT_INDEX,
    PoseLandmark.RIGHT_WRIST to PoseLandmark.RIGHT_PINKY,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
    PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
    PoseLandmark.LEFT_ANKLE to PoseLandmark.LEFT_HEEL,
    PoseLandmark.LEFT_HEEL to PoseLandmark.LEFT_FOOT_INDEX,
    PoseLandmark.LEFT_ANKLE to PoseLandmark.LEFT_FOOT_INDEX,
    PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
    PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
    PoseLandmark.RIGHT_ANKLE to PoseLandmark.RIGHT_HEEL,
    PoseLandmark.RIGHT_HEEL to PoseLandmark.RIGHT_FOOT_INDEX,
    PoseLandmark.RIGHT_ANKLE to PoseLandmark.RIGHT_FOOT_INDEX,
)

private val DISPLAY_POSE_CONNECTIONS = listOf(
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
    PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
    PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
    PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
    PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
    PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
)

private val DISPLAY_POSE_JOINTS = listOf(
    PoseLandmark.LEFT_SHOULDER,
    PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_ELBOW,
    PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.LEFT_WRIST,
    PoseLandmark.RIGHT_WRIST,
    PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_KNEE,
    PoseLandmark.RIGHT_KNEE,
    PoseLandmark.LEFT_ANKLE,
    PoseLandmark.RIGHT_ANKLE,
)

private const val MIN_DRAW_LIKELIHOOD = 0.35f

private class JumpingJackCounter {
    private var currentPhase = JumpingJackPhase.CLOSED
    private var hasReachedOpen = false

    fun update(metrics: JumpingJackMetrics): Int {
        if (!metrics.poseVisible) {
            return 0
        }

        val isOpen = metrics.armsRaised && metrics.legsApart
        val isClosed = !metrics.armsRaised && !metrics.legsApart

        return when {
            isOpen && currentPhase == JumpingJackPhase.CLOSED -> {
                currentPhase = JumpingJackPhase.OPEN
                hasReachedOpen = true
                0
            }

            isClosed && currentPhase == JumpingJackPhase.OPEN && hasReachedOpen -> {
                currentPhase = JumpingJackPhase.CLOSED
                hasReachedOpen = false
                1
            }

            else -> 0
        }
    }
}

@Composable
fun PoseApp(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var currentRoute by remember { mutableStateOf(ScreenRoute.HOME) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasPermission = granted },
    )

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasPermission) {
        PermissionScreen(
            modifier = modifier,
            onRequestPermission = { launcher.launch(Manifest.permission.CAMERA) },
        )
        return
    }

    when (currentRoute) {
        ScreenRoute.HOME -> HomeScreen(
            modifier = modifier,
            onJumpingJackClick = { currentRoute = ScreenRoute.JUMPING_JACK },
            onRhythmJumpClick = { currentRoute = ScreenRoute.RHYTHM_JUMP },
        )

        ScreenRoute.JUMPING_JACK -> JumpingJackScreen(
            modifier = modifier,
            onBackClick = { currentRoute = ScreenRoute.HOME },
        )

        ScreenRoute.RHYTHM_JUMP -> RhythmJumpScreen(
            modifier = modifier,
            onBackClick = { currentRoute = ScreenRoute.HOME },
        )
    }
}

@Composable
private fun PermissionScreen(
    modifier: Modifier = Modifier,
    onRequestPermission: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = "需要相机权限",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "请授权相机权限后再开始运动识别",
                color = Color(0xFFCBD5E1),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onRequestPermission) {
                Text(text = "重新授权")
            }
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    onJumpingJackClick: () -> Unit,
    onRhythmJumpClick: () -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFFF8FAFC),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            Text(
                text = "AI Sports",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "请选择训练项目",
                color = Color(0xFF475569),
            )
            Spacer(modifier = Modifier.height(20.dp))

            EntryRow(
                title = "开合跳",
                desc = "进入训练页后先站进指定区域，倒计时 3 秒开始计数",
                onClick = onJumpingJackClick,
            )
            Spacer(modifier = Modifier.height(14.dp))
            EntryRow(
                title = "节奏跳跃",
                desc = "自然站立观察掉落方块，快速切换左右、并步和分步，双脚跳进对应区域",
                onClick = onRhythmJumpClick,
            )
        }
    }
}

@Composable
private fun EntryRow(
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = desc,
                color = Color(0xFF64748B),
            )
        }
    }
}

@Composable
private fun JumpingJackScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    val cameraFrameState = remember { mutableStateOf<Bitmap?>(null) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraSettings by remember { mutableStateOf(CameraSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var trainingStage by remember { mutableStateOf(TrainingStage.WAITING) }
    var jumpCount by rememberSaveable { mutableIntStateOf(0) }

    val counter = remember { JumpingJackCounter() }
    val metrics = remember(posePointsState.value, previewSize) {
        calculateJumpingJackMetrics(
            points = posePointsState.value,
            previewSize = previewSize,
        )
    }

    LaunchedEffect(previewView, cameraSettings) {
        startCamera(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            cameraExecutor = cameraExecutor,
            poseDetector = poseDetector,
            posePointsState = posePointsState,
            cameraFrameState = cameraFrameState,
            settings = cameraSettings,
        )
    }

    LaunchedEffect(metrics.readyInZone, trainingStage) {
        if (trainingStage == TrainingStage.COUNTING) {
            return@LaunchedEffect
        }

        if (metrics.readyInZone && trainingStage == TrainingStage.WAITING) {
            trainingStage = TrainingStage.COUNTING_DOWN
            countdown = 3
            repeat(3) { index ->
                countdown = 3 - index
                delay(1000)
                if (!calculateJumpingJackMetrics(posePointsState.value, previewSize).readyInZone) {
                    trainingStage = TrainingStage.WAITING
                    countdown = 3
                    return@LaunchedEffect
                }
            }
            trainingStage = TrainingStage.COUNTING
        } else if (!metrics.readyInZone && trainingStage != TrainingStage.COUNTING) {
            trainingStage = TrainingStage.WAITING
            countdown = 3
        }
    }

    LaunchedEffect(metrics, trainingStage) {
        if (trainingStage != TrainingStage.COUNTING) {
            return@LaunchedEffect
        }
        jumpCount += counter.update(metrics)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            TrainingTopBar(
                title = "开合跳",
                onBackClick = onBackClick,
                onSettingsClick = { showSettingsDialog = true },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onSizeChanged { previewSize = it }
                .background(Color.Black),
        ) {
            val cameraFrame = cameraFrameState.value
            if (cameraFrame == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { previewView },
                )
            } else {
                Image(
                    bitmap = cameraFrame.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            TrainingInfoPanel(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                count = jumpCount,
                metrics = metrics,
                trainingStage = trainingStage,
            )

            if (trainingStage != TrainingStage.COUNTING) {
                GuidanceOverlay(
                    modifier = Modifier.fillMaxSize(),
                    isInZone = metrics.readyInZone,
                    countdown = if (trainingStage == TrainingStage.COUNTING_DOWN) countdown else null,
                )
            }
        }
    }

    if (showSettingsDialog) {
        CameraSettingsDialog(
            currentSettings = cameraSettings,
            onDismiss = { showSettingsDialog = false },
            onConfirm = { newSettings ->
                cameraSettings = newSettings
                showSettingsDialog = false
            },
        )
    }
}

@Composable
private fun RhythmJumpScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    val cameraFrameState = remember { mutableStateOf<Bitmap?>(null) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraSettings by remember { mutableStateOf(CameraSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var trainingStage by remember { mutableStateOf(TrainingStage.WAITING) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var combo by rememberSaveable { mutableIntStateOf(0) }
    var timeLeftSec by rememberSaveable { mutableIntStateOf(60) }
    var showResultDialog by remember { mutableStateOf(false) }
    val notes = remember { mutableStateListOf<RhythmNote>() }

    // 双脚平均高度基线，用于稳定识别跳起动作。
    var baselineFootY by remember { mutableStateOf<Float?>(null) }
    // 当前是否处于跳起状态，避免同一次腾空被重复判定。
    var jumpActive by remember { mutableStateOf(false) }
    // 当前起跳离地幅度，供命中窗口使用。
    var jumpLift by remember { mutableStateOf(0f) }

    val metrics = remember(posePointsState.value, previewSize) {
        calculateRhythmJumpMetrics(
            points = posePointsState.value,
            previewSize = previewSize,
        )
    }
    val latestMetrics = rememberUpdatedState(metrics)
    val latestJumpLift = rememberUpdatedState(jumpLift)

    LaunchedEffect(previewView, cameraSettings) {
        startCamera(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            cameraExecutor = cameraExecutor,
            poseDetector = poseDetector,
            posePointsState = posePointsState,
            cameraFrameState = cameraFrameState,
            settings = cameraSettings,
        )
    }

    // 基于脚底平均高度动态维护跳跃基线。
    LaunchedEffect(metrics.poseVisible, metrics.averageFootY, trainingStage) {
        if (!metrics.poseVisible) {
            baselineFootY = null
            jumpActive = false
            jumpLift = 0f
            return@LaunchedEffect
        }
        val currentY = metrics.averageFootY
        val currentBaseline = baselineFootY
        if (currentBaseline == null) {
            baselineFootY = currentY
            jumpLift = 0f
            jumpActive = false
            return@LaunchedEffect
        }
        val lift = (currentBaseline - currentY).coerceAtLeast(0f)
        jumpLift = lift
        val jumpThreshold = 0.038f
        val landThreshold = 0.018f
        if (!jumpActive) {
            baselineFootY = currentBaseline + (currentY - currentBaseline) * 0.08f
            if (lift > jumpThreshold && trainingStage == TrainingStage.COUNTING) {
                jumpActive = true
            }
        } else if (lift < landThreshold) {
            jumpActive = false
        }
    }

    LaunchedEffect(metrics.readyInZone, trainingStage) {
        if (trainingStage == TrainingStage.COUNTING) {
            return@LaunchedEffect
        }

        if (metrics.readyInZone && trainingStage == TrainingStage.WAITING) {
            trainingStage = TrainingStage.COUNTING_DOWN
            countdown = 3
            repeat(3) { index ->
                countdown = 3 - index
                delay(1000)
                if (!calculateRhythmJumpMetrics(posePointsState.value, previewSize).readyInZone) {
                    trainingStage = TrainingStage.WAITING
                    countdown = 3
                    return@LaunchedEffect
                }
            }
            score = 0
            combo = 0
            timeLeftSec = 60
            notes.clear()
            showResultDialog = false
            trainingStage = TrainingStage.COUNTING
        } else if (!metrics.readyInZone && trainingStage != TrainingStage.COUNTING) {
            trainingStage = TrainingStage.WAITING
            countdown = 3
        }
    }

    // 节奏跳跃主循环：负责掉落、命中、漏判和计时。
    LaunchedEffect(trainingStage) {
        if (trainingStage != TrainingStage.COUNTING) {
            return@LaunchedEffect
        }
        val random = Random(System.currentTimeMillis())
        val totalDurationMs = 60_000L
        val spawnIntervalMs = 900L
        val hitLineY = 0.78f
        val hitWindow = 0.08f
        val missLineY = 0.88f
        val jumpHitThreshold = 0.035f
        val fallSpeed = 0.34f
        val startMs = System.currentTimeMillis()
        var lastFrameMs = startMs
        var lastSpawnMs = startMs - spawnIntervalMs
        var nextId = 1L
        var workingNotes = emptyList<RhythmNote>()

        while (trainingStage == TrainingStage.COUNTING) {
            val now = System.currentTimeMillis()
            val elapsed = now - startMs
            timeLeftSec = ((totalDurationMs - elapsed).coerceAtLeast(0L) / 1000L).toInt()
            if (elapsed >= totalDurationMs) {
                notes.clear()
                trainingStage = TrainingStage.WAITING
                showResultDialog = true
                break
            }

            val dt = ((now - lastFrameMs).coerceAtLeast(16L)) / 1000f
            lastFrameMs = now

            if (now - lastSpawnMs >= spawnIntervalMs) {
                lastSpawnMs = now
                workingNotes = workingNotes + RhythmNote(
                    id = nextId++,
                    pattern = RhythmStepPattern.entries[random.nextInt(RhythmStepPattern.entries.size)],
                    y = -0.12f,
                )
            }

            val currentMetrics = latestMetrics.value
            val updatedNotes = ArrayList<RhythmNote>(workingNotes.size)
            for (note in workingNotes) {
                val nextY = note.y + fallSpeed * dt
                val currentNote = note.copy(y = nextY)
                val canHit = nextY in (hitLineY - hitWindow)..(hitLineY + hitWindow)
                val isMatched = matchesRhythmTarget(
                    pattern = currentNote.pattern,
                    leftFootX = currentMetrics.leftFootX,
                    rightFootX = currentMetrics.rightFootX,
                    halfWidth = RHYTHM_BLOCK_HALF_WIDTH,
                ) && latestJumpLift.value >= jumpHitThreshold
                if (canHit && isMatched) {
                    val chainBonus = (combo / 3) * 15
                    score += 100 + chainBonus
                    combo += 1
                    continue
                }
                if (nextY > missLineY) {
                    combo = 0
                    continue
                }
                updatedNotes += currentNote
            }
            workingNotes = updatedNotes
            notes.clear()
            notes.addAll(workingNotes)
            delay(16)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            TrainingTopBar(
                title = "节奏跳跃",
                onBackClick = onBackClick,
                onSettingsClick = { showSettingsDialog = true },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onSizeChanged { previewSize = it }
                .background(Color.Black),
        ) {
            val cameraFrame = cameraFrameState.value
            if (cameraFrame == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { previewView },
                )
            } else {
                Image(
                    bitmap = cameraFrame.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            RhythmJumpOverlay(
                modifier = Modifier.fillMaxSize(),
                notes = notes,
                currentPattern = metrics.currentPattern,
                jumpActive = jumpLift >= 0.035f,
            )

            RhythmJumpInfoPanel(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                score = score,
                combo = combo,
                timeLeftSec = timeLeftSec,
                metrics = metrics,
                jumpLift = jumpLift,
                trainingStage = trainingStage,
            )

            if (trainingStage != TrainingStage.COUNTING) {
                GuidanceOverlay(
                    modifier = Modifier.fillMaxSize(),
                    isInZone = metrics.readyInZone,
                    countdown = if (trainingStage == TrainingStage.COUNTING_DOWN) countdown else null,
                )
            }
        }
    }

    if (showSettingsDialog) {
        CameraSettingsDialog(
            currentSettings = cameraSettings,
            onDismiss = { showSettingsDialog = false },
            onConfirm = { newSettings ->
                cameraSettings = newSettings
                showSettingsDialog = false
            },
        )
    }

    if (showResultDialog) {
        AlertDialog(
            onDismissRequest = { showResultDialog = false },
            title = { Text(text = "本轮完成") },
            text = { Text(text = "最终得分：$score\n最高连击体验：$combo") },
            confirmButton = {
                TextButton(onClick = { showResultDialog = false }) {
                    Text(text = "继续")
                }
            },
        )
    }
}

@Composable
private fun RhythmJumpInfoPanel(
    modifier: Modifier = Modifier,
    score: Int,
    combo: Int,
    timeLeftSec: Int,
    metrics: RhythmJumpMetrics,
    jumpLift: Float,
    trainingStage: TrainingStage,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xAA0F172A)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "得分：$score",
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "连击：$combo",
                color = Color(0xFFFDE68A),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "剩余时间：${timeLeftSec}s",
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "当前步伐：${metrics.currentPattern?.let(::patternLabel) ?: "未识别"}",
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "跳跃幅度：${"%.2f".format(jumpLift)}",
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(4.dp))
            val statusText = when (trainingStage) {
                TrainingStage.WAITING -> "状态：等待进入指定区域"
                TrainingStage.COUNTING_DOWN -> "状态：准备开始"
                TrainingStage.COUNTING -> "状态：节奏进行中"
            }
            Text(
                text = statusText,
                color = Color(0xFFE2E8F0),
            )
        }
    }
}

@Composable
private fun RhythmJumpOverlay(
    modifier: Modifier = Modifier,
    notes: List<RhythmNote>,
    currentPattern: RhythmStepPattern?,
    jumpActive: Boolean,
) {
    Canvas(modifier = modifier) {
        val hitLineY = size.height * 0.78f
        val noteSize = size.width * 0.12f

        drawLine(
            color = Color(0x99FFFFFF),
            start = Offset(0f, hitLineY),
            end = Offset(size.width, hitLineY),
            strokeWidth = 4.dp.toPx(),
        )

        drawPatternPads(
            pattern = currentPattern,
            jumpActive = jumpActive,
            hitLineY = hitLineY,
            padSize = noteSize,
        )

        for (note in notes) {
            drawPatternBlocks(
                pattern = note.pattern,
                centerY = size.height * note.y,
                blockSize = noteSize,
                alpha = 1f,
            )
        }
    }
}

@Composable
private fun TrainingTopBar(
    title: String,
    onBackClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F172A))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "返回",
            color = Color.White,
            modifier = Modifier.clickable(onClick = onBackClick),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "设置",
            color = Color(0xFF93C5FD),
            modifier = Modifier.clickable(onClick = onSettingsClick),
        )
    }
}

@Composable
private fun TrainingInfoPanel(
    modifier: Modifier = Modifier,
    count: Int,
    metrics: JumpingJackMetrics,
    trainingStage: TrainingStage,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xAA0F172A),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "开合跳计数：$count",
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val statusText = when (trainingStage) {
                TrainingStage.WAITING -> "状态：等待进入指定区域"
                TrainingStage.COUNTING_DOWN -> "状态：倒计时中"
                TrainingStage.COUNTING -> "状态：已开始计数"
            }
            Text(
                text = statusText,
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "人体可见：${if (metrics.poseVisible) "是" else "否"}",
                color = Color(0xFFE2E8F0),
            )
        }
    }
}

@Composable
private fun GuidanceOverlay(
    modifier: Modifier = Modifier,
    isInZone: Boolean,
    countdown: Int?,
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rectWidth = size.width * 0.58f
            val rectHeight = size.height * 0.62f
            val left = (size.width - rectWidth) / 2f
            val top = (size.height - rectHeight) / 2f

            drawRect(
                color = if (isInZone) Color(0x6600E676) else Color(0x55FFFFFF),
                topLeft = Offset(left, top),
                size = Size(rectWidth, rectHeight),
                style = Stroke(width = 6.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 36.dp)
                .background(Color(0xAA0F172A), RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (isInZone) "已进入指定区域" else "请站进中间框内",
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            if (countdown != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "$countdown",
                    color = Color(0xFF00E676),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CameraSettingsDialog(
    currentSettings: CameraSettings,
    onDismiss: () -> Unit,
    onConfirm: (CameraSettings) -> Unit,
) {
    var useFrontCamera by remember(currentSettings) {
        mutableStateOf(currentSettings.useFrontCamera)
    }
    var rotationDegrees by remember(currentSettings) {
        mutableIntStateOf(currentSettings.rotationDegrees)
    }
    var mirrorPreview by remember(currentSettings) {
        mutableStateOf(currentSettings.mirrorPreview)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "运动页设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text = "摄像头")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(
                        text = "后置",
                        selected = !useFrontCamera,
                        onClick = { useFrontCamera = false },
                    )
                    ChoiceChip(
                        text = "前置",
                        selected = useFrontCamera,
                        onClick = { useFrontCamera = true },
                    )
                }

                Text(text = "画面旋转角度")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { degree ->
                        ChoiceChip(
                            text = degree.toString(),
                            selected = rotationDegrees == degree,
                            onClick = { rotationDegrees = degree },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "是否镜像",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = mirrorPreview,
                        onCheckedChange = { mirrorPreview = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        CameraSettings(
                            useFrontCamera = useFrontCamera,
                            rotationDegrees = rotationDegrees,
                            mirrorPreview = mirrorPreview,
                        ),
                    )
                },
            ) {
                Text(text = "确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        },
    )
}

@Composable
private fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF2563EB) else Color(0xFFCBD5E1),
                shape = RoundedCornerShape(10.dp),
            )
            .background(
                color = if (selected) Color(0x1A2563EB) else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF2563EB) else Color(0xFF334155),
        )
    }
}

@Composable
private fun PoseOverlay(
    points: Map<Int, NormalizedPosePoint>,
    mirrorPreview: Boolean,
    rotationDegrees: Int,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        fun transform(p: NormalizedPosePoint): Offset {
            val x1 = if (mirrorPreview) 1f - p.x else p.x
            val y1 = p.y
            val rotated = when (rotationDegrees) {
                90 -> Offset(1f - y1, x1)
                180 -> Offset(1f - x1, 1f - y1)
                270 -> Offset(y1, 1f - x1)
                else -> Offset(x1, y1)
            }
            return Offset(rotated.x * size.width, rotated.y * size.height)
        }

        for ((a, b) in ALL_POSE_CONNECTIONS) {
            val pa = points[a] ?: continue
            val pb = points[b] ?: continue
            drawLine(
                color = Color(0xFF00E676),
                start = transform(pa),
                end = transform(pb),
                strokeWidth = 4.dp.toPx(),
            )
        }

        for (landmarkType in ALL_POSE_LANDMARK_TYPES) {
            val p = points[landmarkType] ?: continue
            drawCircle(
                color = Color(0xFF00E676),
                radius = 3.5.dp.toPx(),
                center = transform(p),
            )
        }
    }
}

private fun startCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    cameraExecutor: ExecutorService,
    poseDetector: PoseDetector,
    posePointsState: MutableState<Map<Int, NormalizedPosePoint>>,
    cameraFrameState: MutableState<Bitmap?>,
    settings: CameraSettings,
) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val detectBusy = AtomicBoolean(false)

    cameraProviderFuture.addListener(
        {
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            val mainExecutor = ContextCompat.getMainExecutor(context)

            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                if (!detectBusy.compareAndSet(false, true)) {
                    imageProxy.close()
                    return@setAnalyzer
                }

                val frame = imageProxy.toDisplayBitmap(settings)
                imageProxy.close()

                if (frame == null) {
                    detectBusy.set(false)
                    return@setAnalyzer
                }

                val input = InputImage.fromBitmap(frame, 0)
                poseDetector.process(input)
                    .addOnSuccessListener(cameraExecutor) { pose ->
                        val points = poseToNormalizedPoints(
                            pose = pose,
                            width = frame.width,
                            height = frame.height,
                        )
                        val renderedFrame = frame.copy(Bitmap.Config.ARGB_8888, true)
                        drawStyledPose(renderedFrame, pose)
                        mainExecutor.execute {
                            posePointsState.value = points
                            cameraFrameState.value = renderedFrame
                        }
                    }
                    .addOnFailureListener(cameraExecutor) {
                        mainExecutor.execute {
                            posePointsState.value = emptyMap()
                            cameraFrameState.value = frame
                        }
                    }
                    .addOnCompleteListener(cameraExecutor) {
                        detectBusy.set(false)
                    }
            }

            val cameraSelector = if (settings.useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                analysis,
            )
        },
        ContextCompat.getMainExecutor(context),
    )
}

private fun ImageProxy.toDisplayBitmap(settings: CameraSettings): Bitmap? {
    val source = image ?: return null
    val nv21 = source.toNv21()
    val out = ByteArrayOutputStream()
    YuvImage(nv21, ImageFormat.NV21, source.width, source.height, null).compressToJpeg(
        Rect(0, 0, source.width, source.height),
        82,
        out,
    )
    val decoded = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size()) ?: return null
    val sensorAligned = decoded.transform(
        rotationDegrees = imageInfo.rotationDegrees,
        mirror = false,
    )
    return sensorAligned.transform(
        rotationDegrees = settings.rotationDegrees,
        mirror = settings.mirrorPreview,
    )
}

private fun Image.toNv21(): ByteArray {
    val yPlane = planes[0]
    val uPlane = planes[1]
    val vPlane = planes[2]
    val yBuffer = yPlane.buffer
    val uBuffer = uPlane.buffer
    val vBuffer = vPlane.buffer
    val ySize = width * height
    val output = ByteArray(ySize + ySize / 2)

    var outputOffset = 0
    for (row in 0 until height) {
        val rowOffset = row * yPlane.rowStride
        for (col in 0 until width) {
            output[outputOffset++] = yBuffer.get(rowOffset + col * yPlane.pixelStride)
        }
    }

    val chromaHeight = height / 2
    val chromaWidth = width / 2
    for (row in 0 until chromaHeight) {
        val uRowOffset = row * uPlane.rowStride
        val vRowOffset = row * vPlane.rowStride
        for (col in 0 until chromaWidth) {
            val uIndex = uRowOffset + col * uPlane.pixelStride
            val vIndex = vRowOffset + col * vPlane.pixelStride
            output[outputOffset++] = vBuffer.get(vIndex)
            output[outputOffset++] = uBuffer.get(uIndex)
        }
    }

    return output
}

private fun Bitmap.transform(rotationDegrees: Int, mirror: Boolean): Bitmap {
    val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
    if (normalizedRotation == 0 && !mirror) return this
    val matrix = Matrix()
    matrix.postRotate(normalizedRotation.toFloat())
    if (mirror) {
        matrix.postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun drawStyledPose(bitmap: Bitmap, pose: Pose) {
    val canvas = AndroidCanvas(bitmap)
    val scale = (minOf(bitmap.width, bitmap.height) / 720f).coerceIn(0.75f, 1.8f)
    val outlinePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
        strokeWidth = 9f * scale
        color = AndroidColor.argb(170, 4, 8, 18)
    }
    val linePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
        strokeWidth = 5f * scale
    }
    val jointOutlinePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
        color = AndroidColor.argb(190, 4, 8, 18)
    }
    val jointPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }

    fun point(type: Int): PoseLandmark? {
        return pose.getPoseLandmark(type)?.takeIf { it.inFrameLikelihood >= MIN_DRAW_LIKELIHOOD }
    }

    for ((a, b) in DISPLAY_POSE_CONNECTIONS) {
        val pa = point(a) ?: continue
        val pb = point(b) ?: continue
        val start = pa.position
        val end = pb.position
        canvas.drawLine(start.x, start.y, end.x, end.y, outlinePaint)
        linePaint.color = poseLineColor(a, b)
        canvas.drawLine(start.x, start.y, end.x, end.y, linePaint)
    }

    for (type in DISPLAY_POSE_JOINTS) {
        val landmark = point(type) ?: continue
        val p = landmark.position
        canvas.drawCircle(p.x, p.y, 7.5f * scale, jointOutlinePaint)
        jointPaint.color = poseJointColor(type)
        canvas.drawCircle(p.x, p.y, 4.8f * scale, jointPaint)
    }
}

private fun poseLineColor(a: Int, b: Int): Int {
    return when {
        a.isLeftPoseType() || b.isLeftPoseType() -> AndroidColor.rgb(64, 224, 255)
        a.isRightPoseType() || b.isRightPoseType() -> AndroidColor.rgb(255, 184, 77)
        else -> AndroidColor.rgb(245, 248, 255)
    }
}

private fun poseJointColor(type: Int): Int {
    return when {
        type.isLeftPoseType() -> AndroidColor.rgb(64, 224, 255)
        type.isRightPoseType() -> AndroidColor.rgb(255, 184, 77)
        else -> AndroidColor.rgb(245, 248, 255)
    }
}

private fun Int.isLeftPoseType(): Boolean {
    return this == PoseLandmark.LEFT_SHOULDER ||
        this == PoseLandmark.LEFT_ELBOW ||
        this == PoseLandmark.LEFT_WRIST ||
        this == PoseLandmark.LEFT_HIP ||
        this == PoseLandmark.LEFT_KNEE ||
        this == PoseLandmark.LEFT_ANKLE
}

private fun Int.isRightPoseType(): Boolean {
    return this == PoseLandmark.RIGHT_SHOULDER ||
        this == PoseLandmark.RIGHT_ELBOW ||
        this == PoseLandmark.RIGHT_WRIST ||
        this == PoseLandmark.RIGHT_HIP ||
        this == PoseLandmark.RIGHT_KNEE ||
        this == PoseLandmark.RIGHT_ANKLE
}

private fun poseToNormalizedPoints(
    pose: Pose,
    width: Int,
    height: Int,
): Map<Int, NormalizedPosePoint> {
    if (width <= 0 || height <= 0) return emptyMap()

    val result = LinkedHashMap<Int, NormalizedPosePoint>(ALL_POSE_LANDMARK_TYPES.size)
    for (t in ALL_POSE_LANDMARK_TYPES) {
        val lm = pose.getPoseLandmark(t) ?: continue
        val p = lm.position
        result[t] = NormalizedPosePoint(
            x = (p.x / width).coerceIn(0f, 1f),
            y = (p.y / height).coerceIn(0f, 1f),
            score = lm.inFrameLikelihood,
        )
    }
    return result
}

private fun calculateJumpingJackMetrics(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): JumpingJackMetrics {
    if (points.isEmpty()) {
        return JumpingJackMetrics()
    }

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
    ).all { it.score > 0.35f }

    if (!poseVisible) {
        return JumpingJackMetrics(poseVisible = false)
    }

    val centerX = (
        leftShoulder.x + rightShoulder.x +
            leftHip.x + rightHip.x
        ) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull() ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY

    val zoneCenterX = 0.5f
    val zoneTop = 0.19f
    val zoneBottom = 0.81f
    val zoneWidth = 0.58f
    val readyInZone = bodyHeight in 0.45f..0.88f &&
        abs(centerX - zoneCenterX) < zoneWidth / 4f &&
        topY > zoneTop &&
        bottomY < zoneBottom

    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.08f)
    val ankleDistance = abs(leftAnkle.x - rightAnkle.x)
    val wristsAboveShoulder = leftWrist.y < leftShoulder.y && rightWrist.y < rightShoulder.y
    val wristsCloseToTop = leftWrist.y < topY + 0.12f && rightWrist.y < topY + 0.12f
    val armsRaised = wristsAboveShoulder && wristsCloseToTop
    val legsApart = ankleDistance > shoulderWidth * 1.35f

    return JumpingJackMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        armsRaised = armsRaised,
        legsApart = legsApart,
    )
}

private fun calculateRhythmJumpMetrics(
    points: Map<Int, NormalizedPosePoint>,
    previewSize: IntSize,
): RhythmJumpMetrics {
    if (points.isEmpty()) {
        return RhythmJumpMetrics()
    }

    val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return RhythmJumpMetrics()
    val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return RhythmJumpMetrics()
    val leftHip = points[PoseLandmark.LEFT_HIP] ?: return RhythmJumpMetrics()
    val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return RhythmJumpMetrics()
    val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return RhythmJumpMetrics()
    val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return RhythmJumpMetrics()
    val nose = points[PoseLandmark.NOSE]

    val poseVisible = listOf(
        leftShoulder,
        rightShoulder,
        leftHip,
        rightHip,
        leftAnkle,
        rightAnkle,
    ).all { it.score > 0.35f }

    if (!poseVisible) {
        return RhythmJumpMetrics(poseVisible = false)
    }

    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull() ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY

    val zoneCenterX = 0.5f
    val zoneTop = 0.19f
    val zoneBottom = 0.81f
    val zoneWidth = 0.58f
    val readyInZone = bodyHeight in 0.45f..0.88f &&
        abs(centerX - zoneCenterX) < zoneWidth / 4f &&
        topY > zoneTop &&
        bottomY < zoneBottom &&
        previewSize.width > 0 &&
        previewSize.height > 0

    val averageFootY = (leftAnkle.y + rightAnkle.y) / 2f
    val averageFootX = (leftAnkle.x + rightAnkle.x) / 2f
    val stanceWidth = abs(leftAnkle.x - rightAnkle.x)

    val currentPattern = when {
        averageFootX < 0.38f -> RhythmStepPattern.LEFT
        averageFootX > 0.62f -> RhythmStepPattern.RIGHT
        stanceWidth > 0.28f -> RhythmStepPattern.APART
        stanceWidth < 0.14f -> RhythmStepPattern.TOGETHER
        else -> RhythmStepPattern.TOGETHER
    }

    return RhythmJumpMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        averageFootY = averageFootY,
        leftFootX = leftAnkle.x,
        rightFootX = rightAnkle.x,
        currentPattern = currentPattern,
    )
}

private fun patternLabel(pattern: RhythmStepPattern): String {
    return when (pattern) {
        RhythmStepPattern.LEFT -> "左移"
        RhythmStepPattern.RIGHT -> "右移"
        RhythmStepPattern.TOGETHER -> "并步"
        RhythmStepPattern.APART -> "分步"
    }
}

private fun matchesRhythmTarget(
    pattern: RhythmStepPattern,
    leftFootX: Float,
    rightFootX: Float,
    halfWidth: Float,
): Boolean {
    fun inRange(x: Float, center: Float): Boolean = x in (center - halfWidth)..(center + halfWidth)

    return when (pattern) {
        RhythmStepPattern.LEFT -> inRange(leftFootX, RHYTHM_LANE_LEFT_X) && inRange(rightFootX, RHYTHM_LANE_LEFT_X)
        RhythmStepPattern.RIGHT -> inRange(leftFootX, RHYTHM_LANE_RIGHT_X) && inRange(rightFootX, RHYTHM_LANE_RIGHT_X)
        RhythmStepPattern.TOGETHER -> inRange(leftFootX, RHYTHM_LANE_CENTER_X) && inRange(rightFootX, RHYTHM_LANE_CENTER_X)
        RhythmStepPattern.APART -> {
            val direct = inRange(leftFootX, RHYTHM_LANE_LEFT_X) && inRange(rightFootX, RHYTHM_LANE_RIGHT_X)
            val swapped = inRange(leftFootX, RHYTHM_LANE_RIGHT_X) && inRange(rightFootX, RHYTHM_LANE_LEFT_X)
            direct || swapped
        }
    }
}

private fun DrawScope.drawPatternPads(
    pattern: RhythmStepPattern?,
    jumpActive: Boolean,
    hitLineY: Float,
    padSize: Float,
) {
    val padCenterY = (hitLineY + padSize * 0.75f).coerceIn(padSize, size.height - padSize)
    val strokeWidth = 4.dp.toPx()

    fun drawPad(centerXRatio: Float, highlighted: Boolean) {
        val centerX = size.width * centerXRatio
        val topLeft = Offset(centerX - padSize / 2f, padCenterY - padSize / 2f)
        val baseAlpha = if (highlighted) 0.52f else 0.22f
        val fillColor = Color(0xFF1E293B).copy(alpha = baseAlpha)
        drawRoundRect(
            color = fillColor,
            topLeft = topLeft,
            size = Size(padSize, padSize),
            cornerRadius = CornerRadius(padSize * 0.18f),
        )
        val outlineColor = when {
            highlighted && jumpActive -> Color(0xFF22C55E)
            highlighted -> Color(0xFFFACC15)
            else -> Color(0x55FFFFFF)
        }
        drawRoundRect(
            color = outlineColor,
            topLeft = topLeft,
            size = Size(padSize, padSize),
            cornerRadius = CornerRadius(padSize * 0.18f),
            style = Stroke(width = strokeWidth),
        )
    }

    val highlightLeft = pattern == RhythmStepPattern.LEFT || pattern == RhythmStepPattern.APART
    val highlightCenter = pattern == RhythmStepPattern.TOGETHER
    val highlightRight = pattern == RhythmStepPattern.RIGHT || pattern == RhythmStepPattern.APART

    drawPad(RHYTHM_LANE_LEFT_X, highlightLeft)
    drawPad(RHYTHM_LANE_CENTER_X, highlightCenter)
    drawPad(RHYTHM_LANE_RIGHT_X, highlightRight)
}

private fun DrawScope.drawPatternBlocks(
    pattern: RhythmStepPattern,
    centerY: Float,
    blockSize: Float,
    alpha: Float,
) {
    val fill = when (pattern) {
        RhythmStepPattern.LEFT -> Color(0xFF38BDF8)
        RhythmStepPattern.RIGHT -> Color(0xFFF97316)
        RhythmStepPattern.TOGETHER -> Color(0xFFA855F7)
        RhythmStepPattern.APART -> Color(0xFF22C55E)
    }.copy(alpha = alpha.coerceIn(0f, 1f))

    val outline = Color(0xE6FFFFFF).copy(alpha = alpha.coerceIn(0f, 1f))
    val strokeWidth = 4.dp.toPx()

    val centers = when (pattern) {
        RhythmStepPattern.LEFT -> listOf(RHYTHM_LANE_LEFT_X)
        RhythmStepPattern.RIGHT -> listOf(RHYTHM_LANE_RIGHT_X)
        RhythmStepPattern.TOGETHER -> listOf(RHYTHM_LANE_CENTER_X)
        RhythmStepPattern.APART -> listOf(RHYTHM_LANE_LEFT_X, RHYTHM_LANE_RIGHT_X)
    }

    for (xRatio in centers) {
        val centerX = size.width * xRatio
        val topLeft = Offset(centerX - blockSize / 2f, centerY - blockSize / 2f)
        drawRoundRect(
            color = fill,
            topLeft = topLeft,
            size = Size(blockSize, blockSize),
            cornerRadius = CornerRadius(blockSize * 0.18f),
        )
        drawRoundRect(
            color = outline,
            topLeft = topLeft,
            size = Size(blockSize, blockSize),
            cornerRadius = CornerRadius(blockSize * 0.18f),
            style = Stroke(width = strokeWidth),
        )
    }
}
