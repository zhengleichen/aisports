package com.example.aisports

import com.example.aisports.ui.BoxingGameEngine
import com.example.aisports.ui.BoxingTarget
import com.example.aisports.ui.BoxingTargetType
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BoxingGameLogicTest {
    @Test
    fun expiredTargetCountsAsMissAndClearsCombo() {
        val engine = BoxingGameEngine(Random(1))
        engine.reset()
        engine.addTargetForTest(target(BoxingTargetType.RIGHT_PUNCH, spawnedAtMs = 0L))

        val snapshot = engine.advance(sessionElapsedMs = 2_600L)

        assertFalse(snapshot.targets.any { it.id == 99L })
        assertEquals(1, snapshot.stats.misses)
        assertEquals(0, snapshot.currentCombo)
    }

    @Test
    fun fastLeftHandMotionHitsLeftTarget() {
        val engine = BoxingGameEngine(Random(2))
        engine.reset()
        engine.addTargetForTest(target(BoxingTargetType.LEFT_PUNCH, x = 0.27f, y = 0.40f))

        engine.updatePose(standingPose(leftWristX = 0.12f, leftWristY = 0.40f), 0L)
        val snapshot = engine.updatePose(standingPose(leftWristX = 0.31f, leftWristY = 0.40f), 100L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.leftPunches)
        assertEquals(100, snapshot.stats.score)
        assertEquals(0, snapshot.targets.size)
    }

    @Test
    fun rightHandMotionDoesNotHitLeftTarget() {
        val engine = BoxingGameEngine(Random(3))
        engine.reset()
        engine.addTargetForTest(target(BoxingTargetType.LEFT_PUNCH, x = 0.27f, y = 0.40f))

        engine.updatePose(standingPose(rightWristX = 0.12f, rightWristY = 0.40f), 0L)
        val snapshot = engine.updatePose(standingPose(rightWristX = 0.31f, rightWristY = 0.40f), 100L)

        assertEquals(0, snapshot.stats.hits)
        assertEquals(1, snapshot.targets.size)
    }

    @Test
    fun guardTransitionHitsGuardTarget() {
        val engine = BoxingGameEngine(Random(4))
        engine.reset()
        engine.addTargetForTest(target(BoxingTargetType.GUARD))

        engine.updatePose(standingPose(), 0L)
        val snapshot = engine.updatePose(guardPose(), 100L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.guards)
        assertEquals(100, snapshot.stats.score)
    }

    @Test
    fun duckTransitionHitsDuckTarget() {
        val engine = BoxingGameEngine(Random(5))
        engine.reset()
        engine.addTargetForTest(target(BoxingTargetType.DUCK))

        engine.updatePose(standingPose(), 0L)
        val snapshot = engine.updatePose(duckPose(), 100L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.ducks)
        assertEquals(100, snapshot.stats.score)
    }

    private fun target(
        type: BoxingTargetType,
        x: Float = 0.50f,
        y: Float = 0.40f,
        spawnedAtMs: Long = 0L,
    ) = BoxingTarget(
        id = 99L,
        type = type,
        x = x,
        y = y,
        spawnedAtMs = spawnedAtMs,
        progress = 0.50f,
    )

    private fun guardPose(): Map<Int, NormalizedPosePoint> = standingPose(
        leftElbowX = 0.44f,
        leftElbowY = 0.48f,
        rightElbowX = 0.56f,
        rightElbowY = 0.48f,
        leftWristX = 0.47f,
        leftWristY = 0.38f,
        rightWristX = 0.53f,
        rightWristY = 0.38f,
    )

    private fun duckPose(): Map<Int, NormalizedPosePoint> = standingPose().toMutableMap().apply {
        this[PoseLandmark.LEFT_KNEE] = NormalizedPosePoint(0.36f, 0.70f, 1f)
        this[PoseLandmark.RIGHT_KNEE] = NormalizedPosePoint(0.64f, 0.70f, 1f)
        this[PoseLandmark.LEFT_ANKLE] = NormalizedPosePoint(0.44f, 0.80f, 1f)
        this[PoseLandmark.RIGHT_ANKLE] = NormalizedPosePoint(0.56f, 0.80f, 1f)
    }

    private fun standingPose(
        leftElbowX: Float = 0.38f,
        leftElbowY: Float = 0.46f,
        rightElbowX: Float = 0.62f,
        rightElbowY: Float = 0.46f,
        leftWristX: Float = 0.34f,
        leftWristY: Float = 0.62f,
        rightWristX: Float = 0.66f,
        rightWristY: Float = 0.62f,
    ): Map<Int, NormalizedPosePoint> = mapOf(
        PoseLandmark.NOSE to NormalizedPosePoint(0.50f, 0.20f, 1f),
        PoseLandmark.LEFT_SHOULDER to NormalizedPosePoint(0.42f, 0.32f, 1f),
        PoseLandmark.RIGHT_SHOULDER to NormalizedPosePoint(0.58f, 0.32f, 1f),
        PoseLandmark.LEFT_ELBOW to NormalizedPosePoint(leftElbowX, leftElbowY, 1f),
        PoseLandmark.RIGHT_ELBOW to NormalizedPosePoint(rightElbowX, rightElbowY, 1f),
        PoseLandmark.LEFT_WRIST to NormalizedPosePoint(leftWristX, leftWristY, 1f),
        PoseLandmark.RIGHT_WRIST to NormalizedPosePoint(rightWristX, rightWristY, 1f),
        PoseLandmark.LEFT_HIP to NormalizedPosePoint(0.44f, 0.58f, 1f),
        PoseLandmark.RIGHT_HIP to NormalizedPosePoint(0.56f, 0.58f, 1f),
        PoseLandmark.LEFT_KNEE to NormalizedPosePoint(0.44f, 0.78f, 1f),
        PoseLandmark.RIGHT_KNEE to NormalizedPosePoint(0.56f, 0.78f, 1f),
        PoseLandmark.LEFT_ANKLE to NormalizedPosePoint(0.44f, 0.95f, 1f),
        PoseLandmark.RIGHT_ANKLE to NormalizedPosePoint(0.56f, 0.95f, 1f),
    )
}
