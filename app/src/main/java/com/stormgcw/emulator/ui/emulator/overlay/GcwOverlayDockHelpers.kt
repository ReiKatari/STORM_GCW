package com.stormgcw.emulator.ui.emulator.overlay
import androidx.compose.material.IconButton

import android.os.Vibrator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ControlCamera
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.stormgcw.emulator.R
import com.stormgcw.emulator.data.GcwPrefs
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.SystemOverlayProfile
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Mode 2: Invisible Floating Analog Stick. Completely hidden until finger touches left gameplay zone.
 */
@Composable
internal fun FloatingInvisibleAnalogStick(
    origin: Offset?,
    knobOffset: Offset,
    radiusPx: Float,
    style: GcwButtonStyle,
    alpha: Float,
) {
    if (origin == null) return
    val density = LocalDensity.current
    val outerR = radiusPx * 1.15f
    val sizeDp = with(density) { (outerR * 2f).toDp() }
    val effAlpha = (alpha * 0.72f).coerceIn(0.28f, 0.80f)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (origin.x - outerR).roundToInt(),
                    (origin.y - outerR).roundToInt(),
                )
            }
            .size(sizeDp),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = radiusPx * 0.90f
            drawCircle(
                color = style.dpadBgBottom.copy(alpha = 0.45f * effAlpha),
                radius = r,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = style.glow.copy(alpha = 0.76f * effAlpha),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.0f),
            )
            val nubCenter = Offset(cx + knobOffset.x, cy + knobOffset.y)
            val nubR = r * 0.42f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(style.glow.copy(alpha = 0.92f * effAlpha), style.dpadBgTop.copy(alpha = 0.88f * effAlpha)),
                    center = Offset(nubCenter.x - nubR * 0.25f, nubCenter.y - nubR * 0.25f),
                    radius = nubR * 1.2f,
                ),
                radius = nubR,
                center = nubCenter,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.80f * effAlpha),
                radius = nubR,
                center = nubCenter,
                style = Stroke(width = 1.6f),
            )
        }
    }
}

private enum class GcwHotkeyId {
    MENU,
    REWIND,
    FAST_FORWARD,
    QUICK_SAVE,
    QUICK_LOAD,
    SCREENSHOT,
    CONTROL_MODE,
    LEFT_HANDED,
}

private data class GcwHotkeySpec(
    val id: GcwHotkeyId,
    val icon: ImageVector,
    val contentDesc: String,
    val accentColor: Color,
    val active: Boolean = false,
    val pulseGlow: Boolean = false,
    val isRewindHold: Boolean = false,
    val isFastForwardTrigger: Boolean = false,
    val onClick: () -> Unit = {},
)

@Composable
private fun GcwHotkeyIconButton(
    spec: GcwHotkeySpec,
    borderGlow: Color,
    sizeDp: Dp,
    shape: Shape,
    alpha: Float,
    onRewindHoldChanged: (Boolean) -> Unit,
    onRewindRadialStart: (Offset) -> Unit,
    onRewindRadialMove: (Offset) -> Unit,
    onRewindRadialEnd: () -> Unit,
    onFastForwardPressChanged: (Boolean) -> Unit,
    onFastForwardRadialStart: (Offset) -> Unit,
    onFastForwardRadialMove: (Offset) -> Unit,
    onFastForwardRadialEnd: () -> Unit,
) {
    val curOnClick by rememberUpdatedState(spec.onClick)
    val curActive by rememberUpdatedState(spec.active)
    val curRewindHold by rememberUpdatedState(onRewindHoldChanged)
    val curRwStart by rememberUpdatedState(onRewindRadialStart)
    val curFfPress by rememberUpdatedState(onFastForwardPressChanged)
    val curFfStart by rememberUpdatedState(onFastForwardRadialStart)

    var boundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var pressedLocally by remember { mutableStateOf(false) }

    val speedGestureController = remember(spec.id) {
        SpeedHotkeyGestureController(
            isCurrentlyActive = { curActive },
            onActiveChanged = { active ->
                if (spec.isFastForwardTrigger) {
                    curFfPress(active)
                } else if (spec.isRewindHold) {
                    curRewindHold(active)
                }
            },
            onOpenRadialMenu = {
                if (spec.isFastForwardTrigger) {
                    curFfStart(boundsInRoot.center)
                } else if (spec.isRewindHold) {
                    curRwStart(boundsInRoot.center)
                }
            },
        )
    }

    val clickInteractionSource = remember { MutableInteractionSource() }
    val clickPressed by clickInteractionSource.collectIsPressedAsState()
    val isPressed = pressedLocally || clickPressed
    val highlighted = spec.active || isPressed
    val activeAccent = lerp(if (spec.isRewindHold) Color(0xFF00E5FF) else borderGlow, spec.accentColor, 0.35f)
    val idleBg = Color(0xCC111827)

    val animDuration = 220
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) lerp(idleBg, activeAccent, 0.30f) else idleBg,
        animationSpec = tween(animDuration),
        label = "gcw_hk_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) activeAccent else borderGlow.copy(alpha = 0.44f),
        animationSpec = tween(animDuration),
        label = "gcw_hk_border",
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) lerp(activeAccent, Color.White, 0.25f) else spec.accentColor,
        animationSpec = tween(animDuration),
        label = "gcw_hk_tint",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(animDuration),
        label = "gcw_hk_glow",
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (highlighted) 1.05f else 1.0f,
        animationSpec = tween(animDuration),
        label = "gcw_hk_scale",
    )
    val pulseFactor = if (spec.pulseGlow && spec.active) {
        val infinite = rememberInfiniteTransition(label = "gcw_pulse")
        val p by infinite.animateFloat(
            initialValue = 0.48f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "gcw_pulse_v",
        )
        p
    } else 1.0f

    val gestureMod = when {
        spec.isFastForwardTrigger || spec.isRewindHold -> Modifier.pointerInput(spec.id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                pressedLocally = true
                curOnClick()
                val downMs = down.uptimeMillis
                speedGestureController.onPressDown(downMs)
                var earlyUpMs: Long? = null
                var cancelled = false
                val earlyUp = withTimeoutOrNull(SPEED_HOTKEY_HOLD_THRESHOLD_MS) {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null) {
                            cancelled = true
                            return@withTimeoutOrNull true
                        }
                        if (!ch.pressed) {
                            ch.consume()
                            earlyUpMs = minOf(ch.uptimeMillis, downMs + SPEED_HOTKEY_HOLD_THRESHOLD_MS - 1L)
                            return@withTimeoutOrNull true
                        }
                    }
                    false
                }
                if (cancelled) {
                    pressedLocally = false
                    speedGestureController.onCancel()
                } else if (earlyUp == true && earlyUpMs != null) {
                    pressedLocally = false
                    speedGestureController.onPressUp(earlyUpMs!!)
                } else {
                    speedGestureController.onHoldTimerElapsed(downMs + SPEED_HOTKEY_HOLD_THRESHOLD_MS)
                    var releaseMs: Long? = null
                    var holdCancelled = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null) {
                            holdCancelled = true
                            break
                        }
                        if (!ch.pressed) {
                            ch.consume()
                            releaseMs = maxOf(ch.uptimeMillis, downMs + SPEED_HOTKEY_HOLD_THRESHOLD_MS)
                            break
                        }
                    }
                    pressedLocally = false
                    if (holdCancelled) {
                        speedGestureController.onCancel()
                    } else {
                        speedGestureController.onPressUp(releaseMs ?: (downMs + SPEED_HOTKEY_HOLD_THRESHOLD_MS))
                    }
                }
            }
        }
        else -> Modifier.clickable(
            interactionSource = clickInteractionSource,
            indication = null,
            onClick = { curOnClick() },
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp)
            .semantics {
                if (spec.contentDesc.isNotBlank()) {
                    this.contentDescription = spec.contentDesc
                }
            }
            .onGloballyPositioned { coords -> boundsInRoot = coords.boundsInRoot() }
            .drawBehind {
                if (glowAlpha > 0.01f) {
                    val haloR = size.minDimension * (0.68f + 0.14f * pulseFactor)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(activeAccent.copy(alpha = 0.42f * glowAlpha * pulseFactor), Color.Transparent),
                            center = center,
                            radius = haloR,
                        ),
                        radius = haloR,
                        center = center,
                    )
                }
            }
            .graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
                this.alpha = alpha.coerceIn(0.32f, 1f)
            }
            .clip(shape)
            .background(bgColor)
            .border(if (spec.active) 1.6.dp else 1.0.dp, borderColor, shape)
            .then(gestureMod),
    ) {
        Icon(
            imageVector = spec.icon,
            contentDescription = spec.contentDesc,
            tint = iconTint,
            modifier = Modifier.size((sizeDp * 0.53f).coerceIn(13.dp, 26.dp)),
        )
    }
}

private fun leftModeIcon(mode: Int): ImageVector = when (mode) {
    1 -> Icons.Filled.SportsEsports
    2 -> Icons.Filled.ControlCamera
    else -> Icons.Filled.Gamepad
}

@Composable
internal fun GcwOverlayHotkeyHost(
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    style: GcwButtonStyle,
    alpha: Float,
    isLandscape: Boolean,
    viewportW: Float = 1080f,
    viewportH: Float = 2400f,
    safeTopPx: Float = 0f,
    safeBottomPx: Float = 0f,
    gameRect: Rect? = null,
    fastForwardActive: Boolean,
    rewindActive: Boolean,
    vibrator: Vibrator?,
    hapticsEnabled: Boolean,
    onOpenMenu: () -> Unit,
    onRewindTap: () -> Unit,
    onRewindHoldChanged: (Boolean) -> Unit,
    onToggleFastForward: () -> Unit,
    onFastForwardHoldChanged: (Boolean) -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onRewindRadialStart: (Offset) -> Unit,
    onRewindRadialMove: (Offset) -> Unit,
    onRewindRadialEnd: () -> Unit,
    onFfRadialStart: (Offset) -> Unit,
    onFfRadialMove: (Offset) -> Unit,
    onFfRadialEnd: () -> Unit,
) {
    val curLeftMode = profile.effectiveLeftControlMode(system)
    val defaultLeftMode = GcwPrefs.defaultOverlayFor(system).effectiveLeftControlMode(system)
    val overrides = profile.buttonIconOverrides
    val shape = remember(profile.hotkeyStyle) { OverlayCustomizationKit.resolveHotkeyShape(profile.hotkeyStyle) }

    val menuDesc = stringResource(R.string.qbtn_menu)
    val rewindDesc = stringResource(R.string.qbtn_rewind)
    val ffDesc = stringResource(R.string.pause_fast_forward)
    val qsaveDesc = stringResource(R.string.qbtn_qsave)
    val qloadDesc = stringResource(R.string.qbtn_qload)
    val shotDesc = stringResource(R.string.qbtn_screenshot)
    val ctrlModeDesc = stringResource(R.string.overlay_use_analog_stick)
    val leftHandDesc = stringResource(R.string.overlay_left_handed_mode)

    fun tick() {
        if (!hapticsEnabled || vibrator == null) return
        runCatching {
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(14L, 90))
            }
        }
    }

    val nesCrimson = Color(0xFFEF4444)
    val hotkeys = buildList {
        if (profile.showMenuBtn || !profile.showQuickStrip) {
            add(
                GcwHotkeySpec(
                    id = GcwHotkeyId.MENU,
                    icon = OverlayCustomizationKit.resolveIcon(overrides["MENU"]) ?: Icons.Filled.Menu,
                    contentDesc = menuDesc,
                    accentColor = Color.White,
                    onClick = { tick(); onOpenMenu() },
                ),
            )
        }
        if (profile.showQuickStrip) {
            if (profile.showQuickSaveBtn) {
                add(
                    GcwHotkeySpec(
                        id = GcwHotkeyId.QUICK_SAVE,
                        icon = OverlayCustomizationKit.resolveIcon(overrides["QUICK_SAVE"]) ?: Icons.Filled.Save,
                        contentDesc = qsaveDesc,
                        accentColor = Color(0xFF38BDF8),
                        onClick = { tick(); onQuickSave() },
                    ),
                )
            }
            if (profile.showQuickLoadBtn) {
                add(
                    GcwHotkeySpec(
                        id = GcwHotkeyId.QUICK_LOAD,
                        icon = OverlayCustomizationKit.resolveIcon(overrides["QUICK_LOAD"]) ?: Icons.Filled.Upload,
                        contentDesc = qloadDesc,
                        accentColor = Color(0xFFA855F7),
                        onClick = { tick(); onQuickLoad() },
                    ),
                )
            }
            if (profile.showFastForwardBtn) {
                add(
                    GcwHotkeySpec(
                        id = GcwHotkeyId.FAST_FORWARD,
                        icon = OverlayCustomizationKit.resolveIcon(overrides["FAST_FORWARD"]) ?: Icons.Filled.FastForward,
                        contentDesc = ffDesc,
                        accentColor = nesCrimson,
                        active = fastForwardActive,
                        pulseGlow = true,
                        isFastForwardTrigger = true,
                        onClick = { tick() },
                    ),
                )
            }
            if (profile.showRewindBtn) {
                add(
                    GcwHotkeySpec(
                        id = GcwHotkeyId.REWIND,
                        icon = OverlayCustomizationKit.resolveIcon(overrides["REWIND"]) ?: Icons.Filled.History,
                        contentDesc = rewindDesc,
                        accentColor = Color(0xFFA855F7),
                        active = rewindActive,
                        pulseGlow = true,
                        isRewindHold = true,
                        onClick = { tick() },
                    ),
                )
            }
            if (profile.showScreenshotBtn) {
                add(
                    GcwHotkeySpec(
                        id = GcwHotkeyId.SCREENSHOT,
                        icon = OverlayCustomizationKit.resolveIcon(overrides["SCREENSHOT"]) ?: Icons.Filled.CameraAlt,
                        contentDesc = shotDesc,
                        accentColor = Color(0xFF00E5FF),
                        onClick = { tick(); onTakeScreenshot() },
                    ),
                )
            }
            add(
                GcwHotkeySpec(
                    id = GcwHotkeyId.CONTROL_MODE,
                    icon = leftModeIcon(curLeftMode),
                    contentDesc = ctrlModeDesc,
                    accentColor = nesCrimson,
                    active = curLeftMode != defaultLeftMode,
                    onClick = {
                        tick()
                        val nextMode = profile.nextLeftControlMode(system)
                        GcwPrefs.saveOverlayProfile(system, profile.copy(leftControlMode = nextMode, useAnalogStick = nextMode != 0))
                    },
                ),
            )
            add(
                GcwHotkeySpec(
                    id = GcwHotkeyId.LEFT_HANDED,
                    icon = Icons.Filled.SwapHoriz,
                    contentDesc = leftHandDesc,
                    accentColor = nesCrimson,
                    active = profile.useLeftHandedMode,
                    onClick = {
                        tick()
                        GcwPrefs.saveOverlayProfile(system, profile.copy(useLeftHandedMode = !profile.useLeftHandedMode))
                    },
                ),
            )
        }
    }

    if (hotkeys.isEmpty()) return

    val density = LocalDensity.current
    val hotkeyScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val desiredBtnDp = (44.dp * hotkeyScale).coerceIn(38.dp, 46.dp)
    val symmetricBtnDp = desiredBtnDp.coerceIn(38.dp, 46.dp)
    val dockHeightDp = 46.dp
    val dockHeightPx = with(density) { dockHeightDp.toPx() }
    val dockGapPx = with(density) { 6.dp.toPx() }
    val safeH = (viewportH - safeTopPx - safeBottomPx).coerceAtLeast(1f)
    val isStretchMode = gameRect != null && !gameRect.isEmpty && gameRect.height >= viewportH * 0.82f
    val rawDockTop = if (isStretchMode) {
        safeTopPx + dockGapPx
    } else {
        (gameRect?.takeIf { !it.isEmpty }?.bottom ?: (safeTopPx + safeH * 0.44f)) + dockGapPx
    }
    val minDockTop = safeTopPx + dockGapPx
    val maxDockTop = (viewportH - safeBottomPx - dockHeightPx - with(density) { 80.dp.toPx() }).coerceAtLeast(minDockTop)
    val dockTopPx = rawDockTop.coerceIn(minDockTop, maxDockTop)
    val dockBarRect = Rect(0f, dockTopPx, viewportW, dockTopPx + dockHeightPx)

    if (!isLandscape) {
        // PortraitDockBar: unified full-width edge-to-edge rectangular hotkey bar below gameRect.bottom (capped to 8 circles)
        val cappedHotkeys = hotkeys.take(8)
        val ordered = if (profile.useLeftHandedMode) cappedHotkeys.reversed() else cappedHotkeys
        Row(
            modifier = Modifier
                .offset { IntOffset(0, dockBarRect.top.roundToInt()) }
                .fillMaxWidth()
                .height(dockHeightDp)
                .background(Color(0xEB0B0F1A), RectangleShape)
                .drawBehind {
                    val strokePx = 0.8.dp.toPx()
                    val hairline = nesCrimson.copy(alpha = 0.34f)
                    drawRect(color = hairline, topLeft = Offset.Zero, size = Size(size.width, strokePx))
                    drawRect(color = hairline, topLeft = Offset(0f, size.height - strokePx), size = Size(size.width, strokePx))
                }
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ordered.forEach { spec ->
                GcwHotkeyIconButton(
                    spec = spec,
                    borderGlow = nesCrimson,
                    sizeDp = (34.dp * hotkeyScale).coerceIn(28.dp, 38.dp),
                    shape = shape,
                    alpha = alpha,
                    onRewindHoldChanged = onRewindHoldChanged,
                    onRewindRadialStart = onRewindRadialStart,
                    onRewindRadialMove = onRewindRadialMove,
                    onRewindRadialEnd = onRewindRadialEnd,
                    onFastForwardPressChanged = onFastForwardHoldChanged,
                    onFastForwardRadialStart = onFfRadialStart,
                    onFastForwardRadialMove = onFfRadialMove,
                    onFastForwardRadialEnd = onFfRadialEnd,
                )
            }
        }
    } else {
        // LandscapeWingHotkeysGrid: symmetric 2x2 top-left and top-right wings (>= 44dp base, 0 shoulder overlap)
        val leftIds = listOf(GcwHotkeyId.MENU, GcwHotkeyId.QUICK_SAVE, GcwHotkeyId.QUICK_LOAD, GcwHotkeyId.FAST_FORWARD)
        val rightIds = listOf(GcwHotkeyId.REWIND, GcwHotkeyId.SCREENSHOT, GcwHotkeyId.CONTROL_MODE, GcwHotkeyId.LEFT_HANDED)
        val byId = hotkeys.associateBy { it.id }
        val leftSpecs = (if (profile.useLeftHandedMode) rightIds else leftIds).mapNotNull { byId[it] }
        val rightSpecs = (if (profile.useLeftHandedMode) leftIds else rightIds).mapNotNull { byId[it] }

        @Composable
        fun renderWing(specs: List<GcwHotkeySpec>, alignEnd: Boolean) {
            val r1 = specs.take(2)
            val r2 = specs.drop(2)
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            ) {
                listOf(r1, r2).filter { it.isNotEmpty() }.forEach { rowSpecs ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowSpecs.forEach { spec ->
                            GcwHotkeyIconButton(
                                spec = spec,
                                borderGlow = nesCrimson,
                                sizeDp = symmetricBtnDp,
                                shape = shape,
                                alpha = alpha,
                                onRewindHoldChanged = onRewindHoldChanged,
                                onRewindRadialStart = onRewindRadialStart,
                                onRewindRadialMove = onRewindRadialMove,
                                onRewindRadialEnd = onRewindRadialEnd,
                                onFastForwardPressChanged = onFastForwardHoldChanged,
                                onFastForwardRadialStart = onFfRadialStart,
                                onFastForwardRadialMove = onFfRadialMove,
                                onFastForwardRadialEnd = onFfRadialEnd,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp).padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            renderWing(leftSpecs, alignEnd = false)
            renderWing(rightSpecs, alignEnd = true)
        }
    }
    @Suppress("UNUSED_VARIABLE")
    val unusedDock = dockBarRect
}
