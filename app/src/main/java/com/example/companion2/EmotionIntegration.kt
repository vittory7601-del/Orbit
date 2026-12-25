package com.example.companion2

import kotlin.math.roundToInt

/**
 * Integration layer between Orbit's existing conversation/face code and [EmotionEngine].
 *
 * This file is deliberately small and deterministic. Gemini still makes one Live call and
 * uses the existing non-blocking `express` tool; this layer only validates that tool call,
 * maps the operational [Mood] separately from emotion, and offers a local keyword fallback
 * for transcripts/events when Gemini did not express anything. It never stores transcript
 * text and never makes a second AI call.
 */

/** User-facing emotional-system settings, persisted by Settings.kt wiring. */
data class EmotionSettingsState(
    val enabled: Boolean = true,
    /** 0..1.5 multiplier applied before personality modulation. */
    val animationIntensity: Float = 1f,
    /** 0..1. Zero disables spontaneous emotional micro-events. */
    val spontaneousFrequency: Float = 0.5f,
    val soundsEnabled: Boolean = true
) {
    fun normalized() = copy(
        animationIntensity = animationIntensity.coerceIn(0f, 1.5f),
        spontaneousFrequency = spontaneousFrequency.coerceIn(0f, 1f)
    )
}

/** Legacy gestures remain gestures; they are not forced into the emotion catalog. */
val LEGACY_EXPRESS_GESTURES = setOf("nod", "shake_head", "look_away")

/**
 * Backward-compatible enum for Gemini's existing `express` tool: every old name remains,
 * and the new closed emotion catalog is added. Unknown names are rejected by parsing.
 */
val EMOTION_EXPRESS_NAMES: List<String> = (EXPRESSIONS + Emotion.ids).distinct()

data class GeminiExpressRequest(
    val rawName: String,
    val emotion: Emotion?,
    val gesture: String?,
    val intensity: Int,
    val durationMs: Long?
) {
    val isGesture: Boolean get() = gesture != null
}

/**
 * Parses primitive tool arguments. Intensity/duration are optional for old Gemini calls:
 * pass null when absent. Values are clamped here and again by the engine/personality.
 */
fun parseGeminiExpress(
    name: String?,
    intensity: Int? = null,
    durationMs: Long? = null
): GeminiExpressRequest? {
    val clean = name?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_')
        ?.takeIf { it.isNotEmpty() } ?: return null
    if (clean !in EMOTION_EXPRESS_NAMES && Emotion.fromId(clean) == null) return null
    val gesture = clean.takeIf { it in LEGACY_EXPRESS_GESTURES }
    val emotion = if (gesture == null) Emotion.fromId(clean) else null
    if (gesture == null && emotion == null) return null
    return GeminiExpressRequest(
        rawName = clean,
        emotion = emotion,
        gesture = gesture,
        intensity = (intensity ?: 75).coerceIn(0, 100),
        durationMs = durationMs?.coerceIn(350L, 10_000L)
    )
}

/** Existing operational mood -> engine operational state. Emotion stays independent. */
fun operationalStateFor(mood: Mood): OperationalState = when (mood) {
    Mood.IDLE -> OperationalState.IDLE
    Mood.LISTENING, Mood.HEARING -> OperationalState.LISTENING
    Mood.THINKING -> OperationalState.THINKING
    Mood.SPEAKING -> OperationalState.RESPONDING
    Mood.DOZING, Mood.ASLEEP -> OperationalState.RESTING
}

/**
 * Settings stores the personality prompt text, not its label. Match the five built-in
 * prompts exactly; a custom prompt falls back to Friendly modulation rather than guessing.
 */
fun personalityProfileFor(personalityPrompt: String): PersonalityProfile {
    val label = PERSONALITIES.entries.firstOrNull { it.value == personalityPrompt }?.key
    return PersonalityProfile.fromLabel(label)
}

/**
 * Very small local fallback for clear conversational context. It is intentionally
 * conservative: no match means no emotion. It works offline, does not retain the text,
 * and should only be used when Gemini has not called `express` recently.
 */
fun localFallbackEmotion(text: String): EmotionRequest? {
    val t = " ${text.lowercase().replace(Regex("[^a-zàèéìòù0-9 ]"), " ")} "
    fun has(vararg phrases: String) = phrases.any { " $it " in t || it in t }
    return when {
        has(
            "giornata difficile", "sto male", "sono triste", "mi sento giù", "brutta notizia",
            "hard day", "difficult day", "i feel sad", "bad news", "i'm upset", "i am upset"
        ) -> EmotionRequest(Emotion.EMPATHETIC, intensity = 72, source = "local-fallback")
        has(
            "bella notizia", "buona notizia", "ce l'ho fatta", "ho vinto", "fantastico",
            "great news", "good news", "i did it", "i won", "fantastic", "amazing"
        ) -> EmotionRequest(Emotion.ENTHUSIASTIC, intensity = 82, source = "local-fallback")
        has(
            "guarda cosa ho scoperto", "ho scoperto", "indovina", "look what i found",
            "i discovered", "guess what"
        ) -> EmotionRequest(Emotion.CURIOUS, intensity = 78, source = "local-fallback")
        has(
            "non ho capito", "non capisco", "come funziona", "spiegami",
            "i don't understand", "i do not understand", "how does it work", "explain"
        ) -> EmotionRequest(Emotion.THOUGHTFUL, intensity = 68, source = "local-fallback")
        has(
            "sono stanco", "sono stanca", "ho sonno", "è tardi", "i'm tired", "i am tired",
            "sleepy", "it's late", "it is late"
        ) -> EmotionRequest(Emotion.SLEEPY, intensity = 58, source = "local-fallback")
        has(
            "scherzo", "scherzavo", "ah ah", "haha", "just kidding", "only joking"
        ) -> EmotionRequest(Emotion.MISCHIEVOUS, intensity = 66, source = "local-fallback")
        has(
            "davvero", "non ci credo", "sul serio", "really", "no way", "seriously"
        ) -> EmotionRequest(Emotion.SURPRISED, intensity = 72, source = "local-fallback")
        has(
            "grazie", "sono contento", "sono contenta", "thank you", "thanks", "i'm happy",
            "i am happy"
        ) -> EmotionRequest(Emotion.CONTENT, intensity = 64, source = "local-fallback")
        else -> null
    }
}

sealed interface EmotionIntegrationResult {
    data class EmotionApplied(
        val decision: EmotionDecision,
        val soundToPlay: EmotionSound
    ) : EmotionIntegrationResult

    /** Caller should show this through the legacy MOVES path, unchanged. */
    data class LegacyGesture(val name: String, val durationMs: Long?) : EmotionIntegrationResult
    data class Rejected(val reason: String) : EmotionIntegrationResult
    data object NoFallbackMatch : EmotionIntegrationResult
}

/**
 * Thread-safe owner for the engine. Face/Gemini callbacks may arrive on different threads;
 * synchronization is over tiny in-memory state only, suitable for a Motorola G05-class phone.
 */
class EmotionController(
    private val engine: EmotionEngine = EmotionEngine()
) {
    @Volatile private var settingsState = EmotionSettingsState()
    @Volatile private var lastGeminiExpressAtMs = Long.MIN_VALUE / 4

    @Synchronized
    fun updateSettings(settings: EmotionSettingsState, personalityPrompt: String, nowMs: Long) {
        settingsState = settings.normalized()
        engine.setPersonality(personalityProfileFor(personalityPrompt))
        engine.setEnabled(settingsState.enabled, nowMs)
    }

    @Synchronized
    fun setOperationalMood(mood: Mood, nowMs: Long) {
        engine.setOperationalState(operationalStateFor(mood), nowMs)
    }

    @Synchronized
    fun requestFromGemini(
        name: String?,
        intensity: Int? = null,
        durationMs: Long? = null,
        nowMs: Long
    ): EmotionIntegrationResult {
        val parsed = parseGeminiExpress(name, intensity, durationMs)
            ?: return EmotionIntegrationResult.Rejected("outside closed express catalog")
        lastGeminiExpressAtMs = nowMs
        parsed.gesture?.let {
            return EmotionIntegrationResult.LegacyGesture(it, parsed.durationMs)
        }
        val emotion = parsed.emotion ?: return EmotionIntegrationResult.Rejected("no emotion")
        return apply(
            EmotionRequest(
                emotion = emotion,
                intensity = scaledIntensity(parsed.intensity),
                durationMs = parsed.durationMs,
                source = "gemini-express"
            ),
            nowMs
        )
    }

    /**
     * Local transcript fallback. It yields to a recent Gemini expression and uses slightly
     * lower priority, so it cannot fight the model's own body language.
     */
    @Synchronized
    fun requestLocalFallback(text: String, nowMs: Long): EmotionIntegrationResult {
        if (!settingsState.enabled) return EmotionIntegrationResult.Rejected("disabled")
        if (nowMs - lastGeminiExpressAtMs < 4_000L) {
            return EmotionIntegrationResult.Rejected("gemini expressed recently")
        }
        val request = localFallbackEmotion(text) ?: return EmotionIntegrationResult.NoFallbackMatch
        return apply(
            request.copy(
                intensity = scaledIntensity(request.intensity),
                priority = (request.emotion.defaultPriority - 10).coerceAtLeast(0)
            ),
            nowMs
        )
    }

    @Synchronized
    fun requestLocal(request: EmotionRequest, nowMs: Long): EmotionIntegrationResult =
        apply(request.copy(intensity = scaledIntensity(request.intensity)), nowMs)

    @Synchronized
    fun preview(emotion: Emotion, nowMs: Long): EmotionIntegrationResult {
        // Preview is explicit user action in settings; it may wake the visual layer even
        // when spontaneous behaviour is off, but the master switch still wins.
        if (!settingsState.enabled) return EmotionIntegrationResult.Rejected("disabled")
        return apply(
            EmotionRequest(
                emotion = emotion,
                intensity = scaledIntensity(85),
                durationMs = 2_800L,
                priority = 90,
                source = "settings-preview"
            ),
            nowMs
        )
    }

    @Synchronized
    fun tick(nowMs: Long): EmotionSnapshot = engine.tick(nowMs)

    @Synchronized
    fun returnToNeutral(nowMs: Long) = engine.returnToNeutral(nowMs)

    @Synchronized
    fun settings(): EmotionSettingsState = settingsState

    private fun apply(request: EmotionRequest, nowMs: Long): EmotionIntegrationResult {
        val decision = engine.request(request, nowMs)
        val sound = if (
            decision is EmotionDecision.Accepted &&
            settingsState.soundsEnabled &&
            request.emotion != Emotion.NEUTRAL &&
            decision.active.intensity >= 35
        ) request.emotion.sound else EmotionSound.NONE
        return EmotionIntegrationResult.EmotionApplied(decision, sound)
    }

    private fun scaledIntensity(intensity: Int): Int =
        (intensity.coerceIn(0, 100) * settingsState.animationIntensity)
            .roundToInt().coerceIn(0, 100)
}

/** Short prompt guidance only; no extra AI call and no change to the selected voice. */
fun emotionVoiceInstruction(): String =
    "When you call express, let your voice naturally match that feeling without exaggerating: " +
        "enthusiastic a little brighter and livelier, empathetic slower and gentler, curious " +
        "engaged, thoughtful with brief natural pauses, sleepy quieter. Never name the emotion " +
        "or mention the tool. Keep the same voice and keep replies short."

/**
 * Spontaneous emotional micro-events. Existing blink/glance/idle moves stay in Face.kt;
 * this planner only decides rare emotional colour and is gated hard around conversation,
 * timers, privacy, focus, music, warmth/battery saving and rest. It never chooses a sad or
 * needy emotion to pull the user back.
 */
data class AutonomyContext(
    val enabled: Boolean,
    val spontaneousFrequency: Float,
    val mood: Mood,
    val conversationActive: Boolean,
    val asleepOrPrivate: Boolean,
    val focusing: Boolean,
    val musicPlaying: Boolean,
    val timerDueSoon: Boolean,
    val hushed: Boolean,
    val warmOrBatterySaving: Boolean,
    val personPresent: Boolean,
    val idleForMs: Long,
    val lastAutonomousAtMs: Long
)

sealed interface AutonomyAction {
    data class ShowEmotion(val request: EmotionRequest) : AutonomyAction
    data class Wait(val reason: String, val retryAfterMs: Long) : AutonomyAction
}

fun autonomyIntervalMs(frequency: Float): Long {
    val f = frequency.coerceIn(0f, 1f)
    if (f <= 0.02f) return Long.MAX_VALUE
    // 0.25 -> 3 min, 0.5 -> 90 s, 1 -> 45 s. Deliberately rarer than idle eye moves.
    return (45_000L / f).toLong().coerceIn(45_000L, 240_000L)
}

fun planAutonomousEmotion(context: AutonomyContext, nowMs: Long): AutonomyAction {
    fun wait(reason: String, retry: Long = 8_000L) = AutonomyAction.Wait(reason, retry)
    if (!context.enabled) return wait("emotional system off", 60_000L)
    if (context.spontaneousFrequency <= 0.02f) return wait("spontaneous frequency off", 60_000L)
    if (context.asleepOrPrivate || context.mood == Mood.ASLEEP || context.mood == Mood.DOZING) {
        return wait("resting or private", 30_000L)
    }
    if (context.conversationActive || context.mood != Mood.IDLE) return wait("conversation")
    if (context.focusing) return wait("focus session", 30_000L)
    if (context.musicPlaying) return wait("music")
    if (context.timerDueSoon) return wait("timer or reminder soon")
    if (context.hushed) return wait("hushed")
    if (context.warmOrBatterySaving) return wait("warm or battery saving", 60_000L)

    val interval = autonomyIntervalMs(context.spontaneousFrequency)
    val elapsed = nowMs - context.lastAutonomousAtMs
    if (elapsed < interval) return wait("not due", interval - elapsed)

    val emotion = when {
        context.idleForMs >= 150_000L -> Emotion.SLEEPY
        context.idleForMs >= 90_000L -> Emotion.CONTENT
        context.personPresent -> Emotion.CURIOUS
        else -> Emotion.CONTENT
    }
    val intensity = when (emotion) {
        Emotion.CURIOUS -> 42
        Emotion.SLEEPY -> 38
        else -> 40
    }
    return AutonomyAction.ShowEmotion(
        EmotionRequest(
            emotion = emotion,
            intensity = intensity,
            durationMs = 2_600L,
            priority = 18,
            source = "autonomy"
        )
    )
}

/**
 * Cheap frame policy for modest phones such as Motorola G05. The existing Face loop can
 * keep its 33 ms conversation cadence, but emotional ticking need not run faster than the
 * state can visibly change; rest states are much slower.
 */
fun emotionTickIntervalMs(mood: Mood): Long = when (mood) {
    Mood.SPEAKING, Mood.HEARING, Mood.LISTENING, Mood.THINKING -> 33L
    Mood.IDLE -> 66L
    Mood.DOZING -> 250L
    Mood.ASLEEP -> 1_000L
}

fun shouldTickEmotion(lastTickMs: Long, nowMs: Long, mood: Mood): Boolean =
    nowMs - lastTickMs >= emotionTickIntervalMs(mood)
