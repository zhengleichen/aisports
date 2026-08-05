package com.example.aisports

import com.example.aisports.ui.FlyingFruit
import com.example.aisports.ui.FruitCutGameEngine
import com.example.aisports.ui.FruitObjectType
import com.example.aisports.ui.SwipeDirection
import com.example.aisports.ui.classifySwipeDirection
import com.example.aisports.ui.segmentIntersectsCircle
import com.example.aisports.ui.spawnRadius
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FruitCutGameLogicTest {
    @Test
    fun fruitTypesUseDistinctSizes() {
        assertTrue(FruitObjectType.TANGERINE.spawnRadius < FruitObjectType.APPLE.spawnRadius)
        assertTrue(FruitObjectType.APPLE.spawnRadius < FruitObjectType.BANANA.spawnRadius)
        assertTrue(FruitObjectType.BANANA.spawnRadius < FruitObjectType.WATERMELON.spawnRadius)
    }

    @Test
    fun classifiesHorizontalVerticalAndDiagonalSwipes() {
        assertEquals(SwipeDirection.HORIZONTAL, classifySwipeDirection(0.3f, 0.05f))
        assertEquals(SwipeDirection.VERTICAL, classifySwipeDirection(0.04f, 0.3f))
        assertEquals(SwipeDirection.DIAGONAL, classifySwipeDirection(0.2f, 0.18f))
    }

    @Test
    fun detectsOnlySegmentsThatCrossFruit() {
        assertTrue(
            segmentIntersectsCircle(
                startX = 0.2f,
                startY = 0.5f,
                endX = 0.8f,
                endY = 0.5f,
                centerX = 0.5f,
                centerY = 0.5f,
                radius = 0.05f,
            ),
        )
        assertFalse(
            segmentIntersectsCircle(
                startX = 0.2f,
                startY = 0.2f,
                endX = 0.8f,
                endY = 0.2f,
                centerX = 0.5f,
                centerY = 0.5f,
                radius = 0.05f,
            ),
        )
    }

    @Test
    fun fastLeftHandSwipeCutsFruitAndCountsDirectionOnce() {
        val engine = FruitCutGameEngine(Random(1))
        engine.reset()
        engine.addObjectForTest(testObject(type = FruitObjectType.APPLE))

        engine.updatePose(pose(leftWristX = 0.30f), timestampMs = 0L)
        val hitSnapshot = engine.updatePose(pose(leftWristX = 0.70f), timestampMs = 100L)

        assertEquals(1, hitSnapshot.stats.leftHandHits)
        assertEquals(0, hitSnapshot.stats.rightHandHits)
        assertEquals(10, hitSnapshot.stats.score)
        assertEquals(1, hitSnapshot.currentCombo)
        assertEquals(2, hitSnapshot.cutHalves.size)
        assertEquals(18, hitSnapshot.juiceParticles.size)
        assertEquals(1, hitSnapshot.sliceSoundEventCount)

        val completedSwipe = engine.advance(deltaSeconds = 0f, timestampMs = 260L)
        assertEquals(1, completedSwipe.stats.horizontalSwipes)
        assertEquals(0, completedSwipe.stats.verticalSwipes)
        assertEquals(0, completedSwipe.stats.diagonalSwipes)
    }

    @Test
    fun hoveringOnFruitDoesNotCutIt() {
        val engine = FruitCutGameEngine(Random(2))
        engine.reset()
        engine.addObjectForTest(testObject(type = FruitObjectType.TANGERINE))

        engine.updatePose(pose(leftWristX = 0.49f), timestampMs = 0L)
        val snapshot = engine.updatePose(pose(leftWristX = 0.51f), timestampMs = 100L)

        assertEquals(0, snapshot.stats.totalFruitHits)
        assertTrue(snapshot.cutHalves.isEmpty())
        assertTrue(snapshot.juiceParticles.isEmpty())
        assertEquals(0, snapshot.sliceSoundEventCount)
        assertEquals(1, snapshot.objects.size)
    }

    @Test
    fun bananaUsesTheSameScoringAndCutEffectsAsOtherFruit() {
        val engine = FruitCutGameEngine(Random(4))
        engine.reset()
        engine.addObjectForTest(testObject(type = FruitObjectType.BANANA))

        engine.updatePose(pose(leftWristX = 0.30f), timestampMs = 0L)
        val snapshot = engine.updatePose(pose(leftWristX = 0.70f), timestampMs = 100L)

        assertEquals(10, snapshot.stats.score)
        assertEquals(1, snapshot.stats.leftHandHits)
        assertEquals(2, snapshot.cutHalves.size)
        assertTrue(snapshot.cutHalves.all { it.type == FruitObjectType.BANANA })
        assertEquals(18, snapshot.juiceParticles.size)
        assertTrue(snapshot.juiceParticles.all { it.type == FruitObjectType.BANANA })
        assertEquals(1, snapshot.sliceSoundEventCount)
    }

    @Test
    fun bombDeductsScoreAndResetsCombo() {
        val engine = FruitCutGameEngine(Random(3))
        engine.reset()
        engine.addObjectForTest(testObject(id = 1L, type = FruitObjectType.WATERMELON))
        engine.updatePose(pose(leftWristX = 0.30f), timestampMs = 0L)
        engine.updatePose(pose(leftWristX = 0.70f), timestampMs = 100L)
        engine.advance(deltaSeconds = 0f, timestampMs = 260L)

        engine.addObjectForTest(testObject(id = 2L, type = FruitObjectType.BOMB))
        engine.updatePose(pose(leftWristX = 0.30f), timestampMs = 400L)
        val bombSnapshot = engine.updatePose(pose(leftWristX = 0.70f), timestampMs = 500L)

        assertEquals(1, bombSnapshot.stats.totalFruitHits)
        assertEquals(1, bombSnapshot.stats.bombHits)
        assertEquals(0, bombSnapshot.stats.score)
        assertEquals(0, bombSnapshot.currentCombo)
        assertEquals(1, bombSnapshot.stats.maxCombo)
    }

    private fun testObject(
        id: Long = 1L,
        type: FruitObjectType,
    ) = FlyingFruit(
        id = id,
        type = type,
        x = 0.5f,
        y = 0.5f,
        radius = 0.06f,
        velocityX = 0f,
        velocityY = 0f,
        rotationDegrees = 0f,
        rotationSpeed = 0f,
    )

    private fun pose(leftWristX: Float): Map<Int, NormalizedPosePoint> = mapOf(
        PoseLandmark.LEFT_SHOULDER to NormalizedPosePoint(0.40f, 0.35f, 1f),
        PoseLandmark.RIGHT_SHOULDER to NormalizedPosePoint(0.60f, 0.35f, 1f),
        PoseLandmark.LEFT_WRIST to NormalizedPosePoint(leftWristX, 0.5f, 1f),
    )
}
