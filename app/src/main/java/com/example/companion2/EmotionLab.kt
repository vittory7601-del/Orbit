package com.example.companion2

/** Robottino Lab concepts adapted to Orbit ring eyes. No mask/mouth/nose/skin palette. */
object EmotionLab {
    val synonyms: Map<String, Emotion> = mapOf(
        "neutral" to Emotion.NEUTRAL, "calm" to Emotion.NEUTRAL, "serene" to Emotion.NEUTRAL,
        "happy" to Emotion.HAPPY, "joy" to Emotion.HAPPY, "delighted" to Emotion.HAPPY, "cheerful" to Emotion.HAPPY,
        "content" to Emotion.CONTENT, "love" to Emotion.CONTENT, "affection" to Emotion.CONTENT,
        "enthusiastic" to Emotion.ENTHUSIASTIC, "excited" to Emotion.ENTHUSIASTIC, "eager" to Emotion.ENTHUSIASTIC,
        "curious" to Emotion.CURIOUS, "interested" to Emotion.CURIOUS, "wonder" to Emotion.CURIOUS,
        "surprised" to Emotion.SURPRISED, "amazed" to Emotion.SURPRISED, "startled" to Emotion.SURPRISED,
        "thoughtful" to Emotion.THOUGHTFUL, "pondering" to Emotion.THOUGHTFUL, "reflective" to Emotion.THOUGHTFUL,
        "empathetic" to Emotion.EMPATHETIC, "sad" to Emotion.EMPATHETIC, "tender" to Emotion.EMPATHETIC,
        "mischievous" to Emotion.MISCHIEVOUS, "playful" to Emotion.MISCHIEVOUS, "shy" to Emotion.MISCHIEVOUS,
        "confused" to Emotion.CONFUSED, "puzzled" to Emotion.CONFUSED, "uncertain" to Emotion.CONFUSED,
        "sleepy" to Emotion.SLEEPY, "tired" to Emotion.SLEEPY, "drowsy" to Emotion.SLEEPY
    )
    fun resolve(name: String?): Emotion? = name?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_')
        ?.let { synonyms[it] ?: Emotion.fromId(it) }
    private val opposites = setOf(
        setOf(Emotion.HAPPY, Emotion.EMPATHETIC), setOf(Emotion.ENTHUSIASTIC, Emotion.SLEEPY),
        setOf(Emotion.CONTENT, Emotion.CONFUSED), setOf(Emotion.MISCHIEVOUS, Emotion.EMPATHETIC),
        setOf(Emotion.CURIOUS, Emotion.SLEEPY)
    )
    fun contradictory(a: Emotion, b: Emotion): Boolean = opposites.any { a in it && b in it }
}

data class MixedEmotion(
    val primary: Emotion, val secondary: Emotion? = null,
    val primaryWeight: Float = 0.7f, val secondaryWeight: Float = 0.3f,
    val intensity: Int = 60, val durationMs: Long = 3000L,
    val speed: Float = 1f, val fadeMs: Long = 600L, val returnToNeutral: Boolean = true
) {
    fun resolved(): MixedEmotion {
        val p = primaryWeight.coerceIn(0f, 1f); var s = secondaryWeight.coerceIn(0f, 1f); var sec = secondary
        if (sec == primary || sec == Emotion.NEUTRAL) sec = null
        if (sec != null && EmotionLab.contradictory(primary, sec)) { if (s >= p * 0.6f) sec = null else s *= 0.35f }
        val total = (p + if (sec == null) 0f else s).coerceAtLeast(0.01f)
        return copy(primaryWeight = p / total, secondary = sec, secondaryWeight = if (sec == null) 0f else s / total,
            intensity = intensity.coerceIn(0, 100), durationMs = durationMs.coerceIn(300L, 15000L),
            speed = speed.coerceIn(0.25f, 3f), fadeMs = fadeMs.coerceIn(0L, durationMs / 2))
    }
    fun pose(): EmotionPoseSpec {
        val r = resolved(); val base = r.primary.pose.scaled(r.primaryWeight)
        val sec = r.secondary ?: return base
        return base.blendedToward(sec.pose.scaled(r.secondaryWeight), r.secondaryWeight)
    }
    fun envelope(elapsedMs: Long): Float {
        val r = resolved(); if (elapsedMs < 0L) return 0f
        if (elapsedMs >= r.durationMs) return if (r.returnToNeutral) 0f else 1f
        val fade = (r.fadeMs / r.speed).toLong().coerceAtLeast(1L)
        return minOf((elapsedMs.toFloat() / fade).coerceIn(0f, 1f), ((r.durationMs - elapsedMs).toFloat() / fade).coerceIn(0f, 1f))
    }
}

enum class HeldState { NONE, LISTEN, SPEAK }
data class HeldEmotion(val state: HeldState, val sinceMs: Long) {
    fun poseWeight(nowMs: Long): Float = if (state == HeldState.NONE) 0f else ((nowMs - sinceMs).coerceAtLeast(0L) / 400f).coerceIn(0f, 1f)
}

enum class MangaEffect(val glyph: String) { SPARKLES("✦"), HEART("♥"), SWEAT("💧"), QUESTION("?"), EXCLAMATION("!"), ZZZ("z"), MUSIC("♪") }
fun mangaEffectsFor(emotion: Emotion, secondary: Emotion? = null): List<MangaEffect> =
    (effectsOf(emotion) + (secondary?.let { effectsOf(it) } ?: emptyList())).distinct().take(2)
private fun effectsOf(emotion: Emotion): List<MangaEffect> = when (emotion) {
    Emotion.HAPPY, Emotion.ENTHUSIASTIC -> listOf(MangaEffect.SPARKLES, MangaEffect.MUSIC)
    Emotion.CONTENT -> listOf(MangaEffect.HEART, MangaEffect.SPARKLES)
    Emotion.CURIOUS, Emotion.THOUGHTFUL -> listOf(MangaEffect.QUESTION)
    Emotion.SURPRISED -> listOf(MangaEffect.EXCLAMATION, MangaEffect.SPARKLES)
    Emotion.MISCHIEVOUS -> listOf(MangaEffect.MUSIC, MangaEffect.SPARKLES)
    Emotion.SLEEPY -> listOf(MangaEffect.ZZZ)
    Emotion.EMPATHETIC -> listOf(MangaEffect.HEART)
    Emotion.CONFUSED -> listOf(MangaEffect.SWEAT, MangaEffect.QUESTION)
    Emotion.NEUTRAL -> emptyList()
}

data class BlinkBrow(val blinkIntervalMs: Long, val blinkDurationMs: Long, val browRaise: Float, val browTiltDeg: Float)
fun blinkBrowFor(emotion: Emotion, intensity: Int): BlinkBrow {
    val k = intensity.coerceIn(0, 100) / 100f
    return when (emotion) {
        Emotion.SLEEPY -> BlinkBrow(1800L, 420L, -0.4f * k, 2f)
        Emotion.SURPRISED, Emotion.ENTHUSIASTIC -> BlinkBrow(5200L, 110L, 0.8f * k, -3f)
        Emotion.CONFUSED -> BlinkBrow(3000L, 220L, 0.3f * k, 7f * k)
        Emotion.EMPATHETIC -> BlinkBrow(3200L, 260L, 0.35f * k, -7f * k)
        Emotion.CURIOUS, Emotion.THOUGHTFUL -> BlinkBrow(4200L, 140L, 0.55f * k, 5f * k)
        Emotion.HAPPY, Emotion.CONTENT, Emotion.MISCHIEVOUS -> BlinkBrow(3800L, 150L, 0.3f * k, -2f)
        Emotion.NEUTRAL -> BlinkBrow(4000L, 160L, 0f, 0f)
    }
}
