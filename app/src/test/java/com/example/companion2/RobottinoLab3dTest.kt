package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RobottinoLab3dTest {

    @Test
    fun threeDimensionalModeDefaultsOnAndFallbacksArePreserved() {
        assertTrue(Lab3dSettings.DEFAULT.enabled)
        assertEquals(
            Lab3dRenderChoice.LAB_CHARACTER_3D,
            lab3dRenderChoice(LabFaceSettings(), Lab3dSettings.DEFAULT)
        )
        assertEquals(
            Lab3dRenderChoice.LAB_MASK_2D,
            lab3dRenderChoice(LabFaceSettings(), Lab3dSettings(enabled = false))
        )
        assertEquals(
            Lab3dRenderChoice.ORBIT_ORIGINAL,
            lab3dRenderChoice(
                LabFaceSettings(choice = OrbitFaceChoice.ORBIT_ORIGINAL),
                Lab3dSettings.DEFAULT
            )
        )
    }

    @Test
    fun wholeCharacterIsVisibleAndArmsCannotCoverScreen() {
        val geometry = Lab3dGeometry.compute()
        assertTrue(geometry.wholeCharacterInsideCanvas())
        assertTrue(geometry.armsDoNotCoverScreen())
        assertTrue(geometry.head.width > geometry.torso.width)
        assertTrue(geometry.screen.width > geometry.head.width * 0.75f)
    }

    @Test
    fun everyFaceElementAndEffectStaysInsideScreen() {
        val geometry = Lab3dGeometry.compute()
        assertTrue(geometry.allFaceElementsInsideScreen())
        assertTrue(geometry.noseCenterY < geometry.mouth.top)
        assertTrue(geometry.screen.contains(geometry.mouth, margin = 0.012f))
    }

    @Test
    fun approvedLabRulesRemainAvailableIn3d() {
        assertEquals(0.80f, LabFaceMode.DOLCE.eyeScale, 0.0001f)
        assertEquals("medio", LabSkinPalette.DEFAULT.id)
        assertTrue(LabFaceMode.SEMPLICE.hasMouth.not())
        assertTrue(LabFaceMode.CON_VISO.hasBrows)
        assertTrue(LabFaceMode.DOLCE.hasLashes)
        assertEquals(4, LabFaceMode.DOLCE.lashesPerEye)
    }

    @Test
    fun bodyMotionIsBoundedAndRestingIsCalmer() {
        val activeSnapshot = snapshot(Emotion.ENTHUSIASTIC, OperationalState.RESPONDING)
        val restingSnapshot = snapshot(Emotion.SLEEPY, OperationalState.RESTING)
        val activePose = labFacePose(
            Emotion.ENTHUSIASTIC, 100, OperationalState.RESPONDING,
            nowMs = 12_345L, blinkEnabled = false
        )
        val restingPose = labFacePose(
            Emotion.SLEEPY, 100, OperationalState.RESTING,
            nowMs = 12_345L, blinkEnabled = false
        )
        val active = lab3dBodyPose(activeSnapshot, activePose, nowMs = 12_345L)
        val resting = lab3dBodyPose(restingSnapshot, restingPose, nowMs = 12_345L)

        assertTrue(active.leftArmDeg in -38f..38f)
        assertTrue(active.rightArmDeg in -38f..38f)
        assertTrue(active.bobY in -0.018f..0.018f)
        assertTrue(active.chestGlow > resting.chestGlow)
        assertTrue(kotlin.math.abs(resting.leftArmDeg) < kotlin.math.abs(active.leftArmDeg))
    }

    private fun snapshot(emotion: Emotion, operational: OperationalState) = EmotionSnapshot(
        previous = Emotion.NEUTRAL,
        current = emotion,
        next = null,
        operationalState = operational,
        personality = PersonalityProfile.FRIENDLY,
        intensity = 100,
        progress01 = 0.5f,
        transition01 = 1f,
        remainingMs = 2_000L,
        pose = emotion.pose,
        sound = emotion.sound
    )

    @Test
    fun speakingPreservesEmotionalMouthInsideScreen() {
        val pose = labFacePose(
            Emotion.EMPATHETIC, 90, OperationalState.RESPONDING,
            nowMs = 9_876L, blinkEnabled = false
        )
        assertTrue(pose.mouthCurve > 0f)
        assertTrue(pose.mouthOpen > 0f)
        assertTrue(Lab3dGeometry.compute().allFaceElementsInsideScreen())
    }
}
