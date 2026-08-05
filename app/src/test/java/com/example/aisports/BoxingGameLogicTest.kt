package com.example.aisports

import com.example.aisports.ui.BoxingGameEngine
import com.example.aisports.ui.BoxingTarget
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BoxingGameLogicTest {
    @Test
    fun expiredTargetCountsAsMissAndImmediatelySpawnsNextTarget() {
        val engine = BoxingGameEngine(Random(1))
        engine.reset()
        engine.addTargetForTest(target(spawnedAtMs = 0L))

        val snapshot = engine.advance(sessionElapsedMs = 2_600L)

        assertFalse(snapshot.targets.any { it.id == 99L })
        assertEquals(1, snapshot.stats.misses)
        assertEquals(0, snapshot.currentCombo)
        assertEquals(1, snapshot.targets.size)
        assertEquals(2_600L, snapshot.targets.single().spawnedAtMs)
        assertEquals(0f, snapshot.targets.single().progress)
    }

    @Test
    fun fastLeftHandMotionHitsTarget() {
        val engine = BoxingGameEngine(Random(2))
        engine.reset()
        engine.addTargetForTest(target(x = 0.27f, y = 0.40f))

        engine.updatePose(standingPose(leftWristX = 0.12f, leftWristY = 0.40f), 0L)
        val snapshot = engine.updatePose(standingPose(leftWristX = 0.31f, leftWristY = 0.40f), 100L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.leftPunches)
        assertEquals(100, snapshot.stats.score)
        assertEquals(1, snapshot.targets.size)
        assertFalse(snapshot.targets.any { it.id == 99L })
        assertEquals(100L, snapshot.targets.single().spawnedAtMs)
    }

    @Test
    fun fastRightHandMotionAlsoHitsTarget() {
        val engine = BoxingGameEngine(Random(3))
        engine.reset()
        engine.addTargetForTest(target(x = 0.27f, y = 0.40f))

        engine.updatePose(standingPose(rightWristX = 0.12f, rightWristY = 0.40f), 0L)
        val snapshot = engine.updatePose(standingPose(rightWristX = 0.31f, rightWristY = 0.40f), 100L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.rightPunches)
        assertEquals(100, snapshot.stats.score)
        assertEquals(1, snapshot.targets.size)
    }

    @Test
    fun spawnedTargetAppearsNearTrackedHead() {
        val engine = BoxingGameEngine(Random(4))
        engine.reset()
        engine.updatePose(standingPose(), 0L)

        val target = engine.advance(sessionElapsedMs = 700L).targets.single()

        assertEquals(true, target.x in 0.35f..0.65f)
        assertEquals(true, target.y in 0.17f..0.29f)
    }

    private fun target(
        x: Float = 0.50f,
        y: Float = 0.40f,
        spawnedAtMs: Long = 0L,
    ) = BoxingTarget(
        id = 99L,
        x = x,
        y = y,
        spawnedAtMs = spawnedAtMs,
        progress = 0.50f,
    )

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
