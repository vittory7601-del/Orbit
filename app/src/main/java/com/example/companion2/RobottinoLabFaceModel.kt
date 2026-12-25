package com.example.companion2

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure model for the Robottino Lab mask inside Orbit (Betty, 25 Dec 2026).
 *
 * No Compose/Android/Gemini dependency: every rule Betty approved in Robottino Lab is
 * expressed as numbers here and unit-tested, while [RobottinoLabFace] only draws them.
 * Approved Lab rules carried over: mask always recognisable and big in the foreground;
 * mouth always entirely inside the mask, truly neutral at rest and changing with the
 * emotion; speaking opens the mouth with a simulated syllable envelope (not phoneme
 * lip-sync) without forcing a smile; small triangular nose high above the mouth;
 * eyebrows touching the eyelids and following them, never raised toward the head;
 * Dolce upper-only eyelid clip, eyes reduced by 20%, skin palette with Medio default;
 * small eyelashes mainly visible on closed eyes; Con viso donut eyes; Semplice angled
 * lid cuts with no mouth/nose/brows/lashes; mixed emotions; manga effects beside the
 * face, maximum two, never over the mask or mouth; calibrated blink.
 */

enum class OrbitFaceChoice(val id: String, val italianLabel: String) {
    ORBIT_ORIGINAL("orbit", "Orbit originale"),
    ROBOTTINO_LAB("robottino_lab", "Maschera Robottino Lab");

    companion object {
        fun fromId(raw: String?): OrbitFaceChoice =
            entries.firstOrNull { it.id == raw?.trim()?.lowercase() } ?: ROBOTTINO_LAB
    }
}

enum class LabFaceMode(val id: String, val italianLabel: String) {
    SEMPLICE("semplice", "Semplice"),
    CON_VISO("con_viso", "Con viso"),
    DOLCE("dolce", "Dolce");

    /** Semplice is eyes only, exactly as approved in Robottino Lab. */
    val hasMouth: Boolean get() = this != SEMPLICE
    val hasNose: Boolean get() = this != SEMPLICE
    val hasBrows: Boolean get() = this != SEMPLICE
    val hasLashes: Boolean get() = this != SEMPLICE

    /** Dolce eyes are 20% smaller than the other modes (Betty, 25 Dec 2026). */
    val eyeScale: Float get() = if (this == DOLCE) DOLCE_EYE_SCALE else 1f

    /** Small lashes: 3 per eye Con viso, 4 Dolce, none Semplice. */
    val lashesPerEye: Int get() = when (this) { SEMPLICE -> 0; CON_VISO -> 3; DOLCE -> 4 }

    companion object {
        fun fromId(raw: String?): LabFaceMode =
            entries.firstOrNull { it.id == raw?.trim()?.lowercase() } ?: CON_VISO
    }
}

const val DOLCE_EYE_SCALE: Float = 0.80f

/** Dolce skin palette: same presets/default approved in Robottino Lab. Colours are ARGB. */
data class LabSkinPalette(
    val id: String,
    val italianLabel: String,
    val faceArgb: Long,
    val blushArgb: Long,
    val noseArgb: Long,
    val isDefault: Boolean = false
) {
    companion object {
        val PRESETS: List<LabSkinPalette> = listOf(
            LabSkinPalette("default", "Blu originale", 0xFF1447C8, 0xFFF49AC1, 0xFFF49AC1),
            LabSkinPalette("porcellana", "Porcellana", 0xFFFFE0BD, 0xFFF6A6B2, 0xFFE88CA0),
            LabSkinPalette("chiaro", "Chiaro", 0xFFF1C27D, 0xFFE58E8E, 0xFFD9777F),
            LabSkinPalette("medio-chiaro", "Medio chiaro", 0xFFE0AC69, 0xFFD9776F, 0xFFC65F63),
            LabSkinPalette("medio", "Medio", 0xFFC68642, 0xFFB85C58, 0xFFA84F52, isDefault = true),
            LabSkinPalette("dorato", "Dorato", 0xFFA9744F, 0xFF9C554E, 0xFF8F484C),
            LabSkinPalette("scuro", "Scuro", 0xFF8D5524, 0xFF7E463F, 0xFF713C3D),
            LabSkinPalette("ebano", "Ebano", 0xFF5C3836, 0xFF6E403F, 0xFF5F3438)
        )

        /** Medio is the default (Betty, 25 Dec 2026). */
        val DEFAULT: LabSkinPalette = PRESETS.first { it.isDefault }

        fun fromId(raw: String?): LabSkinPalette =
            PRESETS.firstOrNull { it.id == raw?.trim()?.lowercase() } ?: DEFAULT

        /**
         * Custom colour from a `#rgb`/`#rrggbb` hex string; blush/nose are harmonised
         * toward pink. Returns null for anything invalid, never invents a colour.
         */
        fun custom(rawHex: String?): LabSkinPalette? {
            val rgb = parseHexRgb(rawHex) ?: return null
            fun mix(channel: Int, target: Int, amount: Float): Int =
                (channel + (target - channel) * amount).toInt().coerceIn(0, 255)
            fun argb(r: Int, g: Int, b: Int): Long =
                0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
            return LabSkinPalette(
                id = "personalizzato",
                italianLabel = "Personalizzato",
                faceArgb = argb(r, g, b),
                blushArgb = argb(mix(r, 244, 0.35f), mix(g, 120, 0.35f), mix(b, 140, 0.35f)),
                noseArgb = argb(mix(r, 210, 0.30f), mix(g, 90, 0.30f), mix(b, 110, 0.30f))
            )
        }

        fun parseHexRgb(rawHex: String?): Int? {
            val text = rawHex?.trim()?.lowercase() ?: return null
            val short = Regex("^#([0-9a-f]{3})$").matchEntire(text)
            if (short != null) {
                val h = short.groupValues[1]
                return "${h[0]}${h[0]}${h[1]}${h[1]}${h[2]}${h[2]}".toIntOrNull(16)
            }
            if (!Regex("^#[0-9a-f]{6}$").matches(text)) return null
            return text.drop(1).toIntOrNull(16)
        }
    }
}

/** Persisted face choice; Settings.kt remains the single persistence owner. */
data class LabFaceSettings(
    val choice: OrbitFaceChoice = OrbitFaceChoice.ROBOTTINO_LAB,
    val mode: LabFaceMode = LabFaceMode.CON_VISO,
    val paletteId: String = LabSkinPalette.DEFAULT.id,
    val customPaletteHex: String? = null
) {
    fun palette(): LabSkinPalette =
        if (paletteId == "personalizzato") {
            LabSkinPalette.custom(customPaletteHex) ?: LabSkinPalette.DEFAULT
        } else {
            LabSkinPalette.fromId(paletteId)
        }

    fun normalized(): LabFaceSettings = copy(
        paletteId = if (paletteId == "personalizzato" &&
            LabSkinPalette.custom(customPaletteHex) != null
        ) "personalizzato" else LabSkinPalette.fromId(paletteId).id,
        customPaletteHex = if (paletteId == "personalizzato") customPaletteHex else null
    )
}

/**
 * Numeric Lab face channels. [mouthCurve] -1 frown .. 0 truly neutral .. +1 smile;
 * [mouthOpen] 0 closed .. 1 strong opening; [lidCoverage] is the Dolce upper-only
 * clip plane expressed as how much of the eye the upper lid covers (0 open, 1 closed).
 */
data class LabFacePose(
    val eyeOpen: Float = 1f,
    val eyeGrow: Float = 1f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
    val browLift: Float = 0f,
    val browTilt: Float = 0f,
    val lidCoverage: Float = 0f,
    val lidCutAngleDeg: Float = 0f,
    val mouthCurve: Float = 0f,
    val mouthOpen: Float = 0f,
    val mouthAsymmetry: Float = 0f,
    val cheek: Float = 0f,
    val headTiltDeg: Float = 0f,
    val glow: Float = 1f
) {
    fun clamped(): LabFacePose = copy(
        eyeOpen = eyeOpen.coerceIn(0.02f, 1.25f),
        eyeGrow = eyeGrow.coerceIn(0.75f, 1.35f),
        gazeX = gazeX.coerceIn(-1f, 1f),
        gazeY = gazeY.coerceIn(-1f, 1f),
        browLift = browLift.coerceIn(-1f, 1f),
        browTilt = browTilt.coerceIn(-1f, 1f),
        lidCoverage = lidCoverage.coerceIn(0f, 1f),
        lidCutAngleDeg = lidCutAngleDeg.coerceIn(-35f, 35f),
        mouthCurve = mouthCurve.coerceIn(-1f, 1f),
        mouthOpen = mouthOpen.coerceIn(0f, 1f),
        mouthAsymmetry = mouthAsymmetry.coerceIn(-1f, 1f),
        cheek = cheek.coerceIn(0f, 1f),
        headTiltDeg = headTiltDeg.coerceIn(-14f, 14f),
        glow = glow.coerceIn(0.4f, 1.3f)
    )

    fun blendedToward(other: LabFacePose, amount: Float): LabFacePose {
        val k = amount.coerceIn(0f, 1f)
        fun mix(a: Float, b: Float) = a + (b - a) * k
        return LabFacePose(
            mix(eyeOpen, other.eyeOpen), mix(eyeGrow, other.eyeGrow),
            mix(gazeX, other.gazeX), mix(gazeY, other.gazeY),
            mix(browLift, other.browLift), mix(browTilt, other.browTilt),
            mix(lidCoverage, other.lidCoverage), mix(lidCutAngleDeg, other.lidCutAngleDeg),
            mix(mouthCurve, other.mouthCurve), mix(mouthOpen, other.mouthOpen),
            mix(mouthAsymmetry, other.mouthAsymmetry), mix(cheek, other.cheek),
            mix(headTiltDeg, other.headTiltDeg), mix(glow, other.glow)
        ).clamped()
    }
}

/** Per-emotion Lab pose at intensity 100, before intensity scaling toward neutral. */
fun labBasePose(emotion: Emotion): LabFacePose = when (emotion) {
    Emotion.NEUTRAL -> LabFacePose()
    Emotion.HAPPY -> LabFacePose(
        eyeOpen = 0.72f, eyeGrow = 1.05f, browLift = 0.25f, lidCoverage = 0.18f,
        lidCutAngleDeg = -14f, mouthCurve = 0.85f, mouthOpen = 0.18f, cheek = 0.7f,
        headTiltDeg = -3f, glow = 1.1f
    )
    Emotion.CONTENT -> LabFacePose(
        eyeOpen = 0.82f, browLift = 0.1f, lidCoverage = 0.12f, lidCutAngleDeg = -8f,
        mouthCurve = 0.5f, cheek = 0.45f, glow = 1.05f
    )
    Emotion.ENTHUSIASTIC -> LabFacePose(
        eyeOpen = 1.08f, eyeGrow = 1.2f, browLift = 0.55f, mouthCurve = 1f,
        mouthOpen = 0.55f, cheek = 0.9f, headTiltDeg = -4f, glow = 1.22f
    )
    Emotion.CURIOUS -> LabFacePose(
        eyeOpen = 1.05f, eyeGrow = 1.1f, gazeX = 0.65f, gazeY = -0.15f,
        browLift = 0.4f, browTilt = 0.35f, mouthCurve = 0.12f, mouthOpen = 0.22f,
        mouthAsymmetry = 0.3f, headTiltDeg = 7f, glow = 1.1f
    )
    Emotion.SURPRISED -> LabFacePose(
        eyeOpen = 1.18f, eyeGrow = 1.28f, browLift = 0.8f, mouthCurve = 0f,
        mouthOpen = 0.8f, headTiltDeg = -2f, glow = 1.18f
    )
    Emotion.THOUGHTFUL -> LabFacePose(
        eyeOpen = 0.8f, gazeX = -0.4f, gazeY = -0.55f, browLift = -0.15f,
        browTilt = 0.3f, lidCoverage = 0.15f, mouthCurve = -0.08f,
        mouthAsymmetry = 0.35f, headTiltDeg = -4f, glow = 0.94f
    )
    Emotion.EMPATHETIC -> LabFacePose(
        eyeOpen = 0.85f, gazeY = 0.15f, browLift = 0.2f, browTilt = -0.35f,
        lidCoverage = 0.12f, mouthCurve = 0.28f, cheek = 0.5f, headTiltDeg = 4f,
        glow = 1.04f
    )
    Emotion.MISCHIEVOUS -> LabFacePose(
        eyeOpen = 0.9f, eyeGrow = 1.08f, gazeX = 0.3f, browLift = 0.3f,
        browTilt = 0.55f, lidCutAngleDeg = -10f, mouthCurve = 0.75f,
        mouthOpen = 0.15f, mouthAsymmetry = 0.55f, cheek = 0.6f,
        headTiltDeg = 5f, glow = 1.12f
    )
    Emotion.CONFUSED -> LabFacePose(
        eyeOpen = 0.9f, gazeX = -0.3f, gazeY = -0.2f, browLift = 0.15f,
        browTilt = 0.8f, lidCutAngleDeg = 12f, mouthCurve = -0.25f,
        mouthOpen = 0.18f, mouthAsymmetry = 0.65f, headTiltDeg = -7f, glow = 1.02f
    )
    Emotion.SLEEPY -> LabFacePose(
        eyeOpen = 0.32f, eyeGrow = 0.95f, gazeY = 0.3f, browLift = -0.45f,
        lidCoverage = 0.72f, lidCutAngleDeg = 18f, mouthCurve = -0.05f,
        mouthOpen = 0.3f, headTiltDeg = 4f, glow = 0.72f
    )
}

/**
 * Simulated speaking envelope: irregular syllables with brief pauses. Honest limit,
 * already stated to Betty in Lab: without real audio this is not phoneme lip-sync.
 * Returns 0..1 mouth opening; the emotional curve is preserved by the caller, so a
 * sad/empathetic face never gains a forced smile while speaking.
 */
fun labSpeakingEnvelope(nowMs: Long): Float {
    val t = nowMs / 1000.0
    val syllable = abs(sin(t * 11.0)) * 0.65 + abs(sin(t * 5.3 + 1.1)) * 0.35
    val pause = if (sin(t * 1.7) > 0.86) 0.08 else 1.0
    return (syllable * pause).toFloat().coerceIn(0f, 1f)
}

/**
 * Calibrated blink (Lab Level-0, no camera): light blink ~175 ms with fast close,
 * brief hold, slower reopen; heavy/sleepy ~475 ms. Returns eye-open factor 0..1.
 * [wide] (surprise) reduces coverage without cancelling the blink; [squint] adds a
 * gentle partial closure.
 */
fun labBlinkOpenFactor(nowMs: Long, heavy: Boolean = false, wide: Float = 0f, squint: Float = 0f): Float {
    val period = if (heavy) 2_600L else 3_400L
    val phase = ((nowMs % period) + period) % period
    val closeMs = if (heavy) 140L else 60L
    val holdMs = if (heavy) 120L else 35L
    val openMs = if (heavy) 215L else 80L
    val closed = when {
        phase < closeMs -> phase.toFloat() / closeMs
        phase < closeMs + holdMs -> 1f
        phase < closeMs + holdMs + openMs ->
            1f - (phase - closeMs - holdMs).toFloat() / openMs
        else -> 0f
    }
    val coverage = (closed * (1f - 0.45f * wide.coerceIn(0f, 1f)) +
        0.35f * squint.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    return 1f - coverage
}

/** Manga effects beside the face: closed catalog, sides only, maximum two. */
enum class LabMangaEffect(val id: String, val italianLabel: String) {
    HEART("cuore", "Cuore"), FLOWER("fiorellino", "Fiorellino"),
    MUSIC("nota", "Nota musicale"), SPARKLES("scintille", "Scintille"),
    STAR("stellina", "Stellina"), EXCLAMATION("esclamazione", "Esclamazione"),
    QUESTION("interrogativo", "Punto interrogativo"), SPIRAL("spirale", "Spirale"),
    SWEAT("sudore", "Goccia di sudore"), TEAR("lacrima", "Lacrima"),
    CLOUD("nuvola", "Nuvola"), ANGER("rabbia", "Segno di rabbia"),
    LIGHTNING("fulmine", "Fulmine"), SLEEP_Z("sonno_z", "Z del sonno"),
    THOUGHT_DOTS("puntini", "Puntini di pensiero"),
    THOUGHT_CLOUD("nuvoletta", "Nuvoletta di pensiero"),
    ATTENTION("attenzione", "Linee di attenzione"), SPEECH("fumetto", "Fumetto")
}

data class LabPlacedEffect(val effect: LabMangaEffect, val onLeft: Boolean, val scale: Float)

fun labEffectsFor(emotion: Emotion): List<LabMangaEffect> = when (emotion) {
    Emotion.NEUTRAL -> emptyList()
    Emotion.HAPPY -> listOf(LabMangaEffect.HEART, LabMangaEffect.SPARKLES)
    Emotion.CONTENT -> listOf(LabMangaEffect.FLOWER)
    Emotion.ENTHUSIASTIC -> listOf(LabMangaEffect.MUSIC, LabMangaEffect.STAR)
    Emotion.CURIOUS -> listOf(LabMangaEffect.QUESTION, LabMangaEffect.ATTENTION)
    Emotion.SURPRISED -> listOf(LabMangaEffect.EXCLAMATION, LabMangaEffect.SPARKLES)
    Emotion.THOUGHTFUL -> listOf(LabMangaEffect.THOUGHT_CLOUD, LabMangaEffect.THOUGHT_DOTS)
    Emotion.EMPATHETIC -> listOf(LabMangaEffect.HEART, LabMangaEffect.FLOWER)
    Emotion.MISCHIEVOUS -> listOf(LabMangaEffect.STAR, LabMangaEffect.MUSIC)
    Emotion.CONFUSED -> listOf(LabMangaEffect.SPIRAL, LabMangaEffect.QUESTION)
    Emotion.SLEEPY -> listOf(LabMangaEffect.SLEEP_Z, LabMangaEffect.CLOUD)
}

/**
 * Mixed-emotion effects: one per emotion, held Ascolta/Parla takes a slot, always
 * maximum two and always placed on the sides, never over mask/mouth. Intensity 0
 * shows none; gentle intensity shows one.
 */
fun labPlacedEffects(
    primary: Emotion,
    secondary: Emotion?,
    intensity: Int,
    held: OperationalState
): List<LabPlacedEffect> {
    val k = intensity.coerceIn(0, 100)
    if (k == 0) return emptyList()
    val chosen = mutableListOf<LabMangaEffect>()
    labEffectsFor(primary).firstOrNull()?.let { chosen += it }
    if (secondary != null && secondary != primary) {
        labEffectsFor(secondary).firstOrNull { it !in chosen }?.let { chosen += it }
    }
    if (chosen.size < 2) {
        labEffectsFor(primary).drop(1).firstOrNull { it !in chosen }?.let { chosen += it }
    }
    val heldEffect = when (held) {
        OperationalState.LISTENING -> LabMangaEffect.ATTENTION
        OperationalState.RESPONDING -> LabMangaEffect.SPEECH
        OperationalState.THINKING -> LabMangaEffect.THOUGHT_DOTS
        else -> null
    }
    if (heldEffect != null && heldEffect !in chosen) {
        if (chosen.size >= 2) chosen[1] = heldEffect else chosen += heldEffect
    }
    val limit = if (k < 35) 1 else 2
    val scale = 0.65f + 0.55f * (k / 100f)
    return chosen.take(limit).mapIndexed { index, effect ->
        LabPlacedEffect(effect, onLeft = index == 0, scale = scale)
    }
}

/**
 * Full Lab pose for one frame. Mixed emotions blend primary/secondary with normalised
 * weights (anti-contradiction: an opposite mouth curve is won by the heavier weight,
 * in proportion to the difference); intensity interpolates neutral -> pose, so
 * intensity 0 is exactly neutral; Ascolta widens attention, Parla opens the mouth
 * with the simulated envelope while preserving the emotional curve; Riposo closes.
 */
fun labFacePose(
    primary: Emotion,
    intensity: Int,
    operational: OperationalState = OperationalState.IDLE,
    secondary: Emotion? = null,
    primaryWeight: Float = 1f,
    secondaryWeight: Float = 0f,
    nowMs: Long = 0L,
    blinkEnabled: Boolean = true
): LabFacePose {
    val k = intensity.coerceIn(0, 100) / 100f
    var pose = LabFacePose().blendedToward(labBasePose(primary), k)
    if (secondary != null && secondaryWeight > 0f) {
        val total = max(0.0001f, primaryWeight + secondaryWeight)
        val w = (secondaryWeight / total).coerceIn(0f, 1f)
        val secondaryPose = LabFacePose().blendedToward(labBasePose(secondary), k)
        val blended = pose.blendedToward(secondaryPose, w)
        // Anti-contradiction on the mouth: opposite curves do not cancel into a
        // meaningless flat line unless the weights are truly equal.
        val curve = if (pose.mouthCurve * secondaryPose.mouthCurve < 0f) {
            val diff = abs(1f - 2f * w)
            val winner = if (w < 0.5f) pose.mouthCurve else secondaryPose.mouthCurve
            winner * diff
        } else {
            blended.mouthCurve
        }
        pose = blended.copy(mouthCurve = curve)
    }

    pose = when (operational) {
        OperationalState.LISTENING -> pose.copy(
            eyeOpen = min(1.15f, pose.eyeOpen * 1.12f),
            eyeGrow = min(1.25f, pose.eyeGrow * 1.06f),
            mouthOpen = pose.mouthOpen * 0.4f,
            mouthCurve = pose.mouthCurve * 0.7f,
            glow = min(1.25f, pose.glow * 1.08f)
        )
        OperationalState.THINKING -> pose.copy(
            gazeX = if (pose.gazeX == 0f) -0.35f else pose.gazeX,
            gazeY = min(pose.gazeY, -0.35f),
            mouthCurve = pose.mouthCurve * 0.5f,
            mouthOpen = pose.mouthOpen * 0.3f
        )
        OperationalState.RESPONDING -> pose.copy(
            mouthOpen = max(pose.mouthOpen * 0.35f, labSpeakingEnvelope(nowMs) * 0.85f),
            glow = min(1.25f, pose.glow * 1.06f)
        )
        OperationalState.RESTING -> pose.copy(
            eyeOpen = 0.06f, lidCoverage = 0.95f, mouthCurve = 0f,
            mouthOpen = 0.08f, glow = 0.5f, browLift = -0.5f
        )
        OperationalState.IDLE -> pose
    }

    if (blinkEnabled && operational != OperationalState.RESTING) {
        val heavy = primary == Emotion.SLEEPY || pose.eyeOpen < 0.45f
        val wide = if (primary == Emotion.SURPRISED) 0.8f else 0f
        val blink = labBlinkOpenFactor(nowMs, heavy = heavy, wide = wide)
        pose = pose.copy(
            eyeOpen = pose.eyeOpen * blink,
            lidCoverage = max(pose.lidCoverage, (1f - blink) * 0.95f)
        )
    }
    return pose.clamped()
}

/** Convenience: pose straight from the existing engine snapshot. */
fun labFacePose(
    snapshot: EmotionSnapshot,
    secondary: Emotion? = null,
    primaryWeight: Float = 1f,
    secondaryWeight: Float = 0f,
    nowMs: Long = 0L
): LabFacePose = labFacePose(
    primary = snapshot.current,
    intensity = snapshot.intensity,
    operational = snapshot.operationalState,
    secondary = secondary,
    primaryWeight = primaryWeight,
    secondaryWeight = secondaryWeight,
    nowMs = nowMs
)

/**
 * Normalised face geometry (0..1 of the drawing box). The shell fills the foreground;
 * the mask sits inside it; the nose is high above the mouth; the mouth box, even at
 * maximum opening/curve, stays entirely inside the mask.
 */
data class LabFaceGeometry(
    val shellLeft: Float, val shellTop: Float, val shellRight: Float, val shellBottom: Float,
    val maskLeft: Float, val maskTop: Float, val maskRight: Float, val maskBottom: Float,
    val eyeCenterY: Float, val eyeOffsetX: Float, val eyeRadiusX: Float, val eyeRadiusY: Float,
    val noseCenterY: Float, val mouthCenterY: Float,
    val mouthHalfWidth: Float, val mouthHalfHeight: Float
) {
    val maskCenterX: Float get() = (maskLeft + maskRight) / 2f
    val maskWidth: Float get() = maskRight - maskLeft
    val maskHeight: Float get() = maskBottom - maskTop

    /** True when the widest/tallest possible mouth still lies inside the mask. */
    fun mouthInsideMask(): Boolean =
        maskCenterX - mouthHalfWidth > maskLeft + 0.02f &&
            maskCenterX + mouthHalfWidth < maskRight - 0.02f &&
            mouthCenterY - mouthHalfHeight > maskTop + 0.02f &&
            mouthCenterY + mouthHalfHeight < maskBottom - 0.02f

    companion object {
        fun compute(): LabFaceGeometry = LabFaceGeometry(
            shellLeft = 0.04f, shellTop = 0.03f, shellRight = 0.96f, shellBottom = 0.97f,
            maskLeft = 0.16f, maskTop = 0.16f, maskRight = 0.84f, maskBottom = 0.86f,
            eyeCenterY = 0.42f, eyeOffsetX = 0.145f,
            eyeRadiusX = 0.085f, eyeRadiusY = 0.115f,
            noseCenterY = 0.585f, mouthCenterY = 0.72f,
            mouthHalfWidth = 0.13f, mouthHalfHeight = 0.075f
        )
    }
}
