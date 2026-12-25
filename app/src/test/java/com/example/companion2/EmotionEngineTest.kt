package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionEngineTest {
    @Test fun catalogIsClosedAndLegacyExpressNamesStillResolve() {
        assertEquals(11, Emotion.entries.size)
        assertEquals(Emotion.HAPPY, Emotion.fromId("happy"))
        assertEquals(Emotion.THOUGHTFUL, Emotion.fromId("ponder"))
        assertEquals(Emotion.MISCHIEVOUS, Emotion.fromId("wink"))
        assertNull(Emotion.fromId("invented_emotion"))
        assertNull(EmotionRequest.fromId("invented_emotion"))
        for (legacy in EXPRESSIONS) {
            // nod/shake_head/look_away are gestures, not emotions; all others resolve.
            if (legacy !in setOf("nod", "shake_head", "look_away")) {
                assertTrue("$legacy should resolve", Emotion.fromId(legacy) != null)
            }
        }
    }

    @Test fun intensityIsClampedAndModulatedByPersonality() {
        val calm = EmotionEngine(PersonalityProfile.CALM)
        val accepted = calm.request(EmotionRequest(Emotion.ENTHUSIASTIC, intensity = 500), 1_000L)
        assertTrue(accepted is EmotionDecision.Accepted)
        val active = (accepted as EmotionDecision.Accepted).active
        assertTrue(active.intensity in 1..60)

        val cheeky = EmotionEngine(PersonalityProfile.CHEEKY)
        val cheekyActive = (cheeky.request(
            EmotionRequest(Emotion.MISCHIEVOUS, intensity = 80), 1_000L
        ) as EmotionDecision.Accepted).active
        assertEquals(100, cheekyActive.intensity)
    }

    @Test fun durationExpiryReturnsToNeutralAndPromotesQueued() {
        val engine = EmotionEngine(minChangeIntervalMs = 0L)
        engine.request(EmotionRequest(Emotion.SURPRISED, durationMs = 1_000L), 0L)
        val queued = engine.request(EmotionRequest(Emotion.CURIOUS, durationMs = 1_000L), 100L)
        assertTrue(queued is EmotionDecision.Queued)
        assertEquals(Emotion.CURIOUS, engine.snapshot(500L).next)

        val promoted = engine.tick(1_001L)
        assertEquals(Emotion.CURIOUS, promoted.current)
        assertEquals(Emotion.SURPRISED, promoted.previous)

        val neutral = engine.tick(2_500L)
        assertEquals(Emotion.NEUTRAL, neutral.current)
        assertEquals(0, neutral.intensity)
        assertEquals(Emotion.CURIOUS, neutral.previous)
    }

    @Test fun priorityPreventsInterruptionButUrgentEmotionWins() {
        val engine = EmotionEngine(minChangeIntervalMs = 0L)
        engine.request(EmotionRequest(Emotion.EMPATHETIC, priority = 70), 0L)
        val lower = engine.request(EmotionRequest(Emotion.HAPPY, priority = 40), 100L)
        assertTrue(lower is EmotionDecision.Queued)
        assertEquals(Emotion.EMPATHETIC, engine.snapshot(200L).current)

        val urgent = engine.request(EmotionRequest(Emotion.SURPRISED, priority = 95), 300L)
        assertTrue(urgent is EmotionDecision.Accepted)
        assertEquals(Emotion.SURPRISED, engine.snapshot(400L).current)
        assertEquals(Emotion.EMPATHETIC, engine.snapshot(400L).previous)
    }

    @Test fun frequentChangesAndCooldownArePrevented() {
        val engine = EmotionEngine(minChangeIntervalMs = 650L)
        engine.request(EmotionRequest(Emotion.HAPPY, durationMs = 1_000L), 0L)
        val tooSoon = engine.request(EmotionRequest(Emotion.CURIOUS), 100L)
        assertTrue(tooSoon is EmotionDecision.Queued)

        val cooled = EmotionEngine(minChangeIntervalMs = 0L)
        cooled.request(EmotionRequest(Emotion.HAPPY, durationMs = 500L), 0L)
        cooled.tick(600L)
        val duringCooldown = cooled.request(EmotionRequest(Emotion.HAPPY), 700L)
        assertTrue(duringCooldown is EmotionDecision.Rejected)
        assertEquals(
            EmotionDecision.Reason.COOLDOWN,
            (duringCooldown as EmotionDecision.Rejected).reason
        )
    }

    @Test fun operationalStateIsSeparateFromEmotion() {
        val engine = EmotionEngine(minChangeIntervalMs = 0L)
        engine.request(EmotionRequest(Emotion.EMPATHETIC, intensity = 80), 0L)
        engine.setOperationalState(OperationalState.LISTENING, 100L)
        val listening = engine.snapshot(500L)
        assertEquals(Emotion.EMPATHETIC, listening.current)
        assertEquals(OperationalState.LISTENING, listening.operationalState)
        assertTrue(listening.pose.grow > 1f)

        engine.setOperationalState(OperationalState.RESTING, 600L)
        val rejected = engine.request(EmotionRequest(Emotion.HAPPY), 700L)
        assertTrue(rejected is EmotionDecision.Rejected)
        assertTrue(engine.snapshot(700L).pose.squint < 0.45f)
    }

    @Test fun transitionAndPoseAdapterStayInSafeRanges() {
        val engine = EmotionEngine(minChangeIntervalMs = 0L)
        engine.request(EmotionRequest(Emotion.CONFUSED, intensity = 100), 0L)
        val early = engine.snapshot(10L)
        val settled = engine.snapshot(600L)
        assertTrue(early.transition01 < settled.transition01)
        assertTrue(settled.pose.tilt < -5f)
        assertTrue(settled.pose.sideBoost < 0f)

        val pose = Pose(grow = 1f, squint = 1f, glow = 1f)
        applyEmotionSnapshot(pose, settled, elapsedMs = 600L)
        assertTrue(pose.grow in 0.5f..1.6f)
        assertTrue(pose.squint in 0.04f..1.25f)
        assertTrue(pose.smile in 0f..1f)
        assertTrue(pose.neckPan in -40f..40f)
        assertTrue(pose.neckTilt in -30f..30f)
    }

    @Test fun disabledEngineRejectsAndReturnsNeutral() {
        val engine = EmotionEngine(minChangeIntervalMs = 0L)
        engine.request(EmotionRequest(Emotion.HAPPY), 0L)
        engine.setEnabled(false, 100L)
        assertEquals(Emotion.NEUTRAL, engine.snapshot(200L).current)
        val rejected = engine.request(EmotionRequest(Emotion.CURIOUS), 1_000L)
        assertTrue(rejected is EmotionDecision.Rejected)
        assertEquals(
            EmotionDecision.Reason.DISABLED,
            (rejected as EmotionDecision.Rejected).reason
        )
    }

    @Test fun everyEmotionAndOperationalStateHasDistinctPose() {
        val emotionPoses = Emotion.entries.map { it.pose }
        assertEquals(emotionPoses.size, emotionPoses.toSet().size)
        val operationalPoses = OperationalState.entries.map { it.pose }
        assertEquals(operationalPoses.size, operationalPoses.toSet().size)
        assertEquals(
            listOf("Friendly", "Calm", "Cheeky", "Curious", "Butler"),
            PersonalityProfile.entries.map { it.label }
        )
    }
}
