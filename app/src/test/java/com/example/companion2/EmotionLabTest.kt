package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionLabTest {
    @Test fun synonymsResolve() {
        assertTrue(EmotionLab.synonyms.size >= 31)
        assertEquals(Emotion.HAPPY, EmotionLab.resolve("joy"))
        assertEquals(Emotion.CONTENT, EmotionLab.resolve("love"))
    }
    @Test fun contradictorySecondaryDropped() {
        val mixed = MixedEmotion(Emotion.HAPPY, Emotion.EMPATHETIC, 0.5f, 0.5f).resolved()
        assertNull(mixed.secondary)
    }
    @Test fun envelopeReturnsToNeutral() {
        val mixed = MixedEmotion(Emotion.HAPPY, durationMs = 2000L, fadeMs = 500L)
        assertTrue(mixed.envelope(1000L) > 0.9f)
        assertEquals(0f, mixed.envelope(2500L), 0.001f)
    }
    @Test fun mangaEffectsAtMostTwo() {
        assertTrue(mangaEffectsFor(Emotion.HAPPY, Emotion.CONTENT).size <= 2)
    }
}
