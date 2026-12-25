package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionIntegrationTest {
    private fun controller(
        settings: EmotionSettingsState = EmotionSettingsState(),
        personality: String = PERSONALITIES.getValue("Friendly")
    ): EmotionController {
        val controller = EmotionController(EmotionEngine(minChangeIntervalMs = 0L))
        controller.updateSettings(settings, personality, nowMs = 0L)
        return controller
    }

    @Test fun geminiExpressIsBackwardCompatibleAndClosed() {
        // Old calls had only the expression name.
        val old = parseGeminiExpress("happy")
        assertEquals(Emotion.HAPPY, old?.emotion)
        assertEquals(75, old?.intensity)
        assertNull(old?.durationMs)

        // New optional fields are accepted and clamped.
        val enriched = parseGeminiExpress("empathetic", intensity = 500, durationMs = 99_000L)
        assertEquals(Emotion.EMPATHETIC, enriched?.emotion)
        assertEquals(100, enriched?.intensity)
        assertEquals(10_000L, enriched?.durationMs)

        // Legacy gestures stay on the legacy animation path.
        val gesture = parseGeminiExpress("nod", durationMs = 900L)
        assertEquals("nod", gesture?.gesture)
        assertNull(gesture?.emotion)

        // Closed catalog: invented names and blanks never become emotions.
        assertNull(parseGeminiExpress("furious"))
        assertNull(parseGeminiExpress(""))
        assertNull(parseGeminiExpress(null))
        assertTrue(EXPRESSIONS.all { it in EMOTION_EXPRESS_NAMES })
        assertTrue(Emotion.ids.all { it in EMOTION_EXPRESS_NAMES })
    }

    @Test fun operationalMoodIsSeparateFromEmotion() {
        assertEquals(OperationalState.LISTENING, operationalStateFor(Mood.LISTENING))
        assertEquals(OperationalState.LISTENING, operationalStateFor(Mood.HEARING))
        assertEquals(OperationalState.THINKING, operationalStateFor(Mood.THINKING))
        assertEquals(OperationalState.RESPONDING, operationalStateFor(Mood.SPEAKING))
        assertEquals(OperationalState.RESTING, operationalStateFor(Mood.DOZING))
        assertEquals(OperationalState.RESTING, operationalStateFor(Mood.ASLEEP))

        val controller = controller()
        controller.requestFromGemini("empathetic", intensity = 80, nowMs = 0L)
        controller.setOperationalMood(Mood.LISTENING, nowMs = 100L)
        val snapshot = controller.tick(500L)
        assertEquals(Emotion.EMPATHETIC, snapshot.current)
        assertEquals(OperationalState.LISTENING, snapshot.operationalState)
    }

    @Test fun personalityPromptSelectsModulationProfile() {
        assertEquals(
            PersonalityProfile.CALM,
            personalityProfileFor(PERSONALITIES.getValue("Calm"))
        )
        assertEquals(
            PersonalityProfile.BUTLER,
            personalityProfileFor(PERSONALITIES.getValue("Butler"))
        )
        // A custom prompt is not guessed into a stronger personality.
        assertEquals(PersonalityProfile.FRIENDLY, personalityProfileFor("custom words"))
    }

    @Test fun localFallbackCoversBriefExamplesOffline() {
        assertEquals(
            Emotion.ENTHUSIASTIC,
            localFallbackEmotion("Oggi ho una bella notizia")?.emotion
        )
        assertEquals(
            Emotion.EMPATHETIC,
            localFallbackEmotion("Oggi è stata una giornata difficile")?.emotion
        )
        assertEquals(
            Emotion.THOUGHTFUL,
            localFallbackEmotion("Non ho capito come funziona")?.emotion
        )
        assertEquals(
            Emotion.CURIOUS,
            localFallbackEmotion("Guarda cosa ho scoperto!")?.emotion
        )
        assertNull(localFallbackEmotion("Che ore sono?"))
    }

    @Test fun fallbackYieldsToRecentGeminiExpression() {
        val controller = controller()
        controller.requestFromGemini("happy", nowMs = 1_000L)
        val tooSoon = controller.requestLocalFallback("Oggi ho una bella notizia", nowMs = 2_000L)
        assertTrue(tooSoon is EmotionIntegrationResult.Rejected)

        val later = controller.requestLocalFallback("Oggi ho una bella notizia", nowMs = 8_000L)
        assertTrue(later is EmotionIntegrationResult.EmotionApplied)
    }

    @Test fun disabledAndRestingInterruptionsAreSafe() {
        val disabled = controller(EmotionSettingsState(enabled = false))
        val rejected = disabled.requestFromGemini("happy", nowMs = 0L)
        assertTrue(rejected is EmotionIntegrationResult.EmotionApplied)
        val decision = (rejected as EmotionIntegrationResult.EmotionApplied).decision
        assertTrue(decision is EmotionDecision.Rejected)
        assertEquals(EmotionSound.NONE, rejected.soundToPlay)

        val resting = controller()
        resting.setOperationalMood(Mood.ASLEEP, nowMs = 0L)
        val duringRest = resting.requestFromGemini("happy", nowMs = 100L)
        assertTrue(duringRest is EmotionIntegrationResult.EmotionApplied)
        assertTrue(
            (duringRest as EmotionIntegrationResult.EmotionApplied).decision
                is EmotionDecision.Rejected
        )
        assertEquals(OperationalState.RESTING, resting.tick(200L).operationalState)
    }

    @Test fun priorityConflictAndUrgentInterruptionThroughController() {
        val controller = controller()
        controller.requestFromGemini("empathetic", intensity = 80, durationMs = 5_000L, nowMs = 0L)
        val lower = controller.requestLocal(
            EmotionRequest(Emotion.HAPPY, priority = 20, durationMs = 2_000L),
            nowMs = 100L
        )
        assertTrue(lower is EmotionIntegrationResult.EmotionApplied)
        assertTrue(
            (lower as EmotionIntegrationResult.EmotionApplied).decision is EmotionDecision.Queued
        )
        assertEquals(Emotion.EMPATHETIC, controller.tick(200L).current)

        val urgent = controller.requestLocal(
            EmotionRequest(Emotion.SURPRISED, priority = 95, durationMs = 1_000L),
            nowMs = 300L
        )
        assertTrue(urgent is EmotionIntegrationResult.EmotionApplied)
        assertEquals(Emotion.SURPRISED, controller.tick(400L).current)
    }

    @Test fun settingsScaleIntensityAndGateSounds() {
        val quiet = controller(
            EmotionSettingsState(animationIntensity = 0.5f, soundsEnabled = false)
        )
        val result = quiet.requestFromGemini("enthusiastic", intensity = 100, nowMs = 0L)
        assertTrue(result is EmotionIntegrationResult.EmotionApplied)
        result as EmotionIntegrationResult.EmotionApplied
        assertEquals(EmotionSound.NONE, result.soundToPlay)
        val accepted = result.decision as EmotionDecision.Accepted
        assertTrue(accepted.active.intensity in 40..60)

        val audible = controller()
        val withSound = audible.requestFromGemini("enthusiastic", intensity = 90, nowMs = 0L)
        assertTrue(withSound is EmotionIntegrationResult.EmotionApplied)
        assertEquals(
            EmotionSound.BRIGHT,
            (withSound as EmotionIntegrationResult.EmotionApplied).soundToPlay
        )
    }

    @Test fun autonomyNeverInterferesWithProtectedStates() {
        val base = AutonomyContext(
            enabled = true,
            spontaneousFrequency = 1f,
            mood = Mood.IDLE,
            conversationActive = false,
            asleepOrPrivate = false,
            focusing = false,
            musicPlaying = false,
            timerDueSoon = false,
            hushed = false,
            warmOrBatterySaving = false,
            personPresent = true,
            idleForMs = 10_000L,
            lastAutonomousAtMs = 0L
        )
        assertTrue(planAutonomousEmotion(base, nowMs = 60_000L) is AutonomyAction.ShowEmotion)
        assertTrue(
            planAutonomousEmotion(base.copy(conversationActive = true), 60_000L)
                is AutonomyAction.Wait
        )
        assertTrue(
            planAutonomousEmotion(base.copy(timerDueSoon = true), 60_000L)
                is AutonomyAction.Wait
        )
        assertTrue(
            planAutonomousEmotion(base.copy(asleepOrPrivate = true), 60_000L)
                is AutonomyAction.Wait
        )
        assertTrue(
            planAutonomousEmotion(base.copy(spontaneousFrequency = 0f), 600_000L)
                is AutonomyAction.Wait
        )
        assertTrue(
            planAutonomousEmotion(base.copy(warmOrBatterySaving = true), 600_000L)
                is AutonomyAction.Wait
        )

        // Long idle relaxes; it never becomes sad/needy to pull the user back.
        val relaxed = planAutonomousEmotion(
            base.copy(personPresent = false, idleForMs = 180_000L),
            nowMs = 600_000L
        ) as AutonomyAction.ShowEmotion
        assertEquals(Emotion.SLEEPY, relaxed.request.emotion)
        assertTrue(relaxed.request.priority!! < 30)
    }

    @Test fun soundMappingAndVoiceInstructionAreBounded() {
        assertNull(orbitSoundForEmotion(EmotionSound.NONE))
        assertEquals(Sound.CHIRP, orbitSoundForEmotion(EmotionSound.BRIGHT))
        assertEquals(Sound.TWINKLE, orbitSoundForEmotion(EmotionSound.PLAYFUL))
        assertTrue(emotionSoundVolume(EmotionSound.BRIGHT, 100) <= 0.45f)
        assertTrue(emotionVoiceInstruction().contains("Never name the emotion"))
        assertTrue(emotionVoiceInstruction().length < 500)
    }

    @Test fun modestPhoneTickPolicySlowsDownAtRest() {
        assertEquals(33L, emotionTickIntervalMs(Mood.SPEAKING))
        assertEquals(66L, emotionTickIntervalMs(Mood.IDLE))
        assertEquals(250L, emotionTickIntervalMs(Mood.DOZING))
        assertEquals(1_000L, emotionTickIntervalMs(Mood.ASLEEP))
        assertTrue(!shouldTickEmotion(lastTickMs = 0L, nowMs = 100L, mood = Mood.ASLEEP))
        assertTrue(shouldTickEmotion(lastTickMs = 0L, nowMs = 1_000L, mood = Mood.ASLEEP))
    }
}
