package com.example.aisports.ui

import com.example.aisports.NormalizedPosePoint
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class SpaceDodgeTargetType {
    LEFT_ASTEROID,
    RIGHT_ASTEROID,
    CEILING_LASER,
    FLOOR_LASER,
}

internal data class SpaceDodgeTarget(
    val id: Long,
    val type: SpaceDodgeTargetType,
    val x: Float,
    val y: Float,
    val spawnedAtMs: Long,
    val progress: Float = 0f,
)

internal data class SpaceDodgeStats(
    val score: Int = 0,
    val hits: Int = 0,
    val misses: Int = 0,
    val leftDodges: Int = 0,
    val rightDodges: Int = 0,
    val ducks: Int = 0,
    val jumps: Int = 0,
    val maxCombo: Int = 0,
)

internal data class SpaceDodgePoseStatus(
    val ready: Boolean = false,
    val visible: Boolean = false,
    val dodgingLeft: Boolean = false,
    val dodgingRight: Boolean = false,
    val ducking: Boolean = false,
    val jumping: Boolean = false,
)

internal data class SpaceDodgeImpact(
    val x: Float,
    val y: Float,
    val type: SpaceDodgeTargetType,
    val successful: Boolean,
    val alpha: Float = 1f,
)

internal data class SpaceDodgeGameSnapshot(
    val targets: List<SpaceDodgeTarget> = emptyList(),
    val stats: SpaceDodgeStats = SpaceDodgeStats(),
    val currentCombo: Int = 0,
    val poseStatus: SpaceDodgePoseStatus = SpaceDodgePoseStatus(),
    val impact: SpaceDodgeImpact? = null,
    val feedback: String? = null,
    val elapsedMs: Long = 0L,
    val recognizedTargetIds: Set<Long> = emptySet(),
)

internal class SpaceDodgeGameEngine(
    private val random: Random = Random.Default,
) {
    private val targets = mutableListOf<SpaceDodgeTarget>()
    private var stats = SpaceDodgeStats()
    private var currentCombo = 0
    private var nextTargetId = 1L
    private var nextSpawnAtMs = FIRST_TARGET_MS
    private var poseStatus = SpaceDodgePoseStatus()
    private var neutralCenterX: Float? = null
    private var baselineNoseY: Float? = null
    private var baselineAnkleY: Float? = null
    private var impact: SpaceDodgeImpact? = null
    private var impactExpiresAtMs = 0L
    private var feedback: String? = null
    private var feedbackExpiresAtMs = 0L
    private var elapsedMs = 0L
    private val recognizedTargetIds = mutableSetOf<Long>()

    fun reset(): SpaceDodgeGameSnapshot {
        targets.clear()
        stats = SpaceDodgeStats()
        currentCombo = 0
        nextTargetId = 1L
        nextSpawnAtMs = FIRST_TARGET_MS
        poseStatus = SpaceDodgePoseStatus()
        neutralCenterX = null
        baselineNoseY = null
        baselineAnkleY = null
        impact = null
        impactExpiresAtMs = 0L
        feedback = null
        feedbackExpiresAtMs = 0L
        elapsedMs = 0L
        recognizedTargetIds.clear()
        return snapshot()
    }

    fun advance(sessionElapsedMs: Long): SpaceDodgeGameSnapshot {
        elapsedMs = sessionElapsedMs
        while (sessionElapsedMs >= nextSpawnAtMs) {
            spawnTarget(nextSpawnAtMs)
            nextSpawnAtMs += TARGET_INTERVAL_MS
        }

        val resolved = mutableListOf<SpaceDodgeTarget>()
        targets.indices.forEach { index ->
            val target = targets[index]
            val progress = ((sessionElapsedMs - target.spawnedAtMs) / TARGET_LIFETIME_MS.toFloat())
                .coerceIn(0f, 1f)
            val updated = target.copy(progress = progress)
            targets[index] = updated
            if (progress >= RESOLVE_PROGRESS) resolved += updated
        }
        resolved.forEach { target ->
            resolveTarget(
                target = target,
                successful = target.id in recognizedTargetIds || poseMatches(target.type),
                sessionElapsedMs = sessionElapsedMs,
            )
        }

        if (feedback != null && sessionElapsedMs >= feedbackExpiresAtMs) feedback = null
        impact?.let { current ->
            val alpha = ((impactExpiresAtMs - sessionElapsedMs) / IMPACT_DURATION_MS.toFloat())
                .coerceIn(0f, 1f)
            impact = if (alpha > 0f) current.copy(alpha = alpha) else null
        }
        return snapshot()
    }

    fun updatePose(
        points: Map<Int, NormalizedPosePoint>,
        sessionElapsedMs: Long,
    ): SpaceDodgeGameSnapshot {
        elapsedMs = sessionElapsedMs
        poseStatus = analyzePose(points)
        targets.firstOrNull()?.let { target ->
            val progress = (sessionElapsedMs - target.spawnedAtMs) / TARGET_LIFETIME_MS.toFloat()
            if (progress in RECOGNITION_START_PROGRESS..<RESOLVE_PROGRESS &&
                target.id !in recognizedTargetIds &&
                poseMatches(target.type)
            ) {
                recognizedTargetIds += target.id
                feedback = "已识别"
                feedbackExpiresAtMs = sessionElapsedMs + RECOGNITION_FEEDBACK_DURATION_MS
            }
        }
        return snapshot()
    }

    internal fun addTargetForTest(target: SpaceDodgeTarget) {
        targets += target
    }

    private fun spawnTarget(spawnedAtMs: Long) {
        val type = SpaceDodgeTargetType.entries[random.nextInt(SpaceDodgeTargetType.entries.size)]
        val (x, y) = when (type) {
            SpaceDodgeTargetType.LEFT_ASTEROID -> 0.42f to 0.43f
            SpaceDodgeTargetType.RIGHT_ASTEROID -> 0.58f to 0.43f
            SpaceDodgeTargetType.CEILING_LASER -> 0.50f to 0.34f
            SpaceDodgeTargetType.FLOOR_LASER -> 0.50f to 0.82f
        }
        targets += SpaceDodgeTarget(
            id = nextTargetId++,
            type = type,
            x = x,
            y = y,
            spawnedAtMs = spawnedAtMs,
        )
    }

    private fun poseMatches(type: SpaceDodgeTargetType): Boolean {
        if (!poseStatus.visible) return false
        return when (type) {
            SpaceDodgeTargetType.LEFT_ASTEROID -> poseStatus.dodgingRight
            SpaceDodgeTargetType.RIGHT_ASTEROID -> poseStatus.dodgingLeft
            SpaceDodgeTargetType.CEILING_LASER -> poseStatus.ducking
            SpaceDodgeTargetType.FLOOR_LASER -> poseStatus.jumping
        }
    }

    private fun resolveTarget(
        target: SpaceDodgeTarget,
        successful: Boolean,
        sessionElapsedMs: Long,
    ) {
        targets.removeAll { it.id == target.id }
        recognizedTargetIds.remove(target.id)
        val impactPosition = when (target.type) {
            SpaceDodgeTargetType.LEFT_ASTEROID ->
                lerp(-0.12f, target.x, RESOLVE_PROGRESS) to target.y
            SpaceDodgeTargetType.RIGHT_ASTEROID ->
                lerp(1.12f, target.x, RESOLVE_PROGRESS) to target.y
            SpaceDodgeTargetType.CEILING_LASER ->
                target.x to lerp(0.08f, target.y, RESOLVE_PROGRESS)
            SpaceDodgeTargetType.FLOOR_LASER ->
                target.x to lerp(0.98f, target.y, RESOLVE_PROGRESS)
        }
        impact = SpaceDodgeImpact(
            x = impactPosition.first,
            y = impactPosition.second,
            type = target.type,
            successful = successful,
        )
        impactExpiresAtMs = sessionElapsedMs + IMPACT_DURATION_MS
        if (!successful) {
            currentCombo = 0
            stats = stats.copy(misses = stats.misses + 1)
            feedback = "发生碰撞"
            feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
            return
        }

        val comboBonus = minOf(currentCombo, 10) * COMBO_BONUS
        val points = DODGE_SCORE + comboBonus
        currentCombo += 1
        stats = stats.copy(
            score = stats.score + points,
            hits = stats.hits + 1,
            leftDodges = stats.leftDodges + if (target.type == SpaceDodgeTargetType.RIGHT_ASTEROID) 1 else 0,
            rightDodges = stats.rightDodges + if (target.type == SpaceDodgeTargetType.LEFT_ASTEROID) 1 else 0,
            ducks = stats.ducks + if (target.type == SpaceDodgeTargetType.CEILING_LASER) 1 else 0,
            jumps = stats.jumps + if (target.type == SpaceDodgeTargetType.FLOOR_LASER) 1 else 0,
            maxCombo = maxOf(stats.maxCombo, currentCombo),
        )
        feedback = "${target.type.successLabel} +$points"
        feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
    }

    private fun analyzePose(points: Map<Int, NormalizedPosePoint>): SpaceDodgePoseStatus {
        val nose = points[PoseLandmark.NOSE] ?: return SpaceDodgePoseStatus()
        val leftShoulder = points[PoseLandmark.LEFT_SHOULDER] ?: return SpaceDodgePoseStatus()
        val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER] ?: return SpaceDodgePoseStatus()
        val leftHip = points[PoseLandmark.LEFT_HIP] ?: return SpaceDodgePoseStatus()
        val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return SpaceDodgePoseStatus()
        val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return SpaceDodgePoseStatus()
        val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return SpaceDodgePoseStatus()
        val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return SpaceDodgePoseStatus()
        val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return SpaceDodgePoseStatus()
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
        if (required.any { it.score <= MIN_LANDMARK_SCORE }) return SpaceDodgePoseStatus()

        val shoulderCenterX = (leftShoulder.x + rightShoulder.x) / 2f
        val shoulderCenterY = (leftShoulder.y + rightShoulder.y) / 2f
        val hipCenterX = (leftHip.x + rightHip.x) / 2f
        val centerX = (shoulderCenterX + hipCenterX) / 2f
        val ankleY = (leftAnkle.y + rightAnkle.y) / 2f
        val shoulderWidth = abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.10f)
        val bodyHeight = maxOf(leftAnkle.y, rightAnkle.y) - nose.y
        val ready = bodyHeight in 0.40f..0.92f &&
            centerX in 0.22f..0.78f &&
            nose.y > 0.03f &&
            maxOf(leftAnkle.y, rightAnkle.y) < 0.98f

        val neutralX = neutralCenterX ?: centerX.also { neutralCenterX = it }
        val noseBaseline = baselineNoseY ?: nose.y.also { baselineNoseY = it }
        val ankleBaseline = baselineAnkleY ?: ankleY.also { baselineAnkleY = it }
        val movementX = centerX - neutralX
        val torsoLean = shoulderCenterX - hipCenterX
        val dodgingLeft = movementX < -SIDE_DODGE_DISTANCE || torsoLean < -shoulderWidth * LEAN_RATIO
        val dodgingRight = movementX > SIDE_DODGE_DISTANCE || torsoLean > shoulderWidth * LEAN_RATIO
        val leftKneeAngle = poseAngleDegrees(leftHip, leftKnee, leftAnkle)
        val rightKneeAngle = poseAngleDegrees(rightHip, rightKnee, rightAnkle)
        val ducking = leftKneeAngle <= DUCK_KNEE_ANGLE &&
            rightKneeAngle <= DUCK_KNEE_ANGLE &&
            nose.y > noseBaseline + DUCK_HEAD_DROP
        val jumping = !ducking &&
            ankleY < ankleBaseline - JUMP_ANKLE_RISE &&
            nose.y < noseBaseline - JUMP_HEAD_RISE

        if (!dodgingLeft && !dodgingRight && !ducking && !jumping) {
            neutralCenterX = neutralX * 0.94f + centerX * 0.06f
            baselineNoseY = noseBaseline * 0.96f + nose.y * 0.04f
            baselineAnkleY = ankleBaseline * 0.96f + ankleY * 0.04f
        }
        return SpaceDodgePoseStatus(
            ready = ready,
            visible = true,
            dodgingLeft = dodgingLeft,
            dodgingRight = dodgingRight,
            ducking = ducking,
            jumping = jumping,
        )
    }

    private fun snapshot() = SpaceDodgeGameSnapshot(
        targets = targets.toList(),
        stats = stats,
        currentCombo = currentCombo,
        poseStatus = poseStatus,
        impact = impact,
        feedback = feedback,
        elapsedMs = elapsedMs,
        recognizedTargetIds = recognizedTargetIds.toSet(),
    )

    private companion object {
        const val MIN_LANDMARK_SCORE = 0.25f
        const val FIRST_TARGET_MS = 850L
        const val TARGET_INTERVAL_MS = 1_650L
        const val TARGET_LIFETIME_MS = 2_800L
        const val RECOGNITION_START_PROGRESS = 0.18f
        const val RESOLVE_PROGRESS = 0.86f
        const val SIDE_DODGE_DISTANCE = 0.035f
        const val LEAN_RATIO = 0.20f
        const val DUCK_KNEE_ANGLE = 155f
        const val DUCK_HEAD_DROP = 0.025f
        const val JUMP_ANKLE_RISE = 0.020f
        const val JUMP_HEAD_RISE = 0.008f
        const val DODGE_SCORE = 100
        const val COMBO_BONUS = 10
        const val FEEDBACK_DURATION_MS = 700L
        const val RECOGNITION_FEEDBACK_DURATION_MS = 420L
        const val IMPACT_DURATION_MS = 520L
    }
}

private val SpaceDodgeTargetType.successLabel: String
    get() = when (this) {
        SpaceDodgeTargetType.LEFT_ASTEROID -> "右闪成功"
        SpaceDodgeTargetType.RIGHT_ASTEROID -> "左闪成功"
        SpaceDodgeTargetType.CEILING_LASER -> "下蹲成功"
        SpaceDodgeTargetType.FLOOR_LASER -> "跳跃成功"
    }

private fun lerp(start: Float, end: Float, progress: Float): Float =
    start + (end - start) * progress

private fun poseAngleDegrees(
    first: NormalizedPosePoint,
    vertex: NormalizedPosePoint,
    third: NormalizedPosePoint,
): Float {
    val firstX = first.x - vertex.x
    val firstY = first.y - vertex.y
    val thirdX = third.x - vertex.x
    val thirdY = third.y - vertex.y
    val denominator = sqrt(
        (firstX * firstX + firstY * firstY) *
            (thirdX * thirdX + thirdY * thirdY),
    )
    if (denominator <= 0.000001f) return 180f
    val cosine = ((firstX * thirdX + firstY * thirdY) / denominator).coerceIn(-1f, 1f)
    return Math.toDegrees(acos(cosine).toDouble()).toFloat()
}
