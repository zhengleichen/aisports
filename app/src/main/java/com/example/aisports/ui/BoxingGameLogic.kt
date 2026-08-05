package com.example.aisports.ui

import com.example.aisports.NormalizedPosePoint
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.sqrt
import kotlin.random.Random

internal data class BoxingTarget(
    val id: Long,
    val x: Float,
    val y: Float,
    val spawnedAtMs: Long,
    val progress: Float = 0f,
)

internal data class BoxingStats(
    val score: Int = 0,
    val hits: Int = 0,
    val misses: Int = 0,
    val leftPunches: Int = 0,
    val rightPunches: Int = 0,
    val maxCombo: Int = 0,
)

internal data class BoxingPoseStatus(
    val ready: Boolean = false,
    val visible: Boolean = false,
)

internal data class BoxingImpact(
    val x: Float,
    val y: Float,
    val alpha: Float = 1f,
)

internal data class BoxingGameSnapshot(
    val targets: List<BoxingTarget> = emptyList(),
    val stats: BoxingStats = BoxingStats(),
    val currentCombo: Int = 0,
    val poseStatus: BoxingPoseStatus = BoxingPoseStatus(),
    val impact: BoxingImpact? = null,
    val feedback: String? = null,
)

internal class BoxingGameEngine(
    private val random: Random = Random.Default,
) {
    private enum class PunchHand {
        LEFT,
        RIGHT,
    }

    private data class HeadAnchor(
        val centerX: Float,
        val noseY: Float,
        val shoulderY: Float,
        val shoulderWidth: Float,
    )

    private data class HandPoint(
        val x: Float,
        val y: Float,
        val timestampMs: Long,
    )

    private data class HandMotion(
        val start: HandPoint,
        val end: HandPoint,
        val speed: Float,
    )

    private data class PoseAnalysis(
        val status: BoxingPoseStatus,
        val leftMotion: HandMotion?,
        val rightMotion: HandMotion?,
    )

    private val targets = mutableListOf<BoxingTarget>()
    private var stats = BoxingStats()
    private var currentCombo = 0
    private var nextTargetId = 1L
    private var nextSpawnAtMs = FIRST_TARGET_MS
    private var previousLeftWrist: HandPoint? = null
    private var previousRightWrist: HandPoint? = null
    private var latestHeadAnchor: HeadAnchor? = null
    private var poseStatus = BoxingPoseStatus()
    private var impact: BoxingImpact? = null
    private var impactExpiresAtMs = 0L
    private var feedback: String? = null
    private var feedbackExpiresAtMs = 0L

    fun reset(): BoxingGameSnapshot {
        targets.clear()
        stats = BoxingStats()
        currentCombo = 0
        nextTargetId = 1L
        nextSpawnAtMs = FIRST_TARGET_MS
        previousLeftWrist = null
        previousRightWrist = null
        latestHeadAnchor = null
        poseStatus = BoxingPoseStatus()
        impact = null
        impactExpiresAtMs = 0L
        feedback = null
        feedbackExpiresAtMs = 0L
        return snapshot()
    }

    fun advance(sessionElapsedMs: Long): BoxingGameSnapshot {
        if (targets.isEmpty() && sessionElapsedMs >= nextSpawnAtMs) {
            spawnTarget(nextSpawnAtMs)
            nextSpawnAtMs = NO_TARGET_SCHEDULED
        }

        var missed = 0
        val iterator = targets.listIterator()
        while (iterator.hasNext()) {
            val target = iterator.next()
            val progress = (sessionElapsedMs - target.spawnedAtMs) / TARGET_LIFETIME_MS.toFloat()
            if (progress >= 1f) {
                iterator.remove()
                missed += 1
            } else {
                iterator.set(target.copy(progress = progress.coerceIn(0f, 1f)))
            }
        }
        if (missed > 0) {
            stats = stats.copy(misses = stats.misses + missed)
            currentCombo = 0
            feedback = "漏掉"
            feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
            spawnTarget(sessionElapsedMs)
        }
        if (feedback != null && sessionElapsedMs >= feedbackExpiresAtMs) {
            feedback = null
        }
        val currentImpact = impact
        if (currentImpact != null) {
            val alpha = ((impactExpiresAtMs - sessionElapsedMs) / IMPACT_DURATION_MS.toFloat())
                .coerceIn(0f, 1f)
            impact = if (alpha > 0f) currentImpact.copy(alpha = alpha) else null
        }
        return snapshot()
    }

    fun updatePose(
        points: Map<Int, NormalizedPosePoint>,
        sessionElapsedMs: Long,
    ): BoxingGameSnapshot {
        val analysis = analyzePose(points, sessionElapsedMs)
        poseStatus = analysis.status

        val target = targets.firstOrNull()
        if (target != null && target.progress >= ACTIVE_PROGRESS) {
            val punchHand = when {
                motionHitsTarget(analysis.leftMotion, target) -> PunchHand.LEFT
                motionHitsTarget(analysis.rightMotion, target) -> PunchHand.RIGHT
                else -> null
            }
            if (punchHand != null) resolveHit(target, punchHand, sessionElapsedMs)
        }
        return snapshot()
    }

    internal fun addTargetForTest(target: BoxingTarget) {
        targets.clear()
        targets += target
        nextSpawnAtMs = NO_TARGET_SCHEDULED
    }

    private fun spawnTarget(spawnedAtMs: Long) {
        val head = latestHeadAnchor
        val centerX = head?.centerX ?: 0.50f
        val noseY = head?.noseY ?: 0.22f
        val shoulderY = head?.shoulderY ?: 0.34f
        val shoulderWidth = head?.shoulderWidth ?: 0.18f
        val side = if (random.nextBoolean()) -1f else 1f
        val horizontalOffset = shoulderWidth * (0.55f + random.nextFloat() * 0.35f)
        val headHeight = (shoulderY - noseY).coerceIn(0.06f, 0.24f)
        val verticalOffset = headHeight * (-0.20f + random.nextFloat() * 0.90f)
        targets += BoxingTarget(
            id = nextTargetId++,
            x = (centerX + side * horizontalOffset).coerceIn(0.10f, 0.90f),
            y = (noseY + verticalOffset).coerceIn(0.08f, 0.48f),
            spawnedAtMs = spawnedAtMs,
        )
    }

    private fun resolveHit(
        target: BoxingTarget,
        punchHand: PunchHand,
        sessionElapsedMs: Long,
    ) {
        targets.removeAll { it.id == target.id }
        val comboBonus = minOf(currentCombo, 10) * COMBO_BONUS
        val points = HIT_SCORE + comboBonus
        currentCombo += 1
        stats = stats.copy(
            score = stats.score + points,
            hits = stats.hits + 1,
            leftPunches = stats.leftPunches + if (punchHand == PunchHand.LEFT) 1 else 0,
            rightPunches = stats.rightPunches + if (punchHand == PunchHand.RIGHT) 1 else 0,
            maxCombo = maxOf(stats.maxCombo, currentCombo),
        )
        feedback = "\u547D\u4E2D +$points"
        feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
        impact = BoxingImpact(target.x, target.y)
        impactExpiresAtMs = sessionElapsedMs + IMPACT_DURATION_MS
        spawnTarget(sessionElapsedMs)
    }

    private fun motionHitsTarget(motion: HandMotion?, target: BoxingTarget): Boolean {
        if (motion == null) return false
        val distance = pointDistance(motion.start, motion.end)
        val fastEnough = distance >= MIN_PUNCH_DISTANCE && motion.speed >= MIN_PUNCH_SPEED
        if (!fastEnough) return false
        val hitRadius = TARGET_HIT_RADIUS + target.progress * TARGET_GROWTH_PADDING
        return segmentIntersectsCircle(
            startX = motion.start.x,
            startY = motion.start.y,
            endX = motion.end.x,
            endY = motion.end.y,
            centerX = target.x,
            centerY = target.y,
            radius = hitRadius,
        )
    }

    private fun analyzePose(
        points: Map<Int, NormalizedPosePoint>,
        timestampMs: Long,
    ): PoseAnalysis {
        val nose = points[PoseLandmark.NOSE] ?: return invisiblePose()
        val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return invisiblePose()
        val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return invisiblePose()
        val leftElbow = points[PoseLandmark.LEFT_ELBOW] ?: return invisiblePose()
        val rightElbow = points[PoseLandmark.RIGHT_ELBOW] ?: return invisiblePose()
        val leftWrist = points[PoseLandmark.LEFT_WRIST] ?: return invisiblePose()
        val rightWrist = points[PoseLandmark.RIGHT_WRIST] ?: return invisiblePose()
        val leftHip = points[PoseLandmark.LEFT_HIP] ?: return invisiblePose()
        val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return invisiblePose()
        val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return invisiblePose()
        val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return invisiblePose()
        val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return invisiblePose()
        val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return invisiblePose()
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
        if (required.any { it.score <= MIN_LANDMARK_SCORE }) return invisiblePose()

        val shoulderCenterX = (leftShoulder.x + rightShoulder.x) / 2f
        val shoulderCenterY = (leftShoulder.y + rightShoulder.y) / 2f
        val hipCenterX = (leftHip.x + rightHip.x) / 2f
        val centerX = (shoulderCenterX + hipCenterX) / 2f
        val bodyHeight = maxOf(leftAnkle.y, rightAnkle.y) - nose.y
        val ready = bodyHeight in 0.40f..0.92f &&
            centerX in 0.24f..0.76f &&
            nose.y > 0.03f &&
            maxOf(leftAnkle.y, rightAnkle.y) < 0.98f

        latestHeadAnchor = HeadAnchor(
            centerX = (nose.x * 2f + shoulderCenterX) / 3f,
            noseY = nose.y,
            shoulderY = shoulderCenterY,
            shoulderWidth = kotlin.math.abs(leftShoulder.x - rightShoulder.x)
                .coerceIn(0.10f, 0.35f),
        )

        val currentLeft = HandPoint(leftWrist.x, leftWrist.y, timestampMs)
        val currentRight = HandPoint(rightWrist.x, rightWrist.y, timestampMs)
        val leftMotion = buildMotion(previousLeftWrist, currentLeft)
        val rightMotion = buildMotion(previousRightWrist, currentRight)
        previousLeftWrist = currentLeft
        previousRightWrist = currentRight
        return PoseAnalysis(
            status = BoxingPoseStatus(
                ready = ready,
                visible = true,
            ),
            leftMotion = leftMotion,
            rightMotion = rightMotion,
        )
    }

    private fun invisiblePose(): PoseAnalysis {
        previousLeftWrist = null
        previousRightWrist = null
        return PoseAnalysis(BoxingPoseStatus(), null, null)
    }

    private fun buildMotion(previous: HandPoint?, current: HandPoint): HandMotion? {
        if (previous == null) return null
        val deltaMs = (current.timestampMs - previous.timestampMs).coerceAtLeast(1L)
        val speed = pointDistance(previous, current) / (deltaMs / 1000f)
        return HandMotion(previous, current, speed)
    }

    private fun pointDistance(first: HandPoint, second: HandPoint): Float {
        val dx = second.x - first.x
        val dy = second.y - first.y
        return sqrt(dx * dx + dy * dy)
    }

    private fun snapshot() = BoxingGameSnapshot(
        targets = targets.toList(),
        stats = stats,
        currentCombo = currentCombo,
        poseStatus = poseStatus,
        impact = impact,
        feedback = feedback,
    )

    private companion object {
        const val MIN_LANDMARK_SCORE = 0.25f
        const val FIRST_TARGET_MS = 700L
        const val NO_TARGET_SCHEDULED = Long.MAX_VALUE
        const val TARGET_LIFETIME_MS = 2_500L
        const val ACTIVE_PROGRESS = 0.22f
        const val TARGET_HIT_RADIUS = 0.085f
        const val TARGET_GROWTH_PADDING = 0.035f
        const val MIN_PUNCH_DISTANCE = 0.018f
        const val MIN_PUNCH_SPEED = 0.32f
        const val HIT_SCORE = 100
        const val COMBO_BONUS = 10
        const val FEEDBACK_DURATION_MS = 620L
        const val IMPACT_DURATION_MS = 430L
    }
}
