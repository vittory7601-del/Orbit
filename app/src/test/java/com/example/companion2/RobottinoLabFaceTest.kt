package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Pure-logic tests for the Robottino Lab mask inside Orbit. No Compose/Android. */
class RobottinoLabFaceTest {

    @Test
    fun defaultIsLabMaskMedioPalette() {
        val settings = LabFaceSettings()
        assertEquals(OrbitFaceChoice.ROBOTTINO_LAB, settings.choice)
        assertEquals("medio", LabSkinPalette.DEFAULT.id)
        assertEquals(0xFFC68642L, settings.palette().faceArgb)
        assertEquals(OrbitFaceChoice.ORBIT_ORIGINAL, OrbitFaceChoice.fromId("orbit"))
        assertEquals(LabFaceMode.DOLCE, LabFaceMode.fromId("dolce"))
    }

    @Test
    fun customPaletteParsesAndRejectsInvalid() {
        assertNotNull(LabSkinPalette.custom("#c68642"))
        assertNotNull(LabSkinPalette.custom("#abc"))
        assertNull(LabSkinPalette.custom("rosso"))
        assertNull(LabSkinPalette.custom("#12345"))
        assertNull(LabSkinPalette.custom(null))
        val settings = LabFaceSettings(paletteId = "personalizzato", customPaletteHex = "nope")
        assertEquals(LabSkinPalette.DEFAULT.id, settings.normalized().paletteId)
    }

    @Test
    fun dolceEyesAreTwentyPercentSmallerAndModesKeepApprovedFeatures() {
        assertEquals(0.80f, LabFaceMode.DOLCE.eyeScale, 0.0001f)
        assertEquals(1f, LabFaceMode.CON_VISO.eyeScale, 0.0001f)
        assertFalse(LabFaceMode.SEMPLICE.hasMouth)
        assertFalse(LabFaceMode.SEMPLICE.hasNose)
        assertFalse(LabFaceMode.SEMPLICE.hasBrows)
        assertEquals(0, LabFaceMode.SEMPLICE.lashesPerEye)
        assertEquals(3, LabFaceMode.CON_VISO.lashesPerEye)
        assertEquals(4, LabFaceMode.DOLCE.lashesPerEye)
    }

    @Test
    fun mouthIsTrulyNeutralAtRestAndInsideMask() {
        val neutral = labFacePose(Emotion.NEUTRAL, intensity = 100, nowMs = 10_000L, blinkEnabled = false)
        assertEquals(0f, neutral.mouthCurve, 0.0001f)
        assertEquals(0f, neutral.mouthOpen, 0.0001f)
        val zero = labFacePose(Emotion.ENTHUSIASTIC, intensity = 0, nowMs = 10_000L, blinkEnabled = false)
        assertEquals(0f, zero.mouthCurve, 0.0001f)
        assertTrue(LabFaceGeometry.compute().mouthInsideMask())
        // Nose high above the mouth.
        val g = LabFaceGeometry.compute()
        assertTrue(g.noseCenterY < g.mouthCenterY - 0.10f)
    }

    @Test
    fun mouthChangesWithEmotionAndSpeakingPreservesCurve() {
        val happy = labFacePose(Emotion.HAPPY, 100, nowMs = 10_000L, blinkEnabled = false)
        val confused = labFacePose(Emotion.CONFUSED, 100, nowMs = 10_000L, blinkEnabled = false)
        val surprised = labFacePose(Emotion.SURPRISED, 100, nowMs = 10_000L, blinkEnabled = false)
        assertTrue(happy.mouthCurve > 0.5f)
        assertTrue(confused.mouthCurve < 0f && confused.mouthAsymmetry > 0.3f)
        assertTrue(surprised.mouthOpen > 0.6f)
        // Speaking never forces a smile onto a non-positive emotion.
        for (t in 0L..4_000L step 137L) {
            val speaking = labFacePose(
                Emotion.CONFUSED, 100, OperationalState.RESPONDING,
                nowMs = t, blinkEnabled = false
            )
            assertTrue("curve at $t", speaking.mouthCurve <= 0f)
            assertTrue(speaking.mouthOpen in 0f..1f)
        }
        // Envelope varies and has pauses (simulated, not phoneme lip-sync).
        val samples = (0L..3_000L step 90L).map { labSpeakingEnvelope(it) }
        assertTrue(samples.max() - samples.min() > 0.4f)
    }

    @Test
    fun mixedEmotionsBlendAndAntiContradiction() {
        val mix = labFacePose(
            Emotion.HAPPY, 100, secondary = Emotion.SURPRISED,
            primaryWeight = 70f, secondaryWeight = 30f,
            nowMs = 10_000L, blinkEnabled = false
        )
        val happy = labFacePose(Emotion.HAPPY, 100, nowMs = 10_000L, blinkEnabled = false)
        val surprised = labFacePose(Emotion.SURPRISED, 100, nowMs = 10_000L, blinkEnabled = false)
        assertTrue(mix.mouthOpen > happy.mouthOpen)
        assertTrue(mix.eyeGrow > happy.eyeGrow)
        assertTrue(abs(mix.mouthCurve) <= maxOf(abs(happy.mouthCurve), abs(surprised.mouthCurve)))
        // Equal opposite weights cancel the mouth; heavier side wins proportionally.
        val equal = labFacePose(
            Emotion.HAPPY, 100, secondary = Emotion.CONFUSED,
            primaryWeight = 50f, secondaryWeight = 50f,
            nowMs = 10_000L, blinkEnabled = false
        )
        assertEquals(0f, equal.mouthCurve, 0.02f)
        val happyHeavy = labFacePose(
            Emotion.HAPPY, 100, secondary = Emotion.CONFUSED,
            primaryWeight = 80f, secondaryWeight = 20f,
            nowMs = 10_000L, blinkEnabled = false
        )
        assertTrue(happyHeavy.mouthCurve > 0.2f)
    }

    @Test
    fun blinkIsCalibratedLightAndHeavy() {
        // Light blink: fully closed during the brief hold, open well after ~175 ms.
        assertEquals(0f, labBlinkOpenFactor(80L), 0.01f)
        assertEquals(1f, labBlinkOpenFactor(600L), 0.01f)
        // Heavy blink lasts longer: still partly closed at 300 ms, open by 700 ms.
        assertTrue(labBlinkOpenFactor(300L, heavy = true) < 0.6f)
        assertEquals(1f, labBlinkOpenFactor(700L, heavy = true), 0.01f)
        // Wide (surprise) reduces coverage without cancelling.
        assertTrue(labBlinkOpenFactor(80L, wide = 1f) > labBlinkOpenFactor(80L))
        for (t in 0L..7_000L step 53L) {
            assertTrue(labBlinkOpenFactor(t) in 0f..1f)
            assertTrue(labBlinkOpenFactor(t, heavy = true) in 0f..1f)
        }
    }

    @Test
    fun effectsAreSideOnlyMaximumTwoAndIntensityScaled() {
        assertTrue(labPlacedEffects(Emotion.HAPPY, Emotion.SURPRISED, 0, OperationalState.IDLE).isEmpty())
        val gentle = labPlacedEffects(Emotion.HAPPY, Emotion.SURPRISED, 20, OperationalState.IDLE)
        assertEquals(1, gentle.size)
        val full = labPlacedEffects(
            Emotion.HAPPY, Emotion.SURPRISED, 100, OperationalState.RESPONDING
        )
        assertEquals(2, full.size)
        assertTrue(full[0].onLeft && !full[1].onLeft)
        assertTrue(full.any { it.effect == LabMangaEffect.SPEECH })
        Emotion.entries.forEach { emotion ->
            val placed = labPlacedEffects(emotion, Emotion.CONFUSED, 100, OperationalState.LISTENING)
            assertTrue(placed.size <= 2)
        }
    }

    @Test
    fun operationalStatesLayerOverEmotion() {
        val listening = labFacePose(
            Emotion.EMPATHETIC, 80, OperationalState.LISTENING,
            nowMs = 10_000L, blinkEnabled = false
        )
        val idle = labFacePose(Emotion.EMPATHETIC, 80, nowMs = 10_000L, blinkEnabled = false)
        assertTrue(listening.eyeOpen > idle.eyeOpen)
        assertTrue(listening.mouthCurve > 0f) // empathetic curve survives listening
        val resting = labFacePose(
            Emotion.ENTHUSIASTIC, 100, OperationalState.RESTING,
            nowMs = 10_000L, blinkEnabled = false
        )
        assertTrue(resting.eyeOpen < 0.1f)
        assertEquals(0f, resting.mouthCurve, 0.0001f)
    }

    @Test
    fun everyEmotionPoseIsDistinctAndClamped() {
        val poses = Emotion.entries.map {
            labFacePose(it, 100, nowMs = 10_000L, blinkEnabled = false)
        }
        assertEquals(poses.size, poses.distinct().size)
        poses.forEach { pose ->
            assertTrue(pose.mouthCurve in -1f..1f)
            assertTrue(pose.mouthOpen in 0f..1f)
            assertTrue(pose.lidCoverage in 0f..1f)
            assertTrue(pose.eyeOpen in 0f..1.25f)
        }
    }
}
