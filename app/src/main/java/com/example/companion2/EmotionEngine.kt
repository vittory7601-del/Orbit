package com.example.companion2

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure, deterministic emotional core for Orbit.
 *
 * It deliberately knows nothing about Gemini, Compose, Android, audio playback or storage.
 * Callers supply monotonic timestamps, which makes every rule unit-testable and lets the
 * same engine work for local events while offline. Rendering is a thin adapter at the end
 * of this file; the legacy Gemini `express` path and its [MOVES] remain untouched.
 */

enum class Emotion(
    val id: String,
    val italianLabel: String,
    val defaultDurationMs: Long,
    val defaultPriority: Int,
    val cooldownMs: Long,
    val sound: EmotionSound,
    val pose: EmotionPoseSpec
) {
    NEUTRAL(
        "neutral", "Neutro", 0L, 0, 0L, EmotionSound.NONE,
        EmotionPoseSpec()
    ),
    HAPPY(
        "happy", "Felice", 2_800L, 45, 1_200L, EmotionSound.BRIGHT,
        EmotionPoseSpec(grow = 1.06f, squint = 0.78f, glow = 1.10f, smile = 0.92f, bounce = 0.18f, neckTilt = -5f)
    ),
    CONTENT(
        "content", "Contento", 3_600L, 30, 1_800L, EmotionSound.SOFT,
        EmotionPoseSpec(grow = 1.02f, squint = 0.86f, glow = 1.05f, smile = 0.62f, sway = 0.08f)
    ),
    ENTHUSIASTIC(
        "enthusiastic", "Entusiasta", 2_600L, 62, 1_500L, EmotionSound.BRIGHT,
        EmotionPoseSpec(grow = 1.20f, squint = 1.04f, glow = 1.22f, smile = 1f, bounce = 0.42f, neckTilt = -7f)
    ),
    CURIOUS(
        "curious", "Curioso", 3_000L, 48, 1_200L, EmotionSound.CURIOUS,
        EmotionPoseSpec(grow = 1.12f, squint = 1.02f, glow = 1.10f, lookX = 0.62f, lookY = -0.12f, tilt = 11f, sideBoost = 0.13f, neckPan = 7f)
    ),
    SURPRISED(
        "surprised", "Sorpreso", 1_450L, 78, 900L, EmotionSound.POP,
        EmotionPoseSpec(grow = 1.28f, squint = 1.14f, glow = 1.18f, lookY = -0.10f, neckTilt = -8f)
    ),
    THOUGHTFUL(
        "thoughtful", "Pensieroso", 3_800L, 42, 1_600L, EmotionSound.NONE,
        EmotionPoseSpec(grow = 0.98f, squint = 0.76f, glow = 0.94f, lookX = -0.42f, lookY = -0.58f, tilt = -6f, sway = 0.10f, neckPan = -6f, neckTilt = -4f)
    ),
    EMPATHETIC(
        "empathetic", "Empatico", 4_200L, 58, 2_000L, EmotionSound.SOFT,
        EmotionPoseSpec(grow = 1.03f, squint = 0.82f, glow = 1.04f, smile = 0.34f, lookY = 0.16f, tilt = 4f, sway = 0.07f, neckTilt = 3f)
    ),
    MISCHIEVOUS(
        "mischievous", "Birichino", 2_400L, 52, 1_800L, EmotionSound.PLAYFUL,
        EmotionPoseSpec(grow = 1.08f, squint = 0.88f, glow = 1.12f, smile = 0.78f, wink = 0.92f, tilt = 7f, sideBoost = 0.10f, bounce = 0.20f)
    ),
    CONFUSED(
        "confused", "Confuso", 3_000L, 50, 1_500L, EmotionSound.CURIOUS,
        EmotionPoseSpec(grow = 1.05f, squint = 0.82f, glow = 1.02f, lookX = -0.34f, lookY = -0.22f, tilt = -12f, sideBoost = -0.14f, shakeX = 0.16f, neckPan = -7f)
    ),
    SLEEPY(
        "sleepy", "Sonnolento", 5_000L, 38, 3_000L, EmotionSound.SOFT,
        EmotionPoseSpec(grow = 0.94f, squint = 0.38f, glow = 0.72f, lookY = 0.28f, tilt = 3f, sway = 0.16f, neckTilt = 7f)
    );

    companion object {
        /** Closed catalog: unknown names never create an emotion. */
        fun fromId(raw: String?): Emotion? {
            val key = raw?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_') ?: return null
            return entries.firstOrNull { it.id == key } ?: LEGACY_ALIASES[key]
        }

        val ids: List<String> get() = entries.map { it.id }

        // Legacy Gemini/local names keep working without widening the catalog.
        private val LEGACY_ALIASES = mapOf(
            "neutro" to NEUTRAL,
            "felice" to HAPPY,
            "contento" to CONTENT,
            "entusiasta" to ENTHUSIASTIC,
            "curioso" to CURIOUS,
            "sorpreso" to SURPRISED,
            "pensieroso" to THOUGHTFUL,
            "ponder" to THOUGHTFUL,
            "empatico" to EMPATHETIC,
            "birichino" to MISCHIEVOUS,
            "wink" to MISCHIEVOUS,
            "confuso" to CONFUSED,
            "sonnolento" to SLEEPY,
            "sad" to EMPATHETIC
        )
    }
}

enum class EmotionSound { NONE, SOFT, BRIGHT, POP, CURIOUS, PLAYFUL }

/** Operational state is separate from emotion: Orbit can listen while staying empathetic. */
enum class OperationalState(
    val id: String,
    val italianLabel: String,
    val pose: EmotionPoseSpec,
    val poseWeight: Float
) {
    IDLE("idle", "Neutro operativo", EmotionPoseSpec(), 0f),
    LISTENING(
        "listening", "In ascolto",
        EmotionPoseSpec(grow = 1.10f, squint = 1.02f, glow = 1.12f, lookY = -0.05f, neckTilt = -3f), 0.55f
    ),
    THINKING(
        "thinking", "In elaborazione",
        EmotionPoseSpec(grow = 0.99f, squint = 0.80f, glow = 0.98f, lookX = -0.38f, lookY = -0.48f, tilt = -5f, sway = 0.08f), 0.62f
    ),
    RESPONDING(
        "responding", "In risposta",
        EmotionPoseSpec(grow = 1.05f, squint = 0.94f, glow = 1.10f, smile = 0.22f, bounce = 0.12f), 0.42f
    ),
    RESTING(
        "resting", "Riposo",
        EmotionPoseSpec(grow = 0.92f, squint = 0.16f, glow = 0.48f, lookY = 0.34f, sway = 0.10f, neckTilt = 9f), 0.92f
    );

    companion object {
        fun fromId(raw: String?): OperationalState? {
            val key = raw?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_') ?: return null
            return entries.firstOrNull { it.id == key } ?: when (key) {
                "ascolto", "in_ascolto" -> LISTENING
                "elaborazione", "in_elaborazione", "thinking" -> THINKING
                "risposta", "in_risposta", "speaking" -> RESPONDING
                "riposo", "sleep", "asleep" -> RESTING
                else -> null
            }
        }
    }
}

/**
 * Numeric face channels, independent from Compose. Values are targets at intensity 100;
 * the engine/adapter interpolate them toward neutral and through transitions.
 */
data class EmotionPoseSpec(
    val grow: Float = 1f,
    val squint: Float = 1f,
    val glow: Float = 1f,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val tilt: Float = 0f,
    val smile: Float = 0f,
    val wink: Float = 0f,
    val winkLeft: Float = 0f,
    val sideBoost: Float = 0f,
    val shakeX: Float = 0f,
    val shakeY: Float = 0f,
    val bounce: Float = 0f,
    val sway: Float = 0f,
    val neckPan: Float = 0f,
    val neckTilt: Float = 0f
) {
    fun scaled(intensity01: Float): EmotionPoseSpec {
        val k = intensity01.coerceIn(0f, 1f)
        return EmotionPoseSpec(
            grow = 1f + (grow - 1f) * k,
            squint = 1f + (squint - 1f) * k,
            glow = 1f + (glow - 1f) * k,
            lookX = lookX * k, lookY = lookY * k, tilt = tilt * k,
            smile = smile * k, wink = wink * k, winkLeft = winkLeft * k,
            sideBoost = sideBoost * k, shakeX = shakeX * k, shakeY = shakeY * k,
            bounce = bounce * k, sway = sway * k,
            neckPan = neckPan * k, neckTilt = neckTilt * k
        )
    }

    fun blendedToward(other: EmotionPoseSpec, amount: Float): EmotionPoseSpec {
        val k = amount.coerceIn(0f, 1f)
        fun mix(a: Float, b: Float) = a + (b - a) * k
        return EmotionPoseSpec(
            mix(grow, other.grow), mix(squint, other.squint), mix(glow, other.glow),
            mix(lookX, other.lookX), mix(lookY, other.lookY), mix(tilt, other.tilt),
            mix(smile, other.smile), mix(wink, other.wink), mix(winkLeft, other.winkLeft),
            mix(sideBoost, other.sideBoost), mix(shakeX, other.shakeX), mix(shakeY, other.shakeY),
            mix(bounce, other.bounce), mix(sway, other.sway),
            mix(neckPan, other.neckPan), mix(neckTilt, other.neckTilt)
        )
    }
}

enum class PersonalityProfile(
    val label: String,
    val intensityScale: Float,
    val durationScale: Float,
    val transitionScale: Float,
    val cooldownScale: Float,
    val motionScale: Float,
    private val emotionBias: Map<Emotion, Float> = emptyMap()
) {
    FRIENDLY("Friendly", 1.00f, 1.00f, 1.00f, 1.00f, 1.00f,
        mapOf(Emotion.HAPPY to 1.08f, Emotion.EMPATHETIC to 1.06f)),
    CALM("Calm", 0.72f, 1.28f, 1.45f, 1.35f, 0.55f,
        mapOf(Emotion.CONTENT to 1.15f, Emotion.EMPATHETIC to 1.12f, Emotion.ENTHUSIASTIC to 0.62f)),
    CHEEKY("Cheeky", 1.12f, 0.92f, 0.78f, 0.78f, 1.28f,
        mapOf(Emotion.MISCHIEVOUS to 1.28f, Emotion.HAPPY to 1.12f, Emotion.SLEEPY to 0.78f)),
    CURIOUS("Curious", 1.05f, 1.08f, 0.90f, 0.88f, 1.12f,
        mapOf(Emotion.CURIOUS to 1.25f, Emotion.SURPRISED to 1.14f, Emotion.THOUGHTFUL to 1.10f)),
    BUTLER("Butler", 0.62f, 1.12f, 1.25f, 1.30f, 0.48f,
        mapOf(Emotion.CONTENT to 1.10f, Emotion.ENTHUSIASTIC to 0.55f, Emotion.MISCHIEVOUS to 0.60f));

    fun biasFor(emotion: Emotion): Float = emotionBias[emotion] ?: 1f

    companion object {
        fun fromLabel(raw: String?): PersonalityProfile =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: FRIENDLY
    }
}

data class EmotionRequest(
    val emotion: Emotion,
    val intensity: Int = 75,
    val durationMs: Long? = null,
    val priority: Int? = null,
    val source: String = "local"
) {
    companion object {
        /** Validates an external/catalog request. Returns null outside the closed catalog. */
        fun fromId(
            id: String?, intensity: Int = 75, durationMs: Long? = null,
            priority: Int? = null, source: String = "external"
        ): EmotionRequest? = Emotion.fromId(id)?.let {
            EmotionRequest(it, intensity, durationMs, priority, source)
        }
    }
}

data class ActiveEmotion(
    val emotion: Emotion,
    val intensity: Int,
    val priority: Int,
    val startedAtMs: Long,
    val endsAtMs: Long,
    val transitionFrom: Emotion,
    val transitionStartedAtMs: Long,
    val transitionMs: Long,
    val source: String
) {
    val durationMs: Long get() = max(0L, endsAtMs - startedAtMs)
}

sealed interface EmotionDecision {
    data class Accepted(val active: ActiveEmotion) : EmotionDecision
    data class Queued(val request: EmotionRequest, val behind: Emotion) : EmotionDecision
    data class Rejected(val reason: Reason, val emotion: Emotion) : EmotionDecision

    enum class Reason { DISABLED, COOLDOWN, TOO_FREQUENT, LOWER_PRIORITY, RESTING }
}

data class EmotionSnapshot(
    val previous: Emotion,
    val current: Emotion,
    val next: Emotion?,
    val operationalState: OperationalState,
    val personality: PersonalityProfile,
    val intensity: Int,
    val progress01: Float,
    val transition01: Float,
    val remainingMs: Long,
    val pose: EmotionPoseSpec,
    val sound: EmotionSound
)

class EmotionEngine(
    personality: PersonalityProfile = PersonalityProfile.FRIENDLY,
    private val minChangeIntervalMs: Long = 650L,
    private val baseTransitionMs: Long = 420L
) {
    var personality: PersonalityProfile = personality
        private set
    var enabled: Boolean = true
        private set
    var operationalState: OperationalState = OperationalState.IDLE
        private set

    private var active: ActiveEmotion? = null
    private var queued: EmotionRequest? = null
    private var previous: Emotion = Emotion.NEUTRAL
    private var lastChangeAtMs: Long = Long.MIN_VALUE / 4
    private val lastEndedAtMs = mutableMapOf<Emotion, Long>()

    fun setEnabled(value: Boolean, nowMs: Long) {
        enabled = value
        if (!value) returnToNeutral(nowMs, immediate = false)
    }

    fun setPersonality(profile: PersonalityProfile) {
        personality = profile
    }

    fun setOperationalState(state: OperationalState, nowMs: Long) {
        operationalState = state
        if (state == OperationalState.RESTING) {
            // Rest is an operational override, not a manipulative/sad emotion.
            queued = null
        }
        tick(nowMs)
    }

    fun request(request: EmotionRequest, nowMs: Long): EmotionDecision {
        tick(nowMs)
        val emotion = request.emotion
        if (emotion == Emotion.NEUTRAL) {
            returnToNeutral(nowMs, immediate = false)
            return EmotionDecision.Accepted(neutralActive(nowMs))
        }
        if (!enabled) return EmotionDecision.Rejected(EmotionDecision.Reason.DISABLED, emotion)
        if (operationalState == OperationalState.RESTING && request.priorityOrDefault() < 90) {
            return EmotionDecision.Rejected(EmotionDecision.Reason.RESTING, emotion)
        }

        val priority = request.priorityOrDefault()
        val current = active
        val urgent = priority >= 80

        if (!urgent && nowMs - lastChangeAtMs < minChangeIntervalMs && current?.emotion != emotion) {
            return queueOrReject(request, EmotionDecision.Reason.TOO_FREQUENT)
        }
        val cooldownUntil = (lastEndedAtMs[emotion] ?: Long.MIN_VALUE / 4) +
            (emotion.cooldownMs * personality.cooldownScale).toLong()
        if (!urgent && current?.emotion != emotion && nowMs < cooldownUntil) {
            return queueOrReject(request, EmotionDecision.Reason.COOLDOWN)
        }

        if (current != null && current.emotion != emotion && priority < current.priority && nowMs < current.endsAtMs) {
            return queueOrReject(request, EmotionDecision.Reason.LOWER_PRIORITY)
        }

        return EmotionDecision.Accepted(activate(request, nowMs))
    }

    /** Advances expiry/queue. Call from the render loop or before reading a snapshot. */
    fun tick(nowMs: Long): EmotionSnapshot {
        val current = active
        if (current != null && nowMs >= current.endsAtMs) {
            previous = current.emotion
            lastEndedAtMs[current.emotion] = current.endsAtMs
            active = null
            lastChangeAtMs = current.endsAtMs
            val next = queued
            queued = null
            if (next != null && enabled && operationalState != OperationalState.RESTING) {
                // A queued emotion starts only after the previous one has really ended.
                activate(next, nowMs)
            }
        }
        return snapshot(nowMs)
    }

    fun returnToNeutral(nowMs: Long, immediate: Boolean = false) {
        active?.let {
            previous = it.emotion
            lastEndedAtMs[it.emotion] = nowMs
        }
        active = null
        queued = null
        lastChangeAtMs = if (immediate) nowMs - minChangeIntervalMs else nowMs
    }

    fun snapshot(nowMs: Long): EmotionSnapshot {
        val current = active
        if (current == null) {
            val pose = operationalPose(EmotionPoseSpec())
            return EmotionSnapshot(
                previous = previous, current = Emotion.NEUTRAL, next = queued?.emotion,
                operationalState = operationalState, personality = personality,
                intensity = 0, progress01 = 0f, transition01 = 1f, remainingMs = 0L,
                pose = pose, sound = EmotionSound.NONE
            )
        }

        val duration = max(1L, current.durationMs)
        val progress = ((nowMs - current.startedAtMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val transition = if (current.transitionMs <= 0L) 1f else
            ((nowMs - current.transitionStartedAtMs).toFloat() / current.transitionMs.toFloat()).coerceIn(0f, 1f)
        val easedTransition = transition * transition * (3f - 2f * transition)

        // Gentle entrance/exit envelope: no hard pop at either end.
        val envelope = min(1f, min(progress / 0.12f, (1f - progress) / 0.18f).coerceAtLeast(0f))
        val effectiveIntensity = (current.intensity * envelope).toInt().coerceIn(0, 100)
        val fromPose = current.transitionFrom.pose.scaled(0.65f)
        val targetPose = current.emotion.pose.scaled(effectiveIntensity / 100f)
        val emotionalPose = fromPose.blendedToward(targetPose, easedTransition)

        return EmotionSnapshot(
            previous = current.transitionFrom,
            current = current.emotion,
            next = queued?.emotion,
            operationalState = operationalState,
            personality = personality,
            intensity = effectiveIntensity,
            progress01 = progress,
            transition01 = easedTransition,
            remainingMs = max(0L, current.endsAtMs - nowMs),
            pose = operationalPose(emotionalPose),
            sound = current.emotion.sound
        )
    }

    private fun operationalPose(emotionalPose: EmotionPoseSpec): EmotionPoseSpec {
        if (operationalState == OperationalState.IDLE) return emotionalPose
        return emotionalPose.blendedToward(
            operationalState.pose,
            operationalState.poseWeight
        )
    }

    private fun queueOrReject(
        request: EmotionRequest,
        reason: EmotionDecision.Reason
    ): EmotionDecision {
        val current = active
        val incomingPriority = request.priorityOrDefault()
        val queuedPriority = queued?.priorityOrDefault() ?: -1
        // Only one next emotion is kept: the strongest pending intention wins.
        if (current != null && incomingPriority >= queuedPriority) {
            queued = request
            return EmotionDecision.Queued(request, current.emotion)
        }
        return EmotionDecision.Rejected(reason, request.emotion)
    }

    private fun activate(request: EmotionRequest, nowMs: Long): ActiveEmotion {
        val old = active
        if (old != null && old.emotion != request.emotion) {
            previous = old.emotion
            lastEndedAtMs[old.emotion] = nowMs
        }
        val modulatedIntensity = (
            request.intensity.coerceIn(0, 100) *
                personality.intensityScale *
                personality.biasFor(request.emotion)
            ).toInt().coerceIn(0, 100)
        val requestedDuration = request.durationMs ?: request.emotion.defaultDurationMs
        val duration = (requestedDuration.coerceIn(350L, 30_000L) * personality.durationScale)
            .toLong().coerceIn(350L, 30_000L)
        val transition = (baseTransitionMs * personality.transitionScale).toLong().coerceIn(120L, 1_200L)
        val next = ActiveEmotion(
            emotion = request.emotion,
            intensity = modulatedIntensity,
            priority = request.priorityOrDefault(),
            startedAtMs = nowMs,
            endsAtMs = nowMs + duration,
            transitionFrom = old?.emotion ?: previous,
            transitionStartedAtMs = nowMs,
            transitionMs = transition,
            source = request.source
        )
        active = next
        if (queued?.emotion == request.emotion) queued = null
        lastChangeAtMs = nowMs
        return next
    }

    private fun neutralActive(nowMs: Long) = ActiveEmotion(
        Emotion.NEUTRAL, 0, 0, nowMs, nowMs, previous, nowMs, 0L, "neutral"
    )

    private fun EmotionRequest.priorityOrDefault(): Int =
        (priority ?: emotion.defaultPriority).coerceIn(0, 100)
}

/**
 * Adapter to Orbit's existing rendering pose. It only writes [Pose] channels already used
 * by Face.kt, so classic/holographic eyes, neck and legacy `express` keep their behavior.
 */
fun applyEmotionSnapshot(pose: Pose, snapshot: EmotionSnapshot, elapsedMs: Long) {
    val spec = snapshot.pose
    val t = elapsedMs / 1000f
    val motion = snapshot.personality.motionScale
    val bounce = abs(sin(t * 5.2f)) * spec.bounce * motion
    val sway = sin(t * 1.7f) * spec.sway * motion

    pose.grow = spec.grow + bounce * 0.10f
    pose.squint = spec.squint.coerceIn(0.04f, 1.25f)
    pose.glow = spec.glow.coerceIn(0.05f, 1.45f)
    pose.look = (spec.lookX + sway).coerceIn(-1f, 1f) to spec.lookY.coerceIn(-1f, 1f)
    pose.tilt = spec.tilt + sway * 10f
    pose.smile = spec.smile.coerceIn(0f, 1f)
    pose.wink = spec.wink.coerceIn(0f, 1f)
    pose.winkLeft = spec.winkLeft.coerceIn(0f, 1f)
    pose.sideBoost = spec.sideBoost.coerceIn(-0.25f, 0.25f)
    pose.shakeX = spec.shakeX * sin(t * 7f) * motion
    pose.shakeY = (spec.shakeY + bounce * 0.35f).coerceIn(-0.8f, 0.8f)
    pose.neckPan = spec.neckPan.coerceIn(-40f, 40f)
    pose.neckTilt = (spec.neckTilt - bounce * 4f).coerceIn(-30f, 30f)
}
