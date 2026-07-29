package com.example.aisports.ui

import com.example.aisports.NormalizedPosePoint
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class RhythmDanceAction {
    LEFT_STEP,
    RIGHT_STEP,
    FEET_APART,
    FEET_TOGETHER,
    LEFT_KNEE_LIFT,
    RIGHT_KNEE_LIFT,
    JUMP,
}

internal enum class RhythmDanceLane {
    LEFT,
    CENTER,
    RIGHT,
}

internal data class RhythmDanceNote(
    val id: Long,
    val action: RhythmDanceAction,
    val lane: RhythmDanceLane,
    val spawnedAtMs: Long,
    val progress: Float = 0f,
)

internal data class RhythmDanceStats(
    val score: Int = 0,
    val hits: Int = 0,
    val misses: Int = 0,
    val maxCombo: Int = 0,
)

internal data class RhythmDancePadState(
    val leftOuter: Boolean = false,
    val leftInner: Boolean = false,
    val rightInner: Boolean = false,
    val rightOuter: Boolean = false,
)

internal data class RhythmDancePoseStatus(
    val ready: Boolean = false,
    val visible: Boolean = false,
    val pads: RhythmDancePadState = RhythmDancePadState(),
)

internal data class RhythmDanceGameSnapshot(
    val notes: List<RhythmDanceNote> = emptyList(),
    val stats: RhythmDanceStats = RhythmDanceStats(),
    val currentCombo: Int = 0,
    val poseStatus: RhythmDancePoseStatus = RhythmDancePoseStatus(),
    val feedback: String? = null,
)

internal class RhythmDanceGameEngine(
    private val random: Random = Random.Default,
) {
    private enum class StanceState {
        TOGETHER,
        APART,
    }

    private data class FootTracker(
        var liftActive: Boolean = false,
        var highKneeTriggered: Boolean = false,
        var suppressStep: Boolean = false,
    )

    private data class PoseAnalysis(
        val status: RhythmDancePoseStatus,
        val actions: List<RhythmDanceAction>,
    )

    private val notes = mutableListOf<RhythmDanceNote>()
    private val leftFoot = FootTracker()
    private val rightFoot = FootTracker()
    private var stats = RhythmDanceStats()
    private var currentCombo = 0
    private var nextNoteId = 1L
    private var nextSpawnAtMs = FIRST_NOTE_MS
    private var generatedStance = StanceState.TOGETHER
    private var observedStance: StanceState? = null
    private var groundBaselineY: Float? = null
    private var jumpActive = false
    private var poseStatus = RhythmDancePoseStatus()
    private var feedback: String? = null
    private var feedbackExpiresAtMs = 0L

    fun reset(): RhythmDanceGameSnapshot {
        notes.clear()
        stats = RhythmDanceStats()
        currentCombo = 0
        nextNoteId = 1L
        nextSpawnAtMs = FIRST_NOTE_MS
        generatedStance = StanceState.TOGETHER
        observedStance = null
        groundBaselineY = null
        jumpActive = false
        resetFoot(leftFoot)
        resetFoot(rightFoot)
        poseStatus = RhythmDancePoseStatus()
        feedback = null
        feedbackExpiresAtMs = 0L
        return snapshot()
    }

    fun advance(sessionElapsedMs: Long): RhythmDanceGameSnapshot {
        while (sessionElapsedMs >= nextSpawnAtMs) {
            spawnNote(nextSpawnAtMs)
            nextSpawnAtMs += NOTE_INTERVAL_MS
        }

        var missed = 0
        val iterator = notes.listIterator()
        while (iterator.hasNext()) {
            val note = iterator.next()
            val progress = (sessionElapsedMs - note.spawnedAtMs) / NOTE_LIFETIME_MS.toFloat()
            if (progress >= 1f) {
                iterator.remove()
                missed += 1
            } else {
                iterator.set(note.copy(progress = progress.coerceIn(0f, 1f)))
            }
        }
        if (missed > 0) {
            stats = stats.copy(misses = stats.misses + missed)
            currentCombo = 0
            feedback = "漏掉"
            feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
        }
        if (feedback != null && sessionElapsedMs >= feedbackExpiresAtMs) {
            feedback = null
        }
        return snapshot()
    }

    fun updatePose(
        points: Map<Int, NormalizedPosePoint>,
        sessionElapsedMs: Long,
    ): RhythmDanceGameSnapshot {
        val analysis = analyzePose(points)
        poseStatus = analysis.status
        val currentNote = notes.firstOrNull()
        if (currentNote != null && currentNote.action in analysis.actions) {
            notes.removeAt(0)
            val comboBonus = minOf(currentCombo, 10) * 10
            currentCombo += 1
            stats = stats.copy(
                score = stats.score + HIT_SCORE + comboBonus,
                hits = stats.hits + 1,
                maxCombo = maxOf(stats.maxCombo, currentCombo),
            )
            feedback = "+${HIT_SCORE + comboBonus}"
            feedbackExpiresAtMs = sessionElapsedMs + FEEDBACK_DURATION_MS
        }
        return snapshot()
    }

    private fun spawnNote(spawnedAtMs: Long) {
        val candidates = when (generatedStance) {
            StanceState.TOGETHER -> listOf(
                RhythmDanceAction.LEFT_STEP,
                RhythmDanceAction.RIGHT_STEP,
                RhythmDanceAction.FEET_APART,
                RhythmDanceAction.LEFT_KNEE_LIFT,
                RhythmDanceAction.RIGHT_KNEE_LIFT,
                RhythmDanceAction.JUMP,
            )
            StanceState.APART -> listOf(
                RhythmDanceAction.LEFT_STEP,
                RhythmDanceAction.RIGHT_STEP,
                RhythmDanceAction.FEET_TOGETHER,
                RhythmDanceAction.LEFT_KNEE_LIFT,
                RhythmDanceAction.RIGHT_KNEE_LIFT,
                RhythmDanceAction.JUMP,
            )
        }
        val action = candidates[random.nextInt(candidates.size)]
        generatedStance = when (action) {
            RhythmDanceAction.FEET_APART -> StanceState.APART
            RhythmDanceAction.FEET_TOGETHER -> StanceState.TOGETHER
            else -> generatedStance
        }
        notes += RhythmDanceNote(
            id = nextNoteId++,
            action = action,
            lane = action.lane,
            spawnedAtMs = spawnedAtMs,
        )
    }

    private fun analyzePose(points: Map<Int, NormalizedPosePoint>): PoseAnalysis {
        val leftShoulder = points[PoseLandmark.LEFT_SHOULDER]
            ?: return invisiblePose()
        val rightShoulder = points[PoseLandmark.RIGHT_SHOULDER]
            ?: return invisiblePose()
        val leftHip = points[PoseLandmark.LEFT_HIP] ?: return invisiblePose()
        val rightHip = points[PoseLandmark.RIGHT_HIP] ?: return invisiblePose()
        val leftKnee = points[PoseLandmark.LEFT_KNEE] ?: return invisiblePose()
        val rightKnee = points[PoseLandmark.RIGHT_KNEE] ?: return invisiblePose()
        val leftAnkle = points[PoseLandmark.LEFT_ANKLE] ?: return invisiblePose()
        val rightAnkle = points[PoseLandmark.RIGHT_ANKLE] ?: return invisiblePose()
        val nose = points[PoseLandmark.NOSE]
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
        if (required.any { it.score <= MIN_LANDMARK_SCORE }) return invisiblePose()

        val shoulderCenterX = (leftShoulder.x + rightShoulder.x) / 2f
        val hipCenterX = (leftHip.x + rightHip.x) / 2f
        val centerX = (shoulderCenterX + hipCenterX) / 2f
        val shoulderCenterY = (leftShoulder.y + rightShoulder.y) / 2f
        val hipCenterY = (leftHip.y + rightHip.y) / 2f
        val topY = minOf(nose?.y ?: shoulderCenterY, shoulderCenterY)
        val bottomY = maxOf(leftAnkle.y, rightAnkle.y)
        val bodyHeight = (bottomY - topY).coerceAtLeast(0.01f)
        val shoulderWidth = abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.08f)
        val ready = bodyHeight in 0.38f..0.88f &&
            centerX in 0.25f..0.75f &&
            topY > 0.04f &&
            bottomY < 0.97f

        val averageAnkleY = (leftAnkle.y + rightAnkle.y) / 2f
        val baseline = groundBaselineY ?: averageAnkleY.also { groundBaselineY = it }
        var leftLift = (baseline - leftAnkle.y).coerceAtLeast(0f)
        var rightLift = (baseline - rightAnkle.y).coerceAtLeast(0f)
        val stepThreshold = maxOf(bodyHeight * 0.025f, 0.012f)
        val landThreshold = maxOf(bodyHeight * 0.012f, 0.006f)
        val jumpThreshold = maxOf(bodyHeight * 0.038f, 0.020f)
        var leftGrounded = leftLift <= landThreshold
        var rightGrounded = rightLift <= landThreshold

        if (leftGrounded && rightGrounded && !jumpActive &&
            !leftFoot.liftActive && !rightFoot.liftActive
        ) {
            groundBaselineY = baseline + (averageAnkleY - baseline) * BASELINE_FOLLOW_RATE
            val updatedBaseline = groundBaselineY ?: baseline
            leftLift = (updatedBaseline - leftAnkle.y).coerceAtLeast(0f)
            rightLift = (updatedBaseline - rightAnkle.y).coerceAtLeast(0f)
            leftGrounded = leftLift <= landThreshold
            rightGrounded = rightLift <= landThreshold
        }

        val actions = mutableListOf<RhythmDanceAction>()
        val feetAligned = abs(leftAnkle.y - rightAnkle.y) <= bodyHeight * 0.08f
        val bothAirborne = leftLift >= jumpThreshold &&
            rightLift >= jumpThreshold &&
            feetAligned
        if (!jumpActive && bothAirborne) {
            jumpActive = true
            leftFoot.liftActive = true
            rightFoot.liftActive = true
            leftFoot.suppressStep = true
            rightFoot.suppressStep = true
            actions += RhythmDanceAction.JUMP
        } else if (jumpActive && leftGrounded && rightGrounded) {
            jumpActive = false
            resetFoot(leftFoot)
            resetFoot(rightFoot)
        }

        if (!jumpActive) {
            val leftKneeAngle = poseAngleDegrees(leftHip, leftKnee, leftAnkle)
            val rightKneeAngle = poseAngleDegrees(rightHip, rightKnee, rightAnkle)
            val leftHighKnee = leftKnee.y <= hipCenterY + bodyHeight * 0.06f &&
                leftLift >= bodyHeight * 0.07f &&
                leftKneeAngle <= HIGH_KNEE_MAX_ANGLE &&
                rightGrounded
            val rightHighKnee = rightKnee.y <= hipCenterY + bodyHeight * 0.06f &&
                rightLift >= bodyHeight * 0.07f &&
                rightKneeAngle <= HIGH_KNEE_MAX_ANGLE &&
                leftGrounded

            if (leftHighKnee && !leftFoot.highKneeTriggered) {
                leftFoot.liftActive = true
                leftFoot.highKneeTriggered = true
                actions += RhythmDanceAction.LEFT_KNEE_LIFT
            }
            if (rightHighKnee && !rightFoot.highKneeTriggered) {
                rightFoot.liftActive = true
                rightFoot.highKneeTriggered = true
                actions += RhythmDanceAction.RIGHT_KNEE_LIFT
            }

            if (leftLift >= stepThreshold && !leftGrounded) leftFoot.liftActive = true
            if (rightLift >= stepThreshold && !rightGrounded) rightFoot.liftActive = true

            if (leftGrounded && leftFoot.liftActive) {
                if (!leftFoot.highKneeTriggered && !leftFoot.suppressStep && rightGrounded) {
                    actions += RhythmDanceAction.LEFT_STEP
                }
                resetFoot(leftFoot)
            }
            if (rightGrounded && rightFoot.liftActive) {
                if (!rightFoot.highKneeTriggered && !rightFoot.suppressStep && leftGrounded) {
                    actions += RhythmDanceAction.RIGHT_STEP
                }
                resetFoot(rightFoot)
            }

            if (leftGrounded && rightGrounded) {
                val stanceRatio = abs(leftAnkle.x - rightAnkle.x) / shoulderWidth
                val nextStance = when {
                    stanceRatio >= APART_STANCE_RATIO -> StanceState.APART
                    stanceRatio <= TOGETHER_STANCE_RATIO -> StanceState.TOGETHER
                    else -> null
                }
                if (nextStance != null) {
                    val previousStance = observedStance
                    if (previousStance == null) {
                        observedStance = nextStance
                    } else if (previousStance != nextStance) {
                        observedStance = nextStance
                        actions += if (nextStance == StanceState.APART) {
                            RhythmDanceAction.FEET_APART
                        } else {
                            RhythmDanceAction.FEET_TOGETHER
                        }
                    }
                }
            }
        }

        val padBoundary = shoulderWidth * 0.52f
        val pads = RhythmDancePadState(
            leftOuter = leftGrounded && leftAnkle.x < hipCenterX - padBoundary,
            leftInner = leftGrounded && leftAnkle.x >= hipCenterX - padBoundary,
            rightInner = rightGrounded && rightAnkle.x <= hipCenterX + padBoundary,
            rightOuter = rightGrounded && rightAnkle.x > hipCenterX + padBoundary,
        )
        return PoseAnalysis(
            status = RhythmDancePoseStatus(
                ready = ready,
                visible = true,
                pads = pads,
            ),
            actions = actions,
        )
    }

    private fun invisiblePose(): PoseAnalysis {
        groundBaselineY = null
        observedStance = null
        jumpActive = false
        resetFoot(leftFoot)
        resetFoot(rightFoot)
        return PoseAnalysis(RhythmDancePoseStatus(), emptyList())
    }

    private fun resetFoot(tracker: FootTracker) {
        tracker.liftActive = false
        tracker.highKneeTriggered = false
        tracker.suppressStep = false
    }

    private fun snapshot() = RhythmDanceGameSnapshot(
        notes = notes.toList(),
        stats = stats,
        currentCombo = currentCombo,
        poseStatus = poseStatus,
        feedback = feedback,
    )

    private companion object {
        const val MIN_LANDMARK_SCORE = 0.25f
        const val BASELINE_FOLLOW_RATE = 0.06f
        const val APART_STANCE_RATIO = 1.28f
        const val TOGETHER_STANCE_RATIO = 0.92f
        const val HIGH_KNEE_MAX_ANGLE = 135f
        const val FIRST_NOTE_MS = 470L
        const val NOTE_INTERVAL_MS = 1_000L
        const val NOTE_LIFETIME_MS = 2_600L
        const val FEEDBACK_DURATION_MS = 520L
        const val HIT_SCORE = 100
    }
}

private val RhythmDanceAction.lane: RhythmDanceLane
    get() = when (this) {
        RhythmDanceAction.LEFT_STEP,
        RhythmDanceAction.LEFT_KNEE_LIFT,
        -> RhythmDanceLane.LEFT
        RhythmDanceAction.RIGHT_STEP,
        RhythmDanceAction.RIGHT_KNEE_LIFT,
        -> RhythmDanceLane.RIGHT
        RhythmDanceAction.FEET_APART,
        RhythmDanceAction.FEET_TOGETHER,
        RhythmDanceAction.JUMP,
        -> RhythmDanceLane.CENTER
    }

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
