package com.example.companion2

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
 * Original pseudo-3D Robottino Lab character for Orbit.
 *
 * Betty's reference informs only broad proportions: a large rounded rectangular
 * white head, dark frame, luminous screen and a soft whole body. No reference asset
 * is copied. The complete face — eyes, brows, lashes, nose, mouth, mixed-emotion
 * expression and manga effects — is clipped inside the screen/mask.
 */
@Composable
fun RobottinoLab3dFace(
    snapshot: EmotionSnapshot,
    settings: LabFaceSettings,
    lab3dSettings: Lab3dSettings = Lab3dSettings.DEFAULT,
    modifier: Modifier = Modifier,
    secondary: Emotion? = null,
    primaryWeight: Float = 1f,
    secondaryWeight: Float = 0f,
    timeMs: Long = 0L,
    effectsEnabled: Boolean = true
) {
    if (!lab3dSettings.normalized().enabled) {
        RobottinoLabFace(
            snapshot = snapshot,
            settings = settings,
            modifier = modifier,
            secondary = secondary,
            primaryWeight = primaryWeight,
            secondaryWeight = secondaryWeight,
            timeMs = timeMs,
            effectsEnabled = effectsEnabled
        )
        return
    }

    val current = settings.normalized()
    val pose = labFacePose(snapshot, secondary, primaryWeight, secondaryWeight, timeMs)
    val body = lab3dBodyPose(snapshot, pose, timeMs)
    val effects = if (effectsEnabled) {
        labPlacedEffects(snapshot.current, secondary, snapshot.intensity, snapshot.operationalState)
    } else {
        emptyList()
    }

    Canvas(modifier = modifier) {
        val side = min(size.width, size.height)
        val originX = (size.width - side) / 2f
        val originY = (size.height - side) / 2f
        fun x(fraction: Float) = originX + fraction * side
        fun y(fraction: Float) = originY + fraction * side + body.bobY * side
        fun s(fraction: Float) = fraction * side
        fun rect(r: Lab3dRect) = Rect(x(r.left), y(r.top), x(r.right), y(r.bottom))
        fun roundRect(r: Lab3dRect, radius: Float) =
            RoundRect(rect(r), CornerRadius(s(radius), s(radius)))

        val g = Lab3dGeometry.compute()
        val whiteTop = Color(0xFFFFFFFF)
        val whiteMid = Color(0xFFF1F2F7)
        val whiteShade = Color(0xFFC9CEDD)
        val whiteDeep = Color(0xFF9EA8BF)
        val bodyBrush = Brush.verticalGradient(
            colors = listOf(whiteTop, whiteMid, whiteShade),
            startY = y(0.04f),
            endY = y(0.98f)
        )
        val sideBrush = Brush.horizontalGradient(
            colors = listOf(whiteShade, whiteTop, whiteMid, whiteDeep),
            startX = x(0.04f),
            endX = x(0.96f)
        )

        // Ground contact shadow.
        drawOval(
            color = Color(0xFF111827).copy(alpha = 0.20f),
            topLeft = Offset(x(0.25f), y(0.945f)),
            size = Size(s(0.50f), s(0.045f))
        )

        rotate(body.bodyTiltDeg, pivot = Offset(x(0.5f), y(0.72f))) {
            drawLab3dLeg(
                rect = Lab3dRect(
                    g.leftLeg.left - body.legSpread,
                    g.leftLeg.top,
                    g.leftLeg.right - body.legSpread,
                    g.leftLeg.bottom
                ),
                brush = sideBrush,
                x = ::x,
                y = ::y,
                s = ::s,
                left = true
            )
            drawLab3dLeg(
                rect = Lab3dRect(
                    g.rightLeg.left + body.legSpread,
                    g.rightLeg.top,
                    g.rightLeg.right + body.legSpread,
                    g.rightLeg.bottom
                ),
                brush = sideBrush,
                x = ::x,
                y = ::y,
                s = ::s,
                left = false
            )

            // Arms are below the screen by geometry and can never cover the mask.
            drawLab3dArm(
                shoulder = Offset(x(0.375f), y(0.512f)),
                hand = Offset(x(0.072f), y(0.512f)),
                angleDeg = body.leftArmDeg,
                brush = sideBrush,
                s = ::s,
                left = true
            )
            drawLab3dArm(
                shoulder = Offset(x(0.625f), y(0.512f)),
                hand = Offset(x(0.928f), y(0.512f)),
                angleDeg = body.rightArmDeg,
                brush = sideBrush,
                s = ::s,
                left = false
            )

            drawLab3dTorso(g, body, bodyBrush, ::x, ::y, ::s)
        }

        rotate(body.headTiltDeg, pivot = Offset(x(0.5f), y(0.475f))) {
            // Soft drop shadow and bevelled white head volume.
            drawRoundRect(
                color = Color(0xFF111827).copy(alpha = 0.18f),
                topLeft = Offset(x(g.head.left + 0.012f), y(g.head.top + 0.018f)),
                size = Size(s(g.head.width), s(g.head.height)),
                cornerRadius = CornerRadius(s(0.060f), s(0.060f))
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(whiteTop, whiteMid, whiteShade),
                    startY = y(g.head.top),
                    endY = y(g.head.bottom)
                ),
                topLeft = Offset(x(g.head.left), y(g.head.top)),
                size = Size(s(g.head.width), s(g.head.height)),
                cornerRadius = CornerRadius(s(0.060f), s(0.060f))
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.72f),
                topLeft = Offset(x(g.head.left + 0.025f), y(g.head.top + 0.018f)),
                size = Size(s(g.head.width - 0.05f), s(0.055f)),
                cornerRadius = CornerRadius(s(0.045f), s(0.045f))
            )

            // Dark recessed frame.
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF59647C), Color(0xFF303A52), Color(0xFF171E30)),
                    startY = y(g.darkFrame.top),
                    endY = y(g.darkFrame.bottom)
                ),
                topLeft = Offset(x(g.darkFrame.left), y(g.darkFrame.top)),
                size = Size(s(g.darkFrame.width), s(g.darkFrame.height)),
                cornerRadius = CornerRadius(s(0.050f), s(0.050f))
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.18f),
                topLeft = Offset(x(g.darkFrame.left + 0.018f), y(g.darkFrame.top + 0.014f)),
                size = Size(s(g.darkFrame.width - 0.036f), s(0.030f)),
                cornerRadius = CornerRadius(s(0.025f), s(0.025f))
            )

            val screenPath = Path().apply { addRoundRect(roundRect(g.screen, 0.070f)) }
            clipPath(screenPath) {
                drawLab3dScreenFace(
                    geometry = g,
                    pose = pose,
                    mode = current.mode,
                    palette = current.palette(),
                    effects = effects,
                    screenGlow = body.screenGlow,
                    x = ::x,
                    y = ::y,
                    s = ::s
                )
            }

            // Violet luminous inner rim, drawn after the clipped face.
            drawRoundRect(
                color = Color(0xFF8B7CFF).copy(alpha = 0.55f * body.screenGlow.coerceIn(0.45f, 1f)),
                topLeft = Offset(x(g.screen.left), y(g.screen.top)),
                size = Size(s(g.screen.width), s(g.screen.height)),
                cornerRadius = CornerRadius(s(0.040f), s(0.040f)),
                style = Stroke(width = s(0.006f))
            )
        }
    }
}

private fun DrawScope.drawLab3dLeg(
    rect: Lab3dRect,
    brush: Brush,
    x: (Float) -> Float,
    y: (Float) -> Float,
    s: (Float) -> Float,
    left: Boolean
) {
    val path = Path().apply {
        moveTo(x(rect.left + 0.018f), y(rect.top))
        cubicTo(
            x(rect.left), y(rect.top + 0.10f),
            x(rect.left - 0.006f), y(rect.bottom - 0.10f),
            x(rect.left + 0.012f), y(rect.bottom - 0.025f)
        )
        cubicTo(
            x(rect.left + 0.025f), y(rect.bottom),
            x(rect.right - 0.020f), y(rect.bottom),
            x(rect.right - 0.008f), y(rect.bottom - 0.030f)
        )
        cubicTo(
            x(rect.right + 0.004f), y(rect.bottom - 0.12f),
            x(rect.right - 0.010f), y(rect.top + 0.08f),
            x(rect.right - 0.020f), y(rect.top)
        )
        close()
    }
    drawPath(path, brush)
    drawOval(
        color = Color.White.copy(alpha = 0.48f),
        topLeft = Offset(x(if (left) rect.left + 0.025f else rect.left + 0.045f), y(rect.top + 0.055f)),
        size = Size(s(0.035f), s(0.145f))
    )
}

private fun DrawScope.drawLab3dArm(
    shoulder: Offset,
    hand: Offset,
    angleDeg: Float,
    brush: Brush,
    s: (Float) -> Float,
    left: Boolean
) {
    rotate(angleDeg, pivot = shoulder) {
        drawLine(
            brush = brush,
            start = shoulder,
            end = hand,
            strokeWidth = s(0.058f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.55f),
            start = Offset(shoulder.x, shoulder.y - s(0.018f)),
            end = Offset(hand.x, hand.y - s(0.018f)),
            strokeWidth = s(0.020f),
            cap = StrokeCap.Round
        )
        // Soft mitten hand with a small inner thumb.
        drawOval(
            brush = brush,
            topLeft = Offset(hand.x - s(0.031f), hand.y - s(0.030f)),
            size = Size(s(0.062f), s(0.060f))
        )
        val thumbX = hand.x + if (left) s(0.030f) else -s(0.030f)
        drawOval(
            brush = brush,
            topLeft = Offset(thumbX - s(0.025f), hand.y + s(0.008f)),
            size = Size(s(0.050f), s(0.045f))
        )
    }
}

private fun DrawScope.drawLab3dTorso(
    g: Lab3dGeometry,
    body: Lab3dBodyPose,
    brush: Brush,
    x: (Float) -> Float,
    y: (Float) -> Float,
    s: (Float) -> Float
) {
    val breath = (body.breathScale - 1f) * 0.35f
    val torso = Path().apply {
        moveTo(x(0.395f - breath), y(0.418f))
        cubicTo(x(0.360f - breath), y(0.475f), x(0.365f - breath), y(0.600f), x(0.400f), y(0.640f))
        cubicTo(x(0.445f), y(0.660f), x(0.555f), y(0.660f), x(0.600f), y(0.640f))
        cubicTo(x(0.635f + breath), y(0.600f), x(0.640f + breath), y(0.475f), x(0.605f + breath), y(0.418f))
        cubicTo(x(0.550f), y(0.400f), x(0.450f), y(0.400f), x(0.395f - breath), y(0.418f))
        close()
    }
    drawPath(torso, brush)
    drawOval(
        color = Color.White.copy(alpha = 0.50f),
        topLeft = Offset(x(0.405f), y(0.445f)),
        size = Size(s(0.060f), s(0.110f))
    )

    // Discreet >-- chest symbol, softly embossed/glowing.
    val symbolColor = Color(0xFF8B7CFF).copy(alpha = 0.28f + body.chestGlow * 0.48f)
    val triangle = Path().apply {
        moveTo(x(0.445f), y(0.500f))
        lineTo(x(0.490f), y(0.530f))
        lineTo(x(0.445f), y(0.560f))
        close()
    }
    drawPath(triangle, symbolColor)
    listOf(0.515f, 0.565f).forEach { left ->
        drawRoundRect(
            color = symbolColor,
            topLeft = Offset(x(left), y(0.523f)),
            size = Size(s(0.032f), s(0.012f)),
            cornerRadius = CornerRadius(s(0.006f), s(0.006f))
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    g.torso
}

private fun DrawScope.drawLab3dScreenFace(
    geometry: Lab3dGeometry,
    pose: LabFacePose,
    mode: LabFaceMode,
    palette: LabSkinPalette,
    effects: List<LabPlacedEffect>,
    screenGlow: Float,
    x: (Float) -> Float,
    y: (Float) -> Float,
    s: (Float) -> Float
) {
    val p = pose.clamped()
    val screen = geometry.screen
    val faceSurface = when (mode) {
        LabFaceMode.DOLCE -> Color(palette.faceArgb)
        LabFaceMode.CON_VISO -> Color(0xFFF7F8FF)
        LabFaceMode.SEMPLICE -> Color(0xFFFFFFFF)
    }
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                faceSurface,
                faceSurface.copy(alpha = 0.96f),
                if (mode == LabFaceMode.DOLCE) faceSurface else Color(0xFFE9E7FF)
            ),
            startY = y(screen.top),
            endY = y(screen.bottom)
        ),
        topLeft = Offset(x(screen.left), y(screen.top)),
        size = Size(s(screen.width), s(screen.height))
    )

    if (mode == LabFaceMode.DOLCE) {
        // Fringe stays inside the screen because the caller clips this whole face.
        drawArc(
            color = Color(0xFF5B3A29),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(x(screen.left + 0.035f), y(screen.top - 0.055f)),
            size = Size(s(screen.width - 0.07f), s(0.145f))
        )
    }

    // Effects are inside the screen corners, maximum two, never outside the mask.
    effects.take(2).forEach { placed ->
        val cx = x(if (placed.onLeft) geometry.leftEffectCenterX else geometry.rightEffectCenterX)
        drawLab3dEffect(
            effect = placed.effect,
            center = Offset(cx, y(geometry.effectCenterY)),
            radius = s(geometry.effectRadius * placed.scale.coerceIn(0.65f, 1.15f))
        )
    }

    val eyeRx = s(geometry.eyeRadiusX * mode.eyeScale * p.eyeGrow)
    val eyeRy = s(geometry.eyeRadiusY * mode.eyeScale * p.eyeGrow)
    val eyeCy = y(geometry.eyeCenterY + p.gazeY * 0.012f)
    val centers = listOf(
        x(screen.centerX - geometry.eyeOffsetX + p.gazeX * 0.018f),
        x(screen.centerX + geometry.eyeOffsetX + p.gazeX * 0.018f)
    )

    centers.forEachIndexed { index, cx ->
        val left = index == 0
        when (mode) {
            LabFaceMode.SEMPLICE -> drawLab3dSempliceEye(cx, eyeCy, eyeRx, eyeRy, p, left, s)
            LabFaceMode.CON_VISO -> drawLab3dDonutEye(cx, eyeCy, eyeRx, eyeRy, p, s)
            LabFaceMode.DOLCE -> drawLab3dDolceEye(cx, eyeCy, eyeRx, eyeRy, p, faceSurface, left, s)
        }
        if (mode.hasBrows) drawLab3dBrow(cx, eyeCy, eyeRx, eyeRy, p, mode, left, s)
        if (mode.hasLashes) drawLab3dLashes(cx, eyeCy, eyeRx, eyeRy, p, mode, left, s)
    }

    if (p.cheek > 0.03f && mode != LabFaceMode.SEMPLICE) {
        val cheekColor = if (mode == LabFaceMode.DOLCE) {
            Color(palette.blushArgb)
        } else {
            Color(0xFFF49AC1)
        }.copy(alpha = 0.18f + p.cheek * 0.34f)
        listOf(0.315f, 0.685f).forEach { cx ->
            drawOval(
                color = cheekColor,
                topLeft = Offset(x(cx - 0.040f), y(0.318f)),
                size = Size(s(0.080f), s(0.034f))
            )
        }
    }

    if (mode.hasNose) {
        val noseColor = if (mode == LabFaceMode.DOLCE) Color(palette.noseArgb) else Color(0xFF7C6FF0)
        val nose = Path().apply {
            moveTo(x(0.5f), y(geometry.noseCenterY - 0.014f))
            lineTo(x(0.514f), y(geometry.noseCenterY + 0.012f))
            lineTo(x(0.486f), y(geometry.noseCenterY + 0.012f))
            close()
        }
        drawPath(nose, noseColor.copy(alpha = 0.88f))
    }

    if (mode.hasMouth) drawLab3dMouth(geometry, p, mode, x, y, s)

    // Glass highlight, clipped to the screen by the caller.
    val gloss = Path().apply {
        moveTo(x(screen.left + 0.045f), y(screen.bottom))
        lineTo(x(screen.left + 0.235f), y(screen.top))
        lineTo(x(screen.left + 0.360f), y(screen.top))
        lineTo(x(screen.left + 0.150f), y(screen.bottom))
        close()
    }
    drawPath(gloss, Color.White.copy(alpha = 0.13f * screenGlow.coerceIn(0.45f, 1f)))
}

private fun DrawScope.drawLab3dSempliceEye(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    pose: LabFacePose,
    left: Boolean,
    s: (Float) -> Float
) {
    val open = pose.eyeOpen.coerceIn(0.04f, 1.2f)
    val color = Color(0xFF7C6FF0)
    if (open < 0.22f) {
        drawLine(
            color = color,
            start = Offset(cx - rx, cy),
            end = Offset(cx + rx, cy),
            strokeWidth = s(0.010f),
            cap = StrokeCap.Round
        )
        return
    }
    drawOval(
        color = color.copy(alpha = 0.92f),
        topLeft = Offset(cx - rx, cy - ry * open),
        size = Size(rx * 2f, ry * 2f * open)
    )
    // Angled lid cut, contained in the eye/screen.
    val direction = if (left) 1f else -1f
    val cut = pose.lidCutAngleDeg.coerceIn(-35f, 35f) / 35f
    drawLine(
        color = Color.White,
        start = Offset(cx - rx, cy - ry * open * (0.72f - cut * direction * 0.18f)),
        end = Offset(cx + rx, cy - ry * open * (0.72f + cut * direction * 0.18f)),
        strokeWidth = s(0.018f),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawLab3dDonutEye(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    pose: LabFacePose,
    s: (Float) -> Float
) {
    val open = pose.eyeOpen.coerceIn(0.04f, 1.2f)
    if (open < 0.20f) {
        drawLine(
            color = Color(0xFF26315E),
            start = Offset(cx - rx, cy),
            end = Offset(cx + rx, cy),
            strokeWidth = s(0.009f),
            cap = StrokeCap.Round
        )
        return
    }
    drawOval(
        color = Color(0xFF26315E),
        topLeft = Offset(cx - rx, cy - ry * open),
        size = Size(rx * 2f, ry * 2f * open)
    )
    drawOval(
        color = Color(0xFF67E8F9),
        topLeft = Offset(cx - rx * 0.72f, cy - ry * open * 0.72f),
        size = Size(rx * 1.44f, ry * open * 1.44f),
        style = Stroke(width = s(0.010f))
    )
    val pupilX = cx + pose.gazeX * rx * 0.28f
    val pupilY = cy + pose.gazeY * ry * 0.22f
    drawCircle(Color(0xFF101A3D), radius = rx * 0.34f, center = Offset(pupilX, pupilY))
    drawCircle(Color.White, radius = rx * 0.11f, center = Offset(pupilX - rx * 0.12f, pupilY - ry * 0.14f))
}

private fun DrawScope.drawLab3dDolceEye(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    pose: LabFacePose,
    faceSurface: Color,
    left: Boolean,
    s: (Float) -> Float
) {
    val open = pose.eyeOpen.coerceIn(0.04f, 1.2f)
    drawOval(
        color = Color.White,
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    val irisX = cx + pose.gazeX * rx * 0.24f
    val irisY = cy + pose.gazeY * ry * 0.18f
    drawOval(
        color = Color(0xFF6B3F2A),
        topLeft = Offset(irisX - rx * 0.58f, irisY - ry * 0.68f),
        size = Size(rx * 1.16f, ry * 1.36f)
    )
    drawCircle(Color(0xFF1F130E), radius = rx * 0.30f, center = Offset(irisX, irisY))
    drawCircle(Color.White, radius = rx * 0.13f, center = Offset(irisX - rx * 0.18f, irisY - ry * 0.25f))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = rx * 0.07f, center = Offset(irisX + rx * 0.20f, irisY + ry * 0.20f))

    // Upper-only eyelid clip: face surface covers from above; lower eye squashes a
    // little as it closes, exactly as approved for Dolce.
    val coverage = max(pose.lidCoverage, 1f - open).coerceIn(0f, 1f)
    if (coverage > 0.02f) {
        val lidBottom = cy - ry + (ry * 2f * coverage)
        drawRect(
            color = faceSurface,
            topLeft = Offset(cx - rx * 1.08f, cy - ry * 1.08f),
            size = Size(rx * 2.16f, max(0f, lidBottom - (cy - ry * 1.08f)))
        )
        drawLine(
            color = Color(0xFF3A241A).copy(alpha = 0.72f),
            start = Offset(cx - rx * 0.92f, lidBottom),
            end = Offset(cx + rx * 0.92f, lidBottom),
            strokeWidth = s(0.006f),
            cap = StrokeCap.Round
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    left
}

private fun DrawScope.drawLab3dBrow(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    pose: LabFacePose,
    mode: LabFaceMode,
    left: Boolean,
    s: (Float) -> Float
) {
    // Brows touch the eyelid and follow it; lift is deliberately tiny so they are
    // never raised toward the head.
    val coverage = max(pose.lidCoverage, 1f - pose.eyeOpen).coerceIn(0f, 1f)
    val browY = cy - ry * (1.08f - coverage * 0.72f) - s(0.004f) -
        pose.browLift.coerceIn(-1f, 1f) * s(0.006f)
    val tilt = pose.browTilt * s(0.012f) * if (left) 1f else -1f
    val color = if (mode == LabFaceMode.DOLCE) Color(0xFF4A2C1D) else Color(0xFF26315E)
    val path = Path().apply {
        moveTo(cx - rx * 0.82f, browY + tilt)
        quadraticBezierTo(cx, browY - s(0.010f), cx + rx * 0.82f, browY - tilt)
    }
    drawPath(
        path = path,
        color = color.copy(alpha = 0.88f),
        style = Stroke(width = s(0.007f), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawLab3dLashes(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    pose: LabFacePose,
    mode: LabFaceMode,
    left: Boolean,
    s: (Float) -> Float
) {
    val count = mode.lashesPerEye
    if (count == 0) return
    val closed = (1f - pose.eyeOpen).coerceIn(0f, 1f)
    val alpha = 0.38f + closed * 0.55f
    val color = if (mode == LabFaceMode.DOLCE) Color(0xFF3A241A) else Color(0xFF26315E)
    for (i in 0 until count) {
        val fraction = if (count == 1) 0.5f else i.toFloat() / (count - 1).toFloat()
        val angle = (205f + fraction * 130f) * PI.toFloat() / 180f
        val start = Offset(cx + cos(angle) * rx * 0.96f, cy + sin(angle) * ry * max(0.18f, pose.eyeOpen))
        val outward = if (left) -1f else 1f
        val end = Offset(
            start.x + cos(angle) * s(0.014f) + outward * s(0.003f),
            start.y + sin(angle) * s(0.014f)
        )
        drawLine(color.copy(alpha = alpha), start, end, strokeWidth = s(0.005f), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawLab3dMouth(
    geometry: Lab3dGeometry,
    pose: LabFacePose,
    mode: LabFaceMode,
    x: (Float) -> Float,
    y: (Float) -> Float,
    s: (Float) -> Float
) {
    val mouth = geometry.mouth
    val cx = x(mouth.centerX + pose.mouthAsymmetry * 0.012f)
    val cy = y(mouth.centerY)
    val halfW = s(mouth.width / 2f * (0.72f + pose.mouthOpen * 0.28f))
    val curve = pose.mouthCurve.coerceIn(-1f, 1f)
    val color = if (mode == LabFaceMode.DOLCE) Color(0xFF7A332E) else Color(0xFF26315E)

    if (pose.mouthOpen > 0.58f && curve > 0.35f) {
        // Soft D with tongue only for a strong positive opening.
        val path = Path().apply {
            moveTo(cx - halfW, cy - s(0.010f))
            quadraticBezierTo(cx, cy + s(0.010f), cx + halfW, cy - s(0.010f))
            quadraticBezierTo(cx + halfW * 0.72f, cy + s(0.030f), cx, cy + s(0.032f))
            quadraticBezierTo(cx - halfW * 0.72f, cy + s(0.030f), cx - halfW, cy - s(0.010f))
            close()
        }
        drawPath(path, Color(0xFF5B2333))
        drawOval(
            color = Color(0xFFF49AC1),
            topLeft = Offset(cx - halfW * 0.42f, cy + s(0.014f)),
            size = Size(halfW * 0.84f, s(0.016f))
        )
        return
    }

    if (pose.mouthOpen > 0.16f) {
        val halfH = s(0.006f + pose.mouthOpen * 0.020f)
        drawOval(
            color = Color(0xFF5B2333),
            topLeft = Offset(cx - halfW * 0.62f, cy - halfH),
            size = Size(halfW * 1.24f, halfH * 2f)
        )
    }
    val path = Path().apply {
        moveTo(cx - halfW, cy - curve * s(0.008f))
        quadraticBezierTo(
            cx + pose.mouthAsymmetry * s(0.012f),
            cy + curve * s(0.020f),
            cx + halfW,
            cy - curve * s(0.008f) - pose.mouthAsymmetry * s(0.006f)
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = s(0.007f), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawLab3dEffect(effect: LabMangaEffect, center: Offset, radius: Float) {
    when (effect) {
        LabMangaEffect.QUESTION -> drawLab3dEffectText("?", center, radius, Color(0xFFF59E0B))
        LabMangaEffect.EXCLAMATION -> drawLab3dEffectText("!", center, radius, Color(0xFFEF4444))
        LabMangaEffect.SLEEP_Z -> drawLab3dEffectText("Z", center, radius, Color(0xFF38BDF8))
        LabMangaEffect.MUSIC -> drawLab3dEffectText("♪", center, radius, Color(0xFFEC4899))
        LabMangaEffect.HEART -> {
            val path = Path().apply {
                moveTo(center.x, center.y + radius * 0.82f)
                cubicTo(
                    center.x - radius * 1.15f, center.y,
                    center.x - radius * 0.55f, center.y - radius,
                    center.x, center.y - radius * 0.35f
                )
                cubicTo(
                    center.x + radius * 0.55f, center.y - radius,
                    center.x + radius * 1.15f, center.y,
                    center.x, center.y + radius * 0.82f
                )
                close()
            }
            drawPath(path, Color(0xFFF43F5E))
        }
        LabMangaEffect.TEAR, LabMangaEffect.SWEAT -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius)
                cubicTo(
                    center.x + radius * 0.75f, center.y,
                    center.x + radius * 0.55f, center.y + radius * 0.85f,
                    center.x, center.y + radius * 0.9f
                )
                cubicTo(
                    center.x - radius * 0.55f, center.y + radius * 0.85f,
                    center.x - radius * 0.75f, center.y,
                    center.x, center.y - radius
                )
                close()
            }
            drawPath(path, Color(0xFF38BDF8))
        }
        LabMangaEffect.LIGHTNING -> {
            val path = Path().apply {
                moveTo(center.x + radius * 0.25f, center.y - radius)
                lineTo(center.x - radius * 0.55f, center.y + radius * 0.15f)
                lineTo(center.x - radius * 0.02f, center.y + radius * 0.15f)
                lineTo(center.x - radius * 0.28f, center.y + radius)
                lineTo(center.x + radius * 0.62f, center.y - radius * 0.18f)
                lineTo(center.x + radius * 0.05f, center.y - radius * 0.18f)
                close()
            }
            drawPath(path, Color(0xFFFACC15))
        }
        LabMangaEffect.ANGER -> {
            listOf(0f, 90f, 180f, 270f).forEach { degrees ->
                val a = degrees * PI.toFloat() / 180f
                drawLine(
                    color = Color(0xFFEF4444),
                    start = Offset(center.x + cos(a) * radius * 0.25f, center.y + sin(a) * radius * 0.25f),
                    end = Offset(center.x + cos(a) * radius, center.y + sin(a) * radius),
                    strokeWidth = radius * 0.28f,
                    cap = StrokeCap.Round
                )
            }
        }
        LabMangaEffect.CLOUD, LabMangaEffect.THOUGHT_CLOUD -> {
            drawCircle(Color(0xFFCBD5E1), radius * 0.55f, Offset(center.x - radius * 0.42f, center.y + radius * 0.18f))
            drawCircle(Color(0xFFE2E8F0), radius * 0.68f, Offset(center.x, center.y - radius * 0.12f))
            drawCircle(Color(0xFFCBD5E1), radius * 0.52f, Offset(center.x + radius * 0.45f, center.y + radius * 0.18f))
        }
        LabMangaEffect.THOUGHT_DOTS -> {
            listOf(-0.62f, 0f, 0.62f).forEach { offset ->
                drawCircle(Color(0xFF64748B), radius * 0.20f, Offset(center.x + offset * radius, center.y))
            }
        }
        LabMangaEffect.ATTENTION -> {
            listOf(-0.65f, 0f, 0.65f).forEach { offset ->
                drawLine(
                    color = Color(0xFFF59E0B),
                    start = Offset(center.x + offset * radius, center.y + radius * 0.75f),
                    end = Offset(center.x + offset * radius * 0.72f, center.y - radius * 0.75f),
                    strokeWidth = radius * 0.18f,
                    cap = StrokeCap.Round
                )
            }
        }
        LabMangaEffect.SPIRAL -> {
            val path = Path()
            for (i in 0..42) {
                val t = i / 42f
                val a = t * PI.toFloat() * 4.2f
                val r = radius * (0.12f + t * 0.82f)
                val px = center.x + cos(a) * r
                val py = center.y + sin(a) * r
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, Color(0xFF8B5CF6), style = Stroke(width = radius * 0.16f, cap = StrokeCap.Round))
        }
        LabMangaEffect.SPEECH -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - radius, center.y - radius * 0.72f),
                size = Size(radius * 2f, radius * 1.25f),
                cornerRadius = CornerRadius(radius * 0.35f, radius * 0.35f)
            )
            drawCircle(Color(0xFF64748B), radius * 0.14f, Offset(center.x, center.y - radius * 0.10f))
        }
        else -> {
            // Flower, star and sparkles share an original radial petal/spark shape.
            val color = if (effect == LabMangaEffect.FLOWER) Color(0xFFF9A8D4) else Color(0xFFFACC15)
            for (i in 0 until 6) {
                val a = i * PI.toFloat() / 3f
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(center.x + cos(a) * radius, center.y + sin(a) * radius),
                    strokeWidth = radius * 0.24f,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(Color.White, radius * 0.24f, center)
        }
    }
}

private fun DrawScope.drawLab3dEffectText(
    text: String,
    center: Offset,
    radius: Float,
    color: Color
) {
    drawContext.canvas.nativeCanvas.apply {
        val paint = Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            textSize = radius * 1.85f
            this.color = android.graphics.Color.argb(
                (color.alpha * 255).toInt(),
                (color.red * 255).toInt(),
                (color.green * 255).toInt(),
                (color.blue * 255).toInt()
            )
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val baseline = center.y - (paint.descent() + paint.ascent()) / 2f
        drawText(text, center.x, baseline, paint)
    }
}
