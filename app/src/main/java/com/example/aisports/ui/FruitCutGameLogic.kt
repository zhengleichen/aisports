package com.example.aisports.ui

import com.example.aisports.NormalizedPosePoint
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class FruitObjectType {
    APPLE,
    TANGERINE,
    WATERMELON,
    BANANA,
    BOMB,
}

internal val FruitObjectType.spawnRadius: Float
    get() = when (this) {
        FruitObjectType.APPLE -> 0.057f
        FruitObjectType.TANGERINE -> 0.050f
        FruitObjectType.WATERMELON -> 0.068f
        FruitObjectType.BANANA -> 0.063f
        FruitObjectType.BOMB -> 0.062f
    }

internal enum class FruitCutHand {
    LEFT,
    RIGHT,
}

internal enum class SwipeDirection {
    HORIZONTAL,
    VERTICAL,
    DIAGONAL,
}

internal data class FruitCutPoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long,
)

internal data class FlyingFruit(
    val id: Long,
    val type: FruitObjectType,
    val x: Float,
    val y: Float,
    val radius: Float,
    val velocityX: Float,
    val velocityY: Float,
    val rotationDegrees: Float,
    val rotationSpeed: Float,
)

internal data class CutFruitHalf(
    val id: Long,
    val type: FruitObjectType,
    val side: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val velocityX: Float,
    val velocityY: Float,
    val rotationDegrees: Float,
    val rotationSpeed: Float,
    val cutAngleDegrees: Float,
    val ageSeconds: Float = 0f,
)

internal data class JuiceParticle(
    val id: Long,
    val type: FruitObjectType,
    val x: Float,
    val y: Float,
    val radius: Float,
    val velocityX: Float,
    val velocityY: Float,
    val ageSeconds: Float = 0f,
    val lifetimeSeconds: Float,
) {
    val alpha: Float
        get() = (1f - ageSeconds / lifetimeSeconds).coerceIn(0f, 1f)
}

internal data class FruitCutStats(
    val leftHandHits: Int = 0,
    val rightHandHits: Int = 0,
    val horizontalSwipes: Int = 0,
    val verticalSwipes: Int = 0,
    val diagonalSwipes: Int = 0,
    val maxCombo: Int = 0,
    val bombHits: Int = 0,
    val score: Int = 0,
) {
    val totalFruitHits: Int
        get() = leftHandHits + rightHandHits
}

internal data class FruitCutGameSnapshot(
    val objects: List<FlyingFruit> = emptyList(),
    val cutHalves: List<CutFruitHalf> = emptyList(),
    val juiceParticles: List<JuiceParticle> = emptyList(),
    val leftTrail: List<FruitCutPoint> = emptyList(),
    val rightTrail: List<FruitCutPoint> = emptyList(),
    val stats: FruitCutStats = FruitCutStats(),
    val currentCombo: Int = 0,
    val feedback: String? = null,
    val sliceSoundEventCount: Int = 0,
)

internal class FruitCutGameEngine(
    private val random: Random = Random.Default,
) {
    private data class HandTracker(
        val trail: ArrayDeque<FruitCutPoint> = ArrayDeque(),
        var previous: FruitCutPoint? = null,
        var gestureStart: FruitCutPoint? = null,
        var gestureEnd: FruitCutPoint? = null,
        var lastFastMoveMs: Long = 0L,
        var fruitHitDuringGesture: Boolean = false,
    )

    private val objects = mutableListOf<FlyingFruit>()
    private val cutHalves = mutableListOf<CutFruitHalf>()
    private val juiceParticles = mutableListOf<JuiceParticle>()
    private val leftTracker = HandTracker()
    private val rightTracker = HandTracker()
    private var stats = FruitCutStats()
    private var currentCombo = 0
    private var lastFruitHitMs = Long.MIN_VALUE
    private var nextObjectId = 1L
    private var nextEffectId = 1L
    private var spawnElapsedSeconds = 0f
    private var nextSpawnSeconds = 0.35f
    private var feedback: String? = null
    private var feedbackExpiresAtMs = 0L
    private var sliceSoundEventCount = 0

    fun reset(): FruitCutGameSnapshot {
        objects.clear()
        cutHalves.clear()
        juiceParticles.clear()
        clearTracker(leftTracker)
        clearTracker(rightTracker)
        stats = FruitCutStats()
        currentCombo = 0
        lastFruitHitMs = Long.MIN_VALUE
        nextObjectId = 1L
        nextEffectId = 1L
        spawnElapsedSeconds = 0f
        nextSpawnSeconds = 0.35f
        feedback = null
        feedbackExpiresAtMs = 0L
        sliceSoundEventCount = 0
        return snapshot()
    }

    fun advance(deltaSeconds: Float, timestampMs: Long): FruitCutGameSnapshot {
        val safeDelta = deltaSeconds.coerceIn(0f, 0.05f)
        for (index in objects.indices) {
            val item = objects[index]
            objects[index] = item.copy(
                x = item.x + item.velocityX * safeDelta,
                y = item.y + item.velocityY * safeDelta,
                velocityY = item.velocityY + GRAVITY * safeDelta,
                rotationDegrees = item.rotationDegrees + item.rotationSpeed * safeDelta,
            )
        }
        objects.removeAll { it.y - it.radius > 1.18f || it.x < -0.18f || it.x > 1.18f }
        for (index in cutHalves.indices) {
            val half = cutHalves[index]
            cutHalves[index] = half.copy(
                x = half.x + half.velocityX * safeDelta,
                y = half.y + half.velocityY * safeDelta,
                velocityY = half.velocityY + EFFECT_GRAVITY * safeDelta,
                rotationDegrees = half.rotationDegrees + half.rotationSpeed * safeDelta,
                ageSeconds = half.ageSeconds + safeDelta,
            )
        }
        cutHalves.removeAll {
            it.ageSeconds >= HALF_LIFETIME_SECONDS || it.y - it.radius > 1.2f
        }
        for (index in juiceParticles.indices) {
            val particle = juiceParticles[index]
            juiceParticles[index] = particle.copy(
                x = particle.x + particle.velocityX * safeDelta,
                y = particle.y + particle.velocityY * safeDelta,
                velocityY = particle.velocityY + PARTICLE_GRAVITY * safeDelta,
                ageSeconds = particle.ageSeconds + safeDelta,
            )
        }
        juiceParticles.removeAll {
            it.ageSeconds >= it.lifetimeSeconds || it.y > 1.15f
        }

        spawnElapsedSeconds += safeDelta
        if (spawnElapsedSeconds >= nextSpawnSeconds && objects.size < MAX_OBJECTS) {
            spawnElapsedSeconds = 0f
            nextSpawnSeconds = random.nextFloat().let { 0.62f + it * 0.34f }
            spawnObject()
        }

        trimTrail(leftTracker, timestampMs)
        trimTrail(rightTracker, timestampMs)
        maybeFinishIdleGesture(leftTracker, timestampMs)
        maybeFinishIdleGesture(rightTracker, timestampMs)
        if (currentCombo > 0 && timestampMs - lastFruitHitMs > COMBO_WINDOW_MS) {
            currentCombo = 0
        }
        if (feedback != null && timestampMs >= feedbackExpiresAtMs) {
            feedback = null
        }
        return snapshot()
    }

    fun updatePose(
        points: Map<Int, NormalizedPosePoint>,
        timestampMs: Long,
    ): FruitCutGameSnapshot {
        val shoulderWidth = calculateShoulderWidth(points)
        updateHand(
            hand = FruitCutHand.LEFT,
            point = points[PoseLandmark.LEFT_WRIST],
            tracker = leftTracker,
            shoulderWidth = shoulderWidth,
            timestampMs = timestampMs,
        )
        updateHand(
            hand = FruitCutHand.RIGHT,
            point = points[PoseLandmark.RIGHT_WRIST],
            tracker = rightTracker,
            shoulderWidth = shoulderWidth,
            timestampMs = timestampMs,
        )
        return snapshot()
    }

    fun finishPendingGestures(): FruitCutGameSnapshot {
        finishGesture(leftTracker)
        finishGesture(rightTracker)
        return snapshot()
    }

    internal fun addObjectForTest(item: FlyingFruit) {
        objects += item
    }

    private fun updateHand(
        hand: FruitCutHand,
        point: NormalizedPosePoint?,
        tracker: HandTracker,
        shoulderWidth: Float,
        timestampMs: Long,
    ) {
        if (point == null || point.score <= MIN_LANDMARK_SCORE) {
            finishGesture(tracker)
            tracker.previous = null
            tracker.trail.clear()
            return
        }

        val current = FruitCutPoint(point.x, point.y, timestampMs)
        val previous = tracker.previous
        tracker.previous = current
        tracker.trail.addLast(current)
        trimTrail(tracker, timestampMs)
        if (previous == null) return

        val deltaMs = (current.timestampMs - previous.timestampMs).coerceAtLeast(1L)
        val distance = pointDistance(previous, current)
        val speed = distance / (deltaMs / 1000f)
        val fastEnough = distance >= maxOf(shoulderWidth * 0.035f, 0.006f) &&
            speed >= maxOf(shoulderWidth * 1.05f, 0.20f)

        if (!fastEnough) {
            maybeFinishIdleGesture(tracker, timestampMs)
            return
        }

        if (tracker.gestureStart == null ||
            timestampMs - tracker.gestureStart!!.timestampMs > MAX_GESTURE_MS
        ) {
            finishGesture(tracker)
            tracker.gestureStart = previous
        }
        tracker.gestureEnd = current
        tracker.lastFastMoveMs = timestampMs

        val hitObjects = objects.filter {
            it.velocityY >= 0f && segmentIntersectsCircle(
                startX = previous.x,
                startY = previous.y,
                endX = current.x,
                endY = current.y,
                centerX = it.x,
                centerY = it.y,
                radius = it.radius + HIT_PADDING,
            )
        }
        if (hitObjects.isEmpty()) return

        for (item in hitObjects) {
            objects.removeAll { it.id == item.id }
            if (item.type == FruitObjectType.BOMB) {
                stats = stats.copy(
                    bombHits = stats.bombHits + 1,
                    score = (stats.score - BOMB_PENALTY).coerceAtLeast(0),
                )
                currentCombo = 0
                feedback = "炸弹 -$BOMB_PENALTY"
                feedbackExpiresAtMs = timestampMs + FEEDBACK_DURATION_MS
            } else {
                createCutEffects(item, previous, current)
                sliceSoundEventCount += 1
                if (timestampMs - lastFruitHitMs > COMBO_WINDOW_MS) {
                    currentCombo = 0
                }
                currentCombo += 1
                lastFruitHitMs = timestampMs
                stats = stats.copy(
                    leftHandHits = stats.leftHandHits + if (hand == FruitCutHand.LEFT) 1 else 0,
                    rightHandHits = stats.rightHandHits + if (hand == FruitCutHand.RIGHT) 1 else 0,
                    maxCombo = maxOf(stats.maxCombo, currentCombo),
                    score = stats.score + FRUIT_SCORE,
                )
                tracker.fruitHitDuringGesture = true
                feedback = if (currentCombo >= 2) "${currentCombo} 连击" else "+$FRUIT_SCORE"
                feedbackExpiresAtMs = timestampMs + FEEDBACK_DURATION_MS
            }
        }
    }

    private fun maybeFinishIdleGesture(tracker: HandTracker, timestampMs: Long) {
        if (tracker.gestureStart != null &&
            timestampMs - tracker.lastFastMoveMs >= GESTURE_IDLE_MS
        ) {
            finishGesture(tracker)
        }
    }

    private fun finishGesture(tracker: HandTracker) {
        val start = tracker.gestureStart
        val end = tracker.gestureEnd
        if (tracker.fruitHitDuringGesture && start != null && end != null) {
            stats = when (classifySwipeDirection(end.x - start.x, end.y - start.y)) {
                SwipeDirection.HORIZONTAL -> stats.copy(
                    horizontalSwipes = stats.horizontalSwipes + 1,
                )
                SwipeDirection.VERTICAL -> stats.copy(
                    verticalSwipes = stats.verticalSwipes + 1,
                )
                SwipeDirection.DIAGONAL -> stats.copy(
                    diagonalSwipes = stats.diagonalSwipes + 1,
                )
            }
        }
        tracker.gestureStart = null
        tracker.gestureEnd = null
        tracker.lastFastMoveMs = 0L
        tracker.fruitHitDuringGesture = false
    }

    private fun spawnObject() {
        val type = if (random.nextFloat() < BOMB_CHANCE) {
            FruitObjectType.BOMB
        } else {
            when (random.nextInt(4)) {
                0 -> FruitObjectType.APPLE
                1 -> FruitObjectType.TANGERINE
                2 -> FruitObjectType.WATERMELON
                else -> FruitObjectType.BANANA
            }
        }
        val startX = 0.13f + random.nextFloat() * 0.74f
        val horizontalVelocity = (0.5f - startX) * 0.22f +
            (random.nextFloat() - 0.5f) * 0.16f
        objects += FlyingFruit(
            id = nextObjectId++,
            type = type,
            x = startX,
            y = 1.08f,
            radius = type.spawnRadius,
            velocityX = horizontalVelocity,
            velocityY = -(1.05f + random.nextFloat() * 0.20f),
            rotationDegrees = random.nextFloat() * 360f,
            rotationSpeed = (random.nextFloat() - 0.5f) * 190f,
        )
    }

    private fun createCutEffects(
        item: FlyingFruit,
        start: FruitCutPoint,
        end: FruitCutPoint,
    ) {
        val swipeX = end.x - start.x
        val swipeY = end.y - start.y
        val swipeLength = sqrt(swipeX * swipeX + swipeY * swipeY).coerceAtLeast(0.0001f)
        val normalX = -swipeY / swipeLength
        val normalY = swipeX / swipeLength
        val cutAngleDegrees = Math.toDegrees(
            atan2(swipeY.toDouble(), swipeX.toDouble()),
        ).toFloat()

        for (side in listOf(-1, 1)) {
            cutHalves += CutFruitHalf(
                id = nextEffectId++,
                type = item.type,
                side = side,
                x = item.x + normalX * side * 0.008f,
                y = item.y + normalY * side * 0.008f,
                radius = item.radius,
                velocityX = item.velocityX + normalX * side * 0.24f,
                velocityY = item.velocityY + normalY * side * 0.24f - 0.08f,
                rotationDegrees = item.rotationDegrees,
                rotationSpeed = item.rotationSpeed + side * 260f,
                cutAngleDegrees = cutAngleDegrees,
            )
        }

        repeat(PARTICLE_COUNT) {
            val angle = random.nextFloat() * (PI.toFloat() * 2f)
            val speed = 0.10f + random.nextFloat() * 0.34f
            juiceParticles += JuiceParticle(
                id = nextEffectId++,
                type = item.type,
                x = item.x,
                y = item.y,
                radius = 0.003f + random.nextFloat() * 0.005f,
                velocityX = cos(angle) * speed + item.velocityX * 0.35f,
                velocityY = sin(angle) * speed + item.velocityY * 0.20f - 0.08f,
                lifetimeSeconds = 0.34f + random.nextFloat() * 0.34f,
            )
        }
    }

    private fun calculateShoulderWidth(points: Map<Int, NormalizedPosePoint>): Float {
        val left = points[PoseLandmark.LEFT_SHOULDER]
        val right = points[PoseLandmark.RIGHT_SHOULDER]
        if (left == null || right == null ||
            left.score <= MIN_LANDMARK_SCORE || right.score <= MIN_LANDMARK_SCORE
        ) {
            return DEFAULT_SHOULDER_WIDTH
        }
        return pointDistance(
            FruitCutPoint(left.x, left.y, 0L),
            FruitCutPoint(right.x, right.y, 0L),
        ).coerceIn(0.12f, 0.42f)
    }

    private fun trimTrail(tracker: HandTracker, timestampMs: Long) {
        while (tracker.trail.isNotEmpty() &&
            timestampMs - tracker.trail.first().timestampMs > TRAIL_DURATION_MS
        ) {
            tracker.trail.removeFirst()
        }
    }

    private fun clearTracker(tracker: HandTracker) {
        tracker.trail.clear()
        tracker.previous = null
        tracker.gestureStart = null
        tracker.gestureEnd = null
        tracker.lastFastMoveMs = 0L
        tracker.fruitHitDuringGesture = false
    }

    private fun snapshot() = FruitCutGameSnapshot(
        objects = objects.toList(),
        cutHalves = cutHalves.toList(),
        juiceParticles = juiceParticles.toList(),
        leftTrail = leftTracker.trail.toList(),
        rightTrail = rightTracker.trail.toList(),
        stats = stats,
        currentCombo = currentCombo,
        feedback = feedback,
        sliceSoundEventCount = sliceSoundEventCount,
    )

    private companion object {
        const val MIN_LANDMARK_SCORE = 0.25f
        const val DEFAULT_SHOULDER_WIDTH = 0.22f
        const val GRAVITY = 0.92f
        const val EFFECT_GRAVITY = 1.16f
        const val PARTICLE_GRAVITY = 0.72f
        const val HALF_LIFETIME_SECONDS = 1.05f
        const val PARTICLE_COUNT = 18
        const val HIT_PADDING = 0.014f
        const val BOMB_CHANCE = 0.13f
        const val MAX_OBJECTS = 7
        const val FRUIT_SCORE = 10
        const val BOMB_PENALTY = 30
        const val COMBO_WINDOW_MS = 1_000L
        const val GESTURE_IDLE_MS = 130L
        const val MAX_GESTURE_MS = 700L
        const val TRAIL_DURATION_MS = 220L
        const val FEEDBACK_DURATION_MS = 650L
    }
}

internal fun classifySwipeDirection(deltaX: Float, deltaY: Float): SwipeDirection {
    val horizontal = abs(deltaX)
    val vertical = abs(deltaY)
    return when {
        horizontal >= vertical * 1.5f -> SwipeDirection.HORIZONTAL
        vertical >= horizontal * 1.5f -> SwipeDirection.VERTICAL
        else -> SwipeDirection.DIAGONAL
    }
}

internal fun segmentIntersectsCircle(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    centerX: Float,
    centerY: Float,
    radius: Float,
): Boolean {
    val segmentX = endX - startX
    val segmentY = endY - startY
    val lengthSquared = segmentX * segmentX + segmentY * segmentY
    if (lengthSquared <= 0.000001f) {
        val dx = startX - centerX
        val dy = startY - centerY
        return dx * dx + dy * dy <= radius * radius
    }
    val projection = (
        (centerX - startX) * segmentX + (centerY - startY) * segmentY
        ) / lengthSquared
    val clamped = projection.coerceIn(0f, 1f)
    val closestX = startX + segmentX * clamped
    val closestY = startY + segmentY * clamped
    val dx = closestX - centerX
    val dy = closestY - centerY
    return dx * dx + dy * dy <= radius * radius
}

private fun pointDistance(first: FruitCutPoint, second: FruitCutPoint): Float {
    val dx = second.x - first.x
    val dy = second.y - first.y
    return sqrt(dx * dx + dy * dy)
}
