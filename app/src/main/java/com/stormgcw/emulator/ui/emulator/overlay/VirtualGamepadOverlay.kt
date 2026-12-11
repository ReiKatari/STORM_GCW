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
import com.stormgcw.emulator.data.GbcaPrefs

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

private const val DPAD_DIRECTION_MASK =
    NativeCore.KEY_UP or NativeCore.KEY_DOWN or NativeCore.KEY_LEFT or NativeCore.KEY_RIGHT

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

private enum class QuickActionId {
    REWIND,
    FAST_FORWARD,
    QUICK_SAVE,
    QUICK_LOAD,
    SCREENSHOT,
    MENU,
}

data class ExtraButtonSpec(
    val id: String,
    val label: String,
    val keyBit: Int,
    val center: Offset,
    val width: Float,
    val height: Float,
    val isCircle: Boolean = true,
    val accentKind: Int = 0, // 0=shoulder/pill, 1=face(X/Y), 2=trigger(Z/ZL/ZR/C), 3=arcade(COIN/TEST), 4=sys(HOME/SHAKE)
)

data class ResolvedControlRects(
    val dpadCenter: Offset,
    val dpadRadius: Float,
    val rightStickCenter: Offset,
    val rightStickRadius: Float,
    val btnACenter: Offset,
    val btnARadius: Float,
    val btnBCenter: Offset,
    val btnBRadius: Float,
    val turboACenter: Offset,
    val turboARadius: Float,
    val turboBCenter: Offset,
    val turboBRadius: Float,
    val selectCenter: Offset,
    val selectW: Float,
    val selectH: Float,
    val startCenter: Offset,
    val startW: Float,
    val startH: Float,
    val shoulderLCenter: Offset,
    val shoulderLW: Float,
    val shoulderLH: Float,
    val shoulderRCenter: Offset,
    val shoulderRW: Float,
    val shoulderRH: Float,
    val menuCenter: Offset,
    val menuRadius: Float,
    val rewindCenter: Offset,
    val rewindRadius: Float,
    val fastForwardCenter: Offset,
    val fastForwardRadius: Float,
    val quickSaveCenter: Offset,
    val quickSaveRadius: Float,
    val quickLoadCenter: Offset,
    val quickLoadRadius: Float,
    val screenshotCenter: Offset,
    val screenshotRadius: Float,
    val secDpadCenter: Offset? = null,
    val secDpadRadius: Float = 0f,
    val extraButtons: List<ExtraButtonSpec> = emptyList(),
)

fun computeOverlayControlRects(
    width: Float,
    height: Float,
    system: ConsoleSystem,
    profile: SystemOverlayProfile,
    safeLeftPx: Float = 0f,
    safeTopPx: Float = 0f,
    safeRightPx: Float = 0f,
    safeBottomPx: Float = 0f,
    densityPx: Float = 3.0f,
): ResolvedControlRects {
    val w = width.coerceAtLeast(1f)
    val h = height.coerceAtLeast(1f)
    val isLandscape = w > h
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val activeControls = if (isLandscape) profile.landscapeControls else profile.portraitControls

    val safeW = (w - safeLeftPx - safeRightPx).coerceAtLeast(1f)
    val safeH = (h - safeTopPx - safeBottomPx).coerceAtLeast(1f)

    fun dpPx(v: Float): Float = v * densityPx.coerceIn(1.5f, 4.5f)
    fun ctrlScale(s: Float): Float = s.coerceIn(0.60f, 1.60f)
    val minDim = minOf(w, h)
    val dpadR = (minDim * (if (isLandscape) 0.118f else 0.132f) * baseScale * ctrlScale(activeControls.dpadPos.scale)).coerceIn(dpPx(38f), dpPx(64f))
    val rStickR = (minDim * (if (isLandscape) 0.100f else 0.112f) * baseScale * ctrlScale(activeControls.rightStickPos.scale)).coerceIn(dpPx(34f), dpPx(56f))
    val secDpadR = (minDim * (if (isLandscape) 0.096f else 0.108f) * baseScale).coerceIn(dpPx(32f), dpPx(52f))
    val baseAbR = (minDim * (if (isLandscape) 0.058f else 0.068f) * baseScale).coerceIn(dpPx(20f), dpPx(31f))
    val abClusterScale = ctrlScale(activeControls.abPos.scale)
    val btnAR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnAPos.scale) else abClusterScale).coerceIn(dpPx(14f), dpPx(36f))
    val btnBR = (baseAbR * if (profile.separateABButtons) ctrlScale(activeControls.btnBPos.scale) else abClusterScale).coerceIn(dpPx(14f), dpPx(36f))
    val basePillW = (minDim * (if (isLandscape) 0.122f else 0.130f) * baseScale).coerceIn(dpPx(38f), dpPx(54f))
    val selectW = (basePillW * ctrlScale(activeControls.selectPos.scale)).coerceIn(dpPx(32f), dpPx(70f))
    val selectH = selectW * 0.36f
    val startW = (basePillW * ctrlScale(activeControls.startPos.scale)).coerceIn(dpPx(32f), dpPx(70f))
    val startH = startW * 0.36f
    val baseShW = (minDim * (if (isLandscape) 0.138f else 0.162f) * baseScale).coerceIn(dpPx(44f), dpPx(68f))
    val shLW = (baseShW * ctrlScale(activeControls.lPos.scale)).coerceIn(dpPx(34f), dpPx(76f))
    val shLH = shLW * 0.36f
    val shRW = (baseShW * ctrlScale(activeControls.rPos.scale)).coerceIn(dpPx(34f), dpPx(76f))
    val shRH = shRW * 0.36f
    val baseQBtnR = (minDim * (if (isLandscape) 0.035f else 0.041f) * baseScale).coerceIn(dpPx(12f), dpPx(17f))

    val hasPairedLeftShoulder = isLandscape && (system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED || system == ConsoleSystem.TRIFORCE)
    val hasPairedRightShoulder = isLandscape && (system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED || system == ConsoleSystem.TRIFORCE)

    val dpadC: Offset
    val abBase: Offset
    val selectC: Offset
    val startC: Offset
    val lC: Offset
    val rC: Offset

    when (preset) {
        OverlayLayoutPreset.CUSTOM -> {
            dpadC = Offset(safeLeftPx + safeW * activeControls.dpadPos.xFraction, safeTopPx + safeH * activeControls.dpadPos.yFraction)
            abBase = Offset(safeLeftPx + safeW * activeControls.abPos.xFraction, safeTopPx + safeH * activeControls.abPos.yFraction)
            selectC = Offset(safeLeftPx + safeW * activeControls.selectPos.xFraction, safeTopPx + safeH * activeControls.selectPos.yFraction)
            startC = Offset(safeLeftPx + safeW * activeControls.startPos.xFraction, safeTopPx + safeH * activeControls.startPos.yFraction)
            lC = Offset(safeLeftPx + safeW * activeControls.lPos.xFraction, safeTopPx + safeH * activeControls.lPos.yFraction)
            rC = Offset(safeLeftPx + safeW * activeControls.rPos.xFraction, safeTopPx + safeH * activeControls.rPos.yFraction)
        }
        OverlayLayoutPreset.CLASSIC_HANDHELD -> {
            val lX = if (isLandscape) 0.081f else 0.200f
            val rX = if (isLandscape) 0.910f else 0.830f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.390f else 0.655f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.480f else 0.700f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.340f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.942f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.660f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.942f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.046f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.946f else if (isLandscape) 0.905f else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
        }
        OverlayLayoutPreset.WIDE_GRIP -> {
            val lX = if (isLandscape) 0.078f else 0.185f
            val rX = if (isLandscape) 0.915f else 0.835f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.388f else 0.650f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.478f else 0.695f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.320f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.945f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.910f else 0.680f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.945f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.044f else if (isLandscape) lX else 0.118f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.948f else if (isLandscape) 0.910f else 0.882f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
        }
        OverlayLayoutPreset.COMPACT_MINIMAL -> {
            val lX = if (isLandscape) 0.084f else 0.195f
            val rX = if (isLandscape) 0.906f else 0.830f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.392f else 0.660f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.482f else 0.705f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.345f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.945f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.902f else 0.655f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.945f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.048f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.178f else 0.508f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.944f else if (isLandscape) 0.902f else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.178f else 0.508f))
        }
        OverlayLayoutPreset.FLOATING_GLASS -> {
            val lX = if (isLandscape) 0.082f else 0.195f
            val rX = if (isLandscape) 0.908f else 0.830f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.390f else 0.652f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.480f else 0.698f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.335f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.942f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) 0.905f else 0.665f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.942f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.046f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.946f else if (isLandscape) 0.905f else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.502f))
        }
    }

    val btnA: Offset
    val btnB: Offset
    if (profile.separateABButtons) {
        btnA = Offset(
            (safeLeftPx + safeW * activeControls.btnAPos.xFraction).coerceIn(safeLeftPx + btnAR + 8f, (w - safeRightPx - btnAR - 8f).coerceAtLeast(safeLeftPx + btnAR + 8f)),
            (safeTopPx + safeH * activeControls.btnAPos.yFraction).coerceIn(safeTopPx + btnAR + 8f, (h - safeBottomPx - btnAR - 8f).coerceAtLeast(safeTopPx + btnAR + 8f)),
        )
        btnB = Offset(
            (safeLeftPx + safeW * activeControls.btnBPos.xFraction).coerceIn(safeLeftPx + btnBR + 8f, (w - safeRightPx - btnBR - 8f).coerceAtLeast(safeLeftPx + btnBR + 8f)),
            (safeTopPx + safeH * activeControls.btnBPos.yFraction).coerceIn(safeTopPx + btnBR + 8f, (h - safeBottomPx - btnBR - 8f).coerceAtLeast(safeTopPx + btnBR + 8f)),
        )
    } else {
        val spacingFactor = (profile.abSpacingPercent.coerceIn(100, 180) / 100f)
        val halfDist = btnAR * 1.02f * spacingFactor
        val dx = halfDist * 0.88f
        val dy = halfDist * 0.36f
        val minCenterX = safeLeftPx + btnBR + dx + 8f
        val maxCenterX = (w - safeRightPx - btnAR - 8f - dx).coerceAtLeast(minCenterX)
        val clampedBaseX = abBase.x.coerceIn(minCenterX, maxCenterX)
        btnB = Offset(clampedBaseX - dx, (abBase.y + dy).coerceIn(safeTopPx + btnBR + 8f, (h - safeBottomPx - btnBR - 8f).coerceAtLeast(safeTopPx + btnBR + 8f)))
        btnA = Offset(clampedBaseX + dx, (abBase.y - dy).coerceIn(safeTopPx + btnAR + 8f, (h - safeBottomPx - btnAR - 8f).coerceAtLeast(safeTopPx + btnAR + 8f)))
    }

    fun clampQuick(pos: CustomControlPos): Pair<Offset, Float> {
        val r = (baseQBtnR * ctrlScale(pos.scale)).coerceIn(18f, 76f)
        val minX = safeLeftPx + r + 6f
        val maxX = (w - safeRightPx - r - 6f).coerceAtLeast(minX)
        val minY = safeTopPx + r + 6f
        val maxY = (h - safeBottomPx - r - 6f).coerceAtLeast(minY)
        return Offset(
            (safeLeftPx + safeW * pos.xFraction).coerceIn(minX, maxX),
            (safeTopPx + safeH * pos.yFraction).coerceIn(minY, maxY),
        ) to r
    }

    var (menuC, menuR) = clampQuick(activeControls.menuBtnPos)
    var (rewC, rewR) = clampQuick(activeControls.rewindBtnPos)
    var (ffC, ffR) = clampQuick(activeControls.fastForwardBtnPos)
    var (qsC, qsR) = clampQuick(activeControls.quickSaveBtnPos)
    var (qlC, qlR) = clampQuick(activeControls.quickLoadBtnPos)
    var (shC, shR) = clampQuick(activeControls.screenshotBtnPos)

    if (isLandscape) {
        val minGap = 6f
        if (rewC.x - rewR < menuC.x + menuR + minGap && kotlin.math.abs(rewC.y - menuC.y) < rewR + menuR) {
            rewC = rewC.copy(x = (menuC.x + menuR + minGap + rewR).coerceAtMost(w - safeRightPx - rewR - 6f))
        }
        if (ffC.x - ffR < rewC.x + rewR + minGap && kotlin.math.abs(ffC.y - rewC.y) < ffR + rewR) {
            ffC = ffC.copy(x = (rewC.x + rewR + minGap + ffR).coerceAtMost(w - safeRightPx - ffR - 6f))
        }
        if (qlC.x + qlR + minGap > shC.x - shR && kotlin.math.abs(qlC.y - shC.y) < qlR + shR) {
            qlC = qlC.copy(x = (shC.x - shR - minGap - qlR).coerceAtLeast(safeLeftPx + qlR + 6f))
        }
        if (qsC.x + qsR + minGap > qlC.x - qlR && kotlin.math.abs(qsC.y - qlC.y) < qsR + qlR) {
            qsC = qsC.copy(x = (qlC.x - qlR - minGap - qsR).coerceAtLeast(safeLeftPx + qsR + 6f))
        }
    }

    val baseTurboR = (baseAbR * 0.70f).coerceIn(dpPx(12f), dpPx(18f))
    val turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(dpPx(11f), dpPx(26f))
    val turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(dpPx(11f), dpPx(26f))
    val rawTurboA = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboAPos.xFraction, safeTopPx + safeH * activeControls.turboAPos.yFraction)
    } else {
        Offset(btnA.x, btnA.y - btnAR - turboAR - 14f)
    }
    val rawTurboB = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboBPos.xFraction, safeTopPx + safeH * activeControls.turboBPos.yFraction)
    } else {
        Offset(btnB.x, btnB.y - btnBR - turboBR - 14f)
    }
    val shLCenter = Offset(
        lC.x.coerceIn(safeLeftPx + shLW * 0.5f + 6f, (w - safeRightPx - shLW * 0.5f - 6f).coerceAtLeast(safeLeftPx + shLW * 0.5f + 6f)),
        lC.y.coerceIn(safeTopPx + shLH * 0.5f + 6f, (h - safeBottomPx - shLH * 0.5f - 6f).coerceAtLeast(safeTopPx + shLH * 0.5f + 6f)),
    )
    val shRCenter = Offset(
        rC.x.coerceIn(safeLeftPx + shRW * 0.5f + 6f, (w - safeRightPx - shRW * 0.5f - 6f).coerceAtLeast(safeLeftPx + shRW * 0.5f + 6f)),
        rC.y.coerceIn(safeTopPx + shRH * 0.5f + 6f, (h - safeBottomPx - shRH * 0.5f - 6f).coerceAtLeast(safeTopPx + shRH * 0.5f + 6f)),
    )

    val hasRightAction = profile.showPlatformActions || profile.showShoulders
    val minTurboAY = if (hasRightAction) shRCenter.y + shRH * 0.5f + turboAR + 10f else safeTopPx + turboAR + 8f
    val turboA = Offset(
        rawTurboA.x.coerceIn(safeLeftPx + turboAR + 8f, (w - safeRightPx - turboAR - 8f).coerceAtLeast(safeLeftPx + turboAR + 8f)),
        rawTurboA.y.coerceIn(minTurboAY, (h - safeBottomPx - turboAR - 8f).coerceAtLeast(minTurboAY)),
    )
    val turboB = Offset(
        rawTurboB.x.coerceIn(safeLeftPx + turboBR + 8f, (w - safeRightPx - turboBR - 8f).coerceAtLeast(safeLeftPx + turboBR + 8f)),
        rawTurboB.y.coerceIn(minTurboAY, (h - safeBottomPx - turboBR - 8f).coerceAtLeast(minTurboAY)),
    )

    val dpadCenterClamped = Offset(
        dpadC.x.coerceIn(safeLeftPx + dpadR + 6f, (w - safeRightPx - dpadR - 6f).coerceAtLeast(safeLeftPx + dpadR + 6f)),
        dpadC.y.coerceIn(safeTopPx + dpadR + 6f, (h - safeBottomPx - dpadR - 6f).coerceAtLeast(safeTopPx + dpadR + 6f)),
    )
    val selectCenterClamped = Offset(
        selectC.x.coerceIn(safeLeftPx + selectW * 0.5f + 6f, (w - safeRightPx - selectW * 0.5f - 6f).coerceAtLeast(safeLeftPx + selectW * 0.5f + 6f)),
        selectC.y.coerceIn(safeTopPx + selectH * 0.5f + 6f, (h - safeBottomPx - selectH * 0.5f - 6f).coerceAtLeast(safeTopPx + selectH * 0.5f + 6f)),
    )
    val startCenterClamped = Offset(
        startC.x.coerceIn(safeLeftPx + startW * 0.5f + 6f, (w - safeRightPx - startW * 0.5f - 6f).coerceAtLeast(safeLeftPx + startW * 0.5f + 6f)),
        startC.y.coerceIn(safeTopPx + startH * 0.5f + 6f, (h - safeBottomPx - startH * 0.5f - 6f).coerceAtLeast(safeTopPx + startH * 0.5f + 6f)),
    )

    val secDpadCenterClamped: Offset? = if (profile.useAnalogStick && profile.showDpad) {
        val minSecY = dpadCenterClamped.y + dpadR + secDpadR + 14f
        val maxSecY = (selectCenterClamped.y - selectH * 0.5f - secDpadR - 12f).coerceAtLeast(minSecY)
        val rawSecY = safeTopPx + safeH * (if (isLandscape) 0.700f else 0.845f)
        Offset(
            dpadCenterClamped.x.coerceIn(safeLeftPx + secDpadR + 6f, (w - safeRightPx - secDpadR - 6f).coerceAtLeast(safeLeftPx + secDpadR + 6f)),
            rawSecY.coerceIn(minSecY, maxSecY),
        )
    } else {
        null
    }

    val extras = mutableListOf<ExtraButtonSpec>()
    var resolvedBtnA = btnA
    var resolvedBtnB = btnB
    if (profile.showABButtons) {
        // Authentic GameCube / Wii face cluster mathematically guaranteed ZERO overlap between A, B, X, Y!
        val faceExtraR = (baseAbR * 0.84f).coerceIn(dpPx(19f), dpPx(27f))
        val gapPx = dpPx(8f)
        val minExtraY = (if (hasRightAction) shRCenter.y + shRH * 0.5f + faceExtraR + dpPx(14f) else safeTopPx + faceExtraR + 8f)
        val maxExtraX = (w - safeRightPx - faceExtraR - dpPx(6f)).coerceAtLeast(safeLeftPx + faceExtraR + 8f)
        // Ensure A leaves room on its right for X without clamping X back onto A!
        val neededRightSpan = btnAR + faceExtraR + gapPx
        val maxAllowedAX = (maxExtraX - neededRightSpan).coerceAtLeast(safeLeftPx + btnAR + 8f)
        if (resolvedBtnA.x > maxAllowedAX) {
            val shift = resolvedBtnA.x - maxAllowedAX
            resolvedBtnA = resolvedBtnA.copy(x = maxAllowedAX)
            resolvedBtnB = resolvedBtnB.copy(x = (resolvedBtnB.x - shift).coerceAtLeast(safeLeftPx + btnBR + 8f))
        }
        // Guarantee B never overlaps A
        val minDistAB = btnAR + btnBR + gapPx
        val dxAB = resolvedBtnB.x - resolvedBtnA.x
        val dyAB = resolvedBtnB.y - resolvedBtnA.y
        if (kotlin.math.hypot(dxAB, dyAB) < minDistAB) {
            resolvedBtnB = Offset(
                (resolvedBtnA.x - minDistAB * 0.88f).coerceAtLeast(safeLeftPx + btnBR + 8f),
                (resolvedBtnA.y + minDistAB * 0.48f).coerceAtMost(h - safeBottomPx - btnBR - 8f),
            )
        }
        val yPos = Offset(
            (resolvedBtnA.x - btnAR * 0.22f).coerceIn(safeLeftPx + faceExtraR + 8f, maxExtraX),
            (resolvedBtnA.y - btnAR - faceExtraR - gapPx).coerceIn(minExtraY, (h - safeBottomPx - faceExtraR - 8f).coerceAtLeast(minExtraY)),
        )
        val xPos = Offset(
            (resolvedBtnA.x + btnAR + faceExtraR * 0.82f + gapPx).coerceIn(safeLeftPx + faceExtraR + 8f, maxExtraX),
            (resolvedBtnA.y - btnAR * 0.30f).coerceIn(minExtraY, (h - safeBottomPx - faceExtraR - 8f).coerceAtLeast(minExtraY)),
        )
        extras += ExtraButtonSpec("Y", "Y", NativeCore.KEY_Y, yPos, faceExtraR * 2f, faceExtraR * 2f, isCircle = true, accentKind = 1)
        extras += ExtraButtonSpec("X", "X", NativeCore.KEY_X, xPos, faceExtraR * 2f, faceExtraR * 2f, isCircle = true, accentKind = 1)
    }

    if (hasRightAction) {
        when (system) {
            ConsoleSystem.TRIFORCE -> {
                if (isLandscape) {
                    val coinX = (safeLeftPx + safeW * 0.122f).coerceIn(shLCenter.x + shLW + 10f, (w - safeRightPx - shLW * 0.5f - 6f).coerceAtLeast(shLCenter.x + shLW + 10f))
                    val zX = (safeLeftPx + safeW * 0.848f).coerceAtMost(shRCenter.x - shRW - 10f)
                    val microW = (baseShW * 0.90f).coerceIn(dpPx(30f), dpPx(44f))
                    val microH = dpPx(11f)
                    val testY = (shLCenter.y + shLH * 0.5f + microH * 0.5f + 12f)
                        .coerceAtMost((dpadCenterClamped.y - dpadR - microH * 0.5f - 10f).coerceAtLeast(shLCenter.y + shLH * 0.5f + microH * 0.5f + 8f))
                    extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(coinX, shLCenter.y), shLW, shLH, isCircle = false, accentKind = 3)
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(zX, shRCenter.y), shRW, shRH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(dpadCenterClamped.x, testY), microW, microH, isCircle = false, accentKind = 3)
                } else {
                    val pW = (minDim * 0.115f * baseScale).coerceIn(dpPx(32f), dpPx(44f))
                    val pH = dpPx(15f)
                    val pY = shLCenter.y
                    extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(safeLeftPx + safeW * 0.335f, pY), pW, pH, isCircle = false, accentKind = 3)
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(safeLeftPx + safeW * 0.500f, pY), pW * 0.82f, pH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(safeLeftPx + safeW * 0.665f, pY), pW, pH, isCircle = false, accentKind = 3)
                }
            }
            ConsoleSystem.WII, ConsoleSystem.WII_BASED -> {
                if (isLandscape) {
                    val zlX = (safeLeftPx + safeW * 0.122f).coerceIn(shLCenter.x + shLW + 10f, (w - safeRightPx - shLW * 0.5f - 6f).coerceAtLeast(shLCenter.x + shLW + 10f))
                    val zrX = (safeLeftPx + safeW * 0.848f).coerceAtMost(shRCenter.x - shRW - 10f)
                    extras += ExtraButtonSpec("ZL", "ZL", NativeCore.KEY_L2, Offset(zlX, shLCenter.y), shLW, shLH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("ZR", "ZR", NativeCore.KEY_R2, Offset(zrX, shRCenter.y), shRW, shRH, isCircle = false, accentKind = 2)

                    val mW = dpPx(40f)
                    val mH = dpPx(19f)
                    val mSpacing = mW + dpPx(5f)
                    val stripX = dpadCenterClamped.x.coerceIn(safeLeftPx + mSpacing + mW * 0.5f + 4f, (w - safeRightPx - mSpacing - mW * 0.5f - 4f).coerceAtLeast(safeLeftPx + mSpacing + mW * 0.5f + 4f))
                    val topMicroY = (shLCenter.y + shLH * 0.5f + mH * 0.5f + 12f)
                        .coerceAtMost((dpadCenterClamped.y - dpadR - mH * 0.5f - 10f).coerceAtLeast(shLCenter.y + shLH * 0.5f + mH * 0.5f + 8f))
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(stripX - mSpacing, topMicroY), mW, mH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("C", "C", NativeCore.KEY_C, Offset(stripX, topMicroY), mW, mH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(stripX + mSpacing, topMicroY), mW, mH, isCircle = false, accentKind = 4)

                    val secBot = (secDpadCenterClamped?.let { it.y + secDpadR } ?: (dpadCenterClamped.y + dpadR))
                    val selTop = selectCenterClamped.y - selectH * 0.5f
                    if (system == ConsoleSystem.WII_BASED) {
                        val row2Y = (secBot + mH * 0.5f + 14f).coerceAtMost(selTop - mH * 1.5f - 18f)
                        val row3Y = (row2Y + mH + 10f).coerceAtMost(selTop - mH * 0.5f - 10f)
                        extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(stripX - mSpacing, row2Y), mW, mH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(stripX, row2Y), mW, mH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(stripX + mSpacing, row2Y), mW, mH, isCircle = false, accentKind = 4)
                        val arcW = dpPx(36f)
                        extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(stripX - arcW * 0.68f, row3Y), arcW, mH, isCircle = false, accentKind = 3)
                        extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(stripX + arcW * 0.68f, row3Y), arcW, mH, isCircle = false, accentKind = 3)
                    } else {
                        val row2Y = ((secBot + selTop) * 0.5f).coerceIn(secBot + mH * 0.5f + 10f, (selTop - mH * 0.5f - 10f).coerceAtLeast(secBot + mH * 0.5f + 10f))
                        extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(stripX - mSpacing, row2Y), mW, mH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(stripX, row2Y), mW, mH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(stripX + mSpacing, row2Y), mW, mH, isCircle = false, accentKind = 4)
                    }
                } else {
                    // Clean, readable, well-spaced Wii / Wii Based layout (zero cramped tiny tilted pills!)
                    val pW = (minDim * 0.135f * baseScale).coerceIn(dpPx(42f), dpPx(56f))
                    val pH = dpPx(22f)
                    val pY = shLCenter.y
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(safeLeftPx + safeW * 0.31f, pY), pW, pH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("C", "C", NativeCore.KEY_C, Offset(safeLeftPx + safeW * 0.45f, pY), pW, pH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(safeLeftPx + safeW * 0.59f, pY), pW * 0.86f, pH, isCircle = false, accentKind = 0)
                    extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(safeLeftPx + safeW * 0.72f, pY), pW * 0.86f, pH, isCircle = false, accentKind = 0)

                    val row2H = dpPx(20f)
                    val row2Y = (shLCenter.y + shLH * 0.5f + row2H * 0.5f + dpPx(10f))
                        .coerceAtMost((dpadCenterClamped.y - dpadR - row2H * 0.5f - dpPx(8f)).coerceAtLeast(shLCenter.y + shLH * 0.5f + row2H * 0.5f + dpPx(8f)))
                    val bW = dpPx(56f)
                    if (system == ConsoleSystem.WII_BASED) {
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(safeLeftPx + safeW * 0.16f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(safeLeftPx + safeW * 0.39f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(safeLeftPx + safeW * 0.62f, row2Y), bW, row2H, isCircle = false, accentKind = 3)
                        extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(safeLeftPx + safeW * 0.84f, row2Y), bW, row2H, isCircle = false, accentKind = 3)
                    } else {
                        extras += ExtraButtonSpec("ZL", "ZL", NativeCore.KEY_L2, Offset(safeLeftPx + safeW * 0.16f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 2)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(safeLeftPx + safeW * 0.39f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(safeLeftPx + safeW * 0.62f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("ZR", "ZR", NativeCore.KEY_R2, Offset(safeLeftPx + safeW * 0.84f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 2)
                    }
                }
            }
            else -> {}
        }
    }

    val minRsX = safeLeftPx + rStickR + 6f
    val maxRsX = (w - safeRightPx - rStickR - 6f).coerceAtLeast(minRsX)
    val minRsY = safeTopPx + rStickR + 6f
    val maxRsY = (h - safeBottomPx - rStickR - 6f).coerceAtLeast(minRsY)
    val rawRsPos = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.rightStickPos.xFraction, safeTopPx + safeH * activeControls.rightStickPos.yFraction)
    } else {
        Offset(
            safeLeftPx + safeW * (if (isLandscape) 0.900f else 0.700f),
            safeTopPx + safeH * (if (isLandscape) 0.735f else 0.845f),
        )
    }
    var rsCenter = Offset(rawRsPos.x.coerceIn(minRsX, maxRsX), rawRsPos.y.coerceIn(minRsY, maxRsY))
    if (preset != OverlayLayoutPreset.CUSTOM) {
        val rsMaxBottomY = if (profile.showStartSelect) {
            (startCenterClamped.y - startH * 0.5f - rStickR - 10f).coerceAtLeast(minRsY)
        } else {
            maxRsY
        }
        val clusterBottomY = buildList {
            if (profile.showABButtons) {
                add(btnACenterOrMaxY(btnA, btnAR))
                add(btnACenterOrMaxY(btnB, btnBR))
                extras.filter { it.id == "X" || it.id == "Y" }.forEach { add(it.center.y + it.height * 0.5f) }
            }
        }.maxOrNull() ?: minRsY
        val safeRsTop = (clusterBottomY + rStickR + 12f).coerceIn(minRsY, rsMaxBottomY)
        rsCenter = Offset(rsCenter.x, rsCenter.y.coerceIn(safeRsTop, rsMaxBottomY))
        if (!isLandscape && secDpadCenterClamped != null) {
            val minRightOfDpadX = (secDpadCenterClamped.x + secDpadR + rStickR + 16f).coerceAtMost(maxRsX)
            if (rsCenter.x < minRightOfDpadX && kotlin.math.abs(rsCenter.y - secDpadCenterClamped.y) < secDpadR + rStickR + 8f) {
                rsCenter = rsCenter.copy(x = minRightOfDpadX)
            }
        }
    }

    val effMainDpadC = if (profile.swapDpadAndStick && secDpadCenterClamped != null) secDpadCenterClamped else dpadCenterClamped
    val effSecDpadC = if (profile.swapDpadAndStick && secDpadCenterClamped != null) dpadCenterClamped else secDpadCenterClamped
    return ResolvedControlRects(
        dpadCenter = effMainDpadC,
        dpadRadius = dpadR,
        rightStickCenter = rsCenter,
        rightStickRadius = rStickR,
        btnACenter = resolvedBtnA,
        btnARadius = btnAR,
        btnBCenter = resolvedBtnB,
        btnBRadius = btnBR,
        turboACenter = turboA,
        turboARadius = turboAR,
        turboBCenter = turboB,
        turboBRadius = turboBR,
        selectCenter = selectCenterClamped,
        selectW = selectW,
        selectH = selectH,
        startCenter = startCenterClamped,
        startW = startW,
        startH = startH,
        shoulderLCenter = shLCenter,
        shoulderLW = shLW,
        shoulderLH = shLH,
        shoulderRCenter = shRCenter,
        shoulderRW = shRW,
        shoulderRH = shRH,
        menuCenter = menuC,
        menuRadius = menuR,
        rewindCenter = rewC,
        rewindRadius = rewR,
        fastForwardCenter = ffC,
        fastForwardRadius = ffR,
        quickSaveCenter = qsC,
        quickSaveRadius = qsR,
        quickLoadCenter = qlC,
        quickLoadRadius = qlR,
        screenshotCenter = shC,
        screenshotRadius = shR,
        secDpadCenter = effSecDpadC,
        secDpadRadius = if (secDpadCenterClamped != null) secDpadR else 0f,
        extraButtons = extras,
    )
}

private fun btnACenterOrMaxY(c: Offset, r: Float): Float = c.y + r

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
) {
    val context = LocalContext.current
    val vibrator = remember(context) { resolveVibrator(context) }
    val style = remember(profile.buttonStyle, profile.customAccentColorHex) { OverlayCustomizationKit.applyAccentTint(ButtonThemeManager.resolve(profile.buttonStyle), profile.customAccentColorHex) }
    val alpha = (profile.opacityPercent.coerceIn(20, 100) / 100f)
    val baseScale = (profile.scalePercent.coerceIn(70, 140) / 100f)
    val preset = OverlayLayoutPreset.fromKey(profile.layoutPreset)
    val showPlatActions = profile.showPlatformActions || profile.showShoulders
    val leftActionBit = NativeCore.KEY_L
    val leftActionLabel = "L"
    val rightActionBit = NativeCore.KEY_R
    val rightActionLabel = "R"
    val selectPillBit = when (system) {
        ConsoleSystem.GAMECUBE, ConsoleSystem.PANASONIC_Q -> NativeCore.KEY_Z
        ConsoleSystem.WII, ConsoleSystem.WII_BASED -> NativeCore.KEY_MINUS
        ConsoleSystem.TRIFORCE -> NativeCore.KEY_SERVICE
    }
    val selectPillLabel = when (system) {
        ConsoleSystem.GAMECUBE, ConsoleSystem.PANASONIC_Q -> "Z"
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
    val quickBounds = remember { mutableStateMapOf<QuickActionId, Rect>() }
    val pointerQuickButtons = remember { mutableMapOf<Int, QuickActionId>() }
    val quickCallbacks = remember { mutableMapOf<QuickActionId, () -> Unit>() }

    var stickDx by remember { mutableFloatStateOf(0f) }
    var stickDy by remember { mutableFloatStateOf(0f) }
    var stickPointerId by remember { mutableIntStateOf(-1) }
    var secDpadPointerId by remember { mutableIntStateOf(-1) }
    val stickDxProvider = remember { { stickDx } }
    val stickDyProvider = remember { { stickDy } }

    var rightStickDx by remember { mutableFloatStateOf(0f) }
    var rightStickDy by remember { mutableFloatStateOf(0f) }
    var rightStickPointerId by remember { mutableIntStateOf(-1) }
    var rightStickHotkeyDir by remember { mutableIntStateOf(0) }
    val rightStickDxProvider = remember { { rightStickDx } }
    val rightStickDyProvider = remember { { rightStickDy } }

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
        val rects = remember(
            w, h, system, isLandscape, preset, profile, baseScale, activeControls,
            safeLeftPx, safeTopPx, safeRightPx, safeBottomPx, densityPx,
        ) {
            computeOverlayControlRects(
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
        }

        fun resolveDirectionalMask(dx: Float, dy: Float): Int {
            val dist = hypot(dx, dy)
            if (profile.useAnalogStick) {
                val deadzone = rects.dpadRadius * 0.14f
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
            val dead = rects.dpadRadius * 0.22f
            var mask = 0
            if (dx < -dead) mask = mask or NativeCore.KEY_LEFT
            if (dx > dead) mask = mask or NativeCore.KEY_RIGHT
            if (dy < -dead) mask = mask or NativeCore.KEY_UP
            if (dy > dead) mask = mask or NativeCore.KEY_DOWN
            return mask
        }

        fun updateStickDisplacement(dx: Float, dy: Float) {
            val maxTravel = rects.dpadRadius * 0.44f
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
                                5 -> onTakeScreenshot()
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
                if (insideRect(rects.selectCenter, rects.selectW, rects.selectH)) return selectPillBit
                if (insideRect(rects.startCenter, rects.startW, rects.startH)) return startPillBit
            }
            if (showPlatActions && leftActionBit != 0 && insideRect(rects.shoulderLCenter, rects.shoulderLW, rects.shoulderLH)) return leftActionBit
            if (showPlatActions && rightActionBit != 0 && insideRect(rects.shoulderRCenter, rects.shoulderRW, rects.shoulderRH)) return rightActionBit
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

        fun resolveSecDpadMask(dx: Float, dy: Float): Int {
            val dead = rects.secDpadRadius * 0.22f
            var mask = 0
            if (dx < -dead) mask = mask or NativeCore.KEY_LEFT
            if (dx > dead) mask = mask or NativeCore.KEY_RIGHT
            if (dy < -dead) mask = mask or NativeCore.KEY_UP
            if (dy > dead) mask = mask or NativeCore.KEY_DOWN
            return mask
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

        fun isInsideDpadArea(pt: Offset, radiusMultiplier: Float = 1.25f): Boolean {
            if (!profile.showDpad) return false
            val dx = pt.x - rects.dpadCenter.x
            val dy = pt.y - rects.dpadCenter.y
            val hitR = rects.dpadRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideSecDpadArea(pt: Offset, radiusMultiplier: Float = 1.25f): Boolean {
            val sc = rects.secDpadCenter ?: return false
            if (!profile.showDpad || rects.secDpadRadius <= 0f) return false
            val dx = pt.x - sc.x
            val dy = pt.y - sc.y
            val hitR = rects.secDpadRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun isInsideRightStickArea(pt: Offset, radiusMultiplier: Float = 1.25f): Boolean {
            if (!profile.showRightStick) return false
            val dx = pt.x - rects.rightStickCenter.x
            val dy = pt.y - rects.rightStickCenter.y
            val hitR = rects.rightStickRadius * radiusMultiplier
            return dx * dx + dy * dy <= hitR * hitR
        }

        fun dispatchQuickActionAt(pt: Offset): QuickActionId? {
            for ((id, rect) in quickBounds) {
                if (rect.contains(pt)) {
                    quickCallbacks[id]?.invoke()
                    return id
                }
            }
            return null
        }

        // Multi-touch surface capturing all physical-style virtual buttons
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(alpha)
                .pointerInteropFilter { ev ->
                    val action = ev.actionMasked
                    val idx = ev.actionIndex
                    var changed = false
                    when (action) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                            val pid = ev.getPointerId(idx)
                            val pt = Offset(ev.getX(idx), ev.getY(idx))
                            val quickId = dispatchQuickActionAt(pt)
                            if (quickId != null) {
                                pointerQuickButtons[pid] = quickId
                            } else if (!hideGameplayControls) {
                                if (stickPointerId == -1 && isInsideDpadArea(pt, 1.25f)) {
                                    stickPointerId = pid
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    updateStickDisplacement(dx, dy)
                                    val lMax = rects.dpadRadius.coerceAtLeast(1f)
                                    val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                    onAnalogChanged(
                                        ((dx / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                        ((dy / lMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                        ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                        ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767),
                                    )
                                    if (!profile.useAnalogStick) {
                                        pointerButtons[pid] = resolveDirectionalMask(dx, dy)
                                        changed = true
                                    }
                                } else if (secDpadPointerId == -1 && isInsideSecDpadArea(pt, 1.25f)) {
                                    val sc = rects.secDpadCenter!!
                                    secDpadPointerId = pid
                                    pointerButtons[pid] = resolveSecDpadMask(pt.x - sc.x, pt.y - sc.y)
                                    changed = true
                                } else if (rightStickPointerId == -1 && isInsideRightStickArea(pt, 1.25f)) {
                                    rightStickPointerId = pid
                                    val dx = pt.x - rects.rightStickCenter.x
                                    val dy = pt.y - rects.rightStickCenter.y
                                    updateRightStickDisplacement(dx, dy)
                                    val lMax = rects.dpadRadius.coerceAtLeast(1f)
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
                                        }
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_MOVE -> {
                            for (i in 0 until ev.pointerCount) {
                                val pid = ev.getPointerId(i)
                                if (pid in pointerQuickButtons || hideGameplayControls) continue
                                val pt = Offset(ev.getX(i), ev.getY(i))
                                if (pid == stickPointerId) {
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    if (profile.useAnalogStick || isInsideDpadArea(pt, 1.32f)) {
                                        updateStickDisplacement(dx, dy)
                                        val stickMax = rects.dpadRadius.coerceAtLeast(1f)
                                        val lx = ((dx / stickMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val ly = ((dy / stickMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                        val rx = ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        val ry = ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767)
                                        onAnalogChanged(lx, ly, rx, ry)
                                        if (!profile.useAnalogStick) {
                                            val mask = resolveDirectionalMask(dx, dy)
                                            val prev = pointerButtons[pid] ?: 0
                                            if (mask != prev) {
                                                pointerButtons[pid] = mask
                                                changed = true
                                            }
                                        }
                                    } else {
                                        stickPointerId = -1
                                        stickDx = 0f
                                        stickDy = 0f
                                        val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                        onAnalogChanged(0, 0, ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767), ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767))
                                        val mask = resolveNonDpadMaskAt(pt)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    }
                                } else if (pid == secDpadPointerId) {
                                    val sc = rects.secDpadCenter
                                    if (sc != null && isInsideSecDpadArea(pt, 1.35f)) {
                                        val mask = resolveSecDpadMask(pt.x - sc.x, pt.y - sc.y)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    } else {
                                        secDpadPointerId = -1
                                        val mask = resolveNonDpadMaskAt(pt)
                                        val prev = pointerButtons[pid] ?: 0
                                        if (mask != prev) {
                                            if (mask == 0) pointerButtons.remove(pid) else pointerButtons[pid] = mask
                                            changed = true
                                        }
                                    }
                                } else if (pid == rightStickPointerId) {
                                    val dx = pt.x - rects.rightStickCenter.x
                                    val dy = pt.y - rects.rightStickCenter.y
                                    updateRightStickDisplacement(dx, dy)
                                    val lMax = rects.dpadRadius.coerceAtLeast(1f)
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
                                } else if (stickPointerId == -1 && isInsideDpadArea(pt, 1.25f)) {
                                    stickPointerId = pid
                                    val dx = pt.x - rects.dpadCenter.x
                                    val dy = pt.y - rects.dpadCenter.y
                                    updateStickDisplacement(dx, dy)
                                    val mask = resolveDirectionalMask(dx, dy)
                                    val prev = pointerButtons[pid] ?: 0
                                    if (mask != prev) {
                                        pointerButtons[pid] = mask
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
                            pointerQuickButtons.remove(pid)
                            if (pid == stickPointerId) {
                                stickPointerId = -1
                                stickDx = 0f
                                stickDy = 0f
                                val rMax = rects.rightStickRadius.coerceAtLeast(1f)
                                onAnalogChanged(0, 0, ((rightStickDx / rMax) * 32767f).toInt().coerceIn(-32767, 32767), ((rightStickDy / rMax) * 32767f).toInt().coerceIn(-32767, 32767))
                            }
                            if (pid == secDpadPointerId) {
                                secDpadPointerId = -1
                            }
                            if (pid == rightStickPointerId) {
                                rightStickPointerId = -1
                                rightStickDx = 0f
                                rightStickDy = 0f
                                rightStickHotkeyDir = 0
                                val lMax = rects.dpadRadius.coerceAtLeast(1f)
                                onAnalogChanged(((stickDx / lMax) * 32767f).toInt().coerceIn(-32767, 32767), ((stickDy / lMax) * 32767f).toInt().coerceIn(-32767, 32767), 0, 0)
                            }
                            if (pointerButtons.remove(pid) != null) changed = true
                            if (pointerTurboButtons.remove(pid) != null) changed = true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            pointerQuickButtons.clear()
                            stickPointerId = -1
                            secDpadPointerId = -1
                            stickDx = 0f
                            stickDy = 0f
                            rightStickPointerId = -1
                            rightStickDx = 0f
                            rightStickDy = 0f
                            rightStickHotkeyDir = 0
                            onAnalogChanged(0, 0, 0, 0)
                            if (pointerButtons.isNotEmpty()) {
                                pointerButtons.clear()
                                changed = true
                            }
                            if (pointerTurboButtons.isNotEmpty()) {
                                pointerTurboButtons.clear()
                                changed = true
                            }
                        }
                    }
                    if (changed) {
                        var combined = 0
                        for (m in pointerButtons.values) combined = combined or m
                        val prevCombined = activeTouchMask
                        if (combined != prevCombined) {
                            val newlyPressed = combined and prevCombined.inv()
                            if (newlyPressed != 0) {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                            }
                            activeTouchMask = combined
                            onKeyMaskChanged(combined)
                        }
                        var combinedTurbo = 0
                        for (m in pointerTurboButtons.values) combinedTurbo = combinedTurbo or m
                        if (combinedTurbo != activeTurboMask) {
                            if ((combinedTurbo and activeTurboMask.inv()) != 0) {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                            }
                            activeTurboMask = combinedTurbo
                            onTurboMaskChanged(combinedTurbo)
                        }
                    }
                    pointerButtons.isNotEmpty() || pointerTurboButtons.isNotEmpty() || stickPointerId != -1 || secDpadPointerId != -1 || rightStickPointerId != -1 || pointerQuickButtons.isNotEmpty()
                },
        ) {
            val gameplayAlpha by animateFloatAsState(
                targetValue = if (hideGameplayControls) 0f else 1f,
                animationSpec = tween(200),
                label = "gameplayOverlayFade",
            )
            if (gameplayAlpha > 0.01f) {
            Box(modifier = Modifier.fillMaxSize().alpha(gameplayAlpha)) {
            if (profile.showDpad) {
                if (profile.useAnalogStick) {
                    ModernAnalogStick(
                        center = rects.dpadCenter,
                        isArcadeLever = (system == ConsoleSystem.TRIFORCE || system == ConsoleSystem.WII_BASED),
                        radius = rects.dpadRadius,
                        stickDxProvider = stickDxProvider,
                        stickDyProvider = stickDyProvider,
                        style = style,
                        touchMaskProvider = touchMaskProvider,
                        stickStyle = profile.stickStyle,
                    )
                } else {
                    Modern3DDpad(
                        center = rects.dpadCenter,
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
                ModernAnalogStick(
                    center = rects.rightStickCenter,
                    radius = rects.rightStickRadius,
                    stickDxProvider = rightStickDxProvider,
                    stickDyProvider = rightStickDyProvider,
                    style = style,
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
                    borderGlow = style.glow,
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
                    borderGlow = style.glow,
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
                PillButton(
                    label = selectPillLabel,
                    center = rects.selectCenter,
                    widthPx = rects.selectW,
                    heightPx = rects.selectH,
                    bgColor = style.pillBg,
                    borderColor = style.dpadBorder,
                    glowColor = style.glow,
                    textColor = style.labelColor,
                    keyBit = selectPillBit,
                    touchMaskProvider = touchMaskProvider,
                )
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

            val secCenter = rects.secDpadCenter
            if (profile.showDpad && secCenter != null && rects.secDpadRadius > 0f) {
                Modern3DDpad(
                    center = secCenter,
                    radius = rects.secDpadRadius,
                    style = style,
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
                        2 -> Triple(Color(0xD82A1F4D), Color(0xFF8B5CF6), Color(0xFFA78BFA))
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
                    label = leftActionLabel,
                    isLeft = true,
                    center = rects.shoulderLCenter,
                    widthPx = rects.shoulderLW,
                    heightPx = rects.shoulderLH,
                    topColor = style.shoulderTop,
                    bottomColor = style.shoulderBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = leftActionBit,
                    touchMaskProvider = touchMaskProvider,
                )
            }
            if (showPlatActions && rightActionBit != 0) {
                ShoulderButton(
                    label = rightActionLabel,
                    isLeft = false,
                    center = rects.shoulderRCenter,
                    widthPx = rects.shoulderRW,
                    heightPx = rects.shoulderRH,
                    topColor = style.shoulderTop,
                    bottomColor = style.shoulderBottom,
                    borderGlow = style.glow,
                    textColor = style.labelColor,
                    keyBit = rightActionBit,
                    touchMaskProvider = touchMaskProvider,
                )
            }
            }
            }
        }

        // 5 SEPARATE INDEPENDENTLY POSITIONABLE QUICK ACTION BUTTONS (STORM DS Parity!)
        // Unified Collapsible Top Hotkey Drawer (hidden by default like STORM SATURN, wrapped into 2 rows)
        quickBounds.clear()
        quickCallbacks.clear()
        var hotkeysExpanded by remember { mutableStateOf(false) }
        val showAnyQuick = profile.showQuickStrip
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp, start = 12.dp, end = 12.dp)
                .alpha(alpha.coerceIn(0.45f, 1.0f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (profile.showMenuBtn || !showAnyQuick) {
                    StormDrawerIconButton(
                        icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["MENU"]) ?: Icons.Filled.Menu,
                        accent = Color.White,
                        borderGlow = style.glow,
                        active = false,
                        sizeDp = 38.dp,
                        onClick = {
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            onOpenMenu()
                        },
                    )
                }
                if (showAnyQuick) {
                    StormDrawerIconButton(
                        icon = if (hotkeysExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        accent = if (hotkeysExpanded) style.glow else Color(0xFFCBD5E1),
                        borderGlow = style.glow,
                        active = hotkeysExpanded,
                        sizeDp = 38.dp,
                        onClick = {
                            triggerHapticTick(vibrator, profile.hapticsEnabled)
                            hotkeysExpanded = !hotkeysExpanded
                        },
                    )
                }
            }
            if (showAnyQuick && hotkeysExpanded) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xD80A0E18))
                        .border(1.2.dp, style.glow.copy(alpha = 0.50f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (profile.showRewindBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["REWIND"]) ?: Icons.Filled.History,
                                accent = Color(0xFF94A3B8),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onRewindTap() },
                            )
                        }
                        if (profile.showFastForwardBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["FAST_FORWARD"]) ?: Icons.Filled.FastForward,
                                accent = style.glow,
                                borderGlow = style.glow,
                                active = fastForwardActive,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onToggleFastForward() },
                            )
                        }
                        if (profile.showQuickSaveBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["QUICK_SAVE"]) ?: Icons.Filled.Save,
                                accent = Color(0xFF38BDF8),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onQuickSave() },
                            )
                        }
                        if (profile.showQuickLoadBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["QUICK_LOAD"]) ?: Icons.Filled.Upload,
                                accent = Color(0xFFA855F7),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onQuickLoad() },
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (profile.showScreenshotBtn) {
                            StormDrawerIconButton(
                                icon = OverlayCustomizationKit.resolveIcon(profile.buttonIconOverrides["SCREENSHOT"]) ?: Icons.Filled.CameraAlt,
                                accent = Color(0xFF00E5FF),
                                borderGlow = style.glow,
                                active = false,
                                onClick = { triggerHapticTick(vibrator, profile.hapticsEnabled); onTakeScreenshot() },
                            )
                        }
                        StormDrawerIconButton(
                            icon = Icons.Filled.SportsEsports,
                            accent = if (profile.useAnalogStick) style.glow else Color(0xFFE2E8F0),
                            borderGlow = style.glow,
                            active = profile.useAnalogStick,
                            onClick = {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                                GbcaPrefs.saveOverlayProfile(system, profile.copy(useAnalogStick = !profile.useAnalogStick))
                            },
                        )
                        StormDrawerIconButton(
                            icon = Icons.Filled.SwapVert,
                            accent = if (profile.swapDpadAndStick) style.glow else Color(0xFFE2E8F0),
                            borderGlow = style.glow,
                            active = profile.swapDpadAndStick,
                            onClick = {
                                triggerHapticTick(vibrator, profile.hapticsEnabled)
                                GbcaPrefs.saveOverlayProfile(system, profile.copy(swapDpadAndStick = !profile.swapDpadAndStick))
                            },
                        )

                    }
                }
            }
        }
    }
}


@Composable
private fun StormDrawerIconButton(
    icon: ImageVector,
    accent: Color,
    borderGlow: Color,
    active: Boolean,
    onClick: () -> Unit,
    sizeDp: androidx.compose.ui.unit.Dp = 42.dp,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(if (active) borderGlow.copy(alpha = 0.28f) else Color(0xCC111827))
            .border(
                width = if (active) 1.6.dp else 1.1.dp,
                color = if (active) borderGlow else borderGlow.copy(alpha = 0.42f),
                shape = shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) borderGlow else accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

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
private fun Modern3DDpad(
    center: Offset,
    radius: Float,
    style: GbcaButtonStyle,
    touchMaskProvider: () -> Int,
    overrideIcon: ImageVector? = null,
) {
    val density = LocalDensity.current
    val upPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_UP) != 0 } }
    val downPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_DOWN) != 0 } }
    val leftPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_LEFT) != 0 } }
    val rightPressed by remember { derivedStateOf { (touchMaskProvider() and NativeCore.KEY_RIGHT) != 0 } }

    val dpadSpring = remember { spring<Float>(stiffness = 900f, dampingRatio = 0.70f) }
    val upAnim by animateFloatAsState(if (upPressed) 1f else 0f, dpadSpring, label = "dpadUp")
    val downAnim by animateFloatAsState(if (downPressed) 1f else 0f, dpadSpring, label = "dpadDown")
    val leftAnim by animateFloatAsState(if (leftPressed) 1f else 0f, dpadSpring, label = "dpadLeft")
    val rightAnim by animateFloatAsState(if (rightPressed) 1f else 0f, dpadSpring, label = "dpadRight")

    val wellR = radius * 1.04f
    val armWidth = radius * 0.56f
    val armLen = radius * 1.78f
    val outerCornerR = armWidth * 0.22f
    val innerFilletR = armWidth * 0.16f
    val centerDimpleRadius = armWidth * 0.34f
    val crossBoxHalf = radius * 1.15f
    val crossBoxDp = with(density) { (crossBoxHalf * 2f).toDp() }
    val normalStrokePx = with(density) { 1.5.dp.toPx() }
    val pressedStrokePx = with(density) { 2.4.dp.toPx() }

    val wellBrush = remember(center, wellR, style) {
        Brush.radialGradient(
            colors = listOf(
                Color(0xBB05070D),
                style.dpadBgBottom.copy(alpha = 0.56f),
                style.dpadBgBottom.copy(alpha = 0.34f),
            ),
            center = center,
            radius = wellR,
        )
    }
    val crossBodyBrush = remember(crossBoxHalf, armLen, style) {
        Brush.verticalGradient(
            colors = listOf(style.dpadBgTop, style.dpadBgBottom),
            startY = crossBoxHalf - armLen * 0.5f,
            endY = crossBoxHalf + armLen * 0.5f,
        )
    }
    val crossPathLocal = remember(crossBoxHalf, armWidth, armLen, outerCornerR, innerFilletR) {
        buildUnifiedCrossPath(
            cx = crossBoxHalf,
            cy = crossBoxHalf,
            armWidth = armWidth,
            armLen = armLen,
            outerCornerRadius = outerCornerR,
            innerFilletRadius = innerFilletR,
        )
    }
    val baseChevronColor = remember(style) { style.labelColor.copy(alpha = 0.44f) }

    // 1. Grounded circular housing well + dynamic contact shadow shifting opposite pressed direction
    Canvas(modifier = Modifier.fillMaxSize()) {
        val tiltX = rightAnim - leftAnim
        val tiltY = downAnim - upAnim
        val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)

        drawCircle(brush = wellBrush, radius = wellR, center = center)
        drawCircle(
            color = lerp(style.dpadBorder.copy(alpha = 0.48f), style.glow.copy(alpha = 0.72f), press * 0.45f),
            radius = wellR,
            center = center,
            style = Stroke(width = 2.4f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = wellR - 2.4f,
            center = center,
            style = Stroke(width = 1.2f),
        )

        // Contact shadow shifts opposite the depressed side (tighter under pressed arm, deeper under lifted arm)
        val shadowOffset = Offset(
            x = -tiltX * 3.4f,
            y = 4.2f * (1f - 0.35f * press) - tiltY * 2.6f,
        )
        val shadowPath = buildUnifiedCrossPath(
            cx = center.x + shadowOffset.x,
            cy = center.y + shadowOffset.y,
            armWidth = armWidth,
            armLen = armLen,
            outerCornerRadius = outerCornerR,
            innerFilletRadius = innerFilletR,
        )
        drawPath(
            path = shadowPath,
            color = Color.Black.copy(alpha = 0.58f - 0.10f * press),
        )
    }

    // 2. Physical 3D rocking cross body
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (center.x - crossBoxHalf).roundToInt(),
                    (center.y - crossBoxHalf).roundToInt(),
                )
            }
            .size(crossBoxDp)
            .graphicsLayer {
                val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)
                // Clean straight inward-depression without perspective skew distortion
                val s = 1f - 0.022f * press
                scaleX = s
                scaleY = s
                translationX = 0f
                translationY = 1.6f * press
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(crossBoxHalf, crossBoxHalf)
            val tiltX = rightAnim - leftAnim
            val tiltY = downAnim - upAnim
            val press = maxOf(upAnim, downAnim, leftAnim, rightAnim)
            val halfArmL = armLen * 0.5f
            val armDist = armLen * 0.33f
            val chevronWidth = armWidth * 0.30f
            val chevronDepth = armWidth * 0.16f

            clipPath(crossPathLocal) {
                // Unified cross body fill
                drawPath(path = crossPathLocal, brush = crossBodyBrush)

                // Dynamic rocker tilt shading: lifted edge highlight + depressed side darkening
                if (press > 0.005f) {
                    val vecMag = hypot(tiltX, tiltY).coerceAtLeast(0.001f)
                    val nx = tiltX / vecMag
                    val ny = tiltY / vecMag
                    val span = halfArmL * 0.92f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.16f * press),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.24f * press),
                            ),
                            start = Offset(c.x - nx * span, c.y - ny * span),
                            end = Offset(c.x + nx * span, c.y + ny * span),
                        ),
                        size = size,
                    )

                    // Smooth directional & diagonal accent glow sweeping along pressed arm(s)
                    val glowCenter = Offset(
                        c.x + tiltX * halfArmL * 0.56f,
                        c.y + tiltY * halfArmL * 0.56f,
                    )
                    val glowR = armLen * 0.58f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                style.glow.copy(alpha = 0.44f * press),
                                style.glow.copy(alpha = 0.14f * press),
                                Color.Transparent,
                            ),
                            center = glowCenter,
                            radius = glowR,
                        ),
                        radius = glowR,
                        center = glowCenter,
                    )
                }

                // Per-arm inward recess depression ("sinks into housing" without skewing the cross)
                fun drawArmDepression(anim: Float, armCenter: Offset, dirX: Float, dirY: Float) {
                    if (anim <= 0.005f) return
                    val hw = armWidth * 0.5f
                    val armTopLeft = when {
                        dirY < -0.5f -> Offset(c.x - hw, c.y - halfArmL)
                        dirY > 0.5f -> Offset(c.x - hw, c.y + hw * 0.35f)
                        dirX < -0.5f -> Offset(c.x - halfArmL, c.y - hw)
                        else -> Offset(c.x + hw * 0.35f, c.y - hw)
                    }
                    val armSize = when {
                        dirY != 0f -> Size(armWidth, halfArmL - hw * 0.35f)
                        else -> Size(halfArmL - hw * 0.35f, armWidth)
                    }
                    val outerEdge = Offset(c.x + dirX * halfArmL, c.y + dirY * halfArmL)
                    val innerPivot = Offset(c.x + dirX * hw * 0.35f, c.y + dirY * hw * 0.35f)
                    // Deep sunken cavity shadow receding from outer arm edge toward center pivot
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.52f * anim),
                                Color.Black.copy(alpha = 0.28f * anim),
                                Color.Transparent,
                            ),
                            start = outerEdge,
                            end = innerPivot,
                        ),
                        topLeft = armTopLeft,
                        size = armSize,
                    )
                    // Subtle glowing recessed cavity highlight under the pressed thumb
                    val r = armWidth * 0.78f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                style.glow.copy(alpha = 0.34f * anim),
                                style.glow.copy(alpha = 0.10f * anim),
                                Color.Transparent,
                            ),
                            center = armCenter,
                            radius = r,
                        ),
                        radius = r,
                        center = armCenter,
                    )
                    // Crisp inner recessed rim shadow along the pressed outer lip
                    val px = -dirY
                    val py = dirX
                    drawLine(
                        color = Color.Black.copy(alpha = 0.55f * anim),
                        start = Offset(outerEdge.x - dirX * 3f + px * hw * 0.78f, outerEdge.y - dirY * 3f + py * hw * 0.78f),
                        end = Offset(outerEdge.x - dirX * 3f - px * hw * 0.78f, outerEdge.y - dirY * 3f - py * hw * 0.78f),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round,
                    )
                }
                drawArmDepression(upAnim, Offset(c.x, c.y - armDist), 0f, -1f)
                drawArmDepression(downAnim, Offset(c.x, c.y + armDist), 0f, 1f)
                drawArmDepression(leftAnim, Offset(c.x - armDist, c.y), -1f, 0f)
                drawArmDepression(rightAnim, Offset(c.x + armDist, c.y), 1f, 0f)

                // Specular rim lines along top and horizontal shoulders (brighter on lifted side)
                val topRimAlpha = (0.24f + 0.12f * downAnim - 0.10f * upAnim).coerceIn(0.08f, 0.36f)
                drawLine(
                    color = Color.White.copy(alpha = topRimAlpha),
                    start = Offset(c.x - armWidth * 0.32f, c.y - halfArmL + 2f),
                    end = Offset(c.x + armWidth * 0.32f, c.y - halfArmL + 2f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = (0.18f + 0.08f * rightAnim).coerceAtMost(0.28f)),
                    start = Offset(c.x - halfArmL + armWidth * 0.16f, c.y - armWidth * 0.5f + 2f),
                    end = Offset(c.x - armWidth * 0.5f - innerFilletR, c.y - armWidth * 0.5f + 2f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = (0.18f + 0.08f * leftAnim).coerceAtMost(0.28f)),
                    start = Offset(c.x + armWidth * 0.5f + innerFilletR, c.y - armWidth * 0.5f + 2f),
                    end = Offset(c.x + halfArmL - armWidth * 0.16f, c.y - armWidth * 0.5f + 2f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round,
                )
            }

            // Unified outer cross border transitioning smoothly from dpadBorder -> glow
            val borderCol = lerp(style.dpadBorder.copy(alpha = 0.62f), style.glow, press)
            val borderW = normalStrokePx + (pressedStrokePx - normalStrokePx) * press
            drawPath(
                path = crossPathLocal,
                color = borderCol,
                style = Stroke(width = borderW, join = StrokeJoin.Round),
            )

            // Molded directional chevron ribs integrated on each arm
            fun drawMoldedChevron(anim: Float, armCenter: Offset, dirX: Float, dirY: Float) {
                val px = -dirY
                val py = dirX
                val recessedCenter = Offset(
                    armCenter.x + dirX * (1.2f * anim),
                    armCenter.y + dirY * (1.2f * anim) + 1.1f * anim,
                )
                val tip = Offset(recessedCenter.x + dirX * chevronDepth, recessedCenter.y + dirY * chevronDepth)
                val leftWing = Offset(
                    recessedCenter.x - dirX * chevronDepth * 0.55f + px * chevronWidth * 0.5f,
                    recessedCenter.y - dirY * chevronDepth * 0.55f + py * chevronWidth * 0.5f,
                )
                val rightWing = Offset(
                    recessedCenter.x - dirX * chevronDepth * 0.55f - px * chevronWidth * 0.5f,
                    recessedCenter.y - dirY * chevronDepth * 0.55f - py * chevronWidth * 0.5f,
                )
                val ribPath = Path().apply {
                    moveTo(leftWing.x, leftWing.y)
                    lineTo(tip.x, tip.y)
                    lineTo(rightWing.x, rightWing.y)
                }
                // Subtle etched groove shadow
                val shadowPath = Path().apply {
                    moveTo(leftWing.x, leftWing.y + 1.2f)
                    lineTo(tip.x, tip.y + 1.2f)
                    lineTo(rightWing.x, rightWing.y + 1.2f)
                }
                drawPath(
                    path = shadowPath,
                    color = Color.Black.copy(alpha = 0.42f * (1f - 0.35f * anim)),
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = ribPath,
                    color = lerp(baseChevronColor, style.glow, anim),
                    style = Stroke(width = 2.1f + 0.7f * anim, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            drawMoldedChevron(upAnim, Offset(c.x, c.y - armDist), 0f, -1f)
            drawMoldedChevron(downAnim, Offset(c.x, c.y + armDist), 0f, 1f)
            drawMoldedChevron(leftAnim, Offset(c.x - armDist, c.y), -1f, 0f)
            drawMoldedChevron(rightAnim, Offset(c.x + armDist, c.y), 1f, 0f)

            // Sculpted concave center thumb pivot dimple with specular highlight shifting with (tiltX, tiltY)
            val dimpleFocus = Offset(
                c.x - tiltX * centerDimpleRadius * 0.22f,
                c.y + 1.5f - tiltY * centerDimpleRadius * 0.22f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.48f),
                        style.dpadBgBottom.copy(alpha = 0.76f),
                    ),
                    center = dimpleFocus,
                    radius = centerDimpleRadius,
                ),
                radius = centerDimpleRadius,
                center = c,
            )
            val specOffset = Offset(
                c.x + tiltX * centerDimpleRadius * 0.26f,
                c.y - centerDimpleRadius * 0.22f + tiltY * centerDimpleRadius * 0.26f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f + 0.08f * press),
                        Color.Transparent,
                    ),
                    center = specOffset,
                    radius = centerDimpleRadius * 0.75f,
                ),
                radius = centerDimpleRadius,
                center = c,
            )
            drawCircle(
                color = lerp(Color.White.copy(alpha = 0.14f), style.glow.copy(alpha = 0.36f), press * 0.5f),
                radius = centerDimpleRadius,
                center = c,
                style = Stroke(width = 1.2f),
            )
        }
    }
}

@Composable
private fun ModernAnalogStick(
    center: Offset,
    radius: Float,
    stickDxProvider: () -> Float,
    stickDyProvider: () -> Float,
    style: GbcaButtonStyle,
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
private fun FloatingQuickActionButton(
    icon: ImageVector,
    center: Offset,
    radiusPx: Float,
    accent: Color,
    borderGlow: Color,
    active: Boolean,
    alpha: Float,
    onBoundsChanged: (Rect) -> Unit,
    hotkeyStyle: String = "circle",
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val diameterDp = with(density) { (radiusPx * 2f).toDp() }
    val iconDp = with(density) { (radiusPx * 1.05f).toDp() }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressAnim by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.68f),
        label = "quickBtnPress",
    )
    val bgBrush = remember(active, accent) {
        Brush.verticalGradient(
            if (active) {
                listOf(accent.copy(alpha = 0.42f), Color(0xDD0A0E1A))
            } else {
                listOf(Color(0xCC161C2E), Color(0xCC090C14))
            },
        )
    }
    val hkShape = remember(hotkeyStyle) { OverlayCustomizationKit.resolveHotkeyShape(hotkeyStyle) }
    val isMinimalHk = hotkeyStyle == "minimal"
    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - radiusPx).roundToInt(), (center.y - radiusPx).roundToInt()) }
            .size(diameterDp)
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInParent()) }
            .graphicsLayer {
                val s = 1f - 0.13f * pressAnim
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val ringR = radiusPx * (1.05f + 0.28f * pressAnim)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.42f * pressAnim), Color.Transparent),
                            center = Offset(radiusPx, radiusPx),
                            radius = ringR,
                        ),
                        radius = ringR,
                    )
                }
            }
            .alpha(if (active) 1f else alpha.coerceIn(0.45f, 0.96f))
            .shadow(if (isMinimalHk) 0.dp else if (active) 10.dp else 4.dp, hkShape, spotColor = if (active) accent else borderGlow)
            .clip(hkShape)
            .background(if (isMinimalHk && !active) Color(0x550A0E1A) else Color.Transparent)
            .then(if (isMinimalHk && !active) Modifier else Modifier.background(bgBrush))
            .border(
                width = if (active || isPressed) 1.8.dp else 1.1.dp,
                color = if (active || isPressed) accent else borderGlow.copy(alpha = 0.55f),
                shape = hkShape,
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active || isPressed) accent else Color.White,
            modifier = Modifier.size(iconDp),
        )
    }
}

@Composable
private fun ConcaveCircleButton(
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
    val diameterDp = with(density) { (radius * 2f).toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "circlePress_$label",
    )
    val normalStrokePx = with(density) { 1.6.dp.toPx() }
    val pressedStrokePx = with(density) { 2.7.dp.toPx() }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()) }
            .size(diameterDp)
            .graphicsLayer {
                val s = 1f - 0.11f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 3.5f * pressAnim
            }
            .drawBehind {
                val glowR = radius * (1.16f + 0.16f * pressAnim)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(borderGlow.copy(alpha = 0.22f + 0.34f * pressAnim), Color.Transparent),
                        center = Offset(radius, radius),
                        radius = glowR,
                    ),
                    radius = glowR,
                )
                val gradTop = lerp(topColor, bottomColor, pressAnim * 0.72f)
                val gradBottom = lerp(bottomColor, topColor, pressAnim * 0.50f)
                drawCircle(
                    brush = Brush.verticalGradient(listOf(gradTop, gradBottom), startY = 0f, endY = radius * 2f),
                    radius = radius,
                )
                // Glossy top-crescent highlight
                drawArc(
                    color = Color.White.copy(alpha = 0.28f * (1f - 0.45f * pressAnim)),
                    startAngle = 210f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(3f, 3f),
                    size = Size((radius - 3f) * 2f, (radius - 3f) * 2f),
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round),
                )
                val borderCol = lerp(borderGlow.copy(alpha = 0.72f), borderGlow, pressAnim)
                val strokeW = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim
                drawCircle(
                    color = borderCol,
                    radius = radius - 1f,
                    style = Stroke(width = strokeW),
                )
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
        } else Text(
            text = label,
            color = textColor,
            fontFamily = SpaceGrotesk,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PillButton(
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
    val wDp = with(density) { widthPx.toDp() }
    val hDp = with(density) { heightPx.toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "pillPress_$label",
    )
    val corner = remember(heightPx) { CornerRadius(heightPx / 2f, heightPx / 2f) }
    val normalStroke = with(density) { 1.2.dp.toPx() }
    val pressedStroke = with(density) { 2.0.dp.toPx() }

    Box(
        modifier = Modifier
            .offset { IntOffset((center.x - widthPx / 2f).roundToInt(), (center.y - heightPx / 2f).roundToInt()) }
            .size(wDp, hDp)
            
            .graphicsLayer {
                val s = 1f - 0.10f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 2.5f * pressAnim
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.62f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor.copy(alpha = 0.34f * pressAnim), Color.Transparent),
                            center = Offset(widthPx * 0.5f, heightPx * 0.5f),
                            radius = glowR,
                        ),
                        radius = glowR,
                    )
                }
                val fillCol = lerp(bgColor, glowColor.copy(alpha = 0.55f), pressAnim)
                val strokeCol = lerp(borderColor.copy(alpha = 0.85f), glowColor, pressAnim)
                drawRoundRect(color = fillCol, cornerRadius = corner)
                drawRoundRect(
                    color = strokeCol,
                    cornerRadius = corner,
                    style = Stroke(width = normalStroke + (pressedStroke - normalStroke) * pressAnim),
                )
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
        } else Text(
            text = label,
            color = textColor,
            fontFamily = WatermelonMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ShoulderButton(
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
    val wDp = with(density) { widthPx.toDp() }
    val hDp = with(density) { heightPx.toDp() }
    val pressed by remember(keyBit) { derivedStateOf { (touchMaskProvider() and keyBit) != 0 } }
    val pressAnim by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = 900f, dampingRatio = 0.70f),
        label = "shoulderPress_$label",
    )
    val normalStrokePx = with(density) { 1.5.dp.toPx() }
    val pressedStrokePx = with(density) { 2.5.dp.toPx() }

    val bumperPath = remember(isLeft, widthPx, heightPx) {
        val outerTopR = heightPx * 0.72f
        val innerTopR = heightPx * 0.28f
        val bottomR = heightPx * 0.26f
        val tl = if (isLeft) outerTopR else innerTopR
        val tr = if (isLeft) innerTopR else outerTopR
        Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, widthPx, heightPx),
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
            .offset { IntOffset((center.x - widthPx / 2f).roundToInt(), (center.y - heightPx / 2f).roundToInt()) }
            .size(wDp, hDp)
            .graphicsLayer {
                val s = 1f - 0.08f * pressAnim
                scaleX = s
                scaleY = s
                translationY = 4f * pressAnim
            }
            .drawBehind {
                if (pressAnim > 0.01f) {
                    val glowR = widthPx * 0.60f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(borderGlow.copy(alpha = 0.36f * pressAnim), Color.Transparent),
                            center = Offset(widthPx * 0.5f, heightPx * 0.5f),
                            radius = glowR,
                        ),
                        radius = glowR,
                    )
                }
                val gradTop = lerp(topColor, bottomColor, pressAnim * 0.65f)
                val gradBottom = lerp(bottomColor, borderGlow.copy(alpha = 0.45f), pressAnim * 0.40f)
                drawPath(
                    path = bumperPath,
                    brush = Brush.verticalGradient(listOf(gradTop, gradBottom), startY = 0f, endY = heightPx),
                )
                // Top specular lip
                val lipLeft = if (isLeft) heightPx * 0.48f else heightPx * 0.22f
                val lipRight = widthPx - (if (isLeft) heightPx * 0.22f else heightPx * 0.48f)
                drawLine(
                    color = Color.White.copy(alpha = 0.26f * (1f - 0.4f * pressAnim)),
                    start = Offset(lipLeft, 2.5f),
                    end = Offset(lipRight, 2.5f),
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = bumperPath,
                    color = lerp(borderGlow.copy(alpha = 0.72f), borderGlow, pressAnim),
                    style = Stroke(
                        width = normalStrokePx + (pressedStrokePx - normalStrokePx) * pressAnim,
                        join = StrokeJoin.Round,
                    ),
                )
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
        } else Text(
            text = label,
            color = textColor,
            fontFamily = SpaceGrotesk,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
    }
}
