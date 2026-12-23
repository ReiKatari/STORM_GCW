package com.stormgcw.emulator.ui.emulator.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.OverlayLayoutPreset
import com.stormgcw.emulator.model.RightStickMapping
import com.stormgcw.emulator.model.SystemOverlayProfile
import ru.stormgames.gcw.NativeCore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private fun resolveVibrator(context: Context): Vibrator? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}.getOrNull()

private fun triggerHapticTick(vibrator: Vibrator?, enabled: Boolean) {
    if (!enabled || vibrator == null) return
    runCatching {
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(14L, 90))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VirtualGamepadOverlay(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    fastForwardActive: Boolean,
    onKeyMaskChanged: (Int) -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onToggleFastForward: () -> Unit,
    onRewindTap: () -> Unit,
    onOpenMenu: () -> Unit,
    onTakeScreenshot: () -> Unit = {},
    modifier: Modifier = Modifier,
    onTurboMaskChanged: (Int) -> Unit = {},
    onAnalogChanged: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    hideGameplayControls: Boolean = false,
    rewindActive: Boolean = false,
    fastForwardMultiplier: Float = 2f,
    rewindSpeedMultiplier: Float = 1f,
    onRewindHoldChanged: (Boolean) -> Unit = {},
    onFastForwardHoldChanged: (Boolean) -> Unit = {},
    onFastForwardSpeedSelected: (Float) -> Unit = {},
    onRewindSpeedSelected: (Float) -> Unit = {},
    onShoulderAnalogChanged: (Int, Int) -> Unit = { _, _ -> },
    gameRect: Rect? = null,
) {
    val context = LocalContext.current
    val vibrator = remember(context) { resolveVibrator(context) }
    val baseStyle = remember(profile.buttonStyle, profile.customAccentColorHex) {
        OverlayCustomizationKit.applyAccentTint(ButtonThemeManager.resolve(profile.buttonStyle), profile.customAccentColorHex)
    }
    val isGcFamily = system == ConsoleSystem.GAMECUBE || system == ConsoleSystem.PANASONIC_Q
    val isArcade = system.isArcadePlatform
    val useAuthenticGcColors = isGcFamily && profile.buttonStyle == "storm_neon" && profile.customAccentColorHex.isBlank()
    val style = remember(baseStyle, useAuthenticGcColors) {
        if (useAuthenticGcColors) {
            baseStyle.copy(
                btnATop = Color(0xFF22C55E),
                btnABottom = Color(0xFF047857),
                btnBTop = Color(0xFFEF4444),
                btnBBottom = Color(0xFF991B1B),
            )
        } else {
            baseStyle
        }
    }
    val alpha = (profile.opacityPercent.coerceIn(20, 100) / 100f)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val showPlatActions = profile.showPlatformActions || profile.showShoulders
    val leftActionBit = NativeCore.KEY_L
    val leftActionLabel = "L"
    val rightActionBit = NativeCore.KEY_R
    val rightActionLabel = "R"
    val selectPillBit = when (system) {
        ConsoleSystem.GAMECUBE -> 0
        ConsoleSystem.PANASONIC_Q -> NativeCore.KEY_DVD_MODE
        ConsoleSystem.WII, ConsoleSystem.WII_BASED -> NativeCore.KEY_MINUS
        ConsoleSystem.TRIFORCE -> NativeCore.KEY_SERVICE
    }
    val selectPillLabel = when (system) {
        ConsoleSystem.GAMECUBE -> ""
        ConsoleSystem.PANASONIC_Q -> "DVD"
        ConsoleSystem.WII, ConsoleSystem.WII_BASED -> "-"
        ConsoleSystem.TRIFORCE -> "SERVICE"
    }
    val startPillBit = when (system) {
        ConsoleSystem.WII, ConsoleSystem.WII_BASED -> NativeCore.KEY_PLUS
        else -> NativeCore.KEY_START
    }
    val startPillLabel = when (system) {
        ConsoleSystem.TRIFORCE -> "1P"
        ConsoleSystem.WII, ConsoleSystem.WII_BASED -> "+"
        else -> "START"
    }
    val rightStickMapping = remember(profile.rightStickMapping) { RightStickMapping.fromKey(profile.rightStickMapping) }

    var activeTouchMask by remember { mutableIntStateOf(0) }
    val touchMaskProvider = remember { { activeTouchMask } }
    var activeTurboMask by remember { mutableIntStateOf(0) }
    val turboMaskProvider = remember { { activeTurboMask } }
    val pointerButtons = remember { mutableMapOf<Int, Int>() }
    val pointerTurboButtons = remember { mutableMapOf<Int, Int>() }

    var stickDx by remember { mutableFloatStateOf(0f) }
    var stickDy by remember { mutableFloatStateOf(0f) }
    var stickPointerId by remember { mutableIntStateOf(-1) }
    var floatingStickOrigin by remember { mutableStateOf<Offset?>(null) }
    var dpadPointerId by remember { mutableIntStateOf(-1) }
    val stickDxProvider = remember { { stickDx } }
    val stickDyProvider = remember { { stickDy } }

    var rightStickDx by remember { mutableFloatStateOf(0f) }
    var rightStickDy by remember { mutableFloatStateOf(0f) }
    var rightStickPointerId by remember { mutableIntStateOf(-1) }
    var rightStickHotkeyDir by remember { mutableIntStateOf(0) }
    val rightStickDxProvider = remember { { rightStickDx } }
    val rightStickDyProvider = remember { { rightStickDy } }

    val ffRadialState = remember { StormFastForwardRadialState() }
    val rwRadialState = remember { StormRewindRadialState() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val isLandscape = w > h
        val activeControls = if (isLandscape) profile.landscapeControls else profile.portraitControls

        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val safeDrawing = WindowInsets.safeDrawing
        val safeLeftPx = safeDrawing.getLeft(density, layoutDirection).toFloat()
        val safeTopPx = safeDrawing.getTop(density).toFloat()
        val safeRightPx = safeDrawing.getRight(density, layoutDirection).toFloat()
        val safeBottomPx = safeDrawing.getBottom(density).toFloat()

        val densityPx = density.density
        val coreCfg = com.stormgcw.emulator.data.GcwPrefs.coreConfigState.value
        val activeSkinKey = com.stormgcw.emulator.data.GcwPrefs.getSkinKey(system)
        val screenCfg = (if (isLandscape) profile.landscapeScreen else profile.portraitScreen)
        val isFullscreenMode = screenCfg.screenPreset == 1 || screenCfg.screenPreset == 2 ||
            (screenCfg.useCustom && screenCfg.widthFraction >= 0.96f && screenCfg.heightFraction >= 0.88f)
        val isSkin3DActive = coreCfg.consoleSkinEnabled &&
            !activeSkinKey.equals("none", ignoreCase = true) &&
            !(isFullscreenMode && screenCfg.hideSkinInFullscreen) &&
            preset != OverlayLayoutPreset.CUSTOM
        val skin3DQuery = if (isSkin3DActive) {
            val skinEnum = com.stormgcw.emulator.ui.emulator.skin.GcwSkinId.fromKey(activeSkinKey, system)
            val styleKey = com.stormgcw.emulator.ui.emulator.skin.Skin3DRepository.resolveStyleKey(skinEnum)
            "${system.name.lowercase()}__${styleKey}"
        } else null
        val skin3DRegions = remember(skin3DQuery, isLandscape, w, h) {
            if (skin3DQuery != null) {
                com.stormgcw.emulator.ui.emulator.skin.Skin3DTouchAlignmentMapper.resolveRegions(
                    context = context,
                    skinAssetPathOrId = skin3DQuery,
                    isLandscape = isLandscape,
                    containerWidth = w,
                    containerHeight = h,
                )
            } else {
                emptyMap()
            }
        }
        val rects = remember(
            w, h, system, isLandscape, preset, profile, baseScale, activeControls,
            safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, densityPx, skin3DRegions,
        ) {
            val base = computeOverlayControlRects(
                width = w,
                height = h,
                system = system,
                profile = profile,
                safeLeftPx = safeLeftPx,
                safeTopPx = safeTopPx,
                safeRightPx = safeRightPx,
                safeBottomPx = safeBottomPx,
                densityPx = densityPx,
            )
            applySkin3DRegions(base, skin3DRegions)
        }

        fun resolveStick8WayMask(dx: Float, dy: Float, stickR: Float): Int {
            val dist = hypot(dx, dy)
            val deadzone = stickR.coerceAtLeast(1f) * 0.18f
            if (dist < deadzone) return 0
            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
            if (angle < 0.0) angle += 360.0
            return when {
                angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_RIGHT
                angle < 67.5 -> NativeCore.KEY_RIGHT or NativeCore.KEY_DOWN
                angle < 112.5 -> NativeCore.KEY_DOWN
                angle < 157.5 -> NativeCore.KEY_DOWN or NativeCore.KEY_LEFT
                angle < 202.5 -> NativeCore.KEY_LEFT
                angle < 247.5 -> NativeCore.KEY_LEFT or NativeCore.KEY_UP
                angle < 292.5 -> NativeCore.KEY_UP
                else -> NativeCore.KEY_UP or NativeCore.KEY_RIGHT
            }
        }

        fun resolveDpadMask(dx: Float, dy: Float): Int {
            val dead = rects.dpadRadius.coerceAtLeast(1f) * 0.22f
            var mask = 0
            if (dx < -dead) mask = mask or NativeCore.KEY_LEFT
            if (dx > dead) mask = mask or NativeCore.KEY_RIGHT
            if (dy < -dead) mask = mask or NativeCore.KEY_UP
            if (dy > dead) mask = mask or NativeCore.KEY_DOWN
            return mask
        }

        fun updateStickDisplacement(dx: Float, dy: Float) {
            val maxTravel = rects.leftStickRadius.coerceAtLeast(1f) * 0.44f
            val dist = hypot(dx, dy)
            if (dist > maxTravel && dist > 0.001f) {
                val s = maxTravel / dist
                stickDx = dx * s
                stickDy = dy * s
            } else {
                stickDx = dx
                stickDy = dy
            }
        }

        fun updateRightStickDisplacement(dx: Float, dy: Float) {
            val maxTravel = rects.rightStickRadius * 0.44f
            val dist = hypot(dx, dy)
            if (dist > maxTravel && dist > 0.001f) {
                val s = maxTravel / dist
                rightStickDx = dx * s
                rightStickDy = dy * s
            } else {
                rightStickDx = dx
                rightStickDy = dy
            }
        }

        fun resolveRightStickKeyMasks(dx: Float, dy: Float): Pair<Int, Int> {
            val dist = hypot(dx, dy)
            val deadzone = rects.rightStickRadius * 0.18f
            if (dist < deadzone) {
                rightStickHotkeyDir = 0
                return 0 to 0
            }
            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
            if (angle < 0.0) angle += 360.0

            return when (rightStickMapping) {
                RightStickMapping.C_STICK -> 0 to 0
                RightStickMapping.DPAD -> {
                    val m = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_RIGHT
                        angle < 67.5 -> NativeCore.KEY_RIGHT or NativeCore.KEY_DOWN
                        angle < 112.5 -> NativeCore.KEY_DOWN
                        angle < 157.5 -> NativeCore.KEY_DOWN or NativeCore.KEY_LEFT
                        angle < 202.5 -> NativeCore.KEY_LEFT
                        angle < 247.5 -> NativeCore.KEY_LEFT or NativeCore.KEY_UP
                        angle < 292.5 -> NativeCore.KEY_UP
                        else -> NativeCore.KEY_UP or NativeCore.KEY_RIGHT
                    }
                    m to 0
                }
                RightStickMapping.AB_LR -> {
                    val leftBit = if (leftActionBit != 0) leftActionBit else NativeCore.KEY_A
                    val upBit = if (rightActionBit != 0) rightActionBit else NativeCore.KEY_B
                    val m = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_A
                        angle < 67.5 -> NativeCore.KEY_A or NativeCore.KEY_B
                        angle < 112.5 -> NativeCore.KEY_B
                        angle < 157.5 -> NativeCore.KEY_B or leftBit
                        angle < 202.5 -> leftBit
                        angle < 247.5 -> leftBit or upBit
                        angle < 292.5 -> upBit
                        else -> upBit or NativeCore.KEY_A
                    }
                    m to 0
                }
                RightStickMapping.TURBO_AB -> {
                    val leftBit = if (leftActionBit != 0) leftActionBit else NativeCore.KEY_A
                    val upBit = if (rightActionBit != 0) rightActionBit else NativeCore.KEY_B
                    val t = when {
                        angle >= 337.5 || angle < 22.5 -> NativeCore.KEY_A
                        angle < 67.5 -> NativeCore.KEY_A or NativeCore.KEY_B
                        angle < 112.5 -> NativeCore.KEY_B
                        angle < 157.5 -> NativeCore.KEY_B or leftBit
                        angle < 202.5 -> leftBit
                        angle < 247.5 -> leftBit or upBit
                        angle < 292.5 -> upBit
                        else -> upBit or NativeCore.KEY_A
                    }
                    0 to t
                }
                RightStickMapping.HOTKEYS -> {
                    val activateThreshold = rects.rightStickRadius * 0.50f
                    val releaseThreshold = rects.rightStickRadius * 0.24f
                    if (dist < releaseThreshold) {
                        rightStickHotkeyDir = 0
                    } else if (dist >= activateThreshold) {
                        val dir = if (abs(dx) >= abs(dy)) {
                            if (dx >= 0f) 1 else 2
                        } else {
                            if (dy < 0f) 3 else 4
                        }
                        if (rightStickHotkeyDir != dir) {
                            rightStickHotkeyDir = dir
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            when (dir) {
                                1 -> onToggleFastForward()
                                2 -> onRewindTap()
                                3 -> onQuickSave()
                                4 -> onQuickLoad()
                            }
                        }
                    }
                    0 to 0
                }
            }
        }

        fun resolveNonDpadMaskAt(pt: Offset): Int {
            fun distSqTo(c: Offset): Float {
                val cx = pt.x - c.x
                val cy = pt.y - c.y
                return cx * cx + cy * cy
            }
            if (profile.showABButtons) {
                val hitR2A = (rects.btnARadius * 1.16f) * (rects.btnARadius * 1.16f)
                val hitR2B = (rects.btnBRadius * 1.16f) * (rects.btnBRadius * 1.16f)
                val dA = distSqTo(rects.btnACenter)
                val dB = distSqTo(rects.btnBCenter)
                if (dA <= hitR2A && dB <= hitR2B) {
                    return if (dA <= dB) NativeCore.KEY_A else NativeCore.KEY_B
                }
                if (dA <= hitR2A) return NativeCore.KEY_A
                if (dB <= hitR2B) return NativeCore.KEY_B
            }

            fun insideRect(c: Offset, rw: Float, rh: Float): Boolean {
                return abs(pt.x - c.x) <= rw * 0.60f && abs(pt.y - c.y) <= rh * 0.85f
            }
            if (profile.showStartSelect) {
                if (selectPillBit != 0 && insideRect(rects.selectCenter, rects.selectW, rects.selectH)) return selectPillBit
                if (insideRect(rects.startCenter, rects.startW, rects.startH)) return startPillBit
            }
            val lBtnBit = if (rects.isLeftHanded) rightActionBit else leftActionBit
            val rBtnBit = if (rects.isLeftHanded) leftActionBit else rightActionBit
            if (showPlatActions && lBtnBit != 0 && insideRect(rects.shoulderLCenter, rects.shoulderLW, rects.shoulderLH)) return lBtnBit
            if (showPlatActions && rBtnBit != 0 && insideRect(rects.shoulderRCenter, rects.shoulderRW, rects.shoulderRH)) return rBtnBit
            for (eb in rects.extraButtons) {
                if (eb.isCircle) {
                    val rHit = eb.width * 0.5f * 1.18f
                    if (distSqTo(eb.center) <= rHit * rHit) return eb.keyBit
                } else {
                    if (insideRect(eb.center, eb.width, eb.height)) return eb.keyBit
                }
            }
            return 0
        }

        fun resolveTurboMaskAt(pt: Offset): Int {
            if (!profile.showTurboButtons) return 0
            fun distSqTo(c: Offset): Float {
                val cx = pt.x - c.x
                val cy = pt.y - c.y
                return cx * cx + cy * cy
            }
            val hitR2A = (rects.turboARadius * 1.24f) * (rects.turboARadius * 1.24f)
            val hitR2B = (rects.turboBRadius * 1.24f) * (rects.turboBRadius * 1.24f)
            if (distSqTo(rects.turboACenter) <= hitR2A) return NativeCore.KEY_A
            if (distSqTo(rects.turboBCenter) <= hitR2B) return NativeCore.KEY_B
            return 0
        }

        fun isInsideDpadArea(pt: Offset, radiusMultiplier: Float = 1.06f): Boolean {
            val dc = rects.dpadCenter ?: return false
            if (rects.dpadRadius <= 0f) return false
            val dx = pt.x - dc.x
            val dy = pt.y - dc.y
            val hitR = rects.dpadRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideLeftStickArea(pt: Offset, radiusMultiplier: Float = 1.14f): Boolean {
            val sc = rects.leftStickCenter ?: return false
            if (rects.leftStickRadius <= 0f) return false
            val dx = pt.x - sc.x
            val dy = pt.y - sc.y
            val hitR = rects.leftStickRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideRightStickArea(pt: Offset, radiusMultiplier: Float = 1.18f): Boolean {
            if (!profile.showRightStick) return false
            val dx = pt.x - rects.rightStickCenter.x
            val dy = pt.y - rects.rightStickCenter.y
            val hitR = rects.rightStickRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideFloatingZone(pt: Offset): Boolean {
            if (rects.effectiveLeftMode != 2 || !profile.showDpad) return false
            val minTop = safeTopPx + 56f * densityPx.coerceIn(1.5f, 4.5f)
            if (pt.y < minTop) return false
            return if (rects.isLeftHanded) pt.x >= rects.floatingZoneLimitX else pt.x <= rects.floatingZoneLimitX
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alpha)
                .pointerInteropFilter { ev ->
                    if (hideGameplayControls) return@pointerInteropFilter false
                    val action = ev.actionMasked
                    val idx = ev.actionIndex
                    var changed = false
                    when (action) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                            val pid = ev.getPointerId(idx)
                            val pt = Offset(ev.getX(idx), ev.getY(idx))
                            if (dpadPointerId == -1 && isInsideDpadArea(pt, 1.06f)) {
                                val dc = rects.dpadCenter!!
                                dpadPointerId = pid
                                pointerButtons[pid] = resolveDpadMask(pt.x - dc.x, pt.y - dc.y)
                                changed = true
                            } else if (stickPointerId == -1 && isInsideLeftStickArea(pt, 1.14f)) {
                                val sc = rects.leftStickCenter!!
                                stickPointerId = pid
                                val dx = pt.x - sc.x
                                val dy = pt.y - sc.y
                                updateStickDisplacement(dx, dy)
                                val lMax = rects.leftStickRadius.coerceAtLeast(1f)
                                val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                onAnalogChanged(
                                    ((dx / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((dy / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                )
                                if (isArcade) {
                                    pointerButtons[pid] = resolveStick8WayMask(dx, dy, lMax)
                                    changed = true
                                }
                            } else if (rightStickPointerId == -1 && isInsideRightStickArea(pt, 1.18f)) {
                                rightStickPointerId = pid
                                val dx = pt.x - rects.rightStickCenter.x
                                val dy = pt.y - rects.rightStickCenter.y
                                updateRightStickDisplacement(dx, dy)
                                val lMax = rects.leftStickRadius.coerceAtLeast(1f)
                                val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                onAnalogChanged(
                                    ((stickDx / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((stickDy / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((dx / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    ((dy / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                )
                                val (rm, rtm) = resolveRightStickKeyMasks(dx, dy)
                                if (rm != 0) pointerButtons[pid] = rm
                                if (rtm != 0) pointerTurboButtons[pid] = rtm
                                changed = true
                            } else {
                                val mask = resolveNonDpadMaskAt(pt)
                                if (mask != 0) {
                                    pointerButtons[pid] = mask
                                    changed = true
                                } else {
                                    val tMask = resolveTurboMaskAt(pt)
                                    if (tMask != 0) {
                                        pointerTurboButtons[pid] = tMask
                                        changed = true
                                    } else if (stickPointerId == -1 && isInsideFloatingZone(pt)) {
                                        stickPointerId = pid
                                        floatingStickOrigin = pt
                                        stickDx = 0f
                                        stickDy = 0f
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            for (i in 0 until ev.pointerCount) {
                                val pid = ev.getPointerId(i)
                                val pt = Offset(ev.getX(i), ev.getY(i))
                                if (pid == dpadPointerId) {
                                    val dc = rects.dpadCenter
                                    if (dc != null && isInsideDpadArea(pt, 1.32f)) {
                                        val mask = resolveDpadMask(pt.x - dc.x, pt.y - dc.y)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    } else {
                                        dpadPointerId = -1
                                        if (pointerButtons.remove(pid) != null) changed = true
                                    }
                                } else if (pid == stickPointerId) {
                                    val sc = floatingStickOrigin ?: rects.leftStickCenter
                                    if (sc != null) {
                                        val dx = pt.x - sc.x
                                        val dy = pt.y - sc.y
                                        updateStickDisplacement(dx, dy)
                                        val stickMax = rects.leftStickRadius.coerceAtLeast(1f)
                                        val lx = ((dx / stickMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val ly = ((dy / stickMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                        val rx = ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val ry = ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        onAnalogChanged(lx, ly, rx, ry)
                                        if (isArcade) {
                                            val mask = resolveStick8WayMask(dx, dy, stickMax)
                                            val prev = pointerButtons[pid] ?: 0
                                            if (mask != prev) {
                                                if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                                changed = true
                                            }
                                        }
                                    }
                                } else if (pid == rightStickPointerId) {
                                    val dx = pt.x - rects.rightStickCenter.x
                                    val dy = pt.y - rects.rightStickCenter.y
                                    updateRightStickDisplacement(dx, dy)
                                    val lMax = rects.leftStickRadius.coerceAtLeast(1f)
                                    val lx = ((stickDx / lMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                    val ly = ((stickDy / lMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                    val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                    onAnalogChanged(lx, ly, ((dx / rMax) * 32767f).toInt().coerceIn(-32767, 32767), ((dy / rMax) * 32767f).toInt().coerceIn(-32767, 32767))
                                    val (rm, rtm) = resolveRightStickKeyMasks(dx, dy)
                                    val prevRm = pointerButtons[pid] ?: 0
                                    if (rm != prevRm) {
                                        if (rm == 0) pointerButtons.remove(pid) else pointerButtons[pid] = rm
                                        changed = true
                                    }
                                    val prevRtm = pointerTurboButtons[pid] ?: 0
                                    if (rtm != prevRtm) {
                                        if (rtm == 0) pointerTurboButtons.remove(pid) else pointerTurboButtons[pid] = rtm
                                        changed = true
                                    }
                                } else {
                                    val mask = resolveNonDpadMaskAt(pt)
                                    val prev = pointerButtons[pid] ?: 0
                                    if (mask != prev) {
                                        if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                        changed = true
                                    }
                                    val tMask = if (mask == 0) resolveTurboMaskAt(pt) else 0
                                    val prevTurbo = pointerTurboButtons[pid] ?: 0
                                    if (tMask != prevTurbo) {
                                        if (tMask == 0) pointerTurboButtons.remove(pid) else pointerTurboButtons[pid] = tMask
                                        changed = true
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                            val pid = ev.getPointerId(idx)
                            if (pid == stickPointerId) {
                                stickPointerId = -1
                                floatingStickOrigin = null
                                stickDx = 0f
                                stickDy = 0f
                                val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                onAnalogChanged(0, 0, ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767), ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767))
                            }
                            if (pid == dpadPointerId) dpadPointerId = -1
                            if (pid == rightStickPointerId) {
                                rightStickPointerId = -1
                                rightStickDx = 0f
                                rightStickDy = 0f
                                rightStickHotkeyDir = 0
                                val lMax = rects.leftStickRadius.coerceAtLeast(1f)
                                onAnalogChanged(((stickDx / lMax) * 32767f).toInt().coerceIn(-32767, 32767), ((stickDy / lMax) * 32767f).toInt().coerceIn(-32767, 32767), 0, 0)
                            }
                            if (pointerButtons.remove(pid) != null) changed = true
                            if (pointerTurboButtons.remove(pid) != null) changed = true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            stickPointerId = -1
                            dpadPointerId = -1
                            floatingStickOrigin = null
                            stickDx = 0f
                            stickDy = 0f
                            rightStickPointerId = -1
                            rightStickDx = 0f
                            rightStickDy = 0f
                            rightStickHotkeyDir = 0
                            onAnalogChanged(0, 0, 0, 0)
                            onShoulderAnalogChanged(0, 0)
                            if (pointerButtons.isNotEmpty()) { pointerButtons.clear(); changed = true }
                            if (pointerTurboButtons.isNotEmpty()) { pointerTurboButtons.clear(); changed = true }
                        }
                    }
                    if (changed) {
                        var combined = 0
                        for (m in pointerButtons.values) combined = combined or m
                        val prevCombined = activeTouchMask
                        if (combined != prevCombined) {
                            if ((combined and prevCombined.inv()) != 0) triggerHapticTick(vibrator, profile.hapticsEnabled)
                            activeTouchMask = combined
                            onKeyMaskChanged(combined)
                            val trigL = if ((combined and leftActionBit) != 0) 255 else 0
                            val trigR = if ((combined and rightActionBit) != 0) 255 else 0
                            onShoulderAnalogChanged(trigL, trigR)
                        }
                        var combinedTurbo = 0
                        for (m in pointerTurboButtons.values) combinedTurbo = combinedTurbo or m
                        if (combinedTurbo != activeTurboMask) {
                            if ((combinedTurbo and activeTurboMask.inv()) != 0) triggerHapticTick(vibrator, profile.hapticsEnabled)
                            activeTurboMask = combinedTurbo
                            onTurboMaskChanged(combinedTurbo)
                        }
                    }
                    pointerButtons.isNotEmpty() || pointerTurboButtons.isNotEmpty() || stickPointerId != -1 || dpadPointerId != -1 || rightStickPointerId != -1
                },
        ) {
            val gameplayAlpha by animateFloatAsState(
                targetValue = if (hideGameplayControls) 0f else 1f,
                animationSpec = tween(200),
                label = "gameplayOverlayFade",
            )
            if (gameplayAlpha > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().alpha(gameplayAlpha)) {
                    rects.leftStickCenter?.let { sc ->
                        ModernAnalogStick(
                            center = sc,
                            isArcadeLever = isArcade,
                            radius = rects.leftStickRadius,
                            stickDxProvider = stickDxProvider,
                            stickDyProvider = stickDyProvider,
                            style = style,
                            touchMaskProvider = touchMaskProvider,
                            stickStyle = profile.stickStyle,
                        )
                    }
                    if (rects.effectiveLeftMode == 2 && floatingStickOrigin != null) {
                        FloatingInvisibleAnalogStick(
                            origin = floatingStickOrigin,
                            knobOffset = Offset(stickDx, stickDy),
                            radiusPx = rects.leftStickRadius,
                            style = style,
                            alpha = alpha,
                        )
                    }
                    rects.dpadCenter?.let { dc ->
                        if (rects.dpadRadius > 0f) {
                            Modern3DDpad(
                                center = dc,
                                radius = rects.dpadRadius,
                                style = style,
                                touchMaskProvider = touchMaskProvider,
                            )
                        }
                    }

                    if (profile.showRightStick) {
                        val rBadge = when (rightStickMapping) {
                            RightStickMapping.C_STICK -> "C"
                            RightStickMapping.DPAD -> "D"
                            RightStickMapping.AB_LR -> "R"
                            RightStickMapping.TURBO_AB -> "T"
                            RightStickMapping.HOTKEYS -> "H"
                        }
                        val cStickStyle = remember(style, isGcFamily, rightStickMapping) {
                            if (isGcFamily && rightStickMapping == RightStickMapping.C_STICK) {
                                style.copy(
                                    dpadBgTop = Color(0xFFFACC15),
                                    dpadBgBottom = Color(0xFFA16207),
                                    dpadBorder = Color(0xFFFEF08A),
                                    glow = Color(0xFFFACC15),
                                    labelColor = Color(0xFF422006),
                                )
                            } else style
                        }
                        ModernAnalogStick(
                            center = rects.rightStickCenter,
                            radius = rects.rightStickRadius,
                            stickDxProvider = rightStickDxProvider,
                            stickDyProvider = rightStickDyProvider,
                            style = cStickStyle,
                            touchMaskProvider = touchMaskProvider,
                            stickStyle = profile.stickStyle,
                            centerBadge = rBadge,
                        )
                    }

                    if (profile.showABButtons) {
                        ConcaveCircleButton(
                            label = "B",
                            center = rects.btnBCenter,
                            radius = rects.btnBRadius,
                            topColor = style.btnBTop,
                            bottomColor = style.btnBBottom,
                            borderGlow = if (useAuthenticGcColors) Color(0xFFF87171) else style.glow,
                            textColor = style.labelColor,
                            keyBit = NativeCore.KEY_B,
                            touchMaskProvider = touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["B"]),
                        )
                        ConcaveCircleButton(
                            label = "A",
                            center = rects.btnACenter,
                            radius = rects.btnARadius,
                            topColor = style.btnATop,
                            bottomColor = style.btnABottom,
                            borderGlow = if (useAuthenticGcColors) Color(0xFF4ADE80) else style.glow,
                            textColor = style.labelColor,
                            keyBit = NativeCore.KEY_A,
                            touchMaskProvider = touchMaskProvider,
                            overrideIcon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["A"]),
                        )
                    }

                    if (profile.showTurboButtons) {
                        ConcaveCircleButton(
                            label = "TB",
                            center = rects.turboBCenter,
                            radius = rects.turboBRadius,
                            topColor = style.btnBTop.copy(alpha = 0.88f),
                            bottomColor = style.btnBBottom.copy(alpha = 0.88f),
                            borderGlow = style.glow,
                            textColor = style.labelColor,
                            keyBit = NativeCore.KEY_B,
                            touchMaskProvider = turboMaskProvider,
                        )
                        ConcaveCircleButton(
                            label = "TA",
                            center = rects.turboACenter,
                            radius = rects.turboARadius,
                            topColor = style.btnATop.copy(alpha = 0.88f),
                            bottomColor = style.btnABottom.copy(alpha = 0.88f),
                            borderGlow = style.glow,
                            textColor = style.labelColor,
                            keyBit = NativeCore.KEY_A,
                            touchMaskProvider = turboMaskProvider,
                        )
                    }

                    if (profile.showStartSelect) {
                        if (selectPillBit != 0) {
                            PillButton(
                                label = selectPillLabel,
                                center = rects.selectCenter,
                                widthPx = rects.selectW,
                                heightPx = rects.selectH,
                                bgColor = if (system == ConsoleSystem.PANASONIC_Q) Color(0xD8113542) else style.pillBg,
                                borderColor = if (system == ConsoleSystem.PANASONIC_Q) Color(0xFF06B6D4) else style.dpadBorder,
                                glowColor = if (system == ConsoleSystem.PANASONIC_Q) Color(0xFF22D3EE) else style.glow,
                                textColor = style.labelColor,
                                keyBit = selectPillBit,
                                touchMaskProvider = touchMaskProvider,
                            )
                        }
                        PillButton(
                            label = startPillLabel,
                            center = rects.startCenter,
                            widthPx = rects.startW,
                            heightPx = rects.startH,
                            bgColor = style.pillBg,
                            borderColor = style.dpadBorder,
                            glowColor = style.glow,
                            textColor = style.labelColor,
                            keyBit = startPillBit,
                            touchMaskProvider = touchMaskProvider,
                        )
                    }

                    for (eb in rects.extraButtons) {
                        if (eb.isCircle) {
                            val (tTop, tBot, tGlow) = when (eb.accentKind) {
                                1 -> Triple(Color(0xFF3B82F6), Color(0xFF1D4ED8), Color(0xFF60A5FA))
                                else -> Triple(style.btnATop, style.btnABottom, style.glow)
                            }
                            ConcaveCircleButton(
                                label = eb.label,
                                center = eb.center,
                                radius = eb.width * 0.5f,
                                topColor = tTop,
                                bottomColor = tBot,
                                borderGlow = tGlow,
                                textColor = style.labelColor,
                                keyBit = eb.keyBit,
                                touchMaskProvider = touchMaskProvider,
                            )
                        } else {
                            val (pBg, pBorder, pGlow) = when (eb.accentKind) {
                                1 -> Triple(Color(0xD8334155), Color(0xFF94A3B8), Color(0xFFE2E8F0))
                                2 -> Triple(Color(0xD83B1D6E), Color(0xFF8B5CF6), Color(0xFFA78BFA))
                                3 -> Triple(Color(0xD83B280C), Color(0xFFF59E0B), Color(0xFFFBBF24))
                                4 -> Triple(Color(0xD8113542), Color(0xFF06B6D4), Color(0xFF22D3EE))
                                else -> Triple(style.pillBg, style.dpadBorder, style.glow)
                            }
                            PillButton(
                                label = eb.label,
                                center = eb.center,
                                widthPx = eb.width,
                                heightPx = eb.height,
                                bgColor = pBg,
                                borderColor = pBorder,
                                glowColor = pGlow,
                                textColor = style.labelColor,
                                keyBit = eb.keyBit,
                                touchMaskProvider = touchMaskProvider,
                            )
                        }
                    }

                    if (showPlatActions && leftActionBit != 0) {
                        ShoulderButton(
                            label = if (rects.isLeftHanded) rightActionLabel else leftActionLabel,
                            isLeft = true,
                            center = rects.shoulderLCenter,
                            widthPx = rects.shoulderLW,
                            heightPx = rects.shoulderLH,
                            topColor = style.shoulderTop,
                            bottomColor = style.shoulderBottom,
                            borderGlow = style.glow,
                            textColor = style.labelColor,
                            keyBit = if (rects.isLeftHanded) rightActionBit else leftActionBit,
                            touchMaskProvider = touchMaskProvider,
                        )
                    }
                    if (showPlatActions && rightActionBit != 0) {
                        ShoulderButton(
                            label = if (rects.isLeftHanded) leftActionLabel else rightActionLabel,
                            isLeft = false,
                            center = rects.shoulderRCenter,
                            widthPx = rects.shoulderRW,
                            heightPx = rects.shoulderRH,
                            topColor = style.shoulderTop,
                            bottomColor = style.shoulderBottom,
                            borderGlow = style.glow,
                            textColor = style.labelColor,
                            keyBit = if (rects.isLeftHanded) leftActionBit else rightActionBit,
                            touchMaskProvider = touchMaskProvider,
                        )
                    }
                }
            }
        }

        val radialRadiusPx = with(density) { STORM_FF_WHEEL_RADIUS_DP.toPx() }
        GcwOverlayHotkeyHost(
            system = system,
            profile = profile,
            style = style,
            alpha = alpha,
            isLandscape = isLandscape,
            viewportW = w,
            viewportH = h,
            safeTopPx = safeTopPx,
            safeBottomPx = safeBottomPx,
            gameRect = gameRect,
            fastForwardActive = fastForwardActive,
            rewindActive = rewindActive,
            vibrator = vibrator,
            hapticsEnabled = profile.hapticsEnabled,
            onOpenMenu = onOpenMenu,
            onRewindTap = onRewindTap,
            onRewindHoldChanged = onRewindHoldChanged,
            onToggleFastForward = onToggleFastForward,
            onFastForwardHoldChanged = onFastForwardHoldChanged,
            onQuickSave = onQuickSave,
            onQuickLoad = onQuickLoad,
            onTakeScreenshot = onTakeScreenshot,
            onRewindRadialStart = { rwRadialState.openFromDoubleTap(it) },
            onRewindRadialMove = { rwRadialState.updateDragPointer(it, radialRadiusPx) { triggerHapticTick(vibrator, profile.hapticsEnabled) } },
            onRewindRadialEnd = { rwRadialState.finishDragRelease { speed -> onRewindSpeedSelected(speed) } },
            onFfRadialStart = { ffRadialState.openFromDoubleTap(it) },
            onFfRadialMove = { ffRadialState.updateDragPointer(it, radialRadiusPx) { triggerHapticTick(vibrator, profile.hapticsEnabled) } },
            onFfRadialEnd = { ffRadialState.finishDragRelease { speed -> onFastForwardSpeedSelected(speed) } },
        )

        StormFastForwardRadialMenu(
            state = ffRadialState,
            currentSpeed = fastForwardMultiplier,
            accentColor = style.glow,
            viewportW = w,
            viewportH = h,
            safeLeftPx = safeLeftPx,
            safeTopPx = safeTopPx,
            safeRightPx = safeRightPx,
            safeBottomPx = safeBottomPx,
            onSelectSpeed = { speed -> onFastForwardSpeedSelected(speed) },
        )

        StormRewindRadialMenu(
            state = rwRadialState,
            currentSpeed = rewindSpeedMultiplier,
            accentColor = Color(0xFF38BDF8),
            viewportW = w,
            viewportH = h,
            safeLeftPx = safeLeftPx,
            safeTopPx = safeTopPx,
            safeRightPx = safeRightPx,
            safeBottomPx = safeBottomPx,
            onSelectSpeed = { speed -> onRewindSpeedSelected(speed) },
        )
    }
}
