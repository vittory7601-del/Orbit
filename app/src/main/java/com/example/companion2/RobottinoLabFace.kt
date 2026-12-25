package com.example.companion2

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Robottino Lab mask drawn natively in Compose Canvas inside Orbit.
 *
 * The mask stays big and in the foreground; manga effects live on the sides and
 * never cover the mask or mouth. All proportions/rules come from the pure model in
 * RobottinoLabFaceModel.kt. [timeMs] is supplied by the existing Face loop (no new
 * thread/timer), which keeps blink and the speaking envelope deterministic.
 */
@Composable
fun RobottinoLabFace(
    snapshot: EmotionSnapshot,
    settings: LabFaceSettings,
    modifier: Modifier = Modifier,
    secondary: Emotion? = null,
    primaryWeight: Float = 1f,
    secondaryWeight: Float = 0f,
    timeMs: Long = 0L,
    effectsEnabled: Boolean = true
) {
    val current = settings.normalized()
    val pose = labFacePose(snapshot, secondary, primaryWeight, secondaryWeight, timeMs)
    val effects = if (effectsEnabled) {
        labPlacedEffects(snapshot.current, secondary, snapshot.intensity, snapshot.operationalState)
    } else {
        emptyList()
    }
    RobottinoLabFace(
        pose = pose,
        mode = current.mode,
        palette = current.palette(),
        effects = effects,
        modifier = modifier
    )
}

@Composable
fun RobottinoLabFace(
    pose: LabFacePose,
    mode: LabFaceMode,
    palette: LabSkinPalette,
    effects: List<LabPlacedEffect>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val side = min(size.width, size.height)
        val originX = (size.width - side) / 2f
        val originY = (size.height - side) / 2f
        fun x(fraction: Float) = originX + fraction * side
        fun y(fraction: Float) = originY + fraction * side
        fun s(fraction: Float) = fraction * side

        val g = LabFaceGeometry.compute()
        val p = pose.clamped()
        val shell = Color(0xFFF4F1EA)
        val shellShade = Color(0xFFD9DEE8)
        val maskBlue = Color(0xFF10265E)
        val cyan = Color(0xFF67E8F9)
        val faceSurface = if (mode == LabFaceMode.DOLCE) Color(palette.faceArgb) else maskBlue

        rotate(degrees = p.headTiltDeg, pivot = Offset(x(0.5f), y(0.5f))) {
            // Shell: one continuous rounded volume, soft uniform shading, no
            // separate bump — the frontal reading of the approved uniform back.
            drawRoundRect(
                color = shell,
                topLeft = Offset(x(g.shellLeft), y(g.shellTop)),
                size = Size(s(g.shellRight - g.shellLeft), s(g.shellBottom - g.shellTop)),
                cornerRadius = CornerRadius(s(0.30f), s(0.30f))
            )
            drawRoundRect(
                color = shellShade.copy(alpha = 0.55f),
                topLeft = Offset(x(g.shellLeft + 0.03f), y(g.shellBottom - 0.20f)),
                size = Size(s(g.shellRight - g.shellLeft - 0.06f), s(0.16f)),
                cornerRadius = CornerRadius(s(0.08f), s(0.08f))
            )

            // Mask / Dolce face surface, always inside the shell.
            drawRoundRect(
                color = faceSurface,
                topLeft = Offset(x(g.maskLeft), y(g.maskTop)),
                size = Size(s(g.maskWidth), s(g.maskHeight)),
                cornerRadius = CornerRadius(s(0.20f), s(0.20f))
            )
            if (mode == LabFaceMode.DOLCE) {
                // Soft fringe along the top of the face surface.
                drawArc(
                    color = Color(0xFF5B3A29),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(x(g.maskLeft + 0.02f), y(g.maskTop - 0.055f)),
                    size = Size(s(g.maskWidth - 0.04f), s(0.20f))
                )
            }

            val eyeRx = s(g.eyeRadiusX * mode.eyeScale * p.eyeGrow)
            val eyeRy = s(g.eyeRadiusY * mode.eyeScale * p.eyeGrow)
            val eyeCy = y(g.eyeCenterY)
            val centers = listOf(x(0.5f - g.eyeOffsetX), x(0.5f + g.eyeOffsetX))

            centers.forEachIndexed { index, cx ->
                val left = index == 0
                when (mode) {
                    LabFaceMode.SEMPLICE -> drawSempliceEye(cx, eyeCy, eyeRx, eyeRy, p, cyan, maskBlue, left)
                    LabFaceMode.CON_VISO -> drawDonutEye(cx, eyeCy, eyeRx, eyeRy, p, cyan, s(1f), left)
                    LabFaceMode.DOLCE -> drawDolceEye(
                        cx, eyeCy, eyeRx, eyeRy, p, faceSurface, s(1f), left
                    )
                }
                if (mode.hasBrows) {
                    drawBrowTouchingLid(cx, eyeCy, eyeRx, eyeRy, p, mode, left, s(1f))
                }
                if (mode.hasLashes) {
                    drawLashes(cx, eyeCy, eyeRx, eyeRy, p, mode, left, s(1f))
                }
            }

            if (mode.hasNose) {
                // Small soft triangle, high above the mouth.
                val noseColor = if (mode == LabFaceMode.DOLCE) {
                    Color(palette.noseArgb)
                } else {
                    Color(0xFFF49AC1)
                }
                val nw = s(0.028f)
                val nh = s(0.034f)
                val ny = y(g.noseCenterY)
                val nose = Path().apply {
                    moveTo(x(0.5f), ny - nh)
                    lineTo(x(0.5f) + nw, ny + nh * 0.7f)
                    quadraticBezierTo(x(0.5f), ny + nh, x(0.5f) - nw, ny + nh * 0.7f)
                    close()
                }
                drawPath(nose, noseColor)
            }

            if (mode == LabFaceMode.DOLCE && p.cheek > 0.03f) {
                val blush = Color(palette.blushArgb).copy(alpha = 0.35f + 0.45f * p.cheek)
                listOf(0.30f, 0.70f).forEach { fx ->
                    drawOval(
                        color = blush,
                        topLeft = Offset(x(fx) - s(0.055f), y(0.60f) - s(0.028f)),
                        size = Size(s(0.11f), s(0.056f))
                    )
                }
            }

            if (mode.hasMouth) {
                drawLabMouth(x(0.5f), y(g.mouthCenterY), s(g.mouthHalfWidth), s(g.mouthHalfHeight), p, mode)
            }
        }

        // Manga effects on the sides only, maximum two, never over the mask.
        effects.take(2).forEach { placed ->
            val cx = x(if (placed.onLeft) 0.075f else 0.925f)
            val cy = y(0.30f)
            drawMangaEffect(placed.effect, cx, cy, s(0.045f) * placed.scale)
        }
    }
}

private fun DrawScope.drawSempliceEye(
    cx: Float, cy: Float, rx: Float, ry: Float,
    pose: LabFacePose, cyan: Color, maskBlue: Color, left: Boolean
) {
    val openRy = max(ry * 0.06f, ry * pose.eyeOpen)
    drawOval(
        color = cyan.copy(alpha = (0.55f + 0.45f * pose.glow).coerceIn(0f, 1f)),
        topLeft = Offset(cx - rx, cy - openRy),
        size = Size(rx * 2f, openRy * 2f)
    )
    // Angled lid cut (FluxGarage-inspired concept, own drawing): a mask-coloured
    // polygon whose slope follows the emotion, mirrored per eye.
    val sign = if (left) 1f else -1f
    val slope = (pose.lidCutAngleDeg / 35f) * ry * 0.55f * sign
    val cutTop = cy - openRy - ry * 0.25f
    val cutBottom = cy - openRy * (0.35f + 0.45f * pose.lidCoverage)
    val cut = Path().apply {
        moveTo(cx - rx * 1.15f, cutTop)
        lineTo(cx + rx * 1.15f, cutTop)
        lineTo(cx + rx * 1.15f, cutBottom + slope)
        lineTo(cx - rx * 1.15f, cutBottom - slope)
        close()
    }
    clipPath(Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(cx - rx, cy - openRy, cx + rx, cy + openRy)
        )
    }) {
        drawPath(cut, maskBlue)
    }
}

private fun DrawScope.drawDonutEye(
    cx: Float, cy: Float, rx: Float, ry: Float,
    pose: LabFacePose, cyan: Color, unit: Float, left: Boolean
) {
    val openRy = max(ry * 0.05f, ry * pose.eyeOpen)
    val ring = max(unit * 0.016f, rx * 0.34f)
    // Donut eye: bright ring, dark hole, pupil following the gaze.
    drawOval(
        color = cyan.copy(alpha = (0.55f + 0.45f * pose.glow).coerceIn(0f, 1f)),
        topLeft = Offset(cx - rx, cy - openRy),
        size = Size(rx * 2f, openRy * 2f),
        style = Stroke(width = ring, cap = StrokeCap.Round)
    )
    val pupilR = rx * 0.30f
    val px = cx + pose.gazeX * rx * 0.38f
    val py = cy + pose.gazeY * openRy * 0.38f
    if (pose.eyeOpen > 0.18f) {
        drawCircle(Color(0xFF06202E), pupilR, Offset(px, py))
        drawCircle(Color.White, pupilR * 0.32f, Offset(px - pupilR * 0.35f, py - pupilR * 0.35f))
    }
    if (left && pose.mouthAsymmetry > 0.5f) {
        // Birichino hint kept subtle on the donut ring.
        drawLine(
            cyan, Offset(cx - rx, cy - openRy * 0.2f), Offset(cx + rx, cy - openRy * 0.2f),
            strokeWidth = ring * 0.7f, cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawDolceEye(
    cx: Float, cy: Float, rx: Float, ry: Float,
    pose: LabFacePose, faceSurface: Color, unit: Float, left: Boolean
) {
    val eyeRect = androidx.compose.ui.geometry.Rect(cx - rx, cy - ry, cx + rx, cy + ry)
    val eyePath = Path().apply { addOval(eyeRect) }
    clipPath(eyePath) {
        drawOval(Color.White, topLeft = Offset(cx - rx, cy - ry), size = Size(rx * 2f, ry * 2f))
        val irisR = rx * 0.62f
        val ix = cx + pose.gazeX * rx * 0.30f
        val iy = cy + pose.gazeY * ry * 0.30f
        drawCircle(Color(0xFF6B4226), irisR, Offset(ix, iy))
        drawCircle(Color(0xFF1A0F08), irisR * 0.52f, Offset(ix, iy))
        drawCircle(Color.White, irisR * 0.28f, Offset(ix - irisR * 0.35f, iy - irisR * 0.38f))
        drawCircle(Color.White.copy(alpha = 0.85f), irisR * 0.14f, Offset(ix + irisR * 0.32f, iy + irisR * 0.30f))

        // Upper-only clip plane, conceptually: the lid is the face surface itself
        // covering the eye from above; the lower eye squashes slightly as it closes.
        val coverage = max(pose.lidCoverage, 1f - pose.eyeOpen.coerceIn(0f, 1f))
        val lidBottom = cy - ry + (ry * 2f) * coverage.coerceIn(0f, 1f)
        drawRect(
            color = faceSurface,
            topLeft = Offset(cx - rx - unit * 0.01f, cy - ry - unit * 0.01f),
            size = Size(rx * 2f + unit * 0.02f, lidBottom - (cy - ry) + unit * 0.01f)
        )
        if (coverage > 0.04f) {
            drawLine(
                color = Color(0xFF3A2418),
                start = Offset(cx - rx * 0.92f, lidBottom),
                end = Offset(cx + rx * 0.92f, lidBottom),
                strokeWidth = max(unit * 0.006f, rx * 0.10f),
                cap = StrokeCap.Round
            )
        }
    }
    drawOval(
        color = Color(0xFF3A2418),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = max(unit * 0.005f, rx * 0.09f))
    )
    if (left && pose.mouthAsymmetry > 0.5f && pose.eyeOpen > 0.3f) {
        // Playful asymmetry is expressed by brows/mouth; eyes stay recognisable.
    }
}

private fun DrawScope.drawBrowTouchingLid(
    cx: Float, cy: Float, rx: Float, ry: Float,
    pose: LabFacePose, mode: LabFaceMode, left: Boolean, unit: Float
) {
    // Brows touch the eyelids and accompany them: their baseline follows the
    // visible top of the eye, they are never raised toward the head.
    val visibleTop = cy - ry * pose.eyeOpen.coerceIn(0.05f, 1.15f)
    val lift = pose.browLift * ry * 0.22f
    val browY = visibleTop - unit * 0.008f - lift
    val sign = if (left) 1f else -1f
    val tilt = pose.browTilt * ry * 0.30f * sign
    val color = if (mode == LabFaceMode.DOLCE) Color(0xFF5B3A29) else Color(0xFFBFEFFF)
    val path = Path().apply {
        moveTo(cx - rx * 0.85f, browY + tilt)
        quadraticBezierTo(cx, browY - ry * 0.22f, cx + rx * 0.85f, browY - tilt)
    }
    drawPath(
        path, color,
        style = Stroke(width = max(unit * 0.007f, rx * 0.13f), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawLashes(
    cx: Float, cy: Float, rx: Float, ry: Float,
    pose: LabFacePose, mode: LabFaceMode, left: Boolean, unit: Float
) {
    val count = mode.lashesPerEye
    if (count == 0) return
    // Discreet when open, readable when closed, as approved.
    val alpha = (0.35f + 0.65f * (1f - pose.eyeOpen.coerceIn(0f, 1f))).coerceIn(0f, 1f)
    val color = if (mode == LabFaceMode.DOLCE) Color(0xFF3A2418) else Color(0xFFBFEFFF)
    val openRy = max(ry * 0.05f, ry * pose.eyeOpen)
    for (i in 0 until count) {
        val fraction = if (count == 1) 0.5f else i.toFloat() / (count - 1)
        val angle = PI * (0.15 + 0.70 * fraction) // along the upper lid
        val startX = cx + (cos(angle) * rx).toFloat() * if (left) 1f else 1f
        val startY = cy - (sin(angle) * openRy).toFloat()
        val len = unit * if (mode == LabFaceMode.DOLCE) 0.020f else 0.015f
        val endX = startX + (cos(angle) * len).toFloat()
        val endY = startY - (sin(angle) * len).toFloat()
        drawLine(
            color.copy(alpha = alpha), Offset(startX, startY), Offset(endX, endY),
            strokeWidth = max(unit * 0.004f, rx * 0.07f), cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawLabMouth(
    cx: Float, cy: Float, halfWidth: Float, halfHeight: Float,
    pose: LabFacePose, mode: LabFaceMode
) {
    val width = halfWidth * (0.55f + 0.45f * max(0.25f, kotlin.math.abs(pose.mouthCurve)))
    val open = pose.mouthOpen.coerceIn(0f, 1f)
    val curve = pose.mouthCurve.coerceIn(-1f, 1f)
    val asym = pose.mouthAsymmetry * halfHeight * 0.45f
    val lip = if (mode == LabFaceMode.DOLCE) Color(0xFF8A3B46) else Color(0xFFBFEFFF)
    val stroke = max(halfWidth * 0.07f, 2f)

    if (open > 0.38f) {
        // Open mouth stays inside the mask box: soft D for strong positive opening,
        // small oval otherwise; speaking preserves the emotional curve.
        val mouthH = halfHeight * (0.35f + 0.65f * open)
        val mouthW = width * if (curve > 0.35f) 0.95f else 0.62f
        val top = cy - mouthH * 0.35f + curve * halfHeight * 0.12f
        val path = Path().apply {
            moveTo(cx - mouthW, top)
            quadraticBezierTo(cx, top - halfHeight * 0.18f + asym, cx + mouthW, top)
            quadraticBezierTo(cx, top + mouthH * 2f, cx - mouthW, top)
            close()
        }
        drawPath(path, Color(0xFF4A1622))
        if (curve > 0.35f && open > 0.55f) {
            drawOval(
                color = Color(0xFFF49AC1),
                topLeft = Offset(cx - mouthW * 0.45f, top + mouthH * 0.95f),
                size = Size(mouthW * 0.9f, mouthH * 0.55f)
            )
        }
        drawPath(path, lip, style = Stroke(width = stroke * 0.7f, cap = StrokeCap.Round))
        return
    }

    // Closed mouth: neutral is a soft almost-straight line, smile/frown curve
    // continuously from it. Never a permanent little smile.
    val controlY = cy + curve * halfHeight * 1.15f + open * halfHeight * 0.35f
    val path = Path().apply {
        moveTo(cx - width, cy - curve * halfHeight * 0.25f)
        quadraticBezierTo(cx + asym, controlY, cx + width, cy - curve * halfHeight * 0.25f - asym * 0.4f)
    }
    drawPath(path, lip, style = Stroke(width = stroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawMangaEffect(effect: LabMangaEffect, cx: Float, cy: Float, r: Float) {
    when (effect) {
        LabMangaEffect.HEART -> {
            val path = Path().apply {
                moveTo(cx, cy + r * 0.85f)
                cubicTo(cx - r * 1.25f, cy, cx - r * 0.65f, cy - r, cx, cy - r * 0.35f)
                cubicTo(cx + r * 0.65f, cy - r, cx + r * 1.25f, cy, cx, cy + r * 0.85f)
                close()
            }
            drawPath(path, Color(0xFFF472B6))
        }
        LabMangaEffect.FLOWER -> {
            for (i in 0 until 5) {
                val a = (i * 72.0 - 90.0) * PI / 180.0
                drawCircle(
                    Color(0xFFF9A8D4), r * 0.48f,
                    Offset(cx + (cos(a) * r * 0.55).toFloat(), cy + (sin(a) * r * 0.55).toFloat())
                )
            }
            drawCircle(Color(0xFFFDE68A), r * 0.38f, Offset(cx, cy))
        }
        LabMangaEffect.STAR, LabMangaEffect.SPARKLES -> {
            val points = if (effect == LabMangaEffect.STAR) 5 else 4
            val path = Path()
            for (i in 0 until points * 2) {
                val a = (i * 180.0 / points - 90.0) * PI / 180.0
                val radius = if (i % 2 == 0) r else r * 0.45f
                val px = cx + (cos(a) * radius).toFloat()
                val py = cy + (sin(a) * radius).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, Color(0xFFFDE68A))
        }
        LabMangaEffect.TEAR, LabMangaEffect.SWEAT -> {
            val path = Path().apply {
                moveTo(cx, cy - r)
                cubicTo(cx + r * 0.8f, cy + r * 0.1f, cx + r * 0.55f, cy + r * 0.9f, cx, cy + r * 0.9f)
                cubicTo(cx - r * 0.55f, cy + r * 0.9f, cx - r * 0.8f, cy + r * 0.1f, cx, cy - r)
                close()
            }
            drawPath(path, Color(0xFF7DD3FC))
        }
        LabMangaEffect.CLOUD, LabMangaEffect.THOUGHT_CLOUD -> {
            drawCircle(Color(0xFFE2E8F0), r * 0.62f, Offset(cx - r * 0.45f, cy + r * 0.15f))
            drawCircle(Color(0xFFE2E8F0), r * 0.78f, Offset(cx, cy - r * 0.15f))
            drawCircle(Color(0xFFE2E8F0), r * 0.58f, Offset(cx + r * 0.5f, cy + r * 0.18f))
        }
        LabMangaEffect.THOUGHT_DOTS -> {
            drawCircle(Color(0xFFBAE6FD), r * 0.22f, Offset(cx - r * 0.55f, cy + r * 0.45f))
            drawCircle(Color(0xFFBAE6FD), r * 0.34f, Offset(cx, cy))
            drawCircle(Color(0xFFBAE6FD), r * 0.48f, Offset(cx + r * 0.55f, cy - r * 0.5f))
        }
        LabMangaEffect.ANGER -> {
            val color = Color(0xFFF87171)
            val w = max(2f, r * 0.22f)
            drawLine(color, Offset(cx - r * 0.7f, cy - r * 0.7f), Offset(cx + r * 0.7f, cy + r * 0.7f), w, StrokeCap.Round)
            drawLine(color, Offset(cx + r * 0.7f, cy - r * 0.7f), Offset(cx - r * 0.7f, cy + r * 0.7f), w, StrokeCap.Round)
            drawArc(color, 20f, 120f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(w, cap = StrokeCap.Round))
            drawArc(color, 200f, 120f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(w, cap = StrokeCap.Round))
        }
        LabMangaEffect.LIGHTNING -> {
            val path = Path().apply {
                moveTo(cx + r * 0.25f, cy - r)
                lineTo(cx - r * 0.55f, cy + r * 0.15f)
                lineTo(cx - r * 0.05f, cy + r * 0.15f)
                lineTo(cx - r * 0.3f, cy + r)
                lineTo(cx + r * 0.6f, cy - r * 0.2f)
                lineTo(cx + r * 0.08f, cy - r * 0.2f)
                close()
            }
            drawPath(path, Color(0xFFFACC15))
        }
        LabMangaEffect.SPIRAL -> {
            drawArc(
                Color(0xFFC4B5FD), -30f, 300f, false,
                Offset(cx - r, cy - r), Size(r * 2f, r * 2f),
                style = Stroke(max(2f, r * 0.18f), cap = StrokeCap.Round)
            )
            drawArc(
                Color(0xFFC4B5FD), 120f, 260f, false,
                Offset(cx - r * 0.55f, cy - r * 0.55f), Size(r * 1.1f, r * 1.1f),
                style = Stroke(max(2f, r * 0.18f), cap = StrokeCap.Round)
            )
        }
        LabMangaEffect.ATTENTION -> {
            val color = Color(0xFF67E8F9)
            for (i in -1..1) {
                drawLine(
                    color,
                    Offset(cx + i * r * 0.55f, cy + r * 0.75f),
                    Offset(cx + i * r * 0.8f, cy - r * 0.75f),
                    max(2f, r * 0.18f), StrokeCap.Round
                )
            }
        }
        LabMangaEffect.SPEECH -> {
            drawRoundRect(
                Color.White, Offset(cx - r, cy - r * 0.75f), Size(r * 2f, r * 1.35f),
                CornerRadius(r * 0.45f, r * 0.45f)
            )
            val tail = Path().apply {
                moveTo(cx - r * 0.25f, cy + r * 0.55f)
                lineTo(cx - r * 0.55f, cy + r * 1.05f)
                lineTo(cx + r * 0.25f, cy + r * 0.55f)
                close()
            }
            drawPath(tail, Color.White)
            drawCircle(Color(0xFF334155), r * 0.14f, Offset(cx - r * 0.4f, cy - r * 0.08f))
            drawCircle(Color(0xFF334155), r * 0.14f, Offset(cx, cy - r * 0.08f))
            drawCircle(Color(0xFF334155), r * 0.14f, Offset(cx + r * 0.4f, cy - r * 0.08f))
        }
        LabMangaEffect.QUESTION -> drawEffectText("?", cx, cy, r, 0xFFFDE68A)
        LabMangaEffect.EXCLAMATION -> drawEffectText("!", cx, cy, r, 0xFFFCA5A5)
        LabMangaEffect.SLEEP_Z -> drawEffectText("Z", cx, cy, r, 0xFFBAE6FD)
        LabMangaEffect.MUSIC -> drawEffectText("♪", cx, cy, r, 0xFFF9A8D4)
    }
}

private fun DrawScope.drawEffectText(text: String, cx: Float, cy: Float, r: Float, argb: Long) {
    drawContext.canvas.nativeCanvas.apply {
        val paint = Paint().apply {
            isAntiAlias = true
            color = argb.toInt()
            textSize = r * 2.1f
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        drawText(text, cx, cy + r * 0.72f, paint)
    }
}
