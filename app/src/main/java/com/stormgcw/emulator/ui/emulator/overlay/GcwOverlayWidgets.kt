package com.stormgcw.emulator.ui.emulator.overlay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapVert
import com.stormgcw.emulator.data.GcwPrefs

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import com.stormgcw.emulator.model.CustomControlPos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.OverlayLayoutPreset
import com.stormgcw.emulator.model.RightStickMapping
import com.stormgcw.emulator.model.SystemOverlayProfile
import com.stormgcw.emulator.ui.theme.SpaceGrotesk
import com.stormgcw.emulator.ui.theme.WatermelonMono
import ru.stormgames.gcw.NativeCore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween


private fun buildUnifiedCrossPath(
    cx: Float,
    cy: Float,
    armWidth: Float,
    armLen: Float,
    outerCornerRadius: Float,
    innerFilletRadius: Float,
): Path {
    val hw = armWidth * 0.5f
    val hl = armLen * 0.5f
    val maxCorner = (hl - hw) * 0.45f
    val rOut = outerCornerRadius.coerceIn(1f, minOf(hw * 0.85f, maxCorner))
    val rIn = innerFilletRadius.coerceIn(1f, (hl - hw - rOut).coerceAtLeast(1f))

    val x0 = cx - hl
    val x1 = cx - hw
    val x2 = cx + hw
    val x3 = cx + hl
    val y0 = cy - hl
    val y1 = cy - hw
    val y2 = cy + hw
    val y3 = cy + hl

    return Path().apply {
        moveTo(x1 + rOut, y0)
        lineTo(x2 - rOut, y0)
        quadraticTo(x2, y0, x2, y0 + rOut)
        lineTo(x2, y1 - rIn)
        quadraticTo(x2, y1, x2 + rIn, y1)
        lineTo(x3 - rOut, y1)
        quadraticTo(x3, y1, x3, y1 + rOut)
        lineTo(x3, y2 - rOut)
        quadraticTo(x3, y2, x3 - rOut, y2)
        lineTo(x2 + rIn, y2)
        quadraticTo(x2, y2, x2, y2 + rIn)
        lineTo(x2, y3 - rOut)
        quadraticTo(x2, y3, x2 - rOut, y3)
        lineTo(x1 + rOut, y3)
        quadraticTo(x1, y3, x1, y3 - rOut)
        lineTo(x1, y2 + rIn)
        quadraticTo(x1, y2, x1 - rIn, y2)
        lineTo(x0 + rOut, y2)
        quadraticTo(x0, y2, x0, y2 - rOut)
        lineTo(x0, y1 + rOut)
        quadraticTo(x0, y1, x0 + rOut, y1)
        lineTo(x1 - rIn, y1)
        quadraticTo(x1, y1, x1, y1 - rIn)
        lineTo(x1, y0 + rOut)
        quadraticTo(x1, y0, x1 + rOut, y0)
        close()
    }
}

@Composable
internal fun Modern3DDpad(
    center: Offset,
    radius: Float,
    style: GcwButtonStyle,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
    dpadStyle: String = "sculpted",
) {
    val density = LocalDensity.current
    val resolvedStyle = remember(dpadStyle) {
        when (dpadStyle.trim().lowercase()) {
            "classic" -> "classic"
            else -> "sculpted"
        }
    }
    val upPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_UP) != 0 } }
    val downPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_DOWN) != 0 } }
    val leftPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_LEFT) != 0 } }
    val rightPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_RIGHT) != 0 } }

    val dpadSpring = remember { spring<Float>(stiffness = 780f, dampingRatio = 0.72f) }
    val upAnim by animateFloatAsState(if (upPressed) 1f else 0f, dpadSpring, label = "dpadUp")
    val downAnim by animateFloatAsState(if (downPressed) 1f else 0f, dpadSpring, label = "dpadDown")
    val leftAnim by animateFloatAsState(if (leftPressed) 1f else 0f, dpadSpring, label = "dpadLeft")
    val rightAnim by animateFloatAsState(if (rightPressed) 1f else 0f, dpadSpring, label = "dpadRight")

    val skirtDepthPx = with(density) { 5.5.dp.toPx() }
    val armWidth = radius * 0.56f
    val armLen = radius * 1.80f
    val outerCornerR = armWidth * 0.21f
    val innerFilletR = armWidth * 0.16f
    val bevelInsetPx = with(density) { 2.8.dp.toPx() }
    val boxHalf = radius * 1.18f
    val boxDp = with(density) { (boxHalf * 2f).toDp() }
    val normalStrokePx = with(density) { 1.4.dp.toPx() }
    val pressedStrokePx = with(density) { 2.3.dp.toPx() }

    val crossPathLocal = remember(boxHalf, armWidth, armLen, outerCornerR, innerFilletR) {
        buildUnifiedCrossPath(boxHalf, boxHalf, armWidth, armLen, outerCornerR, innerFilletR)
    }
    val innerCrossPathLocal = remember(boxHalf, armWidth, armLen, outerCornerR, innerFilletR, bevelInsetPx) {
        buildUnifiedCrossPath(
            cx = boxHalf,
            cy = boxHalf,
            armWidth = (armWidth - bevelInsetPx * 2f).coerceAtLeast(8f),
            armLen = (armLen - bevelInsetPx * 2f).coerceAtLeast(16f),
            outerCornerRadius = (outerCornerR - bevelInsetPx * 0.4f).coerceAtLeast(1f),
            innerFilletRadius = (innerFilletR + bevelInsetPx * 0.3f).coerceAtLeast(1f),
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val tiltX = rightAnim - leftAnim
        val tiltY = downAnim - upAnim
        val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)

        val pad = (armWidth * 0.14f).coerceIn(4f, 11f)
        val sockPath = buildUnifiedCrossPath(
            cx = center.x,
            cy = center.y + 1.5f,
            armWidth = armWidth + pad * 2f,
            armLen = armLen + pad * 2f,
            outerCornerRadius = outerCornerR + pad * 0.35f,
            innerFilletRadius = (innerFilletR - pad * 0.15f).coerceAtLeast(1.5f),
        )
        drawPath(sockPath, Color(0xD805070B))
        drawPath(sockPath, Color.Black.copy(alpha = 0.72f), style = Stroke(width = 2.4f))
        drawPath(sockPath, lerp(style.dpadBorder.copy(alpha = 0.38f), style.glow.copy(alpha = 0.70f), press * 0.50f), style = Stroke(width = 1.5f))

        val capAnchor = Offset(
            center.x + tiltX * skirtDepthPx * 0.14f,
            center.y + press * skirtDepthPx * 0.36f + tiltY * skirtDepthPx * 0.22f,
        )
        val skirtBase = Offset(
            center.x - tiltX * skirtDepthPx * 0.24f,
            center.y + skirtDepthPx * (1f - 0.30f * downAnim + 0.22f * upAnim),
        )
        val skirtDark = lerp(style.dpadBgBottom, Color.Black, 0.62f)
        val skirtMid = lerp(style.dpadBgBottom, Color.Black, 0.38f)

        drawPath(buildUnifiedCrossPath(skirtBase.x, skirtBase.y + 3f, armWidth, armLen, outerCornerR, innerFilletR), Color.Black.copy(alpha = 0.56f))
        for (step in 5 downTo 1) {
            val t = step / 5f
            val lx = skirtBase.x + (capAnchor.x - skirtBase.x) * (1f - t)
            val ly = skirtBase.y + (capAnchor.y - skirtBase.y) * (1f - t)
            drawPath(buildUnifiedCrossPath(lx, ly, armWidth, armLen, outerCornerR, innerFilletR), lerp(skirtMid, skirtDark, t))
        }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - boxHalf).roundToInt(), (center.y - boxHalf).roundToInt()) }
            .size(boxDp)
            .dpad3DTiltGraphicsLayer(
                tiltXProvider = { rightAnim - leftAnim },
                tiltYProvider = { downAnim - upAnim },
                pressProvider = { maxOf(upAnim, downAnim, leftAnim, rightAnim) },
                skirtDepthPx = skirtDepthPx,
                densityPx = density.density,
                resolvedStyle = resolvedStyle,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(boxHalf, boxHalf)
            val tiltX = rightAnim - leftAnim
            val tiltY = downAnim - upAnim
            val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)
            val halfArmL = armLen * 0.5f
            val armDist = armLen * 0.33f
            val lightTop = lerp(style.dpadBgTop, Color.White, 0.14f)
            val darkBot = lerp(style.dpadBgBottom, Color.Black, 0.20f)
            val lx = (-tiltX).coerceIn(-1f, 1f)
            val ly = (-1f - tiltY * 0.6f).coerceIn(-1.4f, 0.6f)

            clipPath(crossPathLocal) {
                drawPath(
                    path = crossPathLocal,
                    brush = Brush.linearGradient(
                        colors = listOf(lightTop, style.dpadBgTop, darkBot),
                        start = Offset(c.x + lx * halfArmL, c.y + ly * halfArmL),
                        end = Offset(c.x - lx * halfArmL, c.y - ly * halfArmL),
                    ),
                )
                if (press > 0.01f) {
                    val glowCenter = Offset(c.x + tiltX * halfArmL * 0.62f, c.y + tiltY * halfArmL * 0.62f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(style.glow.copy(alpha = 0.50f * press), Color.Transparent),
                            center = glowCenter,
                            radius = armLen * 0.50f,
                        ),
                        radius = armLen * 0.50f,
                        center = glowCenter,
                    )
                }
            }

            val satinTop = lerp(style.dpadBgTop, style.dpadBgBottom, 0.25f)
            val satinBot = lerp(style.dpadBgBottom, Color.Black, 0.12f)
            clipPath(innerCrossPathLocal) {
                drawPath(
                    path = innerCrossPathLocal,
                    brush = Brush.linearGradient(
                        colors = listOf(satinTop, satinBot),
                        start = Offset(c.x - tiltX * halfArmL * 0.4f, c.y - halfArmL * 0.85f - tiltY * 14f),
                        end = Offset(c.x + tiltX * halfArmL * 0.4f, c.y + halfArmL * 0.85f + tiltY * 14f),
                    ),
                )
            }
            drawPath(innerCrossPathLocal, color = Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.2f, join = StrokeJoin.Round))
            val strokeW = normalStrokePx + (pressedStrokePx - normalStrokePx) * press
            drawPath(crossPathLocal, color = lerp(style.dpadBorder.copy(alpha = 0.68f), style.glow, press), style = Stroke(width = strokeW, join = StrokeJoin.Round))

            fun drawWedge(dirX: Float, dirY: Float, anim: Float) {
                val armCenter = Offset(c.x + dirX * armDist, c.y + dirY * armDist)
                val w = armWidth * 0.34f
                val d = armWidth * 0.21f
                val px = -dirY
                val py = dirX
                fun wedgePath(ac: Offset): Path {
                    val tip = Offset(ac.x + dirX * d * 0.72f, ac.y + dirY * d * 0.72f)
                    val baseL = Offset(ac.x - dirX * d * 0.48f + px * w * 0.5f, ac.y - dirY * d * 0.48f + py * w * 0.5f)
                    val baseR = Offset(ac.x - dirX * d * 0.48f - px * w * 0.5f, ac.y - dirY * d * 0.48f - py * w * 0.5f)
                    return Path().apply {
                        moveTo(tip.x, tip.y); lineTo(baseL.x, baseL.y); lineTo(baseR.x, baseR.y); close()
                    }
                }
                drawPath(wedgePath(Offset(armCenter.x, armCenter.y + 1.2f)), Color.Black.copy(alpha = 0.52f))
                val wedge = wedgePath(armCenter)
                drawPath(wedge, color = lerp(lerp(style.dpadBgBottom, style.labelColor, 0.24f), style.glow, anim))
                if (anim > 0.01f) {
                    drawPath(wedge, color = style.glow.copy(alpha = 0.85f * anim), style = Stroke(width = 1.6f, join = StrokeJoin.Round))
                }
            }
            drawWedge(0f, -1f, upAnim)
            drawWedge(0f, 1f, downAnim)
            drawWedge(-1f, 0f, leftAnim)
            drawWedge(1f, 0f, rightAnim)

            val cradleR = armWidth * 0.35f
            val focus = Offset(c.x - tiltX * cradleR * 0.24f, c.y + 1.4f - tiltY * cradleR * 0.24f)
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.54f), style.dpadBgBottom.copy(alpha = 0.82f)), center = focus, radius = cradleR),
                radius = cradleR,
                center = c,
            )
            val crescentAngle = if (hypot(tiltX, tiltY) > 0.05f) {
                Math.toDegrees(atan2((-tiltY).toDouble(), (-tiltX).toDouble())).toFloat() - 55f
            } else 205f
            drawArc(
                color = lerp(Color.White.copy(alpha = 0.18f), style.glow.copy(alpha = 0.45f), press * 0.5f),
                startAngle = crescentAngle,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(c.x - cradleR, c.y - cradleR),
                size = Size(cradleR * 2f, cradleR * 2f),
                style = Stroke(width = 1.5f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
internal fun ModernAnalogStick(
    center: Offset,
    radius: Float,
    stickDxProvider: () -> Float,
    stickDyProvider: () -> Float,
    style: GcwButtonStyle,
    touchMaskProvider: () -> Int,
    centerBadge: String? = null,
    stickStyle: String = "classic",
    isArcadeLever: Boolean = false,
) {
    val targetDx = stickDxProvider()
    val targetDy = stickDyProvider()
    val stickSpring = remember { spring<Float>(stiffness = 680f, dampingRatio = 0.68f) }
    val animDx by animateFloatAsState(targetDx, stickSpring, label = "stickDx")
    val animDy by animateFloatAsState(targetDy, stickSpring, label = "stickDy")

    val isDeflected by remember(radius, centerBadge) {
        derivedStateOf {
            hypot(stickDxProvider(), stickDyProvider()) > radius * 0.06f
        }
    }
    val activeGlowAnim by animateFloatAsState(
        targetValue = if (isDeflected) 1f else 0f,
        animationSpec = spring(stiffness = 680f, dampingRatio = 0.72f),
        label = "stickActiveGlow",
    )

    val socketR = radius * 0.98f
    val thumbR = radius * 0.52f

    val socketWellBrush = remember(center, socketR, style) {
        Brush.radialGradient(
            colors = listOf(
                Color(0xCC04060B),
                style.dpadBgBottom.copy(alpha = 0.66f),
                style.dpadBgBottom.copy(alpha = 0.34f),
            ),
            center = center,
            radius = socketR,
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val isArcadeBallTop = isArcadeLever || stickStyle == "arcade_octo"
        if (isArcadeBallTop) {
            // Authentic 8-Way Arcade Lever: metallic octagonal restrictor gate + dust washer + steel shaft + 3D glossy ball-top
            drawCircle(brush = socketWellBrush, radius = socketR, center = center)
            val octo = Path().apply {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val px = center.x + (kotlin.math.cos(a) * socketR * 0.94f).toFloat()
                    val py = center.y + (kotlin.math.sin(a) * socketR * 0.94f).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(octo, color = Color(0xCC060911))
            drawPath(
                octo,
                color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, 0.30f + 0.70f * activeGlowAnim),
                style = Stroke(width = 3.2f, join = StrokeJoin.Round),
            )
            // 8 directional gate notches (N, NE, E, SE, S, SW, W, NW)
            val deflDist8 = hypot(animDx, animDy)
            val deflAngle = if (deflDist8 > radius * 0.10f) {
                var deg = Math.toDegrees(kotlin.math.atan2(animDy.toDouble(), animDx.toDouble()))
                if (deg < 0.0) deg += 360.0
                deg
            } else -1.0
            for (i in 0 until 8) {
                val deg = i * 45.0
                val rad = Math.toRadians(deg)
                val cosA = kotlin.math.cos(rad).toFloat()
                val sinA = kotlin.math.sin(rad).toFloat()
                val diff = if (deflAngle >= 0.0) {
                    val d = kotlin.math.abs(deflAngle - deg)
                    minOf(d, 360.0 - d)
                } else 999.0
                val gateLit = diff < 26.0
                val notchIn = socketR * (if (i % 2 == 0) 0.74f else 0.80f)
                val notchOut = socketR * 0.92f
                drawLine(
                    color = if (gateLit) style.glow else style.dpadBorder.copy(alpha = 0.55f),
                    start = Offset(center.x + cosA * notchIn, center.y + sinA * notchIn),
                    end = Offset(center.x + cosA * notchOut, center.y + sinA * notchOut),
                    strokeWidth = if (gateLit) 3.8f else 2.2f,
                    cap = StrokeCap.Round,
                )
            }

            // Dark arcade dust-washer disc sliding subtly with lever
            val washerC = Offset(center.x + animDx * 0.24f, center.y + animDy * 0.24f)
            val washerR = socketR * 0.42f
            drawCircle(color = Color(0xE00A0D16), radius = washerR, center = washerC)
            drawCircle(color = Color.White.copy(alpha = 0.14f), radius = washerR, center = washerC, style = Stroke(width = 1.6f))
            drawCircle(color = Color(0xFF030508), radius = washerR * 0.42f, center = washerC)

            // Brushed chrome steel lever shaft from center pivot to tilted ball-top
            val ballCenter = Offset(center.x + animDx * 1.08f, center.y + animDy * 1.08f)
            val ballR = radius * 0.46f
            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = Offset(washerC.x + 2f, washerC.y + 4f),
                end = Offset(ballCenter.x + 2f, ballCenter.y + 5f),
                strokeWidth = radius * 0.20f,
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF475569), Color(0xFFE2E8F0), Color(0xFF64748B)),
                    start = washerC,
                    end = ballCenter,
                ),
                start = washerC,
                end = ballCenter,
                strokeWidth = radius * 0.17f,
                cap = StrokeCap.Round,
            )

            // Drop shadow under glossy arcade ball-top
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f),
                    radius = ballR * 1.25f,
                ),
                radius = ballR * 1.25f,
                center = Offset(ballCenter.x + animDx * 0.15f + 2f, ballCenter.y + 6f + animDy * 0.15f),
            )
            // Active neon aura behind ball-top
            if (activeGlowAnim > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(style.glow.copy(alpha = 0.52f * activeGlowAnim), Color.Transparent),
                        center = ballCenter,
                        radius = ballR * 1.32f,
                    ),
                    radius = ballR * 1.32f,
                    center = ballCenter,
                )
            }
            // Glossy 3D spherical arcade ball-top
            val ballHighlight = Offset(ballCenter.x - ballR * 0.30f, ballCenter.y - ballR * 0.32f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lerp(style.btnATop, Color.White, 0.35f),
                        style.btnATop,
                        style.btnABottom,
                        Color(0xFF0A0D16),
                    ),
                    center = ballHighlight,
                    radius = ballR * 1.55f,
                ),
                radius = ballR,
                center = ballCenter,
            )
            // Crisp glass specular reflection dot on top-left of arcade ball
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
                    center = ballHighlight,
                    radius = ballR * 0.42f,
                ),
                radius = ballR * 0.42f,
                center = ballHighlight,
            )
            drawCircle(
                color = lerp(style.dpadBorder.copy(alpha = 0.75f), style.glow, activeGlowAnim),
                radius = ballR,
                center = ballCenter,
                style = Stroke(width = 2.0f + 1.2f * activeGlowAnim),
            )
            return@Canvas
        }
        // 1. Socket ring (supports classic, neon_ring, arcade_octo, tactile_concave, minimal_dot)
        val isMinimalStick = stickStyle == "minimal_dot"
        val isNeonStick = stickStyle == "neon_ring"
        val isOctoStick = stickStyle == "arcade_octo"
        if (!isMinimalStick) {
            drawCircle(brush = socketWellBrush, radius = socketR, center = center)
        }
        if (isOctoStick) {
            val octo = Path().apply {
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val px = center.x + (kotlin.math.cos(a) * socketR).toFloat()
                    val py = center.y + (kotlin.math.sin(a) * socketR).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(octo, color = lerp(style.dpadBorder, style.glow, 0.35f + 0.65f * activeGlowAnim), style = Stroke(width = 3.2f))
        } else if (isNeonStick) {
            drawCircle(
                color = style.glow.copy(alpha = 0.72f + 0.28f * activeGlowAnim),
                radius = socketR,
                center = center,
                style = Stroke(width = 3.6f),
            )
        }
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.52f), style.glow.copy(alpha = 0.85f), activeGlowAnim * 0.55f),
            radius = socketR,
            center = center,
            style = Stroke(width = 2.4f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.10f),
            radius = socketR - 3f,
            center = center,
            style = Stroke(width = 1.1f),
        )

        val tickInner = socketR * 0.82f
        val tickOuter = socketR * 0.94f
        val tickColor = style.dpadBorder.copy(alpha = 0.68f)
        // North, South, East, West ticks
        drawLine(tickColor, Offset(center.x, center.y - tickInner), Offset(center.x, center.y - tickOuter), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x - tickInner, center.y), Offset(center.x - tickOuter, center.y), strokeWidth = 2.4f, cap = StrokeCap.Round)
        drawLine(tickColor, Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), strokeWidth = 2.4f, cap = StrokeCap.Round)

        // 2. Active directional radial rim glow along deflected direction
        val deflDist = hypot(animDx, animDy)
        if (activeGlowAnim > 0.02f && deflDist > 1f) {
            val nx = animDx / deflDist
            val ny = animDy / deflDist
            val rimGlowCenter = Offset(center.x + nx * socketR * 0.88f, center.y + ny * socketR * 0.88f)
            val rimGlowR = socketR * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.glow.copy(alpha = 0.42f * activeGlowAnim), Color.Transparent),
                    center = rimGlowCenter,
                    radius = rimGlowR,
                ),
                radius = rimGlowR,
                center = rimGlowCenter,
            )
        }

        // 3. 3D Thumb Cap at (c.x + animDx, c.y + animDy)
        val thumbCenter = Offset(center.x + animDx, center.y + animDy)

        // Dynamic offset drop shadow
        val shadowCenter = Offset(thumbCenter.x + animDx * 0.14f, thumbCenter.y + 5f + animDy * 0.14f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                center = shadowCenter,
                radius = thumbR * 1.15f,
            ),
            radius = thumbR * 1.15f,
            center = shadowCenter,
        )

        // Expanding active aura ring
        if (activeGlowAnim > 0.01f) {
            val auraR = thumbR * (1.08f + 0.12f * activeGlowAnim)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.glow.copy(alpha = 0.40f * activeGlowAnim), Color.Transparent),
                    center = thumbCenter,
                    radius = auraR,
                ),
                radius = auraR,
                center = thumbCenter,
            )
        }

        // 3D vertical dome gradient + glossy top bevel rim
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(style.dpadBgTop, style.dpadBgBottom),
                startY = thumbCenter.y - thumbR,
                endY = thumbCenter.y + thumbR,
            ),
            radius = thumbR,
            center = thumbCenter,
        )
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.72f), style.glow, activeGlowAnim),
            radius = thumbR,
            center = thumbCenter,
            style = Stroke(width = 2.0f + 1.0f * activeGlowAnim),
        )
        // Glossy top bevel highlight
        drawArc(
            color = Color.White.copy(alpha = 0.30f),
            startAngle = 210f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(thumbCenter.x - thumbR + 2f, thumbCenter.y - thumbR + 2f),
            size = Size((thumbR - 2f) * 2f, (thumbR - 2f) * 2f),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round),
        )

        // Inner concave thumb dish + inner rim highlight
        val dishR = thumbR * 0.66f
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(style.dpadBgBottom, style.dpadBgTop.copy(alpha = 0.92f)),
                startY = thumbCenter.y - dishR,
                endY = thumbCenter.y + dishR,
            ),
            radius = dishR,
            center = thumbCenter,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = dishR,
            center = thumbCenter,
            style = Stroke(width = 1.2f),
        )

        // Central grip ring
        val gripR = thumbR * 0.24f
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.45f), style.glow.copy(alpha = 0.90f), activeGlowAnim),
            radius = gripR,
            center = thumbCenter,
            style = Stroke(width = 1.8f),
        )
        if (!centerBadge.isNullOrBlank()) {
            drawIntoCanvas { canvas ->
                val txtP = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = style.labelColor.copy(alpha = 0.85f).toArgb()
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (thumbR * 0.42f).coerceIn(10f, 22f)
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                }
                canvas.nativeCanvas.drawText(centerBadge, thumbCenter.x, thumbCenter.y + txtP.textSize * 0.36f, txtP)
            }
        }
    }
}

@Composable
internal fun ConcaveCircleButton(
    label: String,
    center: Offset,
    radius: Float,
    topColor: Color,
    bottomColor: Color,
    borderGlow: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val padPx = with(density) { 6.dp.toPx() }
    val boxR = radius + padPx
    val boxDp = with(density) { (boxR * 2f).toDp() }
    val skirtDepthPx = with(density) { 4.4.dp.toPx() }.coerceAtMost(radius * 0.20f)
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 780f, dampingRatio = 0.72f),
        label = "circlePress_$label",
    )
    val normalStrokePx = with(density) { 1.4.dp.toPx() }
    val pressedStrokePx = with(density) { 2.5.dp.toPx() }
    val skirtDark = remember(bottomColor) { lerp(bottomColor, Color.Black, 0.58f) }
    val skirtMid = remember(bottomColor) { lerp(bottomColor, Color.Black, 0.34f) }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - boxR).roundToInt(), (center.y - boxR).roundToInt()) }
            .size(boxDp)
            .drawBehind {
                val c = Offset(boxR, boxR)
                val capY = c.y + skirtDepthPx * 0.80f * pressAnim
                val capR = radius * (1f - 0.032f * pressAnim)

                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xCC030509), Color(0x88070B12), Color.Transparent),
                        Offset(c.x, c.y + skirtDepthPx * 0.45f),
                        radius + padPx * 0.85f,
                    ),
                    radius = radius + padPx * 0.85f,
                    center = Offset(c.x, c.y + skirtDepthPx * 0.45f),
                )
                drawCircle(
                    lerp(Color.White.copy(alpha = 0.14f), borderGlow.copy(alpha = 0.55f), pressAnim),
                    radius + 1.8f,
                    Offset(c.x, c.y + skirtDepthPx * 0.35f),
                    style = Stroke(width = 1.6f),
                )

                if (pressAnim > 0.01f) {
                    val glowR = radius * (1.16f + 0.14f * pressAnim)
                    drawCircle(
                        Brush.radialGradient(listOf(borderGlow.copy(alpha = 0.44f * pressAnim), Color.Transparent), Offset(c.x, capY), glowR),
                        glowR,
                        Offset(c.x, capY),
                    )
                }

                val baseSkirtY = c.y + skirtDepthPx * (1f - 0.12f * pressAnim)
                drawCircle(Color.Black.copy(alpha = 0.56f), capR * 1.01f, Offset(c.x, baseSkirtY + 2f))
                for (step in 3 downTo 1) {
                    val t = step / 3f
                    drawCircle(lerp(skirtMid, skirtDark, t), capR, Offset(c.x, capY + (baseSkirtY - capY) * t))
                }

                val capCenter = Offset(c.x, capY)
                drawCircle(Brush.verticalGradient(listOf(lerp(topColor, Color.White, 0.18f), bottomColor), capY - capR, capY + capR), capR, capCenter)
                val dishR = capR * 0.78f
                drawCircle(Brush.verticalGradient(listOf(lerp(bottomColor, Color.Black, 0.24f), lerp(bottomColor, topColor, 0.65f)), capY - dishR, capY + dishR), dishR, capCenter)
                drawArc(
                    color = lerp(Color.White.copy(alpha = 0.30f), borderGlow.copy(alpha = 0.75f), pressAnim),
                    startAngle = 205f, sweepAngle = 130f, useCenter = false,
                    topLeft = Offset(c.x - capR + 2.5f, capY - capR + 2.5f), size = Size((capR - 2.5f) * 2f, (capR - 2.5f) * 2f),
                    style = Stroke(width = 2.0f, cap = StrokeCap.Round),
                )
                drawCircle(lerp(borderGlow.copy(alpha = 0.70f), borderGlow, pressAnim), capR - 0.8f, capCenter, style = Stroke(width = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim))
                if (pressAnim > 0.01f) drawCircle(borderGlow.copy(alpha = 0.42f * pressAnim), dishR, capCenter, style = Stroke(width = 1.6f))
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val s = 1f - 0.032f * pressAnim
                scaleX = s
                scaleY = s
                translationY = skirtDepthPx * 0.80f * pressAnim
            },
            contentAlignment = Alignment.Center,
        ) {
            if (overrideIcon != null) {
                Icon(
                    imageVector = overrideIcon,
                    contentDescription = label,
                    tint = textColor,
                    modifier = Modifier.size(with(density) { (radius * 0.92f).toDp() }),
                )
            } else {
                Text(
                    text = label,
                    color = textColor,
                    fontFamily = SpaceGrotesk,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun PillButton(
    label: String,
    center: Offset,
    widthPx: Float,
    heightPx: Float,
    bgColor: Color,
    borderColor: Color,
    glowColor: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val padPx = with(density) { 4.dp.toPx() }
    val boxW = widthPx + padPx * 2f
    val boxH = heightPx + padPx * 2f
    val wDp = with(density) { boxW.toDp() }
    val hDp = with(density) { boxH.toDp() }
    val skirtPx = with(density) { 2.6.dp.toPx() }.coerceAtMost(heightPx * 0.22f)
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 780f, dampingRatio = 0.72f),
        label = "pillPress_$label",
    )
    val corner = remember(heightPx) { CornerRadius(heightPx / 2f, heightPx / 2f) }
    val normalStroke = with(density) { 1.2.dp.toPx() }
    val pressedStroke = with(density) { 2.1.dp.toPx() }
    val skirtDark = remember(bgColor) { lerp(bgColor, Color.Black, 0.58f) }
    val skirtMid = remember(bgColor) { lerp(bgColor, Color.Black, 0.34f) }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - boxW / 2f).roundToInt(), (center.y - boxH / 2f).roundToInt()) }
            .size(wDp, hDp)
            .drawBehind {
                val capLeft = padPx
                val capTop = padPx + skirtPx * 0.80f * pressAnim
                val baseTop = padPx + skirtPx * (1f - 0.12f * pressAnim)

                drawRoundRect(
                    color = Color(0xCC030509),
                    topLeft = Offset(capLeft - 1.5f, padPx + skirtPx * 0.40f),
                    size = Size(widthPx + 3f, heightPx + skirtPx * 0.55f),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = lerp(Color.White.copy(alpha = 0.12f), glowColor.copy(alpha = 0.45f), pressAnim),
                    topLeft = Offset(capLeft - 1.5f, padPx + skirtPx * 0.35f),
                    size = Size(widthPx + 3f, heightPx + skirtPx * 0.55f),
                    cornerRadius = corner,
                    style = Stroke(width = 1.4f),
                )
                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.62f
                    drawCircle(
                        Brush.radialGradient(listOf(glowColor.copy(alpha = 0.38f * pressAnim), Color.Transparent), Offset(boxW * 0.5f, capTop + heightPx * 0.5f), glowR),
                        glowR,
                        Offset(boxW * 0.5f, capTop + heightPx * 0.5f),
                    )
                }
                drawRoundRect(Color.Black.copy(alpha = 0.54f), Offset(capLeft, baseTop + 1.5f), Size(widthPx, heightPx), corner)
                for (step in 3 downTo 1) {
                    val t = step / 3f
                    drawRoundRect(lerp(skirtMid, skirtDark, t), Offset(capLeft, capTop + (baseTop - capTop) * t), Size(widthPx, heightPx), corner)
                }
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(lerp(bgColor, Color.White, 0.14f * (1f - pressAnim)), lerp(bgColor, glowColor, 0.42f * pressAnim)),
                        startY = capTop,
                        endY = capTop + heightPx,
                    ),
                    topLeft = Offset(capLeft, capTop),
                    size = Size(widthPx, heightPx),
                    cornerRadius = corner,
                )
                drawLine(
                    color = lerp(Color.White.copy(alpha = 0.24f), glowColor.copy(alpha = 0.65f), pressAnim),
                    start = Offset(capLeft + heightPx * 0.38f, capTop + 1.8f),
                    end = Offset(capLeft + widthPx - heightPx * 0.38f, capTop + 1.8f),
                    strokeWidth = 1.5f,
                    cap = StrokeCap.Round,
                )
                drawRoundRect(
                    color = lerp(borderColor.copy(alpha = 0.85f), glowColor, pressAnim),
                    topLeft = Offset(capLeft, capTop),
                    size = Size(widthPx, heightPx),
                    cornerRadius = corner,
                    style = Stroke(width = normalStroke + (pressedStroke - normalStroke) * pressAnim),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val s = 1f - 0.032f * pressAnim
                scaleX = s
                scaleY = s
                translationY = skirtPx * 0.80f * pressAnim
            },
            contentAlignment = Alignment.Center,
        ) {
            if (overrideIcon != null) {
                Icon(
                    imageVector = overrideIcon,
                    contentDescription = label,
                    tint = textColor,
                    modifier = Modifier.size(with(density) { (minOf(widthPx, heightPx) * 0.65f).toDp() }),
                )
            } else {
                Text(
                    text = label,
                    color = textColor,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun ShoulderButton(
    label: String,
    isLeft: Boolean,
    center: Offset,
    widthPx: Float,
    heightPx: Float,
    topColor: Color,
    bottomColor: Color,
    borderGlow: Color,
    textColor: Color,
    keyBit: Int,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val padPx = with(density) { 4.dp.toPx() }
    val boxW = widthPx + padPx * 2f
    val boxH = heightPx + padPx * 2f
    val wDp = with(density) { boxW.toDp() }
    val hDp = with(density) { boxH.toDp() }
    val skirtPx = with(density) { 3.4.dp.toPx() }.coerceAtMost(heightPx * 0.22f)
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 780f, dampingRatio = 0.72f),
        label = "shoulderPress_$label",
    )
    val normalStrokePx = with(density) { 1.4.dp.toPx() }
    val pressedStrokePx = with(density) { 2.4.dp.toPx() }
    val skirtDark = remember(bottomColor) { lerp(bottomColor, Color.Black, 0.58f) }
    val skirtMid = remember(bottomColor) { lerp(bottomColor, Color.Black, 0.34f) }

    fun buildBumperAt(x: Float, y: Float, w: Float, h: Float): Path {
        val outerTopR = h * 0.72f
        val innerTopR = h * 0.28f
        val bottomR = h * 0.26f
        val tl = if (isLeft) outerTopR else innerTopR
        val tr = if (isLeft) innerTopR else outerTopR
        return Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(x, y, x + w, y + h),
                    topLeft = CornerRadius(tl, tl),
                    topRight = CornerRadius(tr, tr),
                    bottomRight = CornerRadius(bottomR, bottomR),
                    bottomLeft = CornerRadius(bottomR, bottomR),
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - boxW / 2f).roundToInt(), (center.y - boxH / 2f).roundToInt()) }
            .size(wDp, hDp)
            .drawBehind {
                val capLeft = padPx
                val capTop = padPx + skirtPx * 0.80f * pressAnim
                val baseTop = padPx + skirtPx * (1f - 0.12f * pressAnim)

                val sockPath = buildBumperAt(capLeft - 1.5f, padPx + skirtPx * 0.35f, widthPx + 3f, heightPx + skirtPx * 0.55f)
                drawPath(sockPath, Color(0xCC030509))
                drawPath(sockPath, lerp(Color.White.copy(alpha = 0.12f), borderGlow.copy(alpha = 0.45f), pressAnim), style = Stroke(width = 1.4f, join = StrokeJoin.Round))

                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.60f
                    drawCircle(
                        Brush.radialGradient(listOf(borderGlow.copy(alpha = 0.38f * pressAnim), Color.Transparent), Offset(boxW * 0.5f, capTop + heightPx * 0.5f), glowR),
                        glowR,
                        Offset(boxW * 0.5f, capTop + heightPx * 0.5f),
                    )
                }

                drawPath(buildBumperAt(capLeft, baseTop + 1.5f, widthPx, heightPx), Color.Black.copy(alpha = 0.54f))
                for (step in 3 downTo 1) {
                    val t = step / 3f
                    drawPath(buildBumperAt(capLeft, capTop + (baseTop - capTop) * t, widthPx, heightPx), lerp(skirtMid, skirtDark, t))
                }

                val capPath = buildBumperAt(capLeft, capTop, widthPx, heightPx)
                val gradTop = lerp(lerp(topColor, Color.White, 0.14f), bottomColor, pressAnim * 0.65f)
                val gradBottom = lerp(bottomColor, borderGlow.copy(alpha = 0.45f), pressAnim * 0.40f)
                drawPath(
                    path = capPath,
                    brush = Brush.verticalGradient(listOf(gradTop, gradBottom), startY = capTop, endY = capTop + heightPx),
                )
                val lipLeft = capLeft + if (isLeft) heightPx * 0.48f else heightPx * 0.22f
                val lipRight = capLeft + widthPx - (if (isLeft) heightPx * 0.22f else heightPx * 0.48f)
                drawLine(
                    color = Color.White.copy(alpha = 0.28f * (1f - 0.4f * pressAnim)),
                    start = Offset(lipLeft, capTop + 2.2f),
                    end = Offset(lipRight, capTop + 2.2f),
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = capPath,
                    color = lerp(borderGlow.copy(alpha = 0.72f), borderGlow, pressAnim),
                    style = Stroke(width = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim, join = StrokeJoin.Round),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                val s = 1f - 0.032f * pressAnim
                scaleX = s
                scaleY = s
                translationY = skirtPx * 0.80f * pressAnim
            },
            contentAlignment = Alignment.Center,
        ) {
            if (overrideIcon != null) {
                Icon(
                    imageVector = overrideIcon,
                    contentDescription = label,
                    tint = textColor,
                    modifier = Modifier.size(with(density) { (minOf(widthPx, heightPx) * 0.65f).toDp() }),
                )
            } else {
                Text(
                    text = label,
                    color = textColor,
                    fontFamily = SpaceGrotesk,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
