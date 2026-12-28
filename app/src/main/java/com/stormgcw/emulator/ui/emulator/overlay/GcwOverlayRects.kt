package com.stormgcw.emulator.ui.emulator.overlay

import androidx.compose.ui.geometry.Offset
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.CustomControlPos
import com.stormgcw.emulator.model.OverlayLayoutPreset
import com.stormgcw.emulator.model.SystemOverlayProfile
import ru.stormgames.gcw.NativeCore
import kotlin.math.hypot

data class ExtraButtonSpec(
    val id: String,
    val label: String,
    val keyBit: Int,
    val center: Offset,
    val width: Float,
    val height: Float,
    val isCircle: Boolean = true,
    val accentKind: Int = 0, // 0=shoulder/pill, 1=face(X/Y), 2=trigger(Z/ZL/ZR/C), 3=arcade(COIN/TEST), 4=sys(HOME/SHAKE/DVD)
)

data class ResolvedControlRects(
    val leftStickCenter: Offset?,
    val leftStickRadius: Float,
    val dpadCenter: Offset?,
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
    val effectiveLeftMode: Int,
    val isLeftHanded: Boolean,
    val floatingZoneLimitX: Float,
    val extraButtons: List<ExtraButtonSpec> = emptyList(),
)

private fun btnACenterOrMaxY(c: Offset, r: Float): Float = c.y + r

internal fun applySkin3DRegions(
    base: ResolvedControlRects,
    regions: Map<String, android.graphics.RectF>,
): ResolvedControlRects {
    if (regions.isEmpty()) return base
    fun circleCenter(key: String, fallbackC: Offset?, fallbackR: Float): Pair<Offset?, Float> {
        val r = regions[key] ?: return fallbackC to fallbackR
        return Offset(r.centerX(), r.centerY()) to (minOf(r.width(), r.height()) * 0.5f).coerceAtLeast(14f)
    }
    fun nonNullCircle(key: String, fallbackC: Offset, fallbackR: Float): Pair<Offset, Float> {
        val r = regions[key] ?: return fallbackC to fallbackR
        return Offset(r.centerX(), r.centerY()) to (minOf(r.width(), r.height()) * 0.5f).coerceAtLeast(14f)
    }
    fun pillRect(key: String, fallbackC: Offset, fallbackW: Float, fallbackH: Float): Triple<Offset, Float, Float> {
        val r = regions[key] ?: return Triple(fallbackC, fallbackW, fallbackH)
        return Triple(Offset(r.centerX(), r.centerY()), r.width().coerceAtLeast(24f), r.height().coerceAtLeast(14f))
    }
    val (lStickC, lStickR) = circleCenter("stick", base.leftStickCenter, base.leftStickRadius)
    val (dpadC, dpadR) = circleCenter("dpad", base.dpadCenter, base.dpadRadius)
    val (rStickC, rStickR) = nonNullCircle("c_stick", base.rightStickCenter, base.rightStickRadius)
    val (aC, aR) = nonNullCircle("a", base.btnACenter, base.btnARadius)
    val (bC, bR) = nonNullCircle("b", base.btnBCenter, base.btnBRadius)
    val (stC, stW, stH) = pillRect("start", base.startCenter, base.startW, base.startH)
    val (shLC, shLW, shLH) = pillRect("l", base.shoulderLCenter, base.shoulderLW, base.shoulderLH)
    val (shRC, shRW, shRH) = pillRect("r", base.shoulderRCenter, base.shoulderRW, base.shoulderRH)
    val updatedExtras = base.extraButtons.map { eb ->
        val r = regions[eb.id.lowercase()]
        if (r != null) {
            eb.copy(center = Offset(r.centerX(), r.centerY()), width = r.width().coerceAtLeast(18f), height = r.height().coerceAtLeast(14f))
        } else {
            eb
        }
    }
    return base.copy(
        leftStickCenter = lStickC, leftStickRadius = lStickR,
        dpadCenter = dpadC, dpadRadius = dpadR,
        rightStickCenter = rStickC, rightStickRadius = rStickR,
        btnACenter = aC, btnARadius = aR,
        btnBCenter = bC, btnBRadius = bR,
        startCenter = stC, startW = stW, startH = stH,
        shoulderLCenter = shLC, shoulderLW = shLW, shoulderLH = shLH,
        shoulderRCenter = shRC, shoulderRW = shRW, shoulderRH = shRH,
        extraButtons = updatedExtras,
    )
}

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
    val effLeftMode = profile.effectiveLeftControlMode(system)
    val isArcade = system.isArcadePlatform
    val isGcFamily = system == ConsoleSystem.GAMECUBE || system == ConsoleSystem.PANASONIC_Q
    val isLeftHanded = profile.useLeftHandedMode

    val safeW = (w - safeLeftPx - safeRightPx).coerceAtLeast(1f)
    val safeH = (h - safeTopPx - safeBottomPx).coerceAtLeast(1f)

    fun dpPx(v: Float): Float = v * densityPx.coerceIn(1.5f, 4.5f)
    // E295: Bezel-invariant outer-edge rail anchoring (D-Pad/L left edge, Face/R right edge regardless of bezel/3D-skin)
    val edgeAnchorMargin = dpPx(8f)
    val bezelInvariantRail = isLandscape && preset != OverlayLayoutPreset.CUSTOM
    fun ctrlScale(s: Float): Float = s.coerceIn(0.60f, 1.60f)
    val minDim = minOf(w, h)
    val isWiiFamily = system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED
    val rawPrimaryLeftR = (minDim * (if (isLandscape) 0.124f else 0.140f) * baseScale * ctrlScale(activeControls.dpadPos.scale)).coerceIn(dpPx(40f), dpPx(68f))
    val primaryLeftR = if (isLandscape && isWiiFamily) minOf(rawPrimaryLeftR, dpPx(33f)) else rawPrimaryLeftR
    val rStickR = (minDim * (if (isLandscape) 0.094f else 0.106f) * baseScale * ctrlScale(activeControls.rightStickPos.scale)).coerceIn(dpPx(32f), dpPx(52f))
    val secDpadR = if (isLandscape && isWiiFamily) dpPx(25f) else (minDim * (if (isLandscape) 0.088f else 0.098f) * baseScale).coerceIn(dpPx(30f), dpPx(48f))
    val baseAbR = (minDim * (if (isLandscape) 0.056f else 0.064f) * baseScale).coerceIn(dpPx(19f), dpPx(30f))
    val abClusterScale = ctrlScale(activeControls.abPos.scale)
    val rawBtnAR = if (isGcFamily) baseAbR * 1.16f else baseAbR
    val rawBtnBR = if (isGcFamily) baseAbR * 0.78f else baseAbR
    val btnAR = (rawBtnAR * if (profile.separateABButtons) ctrlScale(activeControls.btnAPos.scale) else abClusterScale).coerceIn(dpPx(14f), dpPx(38f))
    val btnBR = (rawBtnBR * if (profile.separateABButtons) ctrlScale(activeControls.btnBPos.scale) else abClusterScale).coerceIn(dpPx(13f), dpPx(32f))
    val basePillW = (minDim * (if (isLandscape) 0.118f else 0.126f) * baseScale).coerceIn(dpPx(38f), dpPx(54f))
    val selectW = (basePillW * ctrlScale(activeControls.selectPos.scale)).coerceIn(dpPx(32f), dpPx(70f))
    val selectH = selectW * 0.36f
    val startW = (basePillW * ctrlScale(activeControls.startPos.scale)).coerceIn(dpPx(32f), dpPx(70f))
    val startH = startW * 0.36f
    val baseShW = (minDim * (if (isLandscape) 0.136f else 0.158f) * baseScale).coerceIn(dpPx(44f), dpPx(66f))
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
            val lX = if (isLandscape) 0.062f else 0.200f
            val rX = if (isLandscape) 0.935f else 0.825f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.390f else 0.688f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.475f else 0.735f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.340f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.945f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) rX else if (isGcFamily) 0.500f else 0.660f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.945f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.046f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.946f else if (isLandscape) rX else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
        }
        OverlayLayoutPreset.WIDE_GRIP -> {
            val lX = if (isLandscape) 0.058f else 0.185f
            val rX = if (isLandscape) 0.938f else 0.830f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.388f else 0.685f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.472f else 0.732f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.320f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.946f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) rX else if (isGcFamily) 0.500f else 0.680f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.946f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.044f else if (isLandscape) lX else 0.118f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.948f else if (isLandscape) rX else 0.882f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
        }
        OverlayLayoutPreset.COMPACT_MINIMAL -> {
            val lX = if (isLandscape) 0.066f else 0.195f
            val rX = if (isLandscape) 0.932f else 0.825f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.392f else 0.690f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.478f else 0.738f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.345f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.946f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) rX else if (isGcFamily) 0.500f else 0.655f), safeTopPx + safeH * (if (isLandscape) 0.918f else 0.946f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.048f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.178f else 0.550f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.944f else if (isLandscape) rX else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.178f else 0.550f))
        }
        OverlayLayoutPreset.FLOATING_GLASS -> {
            val lX = if (isLandscape) 0.062f else 0.195f
            val rX = if (isLandscape) 0.935f else 0.825f
            dpadC = Offset(safeLeftPx + safeW * lX, safeTopPx + safeH * (if (isLandscape) 0.390f else 0.686f))
            abBase = Offset(safeLeftPx + safeW * rX, safeTopPx + safeH * (if (isLandscape) 0.475f else 0.734f))
            selectC = Offset(safeLeftPx + safeW * (if (isLandscape) lX else 0.335f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.945f))
            startC = Offset(safeLeftPx + safeW * (if (isLandscape) rX else if (isGcFamily) 0.500f else 0.665f), safeTopPx + safeH * (if (isLandscape) 0.915f else 0.945f))
            lC = Offset(safeLeftPx + safeW * (if (hasPairedLeftShoulder) 0.046f else if (isLandscape) lX else 0.125f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
            rC = Offset(safeLeftPx + safeW * (if (hasPairedRightShoulder) 0.946f else if (isLandscape) rX else 0.875f), safeTopPx + safeH * (if (isLandscape) 0.175f else 0.548f))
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
    } else if (isGcFamily) {
        val gcSpacing = (profile.abSpacingPercent.coerceIn(100, 180) / 132f).coerceAtLeast(1.0f)
        val dx = (btnAR + btnBR + dpPx(4f)) * gcSpacing
        val dy = (btnAR * 0.92f) * gcSpacing
        val minCenterX = safeLeftPx + btnBR + dx + 8f
        val maxCenterX = (w - safeRightPx - btnAR - dpPx(32f)).coerceAtLeast(minCenterX)
        val cx = abBase.x.coerceIn(minCenterX, maxCenterX)
        btnA = Offset(cx, abBase.y.coerceIn(safeTopPx + btnAR + 8f, (h - safeBottomPx - btnAR - 8f).coerceAtLeast(safeTopPx + btnAR + 8f)))
        btnB = Offset((cx - dx).coerceAtLeast(safeLeftPx + btnBR + 8f), (btnA.y + dy).coerceAtMost(h - safeBottomPx - btnBR - 8f))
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

    val (menuC, menuR) = clampQuick(activeControls.menuBtnPos)
    val (rewC, rewR) = clampQuick(activeControls.rewindBtnPos)
    val (ffC, ffR) = clampQuick(activeControls.fastForwardBtnPos)
    val (qsC, qsR) = clampQuick(activeControls.quickSaveBtnPos)
    val (qlC, qlR) = clampQuick(activeControls.quickLoadBtnPos)
    val (shC, shR) = clampQuick(activeControls.screenshotBtnPos)

    val baseTurboR = (baseAbR * 0.70f).coerceIn(dpPx(12f), dpPx(18f))
    val turboAR = (baseTurboR * ctrlScale(activeControls.turboAPos.scale)).coerceIn(dpPx(11f), dpPx(26f))
    val turboBR = (baseTurboR * ctrlScale(activeControls.turboBPos.scale)).coerceIn(dpPx(11f), dpPx(26f))
    // Reserve exact 2x2 landscape wing hotkey height (6 top + 46 max btn + 6 gap + 46 max btn) + 12dp clearance
    val landscapeHotkeyReservePx = if (isLandscape && profile.showQuickStrip) dpPx(116f) else 0f
    val portraitHotkeyFloorPx = if (!isLandscape && profile.showQuickStrip) safeH * 0.528f else 0f
    val minShLY = safeTopPx + maxOf(landscapeHotkeyReservePx, portraitHotkeyFloorPx) + shLH * 0.5f + 6f
    val minShRY = safeTopPx + maxOf(landscapeHotkeyReservePx, portraitHotkeyFloorPx) + shRH * 0.5f + 6f
    val sidePad = if (bezelInvariantRail) edgeAnchorMargin else 6f
    val shLCenter = Offset(
        lC.x.coerceIn(safeLeftPx + shLW * 0.5f + sidePad, (w - safeRightPx - shLW * 0.5f - sidePad).coerceAtLeast(safeLeftPx + shLW * 0.5f + sidePad)),
        lC.y.coerceIn(minShLY, (h - safeBottomPx - shLH * 0.5f - 6f).coerceAtLeast(minShLY)),
    )
    val shRCenter = Offset(
        rC.x.coerceIn(safeLeftPx + shRW * 0.5f + sidePad, (w - safeRightPx - shRW * 0.5f - sidePad).coerceAtLeast(safeLeftPx + shRW * 0.5f + sidePad)),
        rC.y.coerceIn(minShRY, (h - safeBottomPx - shRH * 0.5f - 6f).coerceAtLeast(minShRY)),
    )
    val hasRightAction = profile.showPlatformActions || profile.showShoulders

    val wiiLeftMicroReservePx = when {
        isLandscape && isWiiFamily -> dpPx(23f)
        isLandscape && system == ConsoleSystem.TRIFORCE -> dpPx(23f)
        else -> 0f
    }
    val minPrimaryLeftY = if (isLandscape && profile.showShoulders) {
        shLCenter.y + shLH * 0.5f + wiiLeftMicroReservePx + primaryLeftR + dpPx(4f)
    } else {
        safeTopPx + primaryLeftR + 6f
    }
    val primaryLeftClamped = Offset(
        dpadC.x.coerceIn(safeLeftPx + primaryLeftR + 6f, (w - safeRightPx - primaryLeftR - 6f).coerceAtLeast(safeLeftPx + primaryLeftR + 6f)),
        dpadC.y.coerceIn(minPrimaryLeftY, (h - safeBottomPx - primaryLeftR - 6f).coerceAtLeast(minPrimaryLeftY)),
    )
    val selectCenterClamped = Offset(
        selectC.x.coerceIn(safeLeftPx + selectW * 0.5f + 6f, (w - safeRightPx - selectW * 0.5f - 6f).coerceAtLeast(safeLeftPx + selectW * 0.5f + 6f)),
        selectC.y.coerceIn(safeTopPx + selectH * 0.5f + 6f, (h - safeBottomPx - selectH * 0.5f - 6f).coerceAtLeast(safeTopPx + selectH * 0.5f + 6f)),
    )
    val startCenterClamped = Offset(
        startC.x.coerceIn(safeLeftPx + startW * 0.5f + 6f, (w - safeRightPx - startW * 0.5f - 6f).coerceAtLeast(safeLeftPx + startW * 0.5f + 6f)),
        startC.y.coerceIn(safeTopPx + startH * 0.5f + 6f, (h - safeBottomPx - startH * 0.5f - 6f).coerceAtLeast(safeTopPx + startH * 0.5f + 6f)),
    )

    val secCenterClamped: Offset? = if (!isArcade && effLeftMode != 0 && profile.showDpad) {
        val minSecGap = if (isLandscape && isWiiFamily) dpPx(4f) else dpPx(18f)
        val secBotReserve = if (isLandscape && system == ConsoleSystem.WII) dpPx(23f) else dpPx(10f)
        val minSecY = primaryLeftClamped.y + primaryLeftR + secDpadR + minSecGap
        val maxSecY = (selectCenterClamped.y - selectH * 0.5f - secDpadR - secBotReserve).coerceAtLeast(minSecY)
        val rawSecY = safeTopPx + safeH * (if (isLandscape) 0.720f else 0.840f)
        Offset(
            primaryLeftClamped.x.coerceIn(safeLeftPx + secDpadR + 6f, (w - safeRightPx - secDpadR - 6f).coerceAtLeast(safeLeftPx + secDpadR + 6f)),
            rawSecY.coerceIn(minSecY, maxSecY),
        )
    } else null

    val resolvedLeftStickCenter: Offset?
    val resolvedLeftStickRadius: Float
    val resolvedDpadCenter: Offset?
    val resolvedDpadRadius: Float
    if (!profile.showDpad) {
        resolvedLeftStickCenter = null; resolvedLeftStickRadius = primaryLeftR
        resolvedDpadCenter = null; resolvedDpadRadius = 0f
    } else if (isArcade) {
        resolvedLeftStickCenter = if (effLeftMode == 1) primaryLeftClamped else null
        resolvedLeftStickRadius = primaryLeftR
        resolvedDpadCenter = null; resolvedDpadRadius = 0f
    } else {
        when (effLeftMode) {
            0 -> {
                resolvedLeftStickCenter = null; resolvedLeftStickRadius = primaryLeftR
                resolvedDpadCenter = primaryLeftClamped; resolvedDpadRadius = primaryLeftR
            }
            2 -> {
                resolvedLeftStickCenter = null; resolvedLeftStickRadius = primaryLeftR
                resolvedDpadCenter = secCenterClamped; resolvedDpadRadius = secDpadR
            }
            else -> {
                if (profile.swapDpadAndStick && secCenterClamped != null) {
                    resolvedLeftStickCenter = secCenterClamped; resolvedLeftStickRadius = secDpadR
                    resolvedDpadCenter = primaryLeftClamped; resolvedDpadRadius = primaryLeftR
                } else {
                    resolvedLeftStickCenter = primaryLeftClamped; resolvedLeftStickRadius = primaryLeftR
                    resolvedDpadCenter = secCenterClamped; resolvedDpadRadius = secDpadR
                }
            }
        }
    }

    val extras = mutableListOf<ExtraButtonSpec>()
    var resolvedBtnA = btnA
    var resolvedBtnB = btnB
    if (profile.showABButtons) {
        val faceExtraR = (baseAbR * 0.80f).coerceIn(dpPx(17f), dpPx(25f))
        val yHalfH = if (isGcFamily) faceExtraR * 0.74f else faceExtraR
        val xHalfW = if (isGcFamily) faceExtraR * 0.74f else faceExtraR
        val gapPx = dpPx(7f)
        val wiiRow2Reserve = if (!isLandscape && (system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED)) dpPx(34f) else 0f
        val minExtraY = (if (hasRightAction) shRCenter.y + shRH * 0.5f + wiiRow2Reserve + yHalfH + dpPx(12f) else safeTopPx + yHalfH + 8f)
        val maxExtraX = (w - safeRightPx - xHalfW - dpPx(6f)).coerceAtLeast(safeLeftPx + xHalfW + 8f)
        val neededRightSpan = btnAR + xHalfW + gapPx
        val maxAllowedAX = (maxExtraX - neededRightSpan).coerceAtLeast(safeLeftPx + btnAR + 8f)
        if (resolvedBtnA.x > maxAllowedAX) {
            val shift = resolvedBtnA.x - maxAllowedAX
            resolvedBtnA = resolvedBtnA.copy(x = maxAllowedAX)
            resolvedBtnB = resolvedBtnB.copy(x = (resolvedBtnB.x - shift).coerceAtLeast(safeLeftPx + btnBR + 8f))
        }
        val minDistAB = btnAR + btnBR + gapPx
        val dxAB = resolvedBtnB.x - resolvedBtnA.x
        val dyAB = resolvedBtnB.y - resolvedBtnA.y
        if (hypot(dxAB, dyAB) < minDistAB) {
            resolvedBtnB = Offset(
                (resolvedBtnA.x - minDistAB * 0.86f).coerceAtLeast(safeLeftPx + btnBR + 8f),
                (resolvedBtnA.y + minDistAB * 0.48f).coerceAtMost(h - safeBottomPx - btnBR - 8f),
            )
        }
        val yCenterY = (resolvedBtnA.y - btnAR - yHalfH - gapPx).coerceIn(minExtraY, (h - safeBottomPx - yHalfH - 8f).coerceAtLeast(minExtraY))
        val minAYAfterY = yCenterY + yHalfH + gapPx + btnAR
        if (resolvedBtnA.y < minAYAfterY) {
            val shiftY = minAYAfterY - resolvedBtnA.y
            resolvedBtnA = resolvedBtnA.copy(y = (resolvedBtnA.y + shiftY).coerceAtMost(h - safeBottomPx - btnAR - 8f))
            resolvedBtnB = resolvedBtnB.copy(y = (resolvedBtnB.y + shiftY).coerceAtMost(h - safeBottomPx - btnBR - 8f))
        }
        val yPos = Offset(
            (resolvedBtnA.x - btnAR * 0.24f).coerceIn(safeLeftPx + faceExtraR + 8f, maxExtraX),
            yCenterY,
        )
        val xHalfH = if (isGcFamily) faceExtraR * 1.14f else faceExtraR
        val minXCenterX = resolvedBtnA.x + btnAR + xHalfW + gapPx
        val xPos = Offset(
            minXCenterX.coerceIn(safeLeftPx + xHalfW + 8f, maxExtraX),
            (resolvedBtnA.y - btnAR * 0.28f).coerceIn(
                (if (hasRightAction) shRCenter.y + shRH * 0.5f + wiiRow2Reserve + xHalfH + dpPx(12f) else safeTopPx + xHalfH + 8f),
                (h - safeBottomPx - xHalfH - 8f).coerceAtLeast(safeTopPx + xHalfH + 8f),
            ),
        )
        if (isGcFamily) {
            extras += ExtraButtonSpec("Y", "Y", NativeCore.KEY_Y, yPos, faceExtraR * 2.28f, faceExtraR * 1.48f, isCircle = false, accentKind = 1)
            extras += ExtraButtonSpec("X", "X", NativeCore.KEY_X, xPos, faceExtraR * 1.48f, faceExtraR * 2.28f, isCircle = false, accentKind = 1)
        } else {
            extras += ExtraButtonSpec("Y", "Y", NativeCore.KEY_Y, yPos, faceExtraR * 2f, faceExtraR * 2f, isCircle = true, accentKind = 1)
            extras += ExtraButtonSpec("X", "X", NativeCore.KEY_X, xPos, faceExtraR * 2f, faceExtraR * 2f, isCircle = true, accentKind = 1)
        }
    }

    val minTurboY = if (hasRightAction) shRCenter.y + shRH * 0.5f + turboAR + 10f else safeTopPx + turboAR + 8f
    val yExtra = extras.firstOrNull { it.id == "Y" }
    val rawTurboA = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboAPos.xFraction, safeTopPx + safeH * activeControls.turboAPos.yFraction)
    } else if (yExtra != null) {
        Offset(
            (yExtra.center.x - yExtra.width * 0.5f - turboAR - dpPx(8f)).coerceAtLeast(safeLeftPx + turboAR + 8f),
            yExtra.center.y,
        )
    } else {
        Offset(resolvedBtnA.x, resolvedBtnA.y - btnAR - turboAR - 14f)
    }
    val rawTurboB = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.turboBPos.xFraction, safeTopPx + safeH * activeControls.turboBPos.yFraction)
    } else if (!isLandscape && yExtra != null) {
        Offset(
            (rawTurboA.x - turboAR - turboBR - dpPx(6f)).coerceAtLeast(safeLeftPx + turboBR + 8f),
            rawTurboA.y,
        )
    } else {
        val maxTbX = if (isGcFamily) resolvedBtnA.x - btnAR - turboBR - dpPx(6f) else resolvedBtnB.x
        var candX = minOf(resolvedBtnB.x, maxTbX)
        var candY = resolvedBtnB.y - btnBR - turboBR - dpPx(8f)
        if (kotlin.math.abs(candX - rawTurboA.x) < turboAR + turboBR + dpPx(4f) &&
            kotlin.math.abs(candY - rawTurboA.y) < turboAR + turboBR + dpPx(4f)
        ) {
            candY = (rawTurboA.y + turboAR + turboBR + dpPx(6f)).coerceAtMost(resolvedBtnB.y - btnBR - turboBR - dpPx(4f))
            if (kotlin.math.abs(candY - rawTurboA.y) < turboAR + turboBR + dpPx(4f)) {
                candX = (rawTurboA.x - turboAR - turboBR - dpPx(6f)).coerceAtLeast(safeLeftPx + turboBR + 8f)
            }
        }
        Offset(candX, candY)
    }
    val turboA = Offset(
        rawTurboA.x.coerceIn(safeLeftPx + turboAR + 8f, (w - safeRightPx - turboAR - 8f).coerceAtLeast(safeLeftPx + turboAR + 8f)),
        rawTurboA.y.coerceIn(minTurboY, (h - safeBottomPx - turboAR - 8f).coerceAtLeast(minTurboY)),
    )
    val turboB = Offset(
        rawTurboB.x.coerceIn(safeLeftPx + turboBR + 8f, (w - safeRightPx - turboBR - 8f).coerceAtLeast(safeLeftPx + turboBR + 8f)),
        rawTurboB.y.coerceIn(minTurboY, (h - safeBottomPx - turboBR - 8f).coerceAtLeast(minTurboY)),
    )

    if (hasRightAction) {
        when (system) {
            ConsoleSystem.GAMECUBE, ConsoleSystem.PANASONIC_Q -> {
                val zW = shRW * 0.84f
                val zH = shRH * 0.78f
                val zPos = if (isLandscape) {
                    val zLeft = (shRCenter.x - shRW * 0.5f - zW * 0.5f - dpPx(6f)).coerceAtLeast(safeLeftPx + zW * 0.5f + 8f)
                    Offset(zLeft, shRCenter.y)
                } else {
                    // Place Z inline to the left of R so it stays cleanly below the portrait hotkey bar.
                    val zLeft = (shRCenter.x - shRW * 0.5f - zW * 0.5f - dpPx(8f)).coerceAtLeast(safeLeftPx + zW * 0.5f + 8f)
                    Offset(zLeft, shRCenter.y)
                }
                extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, zPos, zW, zH, isCircle = false, accentKind = 2)
            }
            ConsoleSystem.TRIFORCE -> {
                if (isLandscape) {
                    val coinX = (safeLeftPx + safeW * 0.122f).coerceIn(shLCenter.x + shLW + 10f, (w - safeRightPx - shLW * 0.5f - 6f).coerceAtLeast(shLCenter.x + shLW + 10f))
                    val zX = (safeLeftPx + safeW * 0.848f).coerceAtMost(shRCenter.x - shRW - 10f)
                    val microW = (baseShW * 0.90f).coerceIn(dpPx(30f), dpPx(44f))
                    val microH = dpPx(15f)
                    val testY = shLCenter.y + shLH * 0.5f + microH * 0.5f + dpPx(4f)
                    extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(coinX, shLCenter.y), shLW, shLH, isCircle = false, accentKind = 3)
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(zX, shRCenter.y), shRW, shRH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(primaryLeftClamped.x, testY), microW, microH, isCircle = false, accentKind = 3)
                } else {
                    val pW = (minDim * 0.115f * baseScale).coerceIn(dpPx(32f), dpPx(44f))
                    val pH = dpPx(16f)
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

                    val leftGutterRight = ((w - h * 4f / 3f) * 0.5f - dpPx(4f)).coerceAtLeast(safeLeftPx + dpPx(96f))
                    val availGutterW = (leftGutterRight - safeLeftPx - dpPx(6f)).coerceAtLeast(dpPx(84f))
                    val mGap = dpPx(3f)
                    val mW = minOf(dpPx(34f), (availGutterW - mGap * 2f) / 3f)
                    val mH = dpPx(13f)
                    val mSpacing = mW + mGap
                    val minStripX = safeLeftPx + mSpacing + mW * 0.5f + dpPx(2f)
                    val maxStripX = (leftGutterRight - mSpacing - mW * 0.5f).coerceAtLeast(minStripX)
                    val stripX = primaryLeftClamped.x.coerceIn(minStripX, maxStripX)
                    val topMicroY = shLCenter.y + shLH * 0.5f + mH * 0.5f + dpPx(4f)
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(stripX - mSpacing, topMicroY), mW, mH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("C", "C", NativeCore.KEY_C, Offset(stripX, topMicroY), mW, mH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(stripX + mSpacing, topMicroY), mW, mH, isCircle = false, accentKind = 4)

                    val secBot = (secCenterClamped?.let { it.y + secDpadR } ?: (primaryLeftClamped.y + primaryLeftR))
                    val selTop = selectCenterClamped.y - selectH * 0.5f
                    val availBotH = (selTop - secBot).coerceAtLeast(dpPx(20f))
                    if (system == ConsoleSystem.WII_BASED) {
                        val gapV = dpPx(2f)
                        val rowH = ((availBotH - gapV * 3f) * 0.5f).coerceIn(dpPx(7f), mH)
                        val row2Y = secBot + gapV + rowH * 0.5f
                        val row3Y = row2Y + rowH + gapV
                        extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(stripX - mSpacing, row2Y), mW, rowH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(stripX, row2Y), mW, rowH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(stripX + mSpacing, row2Y), mW, rowH, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(stripX - mSpacing, row3Y), mW, rowH, isCircle = false, accentKind = 3)
                        extras += ExtraButtonSpec("IR_CENTER", "IR", 0, Offset(stripX, row3Y), mW, rowH, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(stripX + mSpacing, row3Y), mW, rowH, isCircle = false, accentKind = 3)
                    } else {
                        val rowH = (availBotH - dpPx(6f)).coerceIn(dpPx(10f), mH)
                        val row2Y = secBot + availBotH * 0.5f
                        val w4 = minOf(dpPx(30f), (availGutterW - mGap * 3f) / 4f)
                        val sp4 = w4 + mGap
                        val minX4 = safeLeftPx + sp4 * 1.5f + w4 * 0.5f + dpPx(2f)
                        val maxX4 = (leftGutterRight - sp4 * 1.5f - w4 * 0.5f).coerceAtLeast(minX4)
                        val cx4 = primaryLeftClamped.x.coerceIn(minX4, maxX4)
                        extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(cx4 - sp4 * 1.5f, row2Y), w4, rowH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(cx4 - sp4 * 0.5f, row2Y), w4, rowH, isCircle = false, accentKind = 0)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(cx4 + sp4 * 0.5f, row2Y), w4, rowH, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("IR_CENTER", "IR", 0, Offset(cx4 + sp4 * 1.5f, row2Y), w4, rowH, isCircle = false, accentKind = 4)
                    }
                } else {
                    val pW = (minDim * 0.135f * baseScale).coerceIn(dpPx(42f), dpPx(56f))
                    val pH = dpPx(22f)
                    val pY = shLCenter.y
                    extras += ExtraButtonSpec("Z", "Z", NativeCore.KEY_Z, Offset(safeLeftPx + safeW * 0.31f, pY), pW, pH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("C", "C", NativeCore.KEY_C, Offset(safeLeftPx + safeW * 0.45f, pY), pW, pH, isCircle = false, accentKind = 2)
                    extras += ExtraButtonSpec("1", "1", NativeCore.KEY_ONE, Offset(safeLeftPx + safeW * 0.59f, pY), pW * 0.86f, pH, isCircle = false, accentKind = 0)
                    extras += ExtraButtonSpec("2", "2", NativeCore.KEY_TWO, Offset(safeLeftPx + safeW * 0.72f, pY), pW * 0.86f, pH, isCircle = false, accentKind = 0)

                    val row2H = dpPx(20f)
                    val row2Y = (shLCenter.y + shLH * 0.5f + row2H * 0.5f + dpPx(10f))
                        .coerceAtMost((primaryLeftClamped.y - primaryLeftR - row2H * 0.5f - dpPx(8f)).coerceAtLeast(shLCenter.y + shLH * 0.5f + row2H * 0.5f + dpPx(8f)))
                    val bW = dpPx(46f)
                    if (system == ConsoleSystem.WII_BASED) {
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(safeLeftPx + safeW * 0.13f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(safeLeftPx + safeW * 0.315f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("IR_CENTER", "IR", 0, Offset(safeLeftPx + safeW * 0.50f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("COIN", "COIN", NativeCore.KEY_COIN, Offset(safeLeftPx + safeW * 0.685f, row2Y), bW, row2H, isCircle = false, accentKind = 3)
                        extras += ExtraButtonSpec("TEST", "TEST", NativeCore.KEY_TEST, Offset(safeLeftPx + safeW * 0.87f, row2Y), bW, row2H, isCircle = false, accentKind = 3)
                    } else {
                        extras += ExtraButtonSpec("ZL", "ZL", NativeCore.KEY_L2, Offset(safeLeftPx + safeW * 0.13f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 2)
                        extras += ExtraButtonSpec("HOME", "HOME", NativeCore.KEY_HOME, Offset(safeLeftPx + safeW * 0.315f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("SHAKE", "SHAKE", NativeCore.KEY_SHAKE, Offset(safeLeftPx + safeW * 0.50f, row2Y), bW, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("IR_CENTER", "IR", 0, Offset(safeLeftPx + safeW * 0.685f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 4)
                        extras += ExtraButtonSpec("ZR", "ZR", NativeCore.KEY_R2, Offset(safeLeftPx + safeW * 0.87f, row2Y), bW * 0.86f, row2H, isCircle = false, accentKind = 2)
                    }
                }
            }
        }
    }

    val minRsX = safeLeftPx + rStickR + 6f
    val maxRsX = (w - safeRightPx - rStickR - 6f).coerceAtLeast(minRsX)
    val minRsY = safeTopPx + rStickR + 6f
    val maxRsY = (h - safeBottomPx - rStickR - 6f).coerceAtLeast(minRsY)
    val rawRsPos = if (preset == OverlayLayoutPreset.CUSTOM) {
        Offset(safeLeftPx + safeW * activeControls.rightStickPos.xFraction, safeTopPx + safeH * activeControls.rightStickPos.yFraction)
    } else {
        Offset(safeLeftPx + safeW * (if (isLandscape) 0.935f else 0.700f), safeTopPx + safeH * (if (isLandscape) 0.735f else 0.845f))
    }
    var rsCenter = Offset(rawRsPos.x.coerceIn(minRsX, maxRsX), rawRsPos.y.coerceIn(minRsY, maxRsY))
    if (preset != OverlayLayoutPreset.CUSTOM) {
        val rsMaxBottomY = if (profile.showStartSelect) (startCenterClamped.y - startH * 0.5f - rStickR - 10f).coerceAtLeast(minRsY) else maxRsY
        val clusterBottomY = buildList {
            if (profile.showABButtons) {
                add(btnACenterOrMaxY(resolvedBtnA, btnAR))
                add(btnACenterOrMaxY(resolvedBtnB, btnBR))
                extras.filter { it.id == "X" || it.id == "Y" }.forEach { add(it.center.y + it.height * 0.5f) }
            }
        }.maxOrNull() ?: minRsY
        val safeRsTop = (clusterBottomY + rStickR + 12f).coerceIn(minRsY, rsMaxBottomY)
        rsCenter = Offset(rsCenter.x, rsCenter.y.coerceIn(safeRsTop, rsMaxBottomY))
        if (!isLandscape && secCenterClamped != null) {
            val minRightOfDpadX = (secCenterClamped.x + secDpadR + rStickR + 16f).coerceAtMost(maxRsX)
            if (rsCenter.x < minRightOfDpadX && kotlin.math.abs(rsCenter.y - secCenterClamped.y) < secDpadR + rStickR + 8f) {
                rsCenter = rsCenter.copy(x = minRightOfDpadX)
            }
        }
    }

    val midX = safeLeftPx + safeW * 0.5f
    fun mirror(pt: Offset): Offset = if (isLeftHanded) Offset(2f * midX - pt.x, pt.y) else pt
    fun mirrorNullable(pt: Offset?): Offset? = pt?.let { mirror(it) }

    val mirroredExtras = if (isLeftHanded) extras.map { it.copy(center = mirror(it.center)) } else extras

    return ResolvedControlRects(
        leftStickCenter = mirrorNullable(resolvedLeftStickCenter),
        leftStickRadius = resolvedLeftStickRadius,
        dpadCenter = mirrorNullable(resolvedDpadCenter),
        dpadRadius = resolvedDpadRadius,
        rightStickCenter = mirror(rsCenter),
        rightStickRadius = rStickR,
        btnACenter = mirror(resolvedBtnA),
        btnARadius = btnAR,
        btnBCenter = mirror(resolvedBtnB),
        btnBRadius = btnBR,
        turboACenter = mirror(turboA),
        turboARadius = turboAR,
        turboBCenter = mirror(turboB),
        turboBRadius = turboBR,
        selectCenter = mirror(selectCenterClamped),
        selectW = selectW,
        selectH = selectH,
        startCenter = mirror(startCenterClamped),
        startW = startW,
        startH = startH,
        shoulderLCenter = mirror(if (isLeftHanded) shRCenter else shLCenter),
        shoulderLW = if (isLeftHanded) shRW else shLW,
        shoulderLH = if (isLeftHanded) shRH else shLH,
        shoulderRCenter = mirror(if (isLeftHanded) shLCenter else shRCenter),
        shoulderRW = if (isLeftHanded) shLW else shRW,
        shoulderRH = if (isLeftHanded) shLH else shRH,
        menuCenter = mirror(menuC),
        menuRadius = menuR,
        rewindCenter = mirror(rewC),
        rewindRadius = rewR,
        fastForwardCenter = mirror(ffC),
        fastForwardRadius = ffR,
        quickSaveCenter = mirror(qsC),
        quickSaveRadius = qsR,
        quickLoadCenter = mirror(qlC),
        quickLoadRadius = qlR,
        screenshotCenter = mirror(shC),
        screenshotRadius = shR,
        effectiveLeftMode = effLeftMode,
        isLeftHanded = isLeftHanded,
        floatingZoneLimitX = midX,
        extraButtons = mirroredExtras,
    )
}
