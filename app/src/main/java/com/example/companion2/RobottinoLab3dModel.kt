package com.example.companion2

import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure model for Betty's Orbit/Lab 3D mode (25 Dec 2026).
 *
 * This is an original pseudo-3D character inspired by the proportions in Betty's
 * reference image; no image asset is copied or embedded. The whole character stays
 * big in the foreground, while every facial/emotional element is geometrically
 * constrained inside the luminous screen/mask. No Compose, Android or Gemini types
 * are used here, so the safety rules can be unit-tested on the JVM.
 */

/** Persisted by Settings.kt. Betty asked to enable 3D, therefore default is ON. */
data class Lab3dSettings(
    val enabled: Boolean = true
) {
    fun normalized(): Lab3dSettings = this

    companion object {
        val DEFAULT = Lab3dSettings(enabled = true)
    }
}

enum class Lab3dRenderChoice {
    ORBIT_ORIGINAL,
    LAB_MASK_2D,
    LAB_CHARACTER_3D
}

/**
 * Resolution order is deliberately conservative: Orbit original remains available;
 * Lab 3D is used only for the Lab face when enabled; disabling 3D falls back to the
 * already-approved 2D Lab mask rather than deleting or replacing it.
 */
fun lab3dRenderChoice(faceSettings: LabFaceSettings, lab3dSettings: Lab3dSettings): Lab3dRenderChoice =
    when {
        faceSettings.normalized().choice == OrbitFaceChoice.ORBIT_ORIGINAL ->
            Lab3dRenderChoice.ORBIT_ORIGINAL
        lab3dSettings.normalized().enabled -> Lab3dRenderChoice.LAB_CHARACTER_3D
        else -> Lab3dRenderChoice.LAB_MASK_2D
    }

data class Lab3dRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun contains(x: Float, y: Float, margin: Float = 0f): Boolean =
        x >= left + margin && x <= right - margin &&
            y >= top + margin && y <= bottom - margin

    fun contains(other: Lab3dRect, margin: Float = 0f): Boolean =
        other.left >= left + margin && other.right <= right - margin &&
            other.top >= top + margin && other.bottom <= bottom - margin
}

/**
 * Normalised character geometry in a portrait-friendly 0..1 square. Rendering maps
 * this square to the smaller screen side and centres it, so the whole character is
 * visible in portrait and landscape. Arms begin below the head/screen and therefore
 * cannot cover the mask.
 */
data class Lab3dGeometry(
    val character: Lab3dRect,
    val head: Lab3dRect,
    val darkFrame: Lab3dRect,
    val screen: Lab3dRect,
    val torso: Lab3dRect,
    val leftArm: Lab3dRect,
    val rightArm: Lab3dRect,
    val leftLeg: Lab3dRect,
    val rightLeg: Lab3dRect,
    val eyeCenterY: Float,
    val eyeOffsetX: Float,
    val eyeRadiusX: Float,
    val eyeRadiusY: Float,
    val noseCenterY: Float,
    val mouth: Lab3dRect,
    val leftEffectCenterX: Float,
    val rightEffectCenterX: Float,
    val effectCenterY: Float,
    val effectRadius: Float
) {
    fun allFaceElementsInsideScreen(): Boolean {
        val eyeBoxes = listOf(-1f, 1f).map { side ->
            val cx = screen.centerX + side * eyeOffsetX
            // Include the largest approved eye growth and Dolce/Con-viso lashes/brows.
            Lab3dRect(
                left = cx - eyeRadiusX * 1.55f,
                top = eyeCenterY - eyeRadiusY * 1.55f,
                right = cx + eyeRadiusX * 1.55f,
                bottom = eyeCenterY + eyeRadiusY * 1.35f
            )
        }
        val effectBoxes = listOf(leftEffectCenterX, rightEffectCenterX).map { cx ->
            Lab3dRect(
                cx - effectRadius,
                effectCenterY - effectRadius,
                cx + effectRadius,
                effectCenterY + effectRadius
            )
        }
        return eyeBoxes.all { screen.contains(it, margin = 0.008f) } &&
            effectBoxes.all { screen.contains(it, margin = 0.008f) } &&
            screen.contains(mouth, margin = 0.012f) &&
            screen.contains(screen.centerX, noseCenterY, margin = 0.02f) &&
            noseCenterY < mouth.top
    }

    fun armsDoNotCoverScreen(): Boolean =
        leftArm.top > screen.bottom && rightArm.top > screen.bottom &&
            leftArm.right < torso.centerX && rightArm.left > torso.centerX

    fun wholeCharacterInsideCanvas(): Boolean =
        character.left >= 0.015f && character.right <= 0.985f &&
            character.top >= 0.015f && character.bottom <= 0.985f

    companion object {
        fun compute(): Lab3dGeometry {
            val screen = Lab3dRect(0.205f, 0.145f, 0.795f, 0.405f)
            return Lab3dGeometry(
                character = Lab3dRect(0.035f, 0.035f, 0.965f, 0.975f),
                head = Lab3dRect(0.145f, 0.045f, 0.855f, 0.475f),
                darkFrame = Lab3dRect(0.175f, 0.105f, 0.825f, 0.445f),
                screen = screen,
                torso = Lab3dRect(0.315f, 0.475f, 0.685f, 0.735f),
                leftArm = Lab3dRect(0.055f, 0.505f, 0.345f, 0.600f),
                rightArm = Lab3dRect(0.655f, 0.505f, 0.945f, 0.600f),
                leftLeg = Lab3dRect(0.335f, 0.700f, 0.485f, 0.965f),
                rightLeg = Lab3dRect(0.515f, 0.700f, 0.665f, 0.965f),
                eyeCenterY = 0.275f,
                eyeOffsetX = 0.145f,
                eyeRadiusX = 0.052f,
                eyeRadiusY = 0.062f,
                noseCenterY = 0.335f,
                mouth = Lab3dRect(0.425f, 0.355f, 0.575f, 0.392f),
                leftEffectCenterX = 0.245f,
                rightEffectCenterX = 0.755f,
                effectCenterY = 0.205f,
                effectRadius = 0.030f
            )
        }
    }
}

/** Small, bounded body motion. Angles are degrees and offsets are normalised. */
data class Lab3dBodyPose(
    val breathScale: Float = 1f,
    val bobY: Float = 0f,
    val bodyTiltDeg: Float = 0f,
    val headTiltDeg: Float = 0f,
    val leftArmDeg: Float = 0f,
    val rightArmDeg: Float = 0f,
    val legSpread: Float = 0f,
    val chestGlow: Float = 0.55f,
    val screenGlow: Float = 1f
) {
    fun clamped(): Lab3dBodyPose = copy(
        breathScale = breathScale.coerceIn(0.985f, 1.025f),
        bobY = bobY.coerceIn(-0.018f, 0.018f),
        bodyTiltDeg = bodyTiltDeg.coerceIn(-5f, 5f),
        headTiltDeg = headTiltDeg.coerceIn(-10f, 10f),
        leftArmDeg = leftArmDeg.coerceIn(-38f, 38f),
        rightArmDeg = rightArmDeg.coerceIn(-38f, 38f),
        legSpread = legSpread.coerceIn(-0.012f, 0.025f),
        chestGlow = chestGlow.coerceIn(0.15f, 1f),
        screenGlow = screenGlow.coerceIn(0.45f, 1.25f)
    )
}

private fun lab3dWave(nowMs: Long, periodMs: Long, phase: Double = 0.0): Float {
    val safePeriod = periodMs.coerceAtLeast(250L).toDouble()
    return sin((nowMs.toDouble() / safePeriod) * PI * 2.0 + phase).toFloat()
}

/**
 * Body motion follows the same emotion/intensity/operational state as the face.
 * Resting is slow and low; listening is attentive; speaking has a gentle bob and
 * alternating arm movement. Motion is intentionally micro, never a dance that hides
 * the screen.
 */
fun lab3dBodyPose(
    snapshot: EmotionSnapshot,
    facePose: LabFacePose,
    nowMs: Long
): Lab3dBodyPose {
    val intensity = snapshot.intensity.coerceIn(0, 100) / 100f
    val resting = snapshot.operationalState == OperationalState.RESTING ||
        snapshot.current == Emotion.SLEEPY
    val breathPeriod = if (resting) 5200L else 3400L
    val breath = lab3dWave(nowMs, breathPeriod)
    val lively = when (snapshot.current) {
        Emotion.ENTHUSIASTIC -> 1f
        Emotion.HAPPY, Emotion.MISCHIEVOUS -> 0.72f
        Emotion.CURIOUS, Emotion.SURPRISED -> 0.58f
        Emotion.CONTENT, Emotion.EMPATHETIC -> 0.34f
        Emotion.SLEEPY -> 0.08f
        else -> 0.42f
    } * intensity
    val speaking = snapshot.operationalState == OperationalState.RESPONDING
    val listening = snapshot.operationalState == OperationalState.LISTENING
    val thinking = snapshot.operationalState == OperationalState.THINKING
    val sway = lab3dWave(nowMs, if (speaking) 1500L else 2800L, phase = 0.7)
    val armWave = lab3dWave(nowMs, if (speaking) 1100L else 2400L, phase = 1.4)

    val baseArm = when (snapshot.current) {
        Emotion.ENTHUSIASTIC -> 24f
        Emotion.HAPPY -> 15f
        Emotion.SURPRISED -> 20f
        Emotion.CURIOUS -> 9f
        Emotion.MISCHIEVOUS -> 13f
        Emotion.EMPATHETIC, Emotion.CONTENT -> 5f
        Emotion.SLEEPY -> -7f
        else -> 7f
    } * intensity

    return Lab3dBodyPose(
        breathScale = 1f + breath * if (resting) 0.006f else 0.010f,
        bobY = sway * (0.003f + lively * 0.008f) + if (speaking) {
            labSpeakingEnvelope(nowMs) * -0.004f
        } else {
            0f
        },
        bodyTiltDeg = sway * (0.7f + lively * 1.8f) + facePose.headTiltDeg * 0.18f,
        headTiltDeg = facePose.headTiltDeg * 0.72f + when {
            listening -> sway * 1.4f
            thinking -> -2.2f
            else -> 0f
        },
        leftArmDeg = -baseArm + armWave * (2f + lively * 7f),
        rightArmDeg = baseArm - armWave * (2f + lively * 7f),
        legSpread = lively * 0.012f,
        chestGlow = 0.38f + intensity * 0.38f + if (speaking) 0.16f else 0f,
        screenGlow = facePose.glow.coerceIn(0.45f, 1.25f)
    ).clamped()
}
