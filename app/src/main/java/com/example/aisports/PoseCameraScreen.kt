package com.example.aisports

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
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
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import kotlinx.coroutines.delay
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt
import kotlin.random.Random

data class NormalizedPosePoint(
    val x: Float,
    val y: Float,
    val score: Float,
)

data class CameraSettings(
    val useFrontCamera: Boolean = true,
    val rotationDegrees: Int = 0,
    val mirrorPreview: Boolean = false,
)

data class JumpingJackMetrics(
    val readyInZone: Boolean = false,
    val poseVisible: Boolean = false,
    val armsRaised: Boolean = false,
    val legsApart: Boolean = false,
)

data class SquatMetrics(
    val readyInZone: Boolean = false,
    val poseVisible: Boolean = false,
    val kneeAngle: Float = 180f,
    val isSquatting: Boolean = false,
    val isStanding: Boolean = false,
)

data class JumpRopeMetrics(
    val readyInZone: Boolean = false,
    val poseVisible: Boolean = false,
    val leftFootY: Float = 0f,
    val rightFootY: Float = 0f,
    val bodyHeight: Float = 0f,
    val feetAligned: Boolean = false,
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

enum class ScreenRoute {
    HOME,
    JUMPING_JACK,
    SQUAT,
    JUMP_ROPE,
    RHYTHM_JUMP,
}

private enum class JumpingJackPhase {
    CLOSED,
    OPEN,
}

private enum class SquatPhase {
    STANDING,
    SQUATTING,
}

private enum class JumpRopePhase {
    GROUNDED,
    AIRBORNE,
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

private const val CAMERA_LOG_TAG = "PoseCamera"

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

internal class SquatCounter(
    private val stableFramesRequired: Int = 4,
) {
    private var currentPhase = SquatPhase.STANDING
    private var squatStableFrames = 0
    private var standingStableFrames = 0

    fun update(metrics: SquatMetrics): Int {
        if (!metrics.poseVisible) {
            squatStableFrames = 0
            standingStableFrames = 0
            return 0
        }

        return when (currentPhase) {
            SquatPhase.STANDING -> {
                standingStableFrames = 0
                if (metrics.isSquatting) {
                    squatStableFrames += 1
                    if (squatStableFrames >= stableFramesRequired) {
                        currentPhase = SquatPhase.SQUATTING
                        squatStableFrames = 0
                    }
                } else {
                    squatStableFrames = 0
                }
                0
            }

            SquatPhase.SQUATTING -> {
                squatStableFrames = 0
                if (metrics.isStanding) {
                    standingStableFrames += 1
                    if (standingStableFrames >= stableFramesRequired) {
                        currentPhase = SquatPhase.STANDING
                        standingStableFrames = 0
                        1
                    } else {
                        0
                    }
                } else {
                    standingStableFrames = 0
                    0
                }
            }
        }
    }
}

internal class JumpRopeCounter(
    private val stableFramesRequired: Int = 2,
    private val minLiftRatio: Float = 0.025f,
    private val landingRatio: Float = 0.012f,
) {
    private var currentPhase = JumpRopePhase.GROUNDED
    private var leftGroundY: Float? = null
    private var rightGroundY: Float? = null
    private var airborneStableFrames = 0
    private var groundedStableFrames = 0

    fun update(metrics: JumpRopeMetrics): Int {
        if (!metrics.poseVisible || metrics.bodyHeight <= 0f) {
            reset()
            return 0
        }

        val currentLeftGround = leftGroundY
        val currentRightGround = rightGroundY
        if (currentLeftGround == null || currentRightGround == null) {
            leftGroundY = metrics.leftFootY
            rightGroundY = metrics.rightFootY
            return 0
        }

        val liftThreshold = maxOf(metrics.bodyHeight * minLiftRatio, 0.008f)
        val landingThreshold = maxOf(metrics.bodyHeight * landingRatio, 0.004f)
        val leftLift = currentLeftGround - metrics.leftFootY
        val rightLift = currentRightGround - metrics.rightFootY
        val bothFeetAirborne = metrics.feetAligned &&
            leftLift >= liftThreshold &&
            rightLift >= liftThreshold
        val bothFeetGrounded = metrics.leftFootY >= currentLeftGround - landingThreshold &&
            metrics.rightFootY >= currentRightGround - landingThreshold

        return when (currentPhase) {
            JumpRopePhase.GROUNDED -> {
                groundedStableFrames = 0
                if (bothFeetAirborne) {
                    airborneStableFrames += 1
                    if (airborneStableFrames >= stableFramesRequired) {
                        currentPhase = JumpRopePhase.AIRBORNE
                        airborneStableFrames = 0
                    }
                } else {
                    airborneStableFrames = 0
                    if (leftLift < liftThreshold && rightLift < liftThreshold) {
                        leftGroundY = smoothGroundLevel(currentLeftGround, metrics.leftFootY)
                        rightGroundY = smoothGroundLevel(currentRightGround, metrics.rightFootY)
                    }
                }
                0
            }

            JumpRopePhase.AIRBORNE -> {
                airborneStableFrames = 0
                if (bothFeetGrounded) {
                    groundedStableFrames += 1
                    if (groundedStableFrames >= stableFramesRequired) {
                        currentPhase = JumpRopePhase.GROUNDED
                        groundedStableFrames = 0
                        leftGroundY = metrics.leftFootY
                        rightGroundY = metrics.rightFootY
                        1
                    } else {
                        0
                    }
                } else {
                    groundedStableFrames = 0
                    0
                }
            }
        }
    }

    private fun smoothGroundLevel(previous: Float, current: Float): Float {
        return previous * 0.85f + current * 0.15f
    }

    private fun reset() {
        currentPhase = JumpRopePhase.GROUNDED
        leftGroundY = null
        rightGroundY = null
        airborneStableFrames = 0
        groundedStableFrames = 0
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
            onSquatClick = { currentRoute = ScreenRoute.SQUAT },
            onJumpRopeClick = { currentRoute = ScreenRoute.JUMP_ROPE },
            onRhythmJumpClick = { currentRoute = ScreenRoute.RHYTHM_JUMP },
        )

        ScreenRoute.JUMPING_JACK -> JumpingJackScreen(
            modifier = modifier,
            onBackClick = { currentRoute = ScreenRoute.HOME },
        )

        ScreenRoute.SQUAT -> SquatScreen(
            modifier = modifier,
            onBackClick = { currentRoute = ScreenRoute.HOME },
        )

        ScreenRoute.JUMP_ROPE -> JumpRopeScreen(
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
    onSquatClick: () -> Unit,
    onJumpRopeClick: () -> Unit,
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
                title = "深蹲",
                desc = "正对镜头完成下蹲和站起，系统自动识别并计数",
                onClick = onSquatClick,
            )
            Spacer(modifier = Modifier.height(14.dp))
            EntryRow(
                title = "跳绳",
                desc = "正对镜头连续双脚起跳，每次稳定落地后自动计数",
                onClick = onJumpRopeClick,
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
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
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
            settings = cameraSettings,
        )
    }

    LaunchedEffect(metrics.readyInZone) {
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
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = cameraSettings.rotationDegrees.toFloat()
                            scaleX = if (cameraSettings.mirrorPreview) -1f else 1f
                        },
                    factory = { previewView },
                )
                PoseOverlay(points = posePointsState.value)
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
private fun SquatScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraSettings by remember { mutableStateOf(CameraSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var trainingStage by remember { mutableStateOf(TrainingStage.WAITING) }
    var squatCount by rememberSaveable { mutableIntStateOf(0) }

    val counter = remember { SquatCounter() }
    val metrics = remember(posePointsState.value, previewSize) {
        calculateSquatMetrics(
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
            settings = cameraSettings,
        )
    }

    LaunchedEffect(metrics.readyInZone) {
        if (trainingStage == TrainingStage.COUNTING) {
            return@LaunchedEffect
        }

        if (metrics.readyInZone && trainingStage == TrainingStage.WAITING) {
            trainingStage = TrainingStage.COUNTING_DOWN
            countdown = 3
            repeat(3) { index ->
                countdown = 3 - index
                delay(1000)
                if (!calculateSquatMetrics(posePointsState.value, previewSize).readyInZone) {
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
        squatCount += counter.update(metrics)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            TrainingTopBar(
                title = "深蹲",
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
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = cameraSettings.rotationDegrees.toFloat()
                            scaleX = if (cameraSettings.mirrorPreview) -1f else 1f
                        },
                    factory = { previewView },
                )
                PoseOverlay(points = posePointsState.value)
            }

            SquatInfoPanel(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                count = squatCount,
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
private fun JumpRopeScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraSettings by remember { mutableStateOf(CameraSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var trainingStage by remember { mutableStateOf(TrainingStage.WAITING) }
    var jumpRopeCount by rememberSaveable { mutableIntStateOf(0) }

    val counter = remember { JumpRopeCounter() }
    val metrics = remember(posePointsState.value, previewSize) {
        calculateJumpRopeMetrics(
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
            settings = cameraSettings,
        )
    }

    LaunchedEffect(metrics.readyInZone) {
        if (trainingStage == TrainingStage.COUNTING) {
            return@LaunchedEffect
        }

        if (metrics.readyInZone && trainingStage == TrainingStage.WAITING) {
            trainingStage = TrainingStage.COUNTING_DOWN
            countdown = 3
            repeat(3) { index ->
                countdown = 3 - index
                delay(1000)
                if (!calculateJumpRopeMetrics(posePointsState.value, previewSize).readyInZone) {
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
        jumpRopeCount += counter.update(metrics)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            TrainingTopBar(
                title = "跳绳",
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
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = cameraSettings.rotationDegrees.toFloat()
                            scaleX = if (cameraSettings.mirrorPreview) -1f else 1f
                        },
                    factory = { previewView },
                )
                PoseOverlay(points = posePointsState.value)
            }

            JumpRopeInfoPanel(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                count = jumpRopeCount,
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
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    val poseDetector = remember {
        PoseDetection.getClient(
            AccuratePoseDetectorOptions.Builder()
                .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose { poseDetector.close() }
    }

    val posePointsState = remember { mutableStateOf<Map<Int, NormalizedPosePoint>>(emptyMap()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var cameraSettings by remember { mutableStateOf(CameraSettings()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var countdown by rememberSaveable { mutableIntStateOf(3) }
    var trainingStage by remember { mutableStateOf(TrainingStage.WAITING) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var combo by rememberSaveable { mutableIntStateOf(0) }
    var timeLeftSec by rememberSaveable { mutableIntStateOf(60) }
    var showResultDialog by remember { mutableStateOf(false) }
    var restartToken by remember { mutableIntStateOf(0) }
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
        val jumpThreshold = 0.020f
        val landThreshold = 0.010f
        if (!jumpActive) {
            baselineFootY = currentBaseline + (currentY - currentBaseline) * 0.08f
            if (lift > jumpThreshold && trainingStage == TrainingStage.COUNTING) {
                jumpActive = true
            }
        } else if (lift < landThreshold) {
            jumpActive = false
        }
    }

    LaunchedEffect(metrics.readyInZone, restartToken) {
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
        val jumpHitThreshold = 0.018f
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
                val isMatched = currentMetrics.poseVisible &&
                    currentMetrics.currentPattern == currentNote.pattern &&
                    latestJumpLift.value >= jumpHitThreshold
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
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = cameraSettings.rotationDegrees.toFloat()
                            scaleX = if (cameraSettings.mirrorPreview) -1f else 1f
                        },
                    factory = { previewView },
                )
                PoseOverlay(points = posePointsState.value)
            }

            RhythmJumpOverlay(
                modifier = Modifier.fillMaxSize(),
                notes = notes,
                currentPattern = metrics.currentPattern,
                jumpActive = jumpLift >= 0.018f,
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
                TextButton(
                    onClick = {
                        showResultDialog = false
                        restartToken += 1
                    },
                ) {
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
            val statusText = when {
                !metrics.poseVisible -> "状态：未检测到完整人体"
                trainingStage == TrainingStage.WAITING && !metrics.readyInZone ->
                    "状态：请完整站入框内"
                trainingStage == TrainingStage.WAITING -> "状态：等待开始"
                trainingStage == TrainingStage.COUNTING_DOWN -> "状态：准备开始"
                else -> "状态：节奏进行中"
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
            .statusBarsPadding()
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
private fun JumpRopeInfoPanel(
    modifier: Modifier = Modifier,
    count: Int,
    metrics: JumpRopeMetrics,
    trainingStage: TrainingStage,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xCC0F172A)),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "跳绳计数：$count",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (metrics.poseVisible) {
                    "双脚状态：${if (metrics.feetAligned) "同步" else "不同步"}"
                } else {
                    "双脚状态：--"
                },
                color = Color(0xFFCBD5E1),
            )
            Spacer(modifier = Modifier.height(4.dp))
            val statusText = when {
                !metrics.poseVisible -> "请保证肩、髋、膝和双脚都在画面中"
                trainingStage == TrainingStage.WAITING && !metrics.readyInZone ->
                    "请正对镜头并自然站入提示区域"
                trainingStage == TrainingStage.COUNTING_DOWN -> "请双脚落地站稳，准备开始"
                trainingStage == TrainingStage.COUNTING && !metrics.feetAligned ->
                    "请保持双脚同步起跳"
                trainingStage == TrainingStage.COUNTING -> "开始跳绳，稳定落地后自动计数"
                else -> "准备开始"
            }
            Text(
                text = statusText,
                color = if (metrics.poseVisible) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
            )
        }
    }
}

@Composable
private fun SquatInfoPanel(
    modifier: Modifier = Modifier,
    count: Int,
    metrics: SquatMetrics,
    trainingStage: TrainingStage,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xCC0F172A)),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "深蹲计数：$count",
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (metrics.poseVisible) {
                    "膝关节角度：${metrics.kneeAngle.toInt()}°"
                } else {
                    "膝关节角度：--"
                },
                color = Color(0xFFCBD5E1),
            )
            Spacer(modifier = Modifier.height(4.dp))
            val statusText = when {
                !metrics.poseVisible -> "请保证肩、髋、膝和脚踝都在画面中"
                trainingStage == TrainingStage.WAITING && !metrics.readyInZone ->
                    "请正对镜头并站进提示区域"
                trainingStage == TrainingStage.COUNTING_DOWN -> "请保持站立，准备开始"
                trainingStage == TrainingStage.COUNTING && metrics.isSquatting ->
                    "下蹲到位，请站起来"
                trainingStage == TrainingStage.COUNTING && metrics.isStanding ->
                    "请开始下蹲"
                trainingStage == TrainingStage.COUNTING -> "继续完成动作"
                else -> "准备开始"
            }
            Text(
                text = statusText,
                color = if (metrics.poseVisible) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
            )
        }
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
            val statusText = when {
                !metrics.poseVisible -> "状态：未检测到完整人体"
                trainingStage == TrainingStage.WAITING && !metrics.readyInZone ->
                    "状态：请完整站入框内"
                trainingStage == TrainingStage.WAITING -> "状态：等待开始"
                trainingStage == TrainingStage.COUNTING_DOWN -> "状态：倒计时中"
                else -> "状态：已开始计数"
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
            Spacer(modifier = Modifier.height(4.dp))
            val actionText = when {
                !metrics.poseVisible -> "未识别"
                metrics.armsRaised && metrics.legsApart -> "张开"
                !metrics.armsRaised && !metrics.legsApart -> "并拢"
                else -> "动作过渡中"
            }
            Text(
                text = "动作状态：$actionText",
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
            val rectWidth = size.width * 0.72f
            val rectHeight = size.height * 0.78f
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
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        fun transform(p: NormalizedPosePoint): Offset {
            return Offset(p.x * size.width, p.y * size.height)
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

                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    detectBusy.set(false)
                    return@setAnalyzer
                }

                val rotationDegrees = imageProxy.imageInfo.rotationDegrees
                val imageWidth = if (rotationDegrees % 180 == 0) imageProxy.width else imageProxy.height
                val imageHeight = if (rotationDegrees % 180 == 0) imageProxy.height else imageProxy.width

                try {
                    val input = InputImage.fromMediaImage(mediaImage, rotationDegrees)
                    poseDetector.process(input)
                        .addOnSuccessListener { pose ->
                            val points = poseToNormalizedPoints(
                                pose = pose,
                                width = imageWidth,
                                height = imageHeight,
                            )
                            posePointsState.value = transformPosePointsForPreview(points, settings)
                        }
                        .addOnFailureListener { error ->
                            Log.w(CAMERA_LOG_TAG, "Pose detection failed", error)
                            posePointsState.value = emptyMap()
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                            detectBusy.set(false)
                        }
                } catch (error: Exception) {
                    Log.e(CAMERA_LOG_TAG, "Unable to process camera frame", error)
                    imageProxy.close()
                    detectBusy.set(false)
                    mainExecutor.execute { posePointsState.value = emptyMap() }
                }
            }

            val cameraSelector = if (settings.useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    analysis,
                )
            } catch (error: Exception) {
                Log.e(CAMERA_LOG_TAG, "Unable to bind camera", error)
                analysis.clearAnalyzer()
            }
        },
        ContextCompat.getMainExecutor(context),
    )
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

private fun transformPosePointsForPreview(
    points: Map<Int, NormalizedPosePoint>,
    settings: CameraSettings,
): Map<Int, NormalizedPosePoint> {
    val shouldMirror = settings.useFrontCamera.xor(settings.mirrorPreview)
    val rotation = ((settings.rotationDegrees % 360) + 360) % 360
    if (!shouldMirror && rotation == 0) return points

    return points.mapValues { (_, point) ->
        val mirroredX = if (shouldMirror) 1f - point.x else point.x
        val transformed = when (rotation) {
            90 -> Offset(1f - point.y, mirroredX)
            180 -> Offset(1f - mirroredX, 1f - point.y)
            270 -> Offset(point.y, 1f - mirroredX)
            else -> Offset(mirroredX, point.y)
        }
        point.copy(x = transformed.x, y = transformed.y)
    }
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
    ).all { it.score > 0.25f }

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
    val zoneTop = 0.08f
    val zoneBottom = 0.94f
    val zoneWidth = 0.72f
    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - zoneCenterX) < zoneWidth * 0.38f &&
        topY > zoneTop &&
        bottomY < zoneBottom &&
        previewSize.width > 0 &&
        previewSize.height > 0

    val shoulderWidth = abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.08f)
    val ankleDistance = abs(leftAnkle.x - rightAnkle.x)
    val raisedMargin = bodyHeight * 0.04f
    val armsRaised = leftWrist.y < leftShoulder.y - raisedMargin &&
        rightWrist.y < rightShoulder.y - raisedMargin
    val legsApartThreshold = maxOf(shoulderWidth * 1.05f, bodyHeight * 0.20f)
    val legsApart = ankleDistance > legsApartThreshold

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
    if (points.isEmpty()) {
        return SquatMetrics()
    }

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

    if (!poseVisible) {
        return SquatMetrics(poseVisible = false)
    }

    val leftKneeAngle = calculateAngleDegrees(leftHip, leftKnee, leftAnkle)
    val rightKneeAngle = calculateAngleDegrees(rightHip, rightKnee, rightAnkle)
    val kneeAngle = (leftKneeAngle + rightKneeAngle) / 2f

    val centerX = (
        leftShoulder.x + rightShoulder.x +
            leftHip.x + rightHip.x
        ) / 4f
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
    if (points.isEmpty()) {
        return JumpRopeMetrics()
    }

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

    if (!poseVisible) {
        return JumpRopeMetrics(poseVisible = false)
    }

    val centerX = (
        leftShoulder.x + rightShoulder.x +
            leftHip.x + rightHip.x
        ) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull()
        ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY
    val leftKneeAngle = calculateAngleDegrees(leftHip, leftKnee, leftAnkle)
    val rightKneeAngle = calculateAngleDegrees(rightHip, rightKnee, rightAnkle)
    val isStanding = (leftKneeAngle + rightKneeAngle) / 2f >= 145f
    val feetAligned = abs(leftAnkle.y - rightAnkle.y) <= maxOf(bodyHeight * 0.06f, 0.02f)

    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - 0.5f) < 0.72f * 0.38f &&
        topY > 0.08f &&
        bottomY < 0.94f &&
        isStanding &&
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

internal fun calculateAngleDegrees(
    first: NormalizedPosePoint,
    middle: NormalizedPosePoint,
    last: NormalizedPosePoint,
): Float {
    val firstX = first.x - middle.x
    val firstY = first.y - middle.y
    val lastX = last.x - middle.x
    val lastY = last.y - middle.y
    val firstLengthSquared = firstX * firstX + firstY * firstY
    val lastLengthSquared = lastX * lastX + lastY * lastY
    if (firstLengthSquared <= 0.000001f || lastLengthSquared <= 0.000001f) {
        return 180f
    }

    val cosine = (
        (firstX * lastX + firstY * lastY) /
            sqrt(firstLengthSquared * lastLengthSquared)
        ).coerceIn(-1f, 1f)
    return Math.toDegrees(acos(cosine).toDouble()).toFloat()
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
    ).all { it.score > 0.25f }

    if (!poseVisible) {
        return RhythmJumpMetrics(poseVisible = false)
    }

    val centerX = (leftShoulder.x + rightShoulder.x + leftHip.x + rightHip.x) / 4f
    val topY = listOfNotNull(nose?.y, leftShoulder.y, rightShoulder.y).minOrNull() ?: leftShoulder.y
    val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
    val bodyHeight = bottomY - topY

    val zoneCenterX = 0.5f
    val zoneTop = 0.08f
    val zoneBottom = 0.94f
    val zoneWidth = 0.72f
    val readyInZone = bodyHeight in 0.35f..0.86f &&
        abs(centerX - zoneCenterX) < zoneWidth * 0.38f &&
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
        stanceWidth > 0.24f -> RhythmStepPattern.APART
        stanceWidth < 0.18f -> RhythmStepPattern.TOGETHER
        else -> null
    }

    return RhythmJumpMetrics(
        readyInZone = readyInZone,
        poseVisible = true,
        averageFootY = averageFootY,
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
