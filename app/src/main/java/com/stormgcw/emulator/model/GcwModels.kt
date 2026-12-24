package com.stormgcw.emulator.model

import kotlinx.serialization.Serializable
import ru.stormgames.gcw.NativeCore

enum class ConsoleSystem(
    val label: String,
    val fullName: String,
    val linkedGroup: String,
) {
    GAMECUBE("Nintendo GameCube", "Nintendo GameCube", "gc_family"),
    PANASONIC_Q("Panasonic Q", "Panasonic Q", "gc_family"),
    WII("Nintendo Wii", "Nintendo Wii", "wii"),
    TRIFORCE("Sega Triforce", "Sega Triforce", "triforce"),
    WII_BASED("Nintendo Wii Based", "Nintendo Wii Based", "wii_based");

    fun matchesLinkedGroup(other: ConsoleSystem): Boolean =
        this == other || linkedGroup == other.linkedGroup

    val isArcadePlatform: Boolean
        get() = this == TRIFORCE || this == WII_BASED

    companion object {
        fun fromPlatform(platform: Int): ConsoleSystem = when (platform) {
            NativeCore.PLATFORM_PANASONIC_Q -> PANASONIC_Q
            NativeCore.PLATFORM_WII -> WII
            NativeCore.PLATFORM_TRIFORCE -> TRIFORCE
            NativeCore.PLATFORM_WII_BASED -> WII_BASED
            else -> GAMECUBE
        }
    }
}

enum class RomFilter {
    ALL,
    FAVORITES,
    RECENTLY_PLAYED,
    UNPLAYED,
    HAS_SAVES,
    GAMECUBE,
    PANASONIC_Q,
    WII,
    TRIFORCE,
    WII_BASED,
    RUS_TRANSLATIONS,
    RETRO_ACHIEVEMENTS;

    val targetSystem: ConsoleSystem?
        get() = when (this) {
            GAMECUBE -> ConsoleSystem.GAMECUBE
            PANASONIC_Q -> ConsoleSystem.PANASONIC_Q
            WII -> ConsoleSystem.WII
            TRIFORCE -> ConsoleSystem.TRIFORCE
            WII_BASED -> ConsoleSystem.WII_BASED
            else -> null
        }

    val linkedGroup: String?
        get() = targetSystem?.linkedGroup

    fun matchesPlatform(platform: Int): Boolean {
        val group = linkedGroup ?: return true
        return ConsoleSystem.fromPlatform(platform).linkedGroup == group
    }
}

enum class RomSortMode {
    TITLE,
    RECENT,
    PLATFORM,
    PLAY_TIME,
}

enum class RomViewMode {
    GRID,
    LIST,
}

enum class OverlayLayoutPreset(val key: String) {
    CLASSIC_HANDHELD("classic_handheld"),
    WIDE_GRIP("wide_grip"),
    COMPACT_MINIMAL("compact_minimal"),
    FLOATING_GLASS("floating_glass"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): OverlayLayoutPreset =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CLASSIC_HANDHELD
    }
}

enum class RightStickMapping(val key: String) {
    C_STICK("c_stick"),
    DPAD("dpad"),
    AB_LR("ab_lr"),
    TURBO_AB("turbo_ab"),
    HOTKEYS("hotkeys");

    companion object {
        fun fromKey(key: String?): RightStickMapping =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: C_STICK
    }
}

@Serializable
data class CustomControlPos(
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
)

@Serializable
data class OrientationControlsLayout(
    val dpadPos: CustomControlPos,
    val abPos: CustomControlPos,
    val btnAPos: CustomControlPos,
    val btnBPos: CustomControlPos,
    val selectPos: CustomControlPos,
    val startPos: CustomControlPos,
    val lPos: CustomControlPos,
    val rPos: CustomControlPos,
    val menuBtnPos: CustomControlPos,
    val rewindBtnPos: CustomControlPos,
    val fastForwardBtnPos: CustomControlPos,
    val quickSaveBtnPos: CustomControlPos,
    val quickLoadBtnPos: CustomControlPos,
    val screenshotBtnPos: CustomControlPos = CustomControlPos(0.910f, 0.042f, 1.0f),
    val turboAPos: CustomControlPos = CustomControlPos(0.895f, 0.560f, 1.0f),
    val turboBPos: CustomControlPos = CustomControlPos(0.765f, 0.595f, 1.0f),
    val rightStickPos: CustomControlPos = CustomControlPos(0.700f, 0.840f, 0.90f),
) {
    companion object {
        fun defaultPortrait(system: ConsoleSystem = ConsoleSystem.GAMECUBE): OrientationControlsLayout {
            val qy = 0.042f
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.200f, 0.655f, 0.90f),
                abPos = CustomControlPos(0.830f, 0.700f, 1.0f),
                btnAPos = CustomControlPos(0.895f, 0.680f, 1.0f),
                btnBPos = CustomControlPos(0.765f, 0.720f, 1.0f),
                selectPos = CustomControlPos(0.340f, 0.942f, 1.0f),
                startPos = CustomControlPos(0.660f, 0.942f, 1.0f),
                lPos = CustomControlPos(0.125f, 0.502f, 0.90f),
                rPos = CustomControlPos(0.875f, 0.502f, 0.90f),
                rewindBtnPos = CustomControlPos(0.090f, qy, 1.0f),
                fastForwardBtnPos = CustomControlPos(0.254f, qy, 1.0f),
                menuBtnPos = CustomControlPos(0.418f, qy, 1.0f),
                quickSaveBtnPos = CustomControlPos(0.582f, qy, 1.0f),
                quickLoadBtnPos = CustomControlPos(0.746f, qy, 1.0f),
                screenshotBtnPos = CustomControlPos(0.910f, qy, 1.0f),
                turboAPos = CustomControlPos(0.895f, 0.560f, 1.0f),
                turboBPos = CustomControlPos(0.765f, 0.595f, 1.0f),
                rightStickPos = CustomControlPos(0.700f, 0.840f, 0.90f),
            )
        }

        fun defaultLandscape(system: ConsoleSystem = ConsoleSystem.GAMECUBE): OrientationControlsLayout {
            return OrientationControlsLayout(
                dpadPos = CustomControlPos(0.062f, 0.390f, 0.86f),
                abPos = CustomControlPos(0.935f, 0.480f, 0.90f),
                btnAPos = CustomControlPos(0.960f, 0.455f, 0.90f),
                btnBPos = CustomControlPos(0.900f, 0.505f, 0.90f),
                selectPos = CustomControlPos(0.062f, 0.915f, 0.92f),
                startPos = CustomControlPos(0.935f, 0.915f, 0.92f),
                lPos = CustomControlPos(0.062f, 0.175f, 0.88f),
                rPos = CustomControlPos(0.935f, 0.175f, 0.88f),
                menuBtnPos = CustomControlPos(0.025f, 0.072f, 0.90f),
                rewindBtnPos = CustomControlPos(0.078f, 0.072f, 0.90f),
                fastForwardBtnPos = CustomControlPos(0.131f, 0.072f, 0.90f),
                quickSaveBtnPos = CustomControlPos(0.845f, 0.072f, 0.90f),
                quickLoadBtnPos = CustomControlPos(0.905f, 0.072f, 0.90f),
                screenshotBtnPos = CustomControlPos(0.965f, 0.072f, 0.90f),
                turboAPos = CustomControlPos(0.960f, 0.305f, 0.90f),
                turboBPos = CustomControlPos(0.900f, 0.355f, 0.90f),
                rightStickPos = CustomControlPos(0.935f, 0.720f, 0.85f),
            )
        }
    }
}

@Serializable
data class ScreenRectConfig(
    val useCustom: Boolean = false,
    val screenPreset: Int = 0, // 0=Inside 3D Skin/Bezel, 1=Max Aspect Fit, 2=Fullscreen Edge-to-Edge, 3=Integer Pixel-Perfect, 4=Free Custom
    val hideSkinInFullscreen: Boolean = true,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.30f,
    val widthFraction: Float = 0.92f,
    val heightFraction: Float = 0.46f,
    val aspectMode: Int = 0, // 0=Fit Original, 1=Integer, 2=Stretch, 3=Free Custom
    val rotationDeg: Int = 0,
)

@Serializable
data class SystemOverlayProfile(
    val layoutVersion: Int = 14,
    val layoutPreset: String = OverlayLayoutPreset.CLASSIC_HANDHELD.key,
    val buttonStyle: String = "storm_neon",
    val customAccentColorHex: String = "",
    val stickStyle: String = "classic",
    val hotkeyStyle: String = "circle",
    val buttonIconOverrides: Map<String, String> = emptyMap(),
    val uiThemeKey: String = "",
    val shaderOverlay: Int = NativeCore.FILTER_NEAREST,
    val retroArchShaderPath: String = "",
    val bezelStyle: String = "none",
    val customBezelPath: String = "",
    val bezelDimmingPercent: Int = 100,
    val opacityPercent: Int = 78,
    val scalePercent: Int = 100,
    val hapticsEnabled: Boolean = true,
    val showDpad: Boolean = true,
    val showABButtons: Boolean = true,
    val showStartSelect: Boolean = true,
    val showPlatformActions: Boolean = true,
    val showShoulders: Boolean = true,
    val showQuickStrip: Boolean = true,
    val showMenuBtn: Boolean = true,
    val showRewindBtn: Boolean = true,
    val showFastForwardBtn: Boolean = true,
    val showQuickSaveBtn: Boolean = true,
    val showQuickLoadBtn: Boolean = true,
    val showScreenshotBtn: Boolean = true,
    val separateABButtons: Boolean = false,
    val abSpacingPercent: Int = 132,
    val useAnalogStick: Boolean = true,
    val leftControlMode: Int = -1, // -1=derive from useAnalogStick; 0=D-Pad (non-arcade), 1=Virtual Stick/Arcade Lever, 2=Floating Invisible Stick
    val useLeftHandedMode: Boolean = false,
    val swapDpadAndStick: Boolean = false,
    val showRightStick: Boolean = true,
    val rightStickMapping: String = RightStickMapping.C_STICK.key,
    val showTurboButtons: Boolean = false,
    val wiimoteControllerMode: Int = NativeCore.CTRL_AUTO,
    val wiimoteGyroEnabled: Boolean = true,
    val portraitScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.30f, widthFraction = 0.94f, heightFraction = 0.43f, aspectMode = 0, rotationDeg = 0,
    ),
    val landscapeScreen: ScreenRectConfig = ScreenRectConfig(
        useCustom = false, screenPreset = 0, hideSkinInFullscreen = true, centerX = 0.50f, centerY = 0.50f, widthFraction = 1.0f, heightFraction = 1.0f, aspectMode = 0, rotationDeg = 0,
    ),
    val portraitControls: OrientationControlsLayout = OrientationControlsLayout.defaultPortrait(),
    val landscapeControls: OrientationControlsLayout = OrientationControlsLayout.defaultLandscape(),
    val dpadPos: CustomControlPos = CustomControlPos(0.102f, 0.665f, 1.0f),
    val abPos: CustomControlPos = CustomControlPos(0.895f, 0.725f, 1.0f),
    val btnAPos: CustomControlPos = CustomControlPos(0.938f, 0.682f, 1.0f),
    val btnBPos: CustomControlPos = CustomControlPos(0.852f, 0.768f, 1.0f),
    val startSelectPos: CustomControlPos = CustomControlPos(0.500f, 0.922f, 1.0f),
    val lPos: CustomControlPos = CustomControlPos(0.095f, 0.275f, 1.0f),
    val rPos: CustomControlPos = CustomControlPos(0.905f, 0.275f, 1.0f),
    val quickStripPos: CustomControlPos = CustomControlPos(0.500f, 0.068f, 1.0f),
) {
    fun effectiveLeftControlMode(system: ConsoleSystem): Int {
        val raw = when {
            leftControlMode in 0..2 -> leftControlMode
            useAnalogStick -> 1
            else -> 0
        }
        // Rule 22: Arcade platforms switch ONLY between 8-Way Arcade Lever (1) and Floating Invisible Stick (2).
        return if (system.isArcadePlatform && raw == 0) 1 else raw
    }

    fun nextLeftControlMode(system: ConsoleSystem): Int {
        val cur = effectiveLeftControlMode(system)
        return if (system.isArcadePlatform) {
            if (cur == 1) 2 else 1
        } else {
            (cur + 1) % 3
        }
    }
}

@Serializable
data class CheatItem(
    val id: String,
    val name: String,
    val code: String,
    val enabled: Boolean = true,
)

private val YEAR_TAG_REGEX = Regex("""\s*[\(\[]\s*(?:19|20)\d{2}\b.*""")
private val BRACKET_TAG_REGEX = Regex("""\s*[\(\[].*""")

@Serializable
data class RomEntry(
    val uriString: String,
    val fileName: String,
    val internalTitle: String,
    val platform: Int,
    val gameCode: String,
    val region: String,
    val crc32: Long,
    val md5: String,
    val romSize: Long,
    val hwFlags: Int,
    val discNumber: Int = 1,
    val romFormat: Int = 0,
    val isFavorite: Boolean = false,
    val coreOverride: Int = -1,
    val softPatchUri: String = "",
    val customName: String = "",
    val lastPlayedEpochMs: Long = 0L,
    val totalPlaySeconds: Long = 0L,
    val isCloudSgw: Boolean = false,
    val sgwEntryId: Int = 0,
    val sgwDownloadUrl: String = "",
    val sgwFallbackUrls: List<String> = emptyList(),
) {
    val consoleSystem: ConsoleSystem get() = ConsoleSystem.fromPlatform(platform)

    val platformLabel: String get() = ConsoleSystem.fromPlatform(platform).fullName

    val fileExtension: String get() {
        val ext = fileName.substringAfterLast('.', "").trim()
        return if (ext.isNotBlank() && ext.length <= 8) ".${ext.uppercase()}" else "-"
    }

    val displayTitle: String get() {
        ArcadeTitleResolver.resolveOrNull(fileName)?.let { return it }
        val base = fileName.substringBeforeLast('.')
            .replace(Regex("""(?i)\.nkit$"""), "")
            .replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        if (base.isNotBlank() && !com.stormgcw.emulator.data.RomRepository.isGenericRomTitle(base)) return base
        val cleanInternal = internalTitle.trim()
        if (cleanInternal.isNotBlank() && !com.stormgcw.emulator.data.RomRepository.isGenericRomTitle(cleanInternal)) {
            return ArcadeTitleResolver.resolveOrNull(cleanInternal) ?: cleanInternal
        }
        return base.ifBlank { cleanInternal.ifBlank { fileName.replace('_', ' ') } }
    }

    val cleanTitleBeforeYear: String get() {
        val raw = displayTitle
        val yearMatch = YEAR_TAG_REGEX.find(raw)
        val cut = if (yearMatch != null) {
            raw.substring(0, yearMatch.range.first)
        } else {
            raw.replace(BRACKET_TAG_REGEX, "")
        }
        val trimmed = cut.trim().trimEnd('-', '_').trim()
        return trimmed.ifBlank { raw }
    }

    fun formattedTitle(useInternalTitle: Boolean): String =
        customName.trim().ifBlank {
            if (useInternalTitle && internalTitle.isNotBlank()) internalTitle else displayTitle
        }

    val hasMemcard: Boolean get() = (hwFlags and NativeCore.HW_MEMCARD) != 0
    val hasWiimote: Boolean get() = (hwFlags and NativeCore.HW_WIIMOTE) != 0
    val hasNunchuk: Boolean get() = (hwFlags and NativeCore.HW_NUNCHUK) != 0
    val hasClassic: Boolean get() = (hwFlags and NativeCore.HW_CLASSIC) != 0
    val hasTriforce: Boolean get() = (hwFlags and NativeCore.HW_TRIFORCE) != 0
    val hasWiiArcade: Boolean get() = (hwFlags and NativeCore.HW_WII_ARCADE) != 0
    val hasPanasonicDvd: Boolean get() = (hwFlags and NativeCore.HW_PANASONIC_DVD) != 0
    val hasPalTiming: Boolean get() = (hwFlags and NativeCore.HW_PAL_TIMING) != 0
}

@Serializable
data class GcwCoreConfig(
    val stormCompilerMode: Int = NativeCore.COMPILER_AUTO,
    val enableStormCompiler: Boolean = true,
    val regionMode: Int = NativeCore.REGION_AUTO,
    val cpuCore: Int = NativeCore.CPU_AUTO,
    val dualCore: Boolean = true,
    val fastDiscSpeed: Boolean = false,
    val skipGcBios: Boolean = true,
    val widescreen169: Boolean = false,
    val progressiveScan: Boolean = true,
    val wiiLanguage: Int = 1,
    val sensorBarTop: Boolean = false,
    val wiimoteControllerMode: Int = NativeCore.CTRL_AUTO,
    val wiimoteGyroEnabled: Boolean = true,
    val biosDir: String = "",
    val colorCorrectionMode: Int = NativeCore.CC_DISABLED,
    val videoFilter: Int = NativeCore.FILTER_FSR3,
    val aspectMode: Int = 0, // 0=Fit Aspect, 1=Integer, 2=Stretch
    val audioHighpassMode: Int = NativeCore.HIGHPASS_ACCURATE,
    val audioInterpMode: Int = NativeCore.INTERP_HERMITE,
    val channelVolumes: List<Float> = listOf(1f, 1f, 1f, 1f, 1f, 1f),
    val masterVolume: Float = 1.0f,
    val audioMuted: Boolean = false,
    val runAheadFrames: Int = 0,
    val rewindEnabled: Boolean = true,
    val rewindBufferMb: Int = 32,
    val rewindInterval: Int = 2,
    val rewindSpeedMultiplier: Float = 1.0f,
    val dynamicRateControl: Boolean = true,
    val drcMaxSkew: Float = 0.005f,
    val fastForwardMultiplier: Float = 3.0f,
    val showBootSplash: Boolean = false,
    val showTranslateButton: Boolean = false,
    val sgwDirectPlayEnabled: Boolean = false,

    // Cover & Badge toggles
    val showLibretroCovers: Boolean = true,
    val showRaCovers: Boolean = false,
    val showPlatformBadge: Boolean = false,
    val showRegionBadge: Boolean = true,
    val showHardwareBadges: Boolean = true,
    val showRaBadge: Boolean = true,
    val romDisplayNameMode: Int = 0,

    // Graphics, Vulkan, Upscaling, AMD FSR & Device Optimization
    val graphicsBackend: Int = 1, // 0=OpenGL, 1=Vulkan
    val customVulkanDriverPath: String = "",
    val resolutionScale: Int = 2,
    val upscaleMode: Int = NativeCore.UPSCALE_NONE,
    val fsrSharpness: Int = 65,
    val fsrQualityMode: Int = 1, // Super Quality 80% default
    val frameGenerationEnabled: Boolean = false,
    val depth3dMode: Int = 0,
    val depth3dStrength: Int = 50,
    val cpuOverclockPct: Int = 100,
    val frameSkip: Int = 0,
    val optimizationProfile: Int = -1,

    // App language, Orientation, Pause Menu, Auto-Update
    val appLanguage: String = "system",
    val appOrientation: String = "auto",
    val extendedPauseMenu: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val updateChannel: String = "stable",
    val updateSourcePref: String = "auto",
    val autoCheckGameUpdates: Boolean = true,

    // HUD, Audio & Auto-save defaults
    val showFpsCounter: Boolean = false,
    val fpsCounterPosition: Int = 0,
    val muteAudioOnFastForward: Boolean = false,
    val audioLatencyMs: Int = 48,
    val autoSaveOnExit: Boolean = true,
    val autoLoadOnStart: Boolean = false,
    val periodicAutoSaveMin: Int = 0,
    val consoleSkinEnabled: Boolean = false,
    val turboRateHz: Int = 15,
    val showTouchControls: Boolean = true,
    val hideTouchOnGamepad: Boolean = true,
    val keepHotkeysOnGamepad: Boolean = false,
    val fastForwardMode: String = FastForwardMode.TOGGLE.prefValue,
    val screenViewLocked: Boolean = false,
    val audioStereoPanorama: Int = 0,
    val tvCalibrationMode: String = "off",
    val tvCalibrationAsBackground: Boolean = false,
)

enum class FastForwardMode(val prefValue: String) {
    TOGGLE("toggle"),
    HOLD("hold");

    companion object {
        fun fromPrefValue(value: String?): FastForwardMode =
            entries.firstOrNull { it.prefValue.equals(value?.trim(), ignoreCase = true) } ?: TOGGLE
    }
}

object GamepadAxisBinding {
    const val AXIS_FLAG: Int = 0x40000000
    const val NEGATIVE_FLAG: Int = 0x20000000
    private const val AXIS_MASK: Int = 0x0000FFFF

    fun encode(axis: Int, positive: Boolean): Int {
        val sign = if (positive) 0 else NEGATIVE_FLAG
        return AXIS_FLAG or sign or (axis and AXIS_MASK)
    }

    fun isAxis(code: Int): Boolean = code != 0 && (code and AXIS_FLAG) != 0

    fun axisCode(code: Int): Int = code and AXIS_MASK

    fun isPositive(code: Int): Boolean = (code and NEGATIVE_FLAG) == 0

    fun formatAxisChip(code: Int): String {
        if (!isAxis(code)) return ""
        val axis = axisCode(code)
        val pos = isPositive(code)
        return when (axis) {
            android.view.MotionEvent.AXIS_Z -> if (pos) "RS ->" else "RS <-"
            android.view.MotionEvent.AXIS_RZ -> if (pos) "RS down" else "RS up"
            android.view.MotionEvent.AXIS_RX -> if (pos) "RX ->" else "RX <-"
            android.view.MotionEvent.AXIS_RY -> if (pos) "RY down" else "RY up"
            android.view.MotionEvent.AXIS_X -> if (pos) "LS ->" else "LS <-"
            android.view.MotionEvent.AXIS_Y -> if (pos) "LS down" else "LS up"
            android.view.MotionEvent.AXIS_HAT_X -> if (pos) "HAT ->" else "HAT <-"
            android.view.MotionEvent.AXIS_HAT_Y -> if (pos) "HAT down" else "HAT up"
            android.view.MotionEvent.AXIS_LTRIGGER,
            android.view.MotionEvent.AXIS_BRAKE -> "LT"
            android.view.MotionEvent.AXIS_RTRIGGER,
            android.view.MotionEvent.AXIS_GAS -> "RT"
            else -> {
                val name = android.view.MotionEvent.axisToString(axis).removePrefix("AXIS_")
                if (pos) "$name +" else "$name -"
            }
        }
    }
}

enum class PhysicalAction(val defaultKeyCode: Int, val coreKeyMask: Int = 0, val isTurbo: Boolean = false) {
    UP(android.view.KeyEvent.KEYCODE_DPAD_UP, NativeCore.KEY_UP),
    DOWN(android.view.KeyEvent.KEYCODE_DPAD_DOWN, NativeCore.KEY_DOWN),
    LEFT(android.view.KeyEvent.KEYCODE_DPAD_LEFT, NativeCore.KEY_LEFT),
    RIGHT(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, NativeCore.KEY_RIGHT),
    A(android.view.KeyEvent.KEYCODE_BUTTON_A, NativeCore.KEY_A),
    B(android.view.KeyEvent.KEYCODE_BUTTON_B, NativeCore.KEY_B),
    X(android.view.KeyEvent.KEYCODE_BUTTON_X, NativeCore.KEY_X),
    Y(android.view.KeyEvent.KEYCODE_BUTTON_Y, NativeCore.KEY_Y),
    Z(android.view.KeyEvent.KEYCODE_BUTTON_R1, NativeCore.KEY_Z),
    L(android.view.KeyEvent.KEYCODE_BUTTON_L1, NativeCore.KEY_L),
    R(android.view.KeyEvent.KEYCODE_BUTTON_R2, NativeCore.KEY_R),
    START(android.view.KeyEvent.KEYCODE_BUTTON_START, NativeCore.KEY_START),
    MINUS(android.view.KeyEvent.KEYCODE_BUTTON_SELECT, NativeCore.KEY_MINUS),
    ONE(android.view.KeyEvent.KEYCODE_1, NativeCore.KEY_ONE),
    TWO(android.view.KeyEvent.KEYCODE_2, NativeCore.KEY_TWO),
    HOME(android.view.KeyEvent.KEYCODE_BUTTON_MODE, NativeCore.KEY_HOME),
    SHAKE(android.view.KeyEvent.KEYCODE_BUTTON_THUMBL, NativeCore.KEY_SHAKE),
    COIN(android.view.KeyEvent.KEYCODE_BUTTON_THUMBR, NativeCore.KEY_COIN),
    SERVICE(0, NativeCore.KEY_SERVICE),
    TEST(0, NativeCore.KEY_TEST),
    DISC_SWAP(0, NativeCore.KEY_DISC_SWAP),
    POWER(0, NativeCore.KEY_POWER),
    TURBO_A(0, NativeCore.KEY_A, isTurbo = true),
    TURBO_B(0, NativeCore.KEY_B, isTurbo = true),
    FAST_FORWARD(0),
    HOLD_FAST_FORWARD(0),
    REWIND(android.view.KeyEvent.KEYCODE_BUTTON_L2),
    SLOW_MOTION(0),
    FRAME_ADVANCE(0),
    QUICK_SAVE(0),
    QUICK_LOAD(0),
    SAVE_SLOT_PREV(0),
    SAVE_SLOT_NEXT(0),
    TAKE_SCREENSHOT(0),
    OPEN_MENU(0),
    PAUSE_TOGGLE(0),
    TOGGLE_SOFT_INPUT(0),
    SCREEN_VIEW_LOCK(0),
    LOCK_ROTATION(0),
    CYCLE_LAYOUT(0),
    RESET_ROM(0),
}
