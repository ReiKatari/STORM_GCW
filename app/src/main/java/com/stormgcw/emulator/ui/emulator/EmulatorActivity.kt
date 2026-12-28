package com.stormgcw.emulator.ui.emulator

import com.stormgcw.emulator.utils.StormUserStorage
import androidx.compose.runtime.getValue

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.stormgcw.emulator.R
import com.stormgcw.emulator.data.BoxArtRepository
import com.stormgcw.emulator.data.GcwPrefs
import com.stormgcw.emulator.data.GcwGamepadPortPrefs
import com.stormgcw.emulator.data.RaAchievementBadge
import com.stormgcw.emulator.data.RaGameSession
import com.stormgcw.emulator.data.RetroAchievementsClient
import com.stormgcw.emulator.data.RomRepository
import com.stormgcw.emulator.data.ShaderRepository
import com.stormgcw.emulator.model.CheatItem
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.OverlayLayoutPreset
import com.stormgcw.emulator.model.PhysicalAction
import com.stormgcw.emulator.model.RomEntry
import com.stormgcw.emulator.ui.common.stormBottomSystemBarPadding
import com.stormgcw.emulator.ui.common.stormHorizontalSafePadding
import com.stormgcw.emulator.ui.common.stormTopSystemBarPadding
import com.stormgcw.emulator.ui.emulator.overlay.LayoutEditorActivity
import com.stormgcw.emulator.ui.emulator.overlay.OverlayPickerDialog
import com.stormgcw.emulator.ui.emulator.overlay.VirtualGamepadOverlay
import com.stormgcw.emulator.ui.emulator.skin.ConsoleSkinOverlayView
import com.stormgcw.emulator.ui.emulator.skin.ConsoleSkinPickerDialog
import com.stormgcw.emulator.ui.emulator.skin.GcwSkinId
import com.stormgcw.emulator.ui.emulator.skin.computeGameViewportRect
import com.stormgcw.emulator.ui.ra.RaActiveLeaderboardData
import com.stormgcw.emulator.ui.ra.RaChallengeOverlayStrip
import com.stormgcw.emulator.ui.ra.RaLeaderboardTrackerPill
import com.stormgcw.emulator.ui.ra.RaMeasuredPill
import com.stormgcw.emulator.ui.ra.RaMeasuredProgress
import com.stormgcw.emulator.ui.ra.RaStartupSessionBanner
import com.stormgcw.emulator.ui.ra.RaSwitchToHardcoreConfirmDialog
import com.stormgcw.emulator.ui.ra.RaUnlockToastCard
import com.stormgcw.emulator.ui.ra.RaUnlockToastData
import com.stormgcw.emulator.ui.ra.RetroAchievementsAccountDialog
import com.stormgcw.emulator.ui.settings.SettingsActivity
import com.stormgcw.emulator.model.AppOrientation
import com.stormgcw.emulator.ui.theme.AppOrientationManager
import com.stormgcw.emulator.ui.theme.AppThemeManager
import com.stormgcw.emulator.ui.theme.StormWatermelonTheme
import com.stormgcw.emulator.ui.theme.Theme
import com.stormgcw.emulator.ui.theme.WatermelonMono
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.stormgames.gcw.NativeCore
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.LockSupport
import java.util.concurrent.locks.ReentrantLock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.concurrent.withLock
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf

class EmulatorActivity : AppCompatActivity(), SensorEventListener {
    companion object {
        const val EXTRA_ROM_JSON = "extra_rom_json"
        private const val FRAME_DURATION_NS = 16_639_267L // 60.0988 Hz exact NTSC NES refresh
        private val globalLifecycleLock = ReentrantLock()
        private val activeSessionGen = java.util.concurrent.atomic.AtomicLong(0L)
    }

    private val sessionGen: Long = activeSessionGen.incrementAndGet()

    private val json = Json { ignoreUnknownKeys = true }
    private val activityExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("StormEmu", "Uncaught coroutine error", throwable)
    }
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main + activityExceptionHandler)
    private val coreLock = ReentrantLock()
    private val vkLock = ReentrantLock()

    @Volatile private var nativeHandle: Long = 0L
    private var romEntry: RomEntry? = null
    private var activeRomKey: String = ""
    private val romFilterOverrideState = mutableIntStateOf(-1)
    private val romAspectOverrideState = mutableIntStateOf(-1)
    private val perGameConfigState = androidx.compose.runtime.mutableStateOf(com.stormgcw.emulator.model.PerGameGcwConfig())
    private var activeSystem: ConsoleSystem = ConsoleSystem.GAMECUBE

    private fun refreshRomOverrides() {
        val key = activeRomKey
        if (key.isBlank()) {
            romFilterOverrideState.intValue = -1
            romAspectOverrideState.intValue = -1
            perGameConfigState.value = com.stormgcw.emulator.model.PerGameGcwConfig()
            return
        }
        val uiPrefs = getSharedPreferences("storm_gcw_ui_prefs", MODE_PRIVATE)
        val loaded = GcwPrefs.getPerGameConfig(key)
        val merged = loaded.copy(
            filterOverride = if (loaded.filterOverride != -1) loaded.filterOverride else uiPrefs.getInt("rom_override_filter_$key", -1),
            aspectOverride = if (loaded.aspectOverride != -1) loaded.aspectOverride else uiPrefs.getInt("rom_override_aspect_$key", -1),
        )
        perGameConfigState.value = merged
        romFilterOverrideState.intValue = merged.filterOverride
        romAspectOverrideState.intValue = merged.aspectOverride
    }
    private var glView: GLSurfaceView? = null
    private var vkView: SurfaceView? = null
    private var shaderSource: String = ""

    private val useVulkanState = androidx.compose.runtime.mutableStateOf(false)
    private val vulkanReady = AtomicBoolean(false)
    private val pendingVkRender = AtomicBoolean(false)
    private val vkRenderFailures = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var displayRefreshHz: Float = 60f
    @Volatile private var targetFrameDurationNs: Long = FRAME_DURATION_NS
    @Volatile private var activeGraphicsBackend: Int = 0
    @Volatile private var activeCustomDriverPath: String = ""

    private val isPaused = AtomicBoolean(false)
    private val isGamepadConnectedState = androidx.compose.runtime.mutableStateOf(false)
    private var inputManagerRef: android.hardware.input.InputManager? = null
    private var inputDeviceListener: android.hardware.input.InputManager.InputDeviceListener? = null

    private fun refreshConnectedGamepadState() {
        val im = inputManagerRef ?: getSystemService(android.hardware.input.InputManager::class.java) ?: return
        var connected = false
        for (id in im.inputDeviceIds) {
            val dev = im.getInputDevice(id) ?: continue
            if (dev.isVirtual) continue
            val src = dev.sources
            val isPad = (src and android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD ||
                (src and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK
            val hasButton = dev.hasKeys(
                android.view.KeyEvent.KEYCODE_BUTTON_A,
                android.view.KeyEvent.KEYCODE_BUTTON_B,
                android.view.KeyEvent.KEYCODE_BUTTON_X,
                android.view.KeyEvent.KEYCODE_BUTTON_Y,
                android.view.KeyEvent.KEYCODE_BUTTON_START,
                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
            ).any { it } || (src and android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD
            if (isPad && hasButton) {
                connected = true
                break
            }
        }
        isGamepadConnectedState.value = connected
    }
    private val isRunning = AtomicBoolean(false)
    private val fastForward = AtomicBoolean(false)
    private val fastForwardState = androidx.compose.runtime.mutableStateOf(false)
    private val slowMotion = AtomicBoolean(false)
    private val touchKeyMask = AtomicInteger(0)
    private val touchTurboMask = AtomicInteger(0)
    private val sensorKeyMask = AtomicInteger(0)
    private val rewindHeld = AtomicBoolean(false)
    private val rewindHeldState = androidx.compose.runtime.mutableStateOf(false)
    private val inputHelper = EmulatorInputHelper()

    private var emuThread: Thread? = null
    private var sensorManager: SensorManager? = null
    private var powerManager: PowerManager? = null
    private var thermalListenerObj: Any? = null
    private var vibrator: Vibrator? = null
    private var lastRumbleTimeMs = 0L
    private var lastPeriodicSaveMs = 0L
    private val autoSavedOnExit = AtomicBoolean(false)
    @Volatile private var lastShakeTriggerMs = 0L
    private var shakeReleaseJob: Job? = null
    private var sessionStartMs = 0L
    private val isThermalThrottled = AtomicBoolean(false)
    @Volatile private var romSupportsTilt = false
    @Volatile private var romSupportsGyro = false
    @Volatile private var isActivityResumed = false
    @Volatile private var activeDepth3dMode = 0
    @Volatile private var depthUsesRotationVector = false
    @Volatile private var hasDepthBaseline = false
    @Volatile private var baseDepthPitch = 0f
    @Volatile private var baseDepthRoll = 0f
    @Volatile private var smoothDepthTiltX = 0f
    @Volatile private var smoothDepthTiltY = 0f
    private val depthRotMatrix = FloatArray(9)
    private val depthRemappedMatrix = FloatArray(9)
    private val depthOrientAngles = FloatArray(3)

    private val showPauseMenuState = androidx.compose.runtime.mutableStateOf(false)
    private val showSkinPickerState = androidx.compose.runtime.mutableStateOf(false)
    private val showOverlayPickerState = androidx.compose.runtime.mutableStateOf(false)
    private val livePauseFrameState = androidx.compose.runtime.mutableStateOf<Bitmap?>(null)
    private val showRamFinderState = androidx.compose.runtime.mutableStateOf(false)
    private val showMultiplayerState = androidx.compose.runtime.mutableStateOf(false)
    private val showRaAccountState = androidx.compose.runtime.mutableStateOf(false)
    private val linkStatusState = androidx.compose.runtime.mutableStateOf(LinkStatusInfo())
    private val activeCoreLabelState = androidx.compose.runtime.mutableStateOf(NativeCore.CORE_BRAND_NAME)
    private val activeBackendLabelState = androidx.compose.runtime.mutableStateOf("GLES")
    private val rewindFramesState = androidx.compose.runtime.mutableIntStateOf(0)
    private val statusToastState = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val raSessionState = androidx.compose.runtime.mutableStateOf<RaGameSession?>(null)
    private val raHardcoreActive = AtomicBoolean(false)
    private val isBootCompleted = AtomicBoolean(false)
    private val raHardcoreActiveState = androidx.compose.runtime.mutableStateOf(false)
    private val showSwitchToHardcoreDialogState = androidx.compose.runtime.mutableStateOf(false)
    private val raStartupBannerState = androidx.compose.runtime.mutableStateOf<Pair<RaGameSession, Boolean>?>(null)
    private val raUnlockToastState = androidx.compose.runtime.mutableStateOf<RaUnlockToastData?>(null)
    private val raMeasuredPillState = androidx.compose.runtime.mutableStateOf<String?>(null)
    private val raActiveLeaderboardState = androidx.compose.runtime.mutableStateOf<RaActiveLeaderboardData?>(null)
    private val raPrimedMapState = androidx.compose.runtime.mutableStateOf<Map<Int, RaAchievementBadge>>(emptyMap())
    private val raMeasuredMapState = androidx.compose.runtime.mutableStateOf<Map<Int, RaMeasuredProgress>>(emptyMap())
    private val raRichPresenceState = androidx.compose.runtime.mutableStateOf("")
    @Volatile private var activeRaHash: String = ""
    @Volatile private var lastRaLoggedInState = false
    private var raPollJob: Job? = null
    private var raPingJob: Job? = null
    private var raBannerJob: Job? = null
    private var raUnlockToastJob: Job? = null
    private var raMeasuredPillJob: Job? = null
    private val videoWidthState = androidx.compose.runtime.mutableIntStateOf(256)
    private val videoHeightState = androidx.compose.runtime.mutableIntStateOf(240)
    private val fpsValueState = androidx.compose.runtime.mutableIntStateOf(60)

    private val patchPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) applySoftPatchFromUri(uri)
    }

    @Volatile private var glVpX = 0
    @Volatile private var glVpY = 0
    @Volatile private var vkVpY = 0
    @Volatile private var glVpW = 1
    @Volatile private var glVpH = 1
    @Volatile private var glSurfaceW = 1
    @Volatile private var glSurfaceH = 1
    @Volatile private var activeRotationDeg = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyEdgeToEdgeTheme(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    togglePauseMenu()
                }
            },
        )
        inputManagerRef = getSystemService(android.hardware.input.InputManager::class.java)
        refreshConnectedGamepadState()
        inputHelper.refresh(this@EmulatorActivity)
        val devListener = object : android.hardware.input.InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                refreshConnectedGamepadState()
                inputHelper.refresh(this@EmulatorActivity)
            }
            override fun onInputDeviceRemoved(deviceId: Int) {
                refreshConnectedGamepadState()
                inputHelper.refresh(this@EmulatorActivity)
            }
            override fun onInputDeviceChanged(deviceId: Int) {
                refreshConnectedGamepadState()
                inputHelper.refresh(this@EmulatorActivity)
            }
        }
        inputDeviceListener = devListener
        inputManagerRef?.registerInputDeviceListener(devListener, android.os.Handler(android.os.Looper.getMainLooper()))
        AppThemeManager.applyImmersiveFullscreen(this)

        val rawJson = intent.getStringExtra(EXTRA_ROM_JSON)
        romEntry = rawJson?.let { runCatching { json.decodeFromString<RomEntry>(it) }.getOrNull() }
        val rom = romEntry ?: run {
            Toast.makeText(this, getString(R.string.toast_open_rom_fail), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        activeRomKey = RomRepository.getRomStorageKey(rom)
        refreshRomOverrides()
        activeSystem = rom.consoleSystem
        videoWidthState.intValue = 256
        videoHeightState.intValue = 240

        ShaderRepository.ensureExtracted(this)
        shaderSource = runCatching {
            assets.open("storm_gcw_lcd.glsl").bufferedReader().use { it.readText() }
        }.getOrDefault("")

        // Apply active per-game / per-system RetroArch .slangp shader immediately before renderer creation
        val initOverlay = GcwPrefs.getOverlayProfile(activeSystem)
        val initPerGame = activeRomKey.takeIf { it.isNotBlank() }?.let { GcwPrefs.getPerGameConfig(it) }
            ?: com.stormgcw.emulator.model.PerGameGcwConfig()
        perGameConfigState.value = initPerGame
        NativeCore.nativeSetRetroArchShader(
            ShaderRepository.resolvePlayableSlangpPath(
                this,
                initPerGame.shaderPathOverride.ifBlank { initOverlay.retroArchShaderPath },
            ),
        )

        refreshDisplayHz()
        refreshConnectedGamepadState()
        inputHelper.refresh(this@EmulatorActivity)
        val initCfg = GcwPrefs.coreConfigState.value
        val vkSupported = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
            java.io.File("/system/lib64/libvulkan.so").exists() ||
            java.io.File("/system/lib/libvulkan.so").exists() ||
            java.io.File("/vendor/lib64/libvulkan.so").exists()
        activeGraphicsBackend = initCfg.graphicsBackend
        activeCustomDriverPath = initCfg.customVulkanDriverPath
        val wantVulkan = initCfg.graphicsBackend == 1 && vkSupported
        useVulkanState.value = wantVulkan
        activeBackendLabelState.value = if (wantVulkan) "Vulkan" else "OpenGL"
        refreshTelemetryAsync(wantVulkan)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        romSupportsTilt = false
        romSupportsGyro = false
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        // Single active video surface allocation: create GL or Vulkan view lazily on demand
        // (avoids allocating both EGL and Vulkan surfaces concurrently on Android 13 / Mali TV boxes).

        setContent {
            val initOverlayForTheme = GcwPrefs.overlayStateFor(activeSystem).value
            val systemThemeOverride = remember(initOverlayForTheme.uiThemeKey) {
                initOverlayForTheme.uiThemeKey.takeIf { it.isNotBlank() }?.let { Theme.fromPreference(it) }
            }
            StormWatermelonTheme(themeOverride = systemThemeOverride) {
                val pg = perGameConfigState.value
                val skinKey = pg.skinKeyOverride.ifBlank { GcwPrefs.skinStateFor(activeSystem).value }
                val skinDim = GcwPrefs.skinDimmingStateFor(activeSystem).intValue
                val rawOverlayProfile = GcwPrefs.overlayStateFor(activeSystem).value
                val overlayProfile = remember(rawOverlayProfile, pg) {
                    rawOverlayProfile.copy(
                        shaderOverlay = if (pg.filterOverride >= 0) pg.filterOverride else rawOverlayProfile.shaderOverlay,
                        retroArchShaderPath = pg.shaderPathOverride.ifBlank { rawOverlayProfile.retroArchShaderPath },
                        bezelStyle = pg.bezelStyleOverride.ifBlank { rawOverlayProfile.bezelStyle },
                        layoutPreset = pg.overlayPresetOverride.ifBlank { rawOverlayProfile.layoutPreset },
                        buttonStyle = pg.buttonStyleOverride.ifBlank { rawOverlayProfile.buttonStyle },
                    )
                }
                val coreCfg = GcwPrefs.coreConfigState.value
                val autoOrient by GcwPrefs.autoSkinBezelState
                val baseSkinId = remember(skinKey, activeSystem, coreCfg.consoleSkinEnabled, autoOrient) {
                    if (coreCfg.consoleSkinEnabled || autoOrient) GcwSkinId.fromKey(skinKey, activeSystem) else GcwSkinId.NONE
                }
                val aspectMode = romAspectOverrideState.intValue.takeIf { it >= 0 } ?: coreCfg.aspectMode
                val effectiveOverlayFilter = romFilterOverrideState.intValue.takeIf { it >= 0 } ?: overlayProfile.shaderOverlay
                val isVulkanActive = useVulkanState.value

                LaunchedEffect(overlayProfile.retroArchShaderPath) {
                    val playable = com.stormgcw.emulator.data.ShaderRepository.resolvePlayableSlangpPath(
                        this@EmulatorActivity,
                        overlayProfile.retroArchShaderPath,
                    )
                    NativeCore.nativeSetRetroArchShader(playable)
                    requestVideoRender()
                }

                LaunchedEffect(
                    effectiveOverlayFilter,
                    coreCfg.fsrSharpness,
                    coreCfg.fsrQualityMode,
                    coreCfg.frameGenerationEnabled,
                ) {
                    syncPostProcessConfig()
                    requestVideoRender()
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
                    val hPx = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
                    val isLandscape = wPx > hPx
                    val skinId = if (autoOrient) {
                        if (isLandscape) GcwSkinId.NONE else baseSkinId
                    } else {
                        baseSkinId
                    }
                    val activeScreenCfg = if (isLandscape) overlayProfile.landscapeScreen else overlayProfile.portraitScreen

                    LaunchedEffect(activeScreenCfg.rotationDeg) {
                        activeRotationDeg = activeScreenCfg.rotationDeg
                        NativeCore.nativeGlesSetRotation(activeScreenCfg.rotationDeg)
                        requestVideoRender()
                    }

                    val vpDensity = androidx.compose.ui.platform.LocalDensity.current
                    val vpLayoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current
                    val vpSafeInsets = WindowInsets.safeDrawing
                    val vpSafeL = vpSafeInsets.getLeft(vpDensity, vpLayoutDir).toFloat()
                    val vpSafeT = vpSafeInsets.getTop(vpDensity).toFloat()
                    val vpSafeR = vpSafeInsets.getRight(vpDensity, vpLayoutDir).toFloat()
                    val vpSafeB = vpSafeInsets.getBottom(vpDensity).toFloat()
                    val screenRect = remember(
                        wPx, hPx, activeSystem, skinId, aspectMode,
                        videoWidthState.intValue, videoHeightState.intValue, activeScreenCfg,
                        vpSafeL, vpSafeT, vpSafeR, vpSafeB,
                    ) {
                        computeGameViewportRect(
                            containerW = wPx,
                            containerH = hPx,
                            skinId = skinId,
                            aspectMode = aspectMode,
                            nativeW = videoWidthState.intValue,
                            nativeH = videoHeightState.intValue,
                            customScreen = activeScreenCfg,
                            safeLeftPx = vpSafeL,
                            safeTopPx = vpSafeT,
                            safeRightPx = vpSafeR,
                            safeBottomPx = vpSafeB,
                            system = activeSystem,
                            widescreen169 = (activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED || coreCfg.widescreen169),
                        )
                    }

                    SideEffect {
                        glVpX = screenRect.left.roundToInt()
                        glVpY = (hPx - screenRect.bottom).roundToInt().coerceAtLeast(0)
                        vkVpY = screenRect.top.roundToInt().coerceAtLeast(0)
                        glVpW = screenRect.width.roundToInt().coerceAtLeast(1)
                        glVpH = screenRect.height.roundToInt().coerceAtLeast(1)
                    }

                    val wiiIrActive = activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED || rom.hasWiimote
                    @OptIn(ExperimentalComposeUiApi::class)
                    val videoMod = if (wiiIrActive) {
                        Modifier
                            .fillMaxSize()
                            .pointerInteropFilter { ev ->
                                if (screenRect.width > 1f && screenRect.height > 1f) {
                                    val action = ev.actionMasked
                                    val inside = ev.x in screenRect.left..screenRect.right && ev.y in screenRect.top..screenRect.bottom
                                    val nx = ((ev.x - screenRect.left) / screenRect.width).coerceIn(0f, 1f)
                                    val ny = ((ev.y - screenRect.top) / screenRect.height).coerceIn(0f, 1f)
                                    coreLock.withLock {
                                        if (nativeHandle != 0L) {
                                            NativeCore.nativeSetWiimoteIr(nativeHandle, 0, nx, ny, !inside)
                                        }
                                    }
                                    action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL
                                } else false
                            }
                    } else {
                        Modifier.fillMaxSize()
                    }
                    if (isVulkanActive) {
                        AndroidView(
                            factory = { ensureVkView() },
                            modifier = videoMod,
                        )
                    } else {
                        AndroidView(
                            factory = { ensureGlView() },
                            modifier = videoMod,
                        )
                    }

                    val effectiveSkinId = remember(skinId, activeScreenCfg, screenRect, wPx, hPx) {
                        val isFullscreenMode = activeScreenCfg.screenPreset == 1 ||
                            activeScreenCfg.screenPreset == 2 ||
                            (activeScreenCfg.useCustom && activeScreenCfg.widthFraction >= 0.96f && activeScreenCfg.heightFraction >= 0.88f)
                        if (isFullscreenMode && activeScreenCfg.hideSkinInFullscreen) GcwSkinId.NONE else skinId
                    }

                    ConsoleSkinOverlayView(
                        skinId = effectiveSkinId,
                        screenRect = screenRect,
                        dimmingPercent = skinDim,
                        system = activeSystem,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (effectiveSkinId == GcwSkinId.NONE &&
                        com.stormgcw.emulator.ui.emulator.skin.SystemBezelStyle.fromKey(overlayProfile.bezelStyle) !=
                        com.stormgcw.emulator.ui.emulator.skin.SystemBezelStyle.NONE
                    ) {
                        val isFullscreenMode = activeScreenCfg.screenPreset == 1 ||
                            activeScreenCfg.screenPreset == 2 ||
                            (activeScreenCfg.useCustom && activeScreenCfg.widthFraction >= 0.96f && activeScreenCfg.heightFraction >= 0.88f)
                        if (!isFullscreenMode || !activeScreenCfg.hideSkinInFullscreen) {
                            com.stormgcw.emulator.ui.emulator.skin.ConsoleBezelOverlayView(
                                system = activeSystem,
                                profile = overlayProfile,
                                screenRect = screenRect,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    val isGamepadConn = isGamepadConnectedState.value
                    val hideGameplayForGamepad = coreCfg.hideTouchOnGamepad && isGamepadConn
                    androidx.compose.animation.AnimatedVisibility(
                        visible = coreCfg.showTouchControls && (!hideGameplayForGamepad || coreCfg.keepHotkeysOnGamepad),
                        enter = androidx.compose.animation.fadeIn(tween(200)),
                        exit = androidx.compose.animation.fadeOut(tween(200)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    VirtualGamepadOverlay(
                        system = activeSystem,
                        profile = overlayProfile,
                        fastForwardActive = fastForwardState.value,
                        gameRect = screenRect,
                        dpadStyleOverride = pg.dpadStyleOverride,
                        onKeyMaskChanged = { mask ->
                            touchKeyMask.set(mask)
                            pushCombinedKeys(0)
                        },
                        onQuickSave = { saveStateSlot(0) },
                        onQuickLoad = { loadStateSlot(0) },
                        onToggleFastForward = {
                            val next = !fastForward.get()
                            val mult = applyFastForwardState(next)
                            showToast(if (next) getString(R.string.toast_ff_on_fmt, mult.toInt()) else getString(R.string.toast_ff_off))
                        },
                        onRewindTap = { performRewindStep() },
                        onOpenMenu = { togglePauseMenu() },
                        onTakeScreenshot = { captureScreenshot() },
                        onTurboMaskChanged = { mask ->
                            touchTurboMask.set(mask)
                        },
                        onAnalogChanged = { lx, ly, rx, ry ->
                            inputHelper.updateTouchSticks(lx, ly, rx, ry)
                            inputHelper.pushAnalogForPlayer(nativeHandle, coreLock, 0)
                        },
                        hideGameplayControls = hideGameplayForGamepad,
                        rewindActive = rewindHeldState.value,
                        fastForwardMultiplier = coreCfg.fastForwardMultiplier,
                        rewindSpeedMultiplier = coreCfg.rewindSpeedMultiplier,
                        onRewindHoldChanged = { active -> applyRewindState(active) },
                        onFastForwardHoldChanged = { active -> applyFastForwardState(active) },
                        onFastForwardSpeedSelected = { mult ->
                            GcwPrefs.updateCoreConfig { it.copy(fastForwardMultiplier = mult) }
                            if (fastForward.get()) {
                                applyFastForwardState(true)
                            }
                            val label = if (mult == mult.toInt().toFloat()) "${mult.toInt()}x" else "${mult}x"
                            showToast("${getString(R.string.pause_fast_forward)} $label")
                        },
                        onRewindSpeedSelected = { spd ->
                            GcwPrefs.updateCoreConfig { it.copy(rewindSpeedMultiplier = spd) }
                            val label = if (spd == spd.toInt().toFloat()) "${spd.toInt()}x" else "${spd}x"
                            showToast("${getString(R.string.pause_rewind)} $label")
                        },
                        onShoulderAnalogChanged = { trigLByte, trigRByte ->
                            inputHelper.updateTouchShoulders(trigLByte, trigRByte)
                            inputHelper.pushAnalogForPlayer(nativeHandle, coreLock, 0)
                        },
                        onRecenterWiimoteIr = {
                            coreLock.withLock {
                                if (nativeHandle != 0L) {
                                    NativeCore.nativeSetWiimoteIr(nativeHandle, 0, 0.5f, 0.5f, false)
                                }
                            }
                            showToast("IR")
                        },
                    )
                    }

                    if (coreCfg.showTranslateButton) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .stormTopSystemBarPadding()
                                .stormHorizontalSafePadding()
                                .padding(top = 50.dp, end = 12.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC0A0D16))
                                .border(1.dp, Color(0x8800E5FF), CircleShape)
                                .clickable { showToast(getString(R.string.ctrl_show_translate_title)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Translate,
                                contentDescription = stringResource(R.string.ctrl_show_translate_title),
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (coreCfg.showFpsCounter) {
                        val fpsAlign = when (coreCfg.fpsCounterPosition) {
                            1 -> Alignment.TopEnd
                            2 -> Alignment.BottomStart
                            3 -> Alignment.BottomEnd
                            else -> Alignment.TopStart
                        }
                        val isTop = coreCfg.fpsCounterPosition == 0 || coreCfg.fpsCounterPosition == 1
                        EmulatorFpsBadge(
                            fpsState = fpsValueState,
                            modifier = Modifier
                                .align(fpsAlign)
                                .then(if (isTop) Modifier.stormTopSystemBarPadding() else Modifier.stormBottomSystemBarPadding())
                                .stormHorizontalSafePadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }

                    // RetroAchievements Section E Startup Mode Banner
                    AnimatedVisibility(
                        visible = raStartupBannerState.value != null,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .stormTopSystemBarPadding()
                            .stormHorizontalSafePadding()
                            .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                    ) {
                        raStartupBannerState.value?.let { (sess, hc) ->
                            RaStartupSessionBanner(session = sess, hardcore = hc)
                        }
                    }

                    // RetroAchievements Achievement Unlocked Toast
                    val notifAlign = if (GcwPrefs.getRaNotifPosition() == "bottom") Alignment.BottomCenter else Alignment.TopCenter
                    AnimatedVisibility(
                        visible = raUnlockToastState.value != null,
                        enter = fadeIn() + slideInVertically { if (notifAlign == Alignment.TopCenter) -it else it },
                        exit = fadeOut() + slideOutVertically { if (notifAlign == Alignment.TopCenter) -it else it },
                        modifier = Modifier
                            .align(notifAlign)
                            .then(
                                if (notifAlign == Alignment.TopCenter) Modifier.stormTopSystemBarPadding()
                                else Modifier.stormBottomSystemBarPadding()
                            )
                            .stormHorizontalSafePadding()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                    ) {
                        raUnlockToastState.value?.let { toast ->
                            RaUnlockToastCard(toast = toast)
                        }
                    }

                    // RetroAchievements Primed Challenge Indicators
                    if (GcwPrefs.isRaChallengeIndicators() && raPrimedMapState.value.isNotEmpty()) {
                        RaChallengeOverlayStrip(
                            primed = raPrimedMapState.value.values.toList(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .stormTopSystemBarPadding()
                                .stormHorizontalSafePadding()
                                .padding(top = 12.dp, end = 12.dp),
                        )
                    }

                    // RetroAchievements Measured Progress Pill
                    if (GcwPrefs.isRaProgressIndicators()) {
                        raMeasuredPillState.value?.let { pillText ->
                            RaMeasuredPill(
                                text = pillText,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .stormTopSystemBarPadding()
                                    .stormHorizontalSafePadding()
                                    .padding(top = 12.dp, start = 12.dp),
                            )
                        }
                    }

                    // RetroAchievements Active Leaderboard Tracker Pill
                    if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                        raActiveLeaderboardState.value?.let { lbData ->
                            RaLeaderboardTrackerPill(
                                lb = lbData,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .stormBottomSystemBarPadding()
                                    .stormHorizontalSafePadding()
                                    .padding(end = 12.dp, bottom = 14.dp),
                            )
                        }
                    }

                    statusToastState.value?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .stormBottomSystemBarPadding()
                                .stormHorizontalSafePadding()
                                .padding(bottom = 22.dp, start = 16.dp, end = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xEB1D5FD6), Color(0xEB2563EB))))
                                .border(1.5.dp, Color(0xCC60A5FA), RoundedCornerShape(14.dp))
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text(msg, color = Color.White, fontSize = 13.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }


                    // Wave 2: Floating In-Game SGW Walkthrough Overlay (never pauses gameplay)
                    StormWalkthroughHudHost(
                        gameTitle = rom.displayTitle,
                        platformName = "GameCube",
                        sgwPlatformId = 193,
                        isRaHardcore = raHardcoreActiveState.value,
                        onApplyCheat = { chTitle, chCode ->
                            if (raHardcoreActive.get()) false
                            else {
                                val rKey = RomRepository.getRomStorageKey(rom)
                                val list = GcwPrefs.getCheatsForRom(rKey).toMutableList()
                                val existingIdx = list.indexOfFirst { it.code.trim().equals(chCode.trim(), ignoreCase = true) }
                                if (existingIdx >= 0) {
                                    list[existingIdx] = list[existingIdx].copy(enabled = true)
                                } else {
                                    list.add(CheatItem(id = "wt_${System.currentTimeMillis()}", name = chTitle, code = chCode.trim(), enabled = true))
                                }
                                GcwPrefs.saveCheatsForRom(rKey, list)
                                applyCheats(list)
                                true
                            }
                        },
                    )

                    if (showPauseMenuState.value) {
                        val coverPath = remember(rom) {
                            BoxArtRepository.getCachedBoxArtPath(this@EmulatorActivity, rom, allowLibretro = true, allowRa = true)
                        }
                        PauseMenuOverlay(
                            rom = rom,
                            system = activeSystem,
                            boxArtPath = coverPath,
                            sessionStartMs = sessionStartMs,
                            activeCoreName = activeCoreLabelState.value,
                            activeBackendLabel = activeBackendLabelState.value,
                            fastForwardActive = fastForward.get(),
                            rewindAvailableFrames = rewindFramesState.intValue,
                            raSession = raSessionState.value,
                            raHardcoreActive = raHardcoreActiveState.value,
                            raRichPresence = raRichPresenceState.value,
                            raPrimedIds = raPrimedMapState.value.keys,
                            raMeasuredMap = raMeasuredMapState.value,
                            linkStatus = linkStatusState.value,
                            onResume = { setPaused(false) },
                            onQuickSave = { slot -> saveStateSlot(slot) },
                            onQuickLoad = { slot -> loadStateSlot(slot) },
                            onSaveSlot = { slot -> saveStateSlot(slot) },
                            onLoadSlot = { slot -> loadStateSlot(slot) },
                            onRewindStep = { performRewindStep() },
                            onToggleFastForward = {
                                val next = !fastForward.get()
                                applyFastForwardState(next)
                            },
                            onToggleHardcoreMode = { targetHc -> requestRaModeSwitch(targetHc) },
                            onHardcoreBlocked = { msg -> showToast(msg) },
                            onOpenSkinPicker = { showSkinPickerState.value = true },
                            onOpenOverlayPicker = { showOverlayPickerState.value = true },
                            onOpenLayoutEditor = {
                                val intent = Intent(this@EmulatorActivity, LayoutEditorActivity::class.java).apply {
                                    putExtra("system", activeSystem.name)
                                }
                                startActivity(intent)
                            },
                            onOpenRamFinder = {
                                if (raHardcoreActive.get()) {
                                    showToast(getString(R.string.ra_hardcore_blocked_ram_finder))
                                } else {
                                    showRamFinderState.value = true
                                }
                            },
                            onOpenMultiplayer = { showMultiplayerState.value = true },
                            onOpenRaAccount = { showRaAccountState.value = true },
                            onDiscSwapNext = if (activeSystem == ConsoleSystem.GAMECUBE || activeSystem == ConsoleSystem.PANASONIC_Q) {
                                {
                                    coreLock.withLock {
                                        if (nativeHandle != 0L) NativeCore.nativeDiscSwapNext(nativeHandle)
                                    }
                                    showToast(getString(R.string.action_disc_swap))
                                    setPaused(false)
                                }
                            } else null,
                            onInsertCoin = if (activeSystem == ConsoleSystem.TRIFORCE || activeSystem == ConsoleSystem.WII_BASED) {
                                {
                                    coreLock.withLock {
                                        if (nativeHandle != 0L) NativeCore.nativeInsertCoin(nativeHandle, 0)
                                    }
                                    showToast(getString(R.string.action_coin))
                                    setPaused(false)
                                }
                            } else null,
                            onPressService = if (activeSystem == ConsoleSystem.TRIFORCE || activeSystem == ConsoleSystem.WII_BASED) {
                                {
                                    coreLock.withLock {
                                        if (nativeHandle != 0L) NativeCore.nativePressService(nativeHandle)
                                    }
                                    showToast(getString(R.string.action_service))
                                    setPaused(false)
                                }
                            } else null,
                            onPressTest = if (activeSystem == ConsoleSystem.TRIFORCE || activeSystem == ConsoleSystem.WII_BASED) {
                                {
                                    coreLock.withLock {
                                        if (nativeHandle != 0L) NativeCore.nativePressTest(nativeHandle)
                                    }
                                    showToast(getString(R.string.action_test))
                                    setPaused(false)
                                }
                            } else null,
                            onConfigApplied = { applyCoreConfig() },
                            onCheatsUpdated = { list -> applyCheats(list) },
                            onApplySoftPatch = {
                                if (raHardcoreActive.get()) {
                                    showToast(getString(R.string.ra_hardcore_blocked_patch))
                                } else {
                                    patchPickerLauncher.launch(arrayOf("*/*"))
                                }
                            },
                            onTakeScreenshot = { captureScreenshot() },
                            onOpenSettings = {
                                startActivity(
                                    Intent(this@EmulatorActivity, SettingsActivity::class.java).apply {
                                        putExtra("in_game", true)
                                    }
                                )
                            },
                            onReset = {
                                coreLock.withLock {
                                    if (nativeHandle != 0L) {
                                        NativeCore.nativeReset(nativeHandle)
                                        NativeCore.raReset(nativeHandle)
                                    }
                                }
                                raPrimedMapState.value = emptyMap()
                                raMeasuredMapState.value = emptyMap()
                                raActiveLeaderboardState.value = null
                                setPaused(false)
                            },
                            onExit = {
                                performAutoSaveIfConfigured(force = true)
                                flushSram()
                                finish()
                            },
                            liveFrameBitmap = livePauseFrameState.value,
                        )
                    }

                    if (showMultiplayerState.value) {
                        MultiplayerDialog(
                            nativeHandle = nativeHandle,
                            romTitle = rom.displayTitle,
                            onConfigChanged = { applyCoreConfig() },
                            onDismiss = { showMultiplayerState.value = false },
                        )
                    }

                    if (showSkinPickerState.value) {
                        ConsoleSkinPickerDialog(
                            initialSystem = activeSystem,
                            onDismiss = { showSkinPickerState.value = false },
                        )
                    }

                    if (showOverlayPickerState.value) {
                        OverlayPickerDialog(
                            initialSystem = activeSystem,
                            liveFrameBitmap = livePauseFrameState.value,
                            onShaderChanged = { sys, path ->
                                if (sys == activeSystem) {
                                    NativeCore.nativeSetRetroArchShader(path)
                                    requestVideoRender()
                                }
                            },
                            onDismiss = { showOverlayPickerState.value = false },
                        )
                    }

                    if (showRamFinderState.value) {
                        val romKey = remember(rom) { RomRepository.getRomStorageKey(rom) }
                        RamCheatFinderDialog(
                            system = activeSystem,
                            onResetSearch = { region, size ->
                                coreLock.withLock {
                                    if (nativeHandle != 0L) NativeCore.nativeMemSearchReset(nativeHandle, region, size) else 0
                                }
                            },
                            onFilterSearch = { op, target ->
                                coreLock.withLock {
                                    if (nativeHandle != 0L) NativeCore.nativeMemSearchFilter(nativeHandle, op, target) else 0
                                }
                            },
                            onFetchResults = {
                                coreLock.withLock {
                                    if (nativeHandle == 0L) emptyList() else {
                                        val addrs = IntArray(64)
                                        val vals = IntArray(64)
                                        val n = NativeCore.nativeMemSearchGetResults(nativeHandle, addrs, vals)
                                        (0 until n).map { idx -> RamSearchHit(addrs[idx], vals[idx]) }
                                    }
                                }
                            },
                            onWriteValue = { region, offset, value, size ->
                                coreLock.withLock {
                                    nativeHandle != 0L && NativeCore.nativeWriteMemory(nativeHandle, region, offset, value, size) == 0
                                }
                            },
                            onAddAsCheat = { name, code ->
                                val cur = GcwPrefs.getCheatsForRom(romKey)
                                val next = cur + CheatItem(UUID.randomUUID().toString(), name, code, true)
                                GcwPrefs.saveCheatsForRom(romKey, next)
                                applyCheats(next)
                            },
                            onDismiss = { showRamFinderState.value = false },
                        )
                    }

                    if (showRaAccountState.value) {
                        RetroAchievementsAccountDialog(
                            onHardcoreChanged = { wantsHardcore ->
                                if (raSessionState.value != null || RetroAchievementsClient.isLoggedIn()) {
                                    requestRaModeSwitch(wantsHardcore)
                                } else {
                                    GcwPrefs.setRaHardcore(wantsHardcore)
                                    if (wantsHardcore) GcwPrefs.setRaRichPresence(true)
                                }
                            },
                            onDismiss = {
                                showRaAccountState.value = false
                                refreshRaSessionAsync()
                            },
                        )
                    }

                    if (showSwitchToHardcoreDialogState.value) {
                        RaSwitchToHardcoreConfirmDialog(
                            onConfirm = {
                                showSwitchToHardcoreDialogState.value = false
                                executeSwitchToHardcore()
                            },
                            onDismiss = {
                                showSwitchToHardcoreDialogState.value = false
                                GcwPrefs.setRaHardcore(false)
                            },
                        )
                    }
                }
            }
        }

        bootNativeCore(rom)
    }

    private fun ensureGlView(): GLSurfaceView = glView ?: createGlSurfaceView().also { glView = it }

    private fun ensureVkView(): SurfaceView = vkView ?: createVulkanSurfaceView().also { vkView = it }

    private fun createGlSurfaceView(): GLSurfaceView = GLSurfaceView(this).apply {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                NativeCore.nativeGlesInit(shaderSource)
                val playable = ShaderRepository.resolvePlayableSlangpPath(
                    this@EmulatorActivity,
                    GcwPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
                )
                NativeCore.nativeSetRetroArchShader(playable)
                syncPostProcessConfig()
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                glSurfaceW = width.coerceAtLeast(1)
                glSurfaceH = height.coerceAtLeast(1)
                syncViewportForSurface(glSurfaceW, glSurfaceH)
                NativeCore.nativeGlesResize(glSurfaceW, glSurfaceH)
                updateSurfaceFrameRateHint(GcwPrefs.coreConfigState.value.frameGenerationEnabled)
            }

            override fun onDrawFrame(gl: GL10?) {
                val h = nativeHandle
                if (h == 0L) return
                val cfg = GcwPrefs.coreConfigState.value
                val overlayProf = GcwPrefs.getOverlayProfile(activeSystem)
                val displayMode = romFilterOverrideState.intValue.takeIf { it >= 0 } ?: overlayProf.shaderOverlay
                val ghosting = 0f
                val ccStrength = if (cfg.colorCorrectionMode == NativeCore.CC_DISABLED) 0f else 1f
                val isGray = false
                val effectiveAspect = romAspectOverrideState.intValue.takeIf { it >= 0 } ?: cfg.aspectMode
                val intScale = effectiveAspect == 1
                coreLock.withLock {
                    NativeCore.nativeGlesRender(
                        h, glVpX, glVpY, glVpW, glVpH,
                        displayMode, ghosting, ccStrength, isGray, intScale,
                    )
                }
            }
        })
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }

    private fun createVulkanSurfaceView(): SurfaceView = SurfaceView(this).apply {
        holder.addCallback(object : SurfaceHolder.Callback {
            private fun tryInitVulkanSurface(holder: SurfaceHolder, fallbackOnFail: Boolean) {
                val driverPath = GcwPrefs.coreConfigState.value.customVulkanDriverPath
                val ok = vkLock.withLock {
                    NativeCore.nativeVkInit(
                        holder.surface,
                        driverPath,
                        applicationInfo.nativeLibraryDir,
                        cacheDir.absolutePath,
                    )
                }
                if (ok) {
                    vkRenderFailures.set(0)
                    vulkanReady.set(true)
                    activeBackendLabelState.value = "Vulkan"
                    val playable = ShaderRepository.resolvePlayableSlangpPath(
                        this@EmulatorActivity,
                        GcwPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
                    )
                    NativeCore.nativeSetRetroArchShader(playable)
                    syncPostProcessConfig()
                    pendingVkRender.set(true)
                    refreshTelemetryAsync(true)
                } else if (fallbackOnFail) {
                    vkRenderFailures.set(0)
                    vulkanReady.set(false)
                    useVulkanState.value = false
                    activeBackendLabelState.value = "GLES"
                    glView?.onResume()
                    showToast(getString(R.string.toast_vulkan_fallback))
                    refreshTelemetryAsync(false)
                }
            }

            override fun surfaceCreated(holder: SurfaceHolder) {
                val frame = holder.surfaceFrame
                if (frame != null && frame.width() > 0 && frame.height() > 0) {
                    tryInitVulkanSurface(holder, fallbackOnFail = false)
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                glSurfaceW = width.coerceAtLeast(1)
                glSurfaceH = height.coerceAtLeast(1)
                syncViewportForSurface(glSurfaceW, glSurfaceH)
                refreshDisplayHz()
        refreshConnectedGamepadState()
        inputHelper.refresh(this@EmulatorActivity)
                if (!vulkanReady.get() && useVulkanState.value && width > 0 && height > 0) {
                    tryInitVulkanSurface(holder, fallbackOnFail = true)
                }
                if (vulkanReady.get()) {
                    vkLock.withLock { NativeCore.nativeVkResize(glSurfaceW, glSurfaceH) }
                    updateSurfaceFrameRateHint(GcwPrefs.coreConfigState.value.frameGenerationEnabled)
                    pendingVkRender.set(true)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                vulkanReady.set(false)
                vkLock.withLock { NativeCore.nativeVkSuspendSurface() }
            }
        })
    }


    private fun syncViewportForSurface(width: Int, height: Int) {
        val cw = width.coerceAtLeast(1)
        val ch = height.coerceAtLeast(1)
        val isLand = cw > ch
        val cfg = GcwPrefs.coreConfigState.value
        val ov = GcwPrefs.getOverlayProfile(activeSystem)
        val activeScreen = if (isLand) ov.landscapeScreen else ov.portraitScreen
        val skinKey = GcwPrefs.getSkinKey(activeSystem)
        val skinId = if (cfg.consoleSkinEnabled) com.stormgcw.emulator.ui.emulator.skin.GcwSkinId.fromKey(skinKey, activeSystem) else com.stormgcw.emulator.ui.emulator.skin.GcwSkinId.NONE
        val rect = com.stormgcw.emulator.ui.emulator.skin.computeGameViewportRect(
            containerW = cw,
            containerH = ch,
            skinId = skinId,
            aspectMode = romAspectOverrideState.intValue.takeIf { it >= 0 } ?: cfg.aspectMode,
            nativeW = videoWidthState.intValue,
            nativeH = videoHeightState.intValue,
            customScreen = activeScreen,
            system = activeSystem,
            widescreen169 = (activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED || cfg.widescreen169),
        )
        glVpX = kotlin.math.round(rect.left).toInt()
        glVpY = kotlin.math.round(ch - rect.bottom).toInt().coerceAtLeast(0)
        vkVpY = kotlin.math.round(rect.top).toInt().coerceAtLeast(0)
        glVpW = kotlin.math.round(rect.width).toInt().coerceAtLeast(1)
        glVpH = kotlin.math.round(rect.height).toInt().coerceAtLeast(1)
    }

    private fun refreshDisplayHz(): Float {
        val hz = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.refreshRate ?: 60f
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay?.refreshRate ?: 60f
            }
        }.getOrDefault(60f)
        displayRefreshHz = hz
        return hz
    }

    private fun refreshTelemetryAsync(@Suppress("UNUSED_PARAMETER") expectVulkan: Boolean) {
        activityScope.launch(Dispatchers.IO) {
            val tel = com.stormgcw.emulator.vulkandriver.VulkanDriverRepository.readGraphicsTelemetry(this@EmulatorActivity)
            val vkLabel = tel.vulkanDeviceApi.ifBlank { tel.vulkanInstanceApi }.let { ver ->
                if (ver.isNotBlank()) "Vulkan $ver" else "Vulkan"
            }
            val glesLabel = if (tel.glesVersion.isNotBlank()) "GLES ${tel.glesVersion}" else "GLES"
            withContext(Dispatchers.Main) {
                activeBackendLabelState.value = if (useVulkanState.value) vkLabel else glesLabel
            }
        }
    }

    private fun fallbackToOpenGlFromVulkan() {
        vulkanReady.set(false)
        vkRenderFailures.set(0)
        vkLock.withLock { NativeCore.nativeVkDestroy() }
        runOnUiThread {
            if (useVulkanState.value) {
                useVulkanState.value = false
                activeBackendLabelState.value = "GLES"
                glView?.let { gl -> gl.post { gl.onResume() } }
                showToast(getString(R.string.toast_vulkan_fallback))
                refreshTelemetryAsync(false)
            }
        }
    }

    private fun renderVulkanFrame() {
        if (!vulkanReady.get() || nativeHandle == 0L) return
        val cfg = GcwPrefs.coreConfigState.value
        val overlayProf = GcwPrefs.getOverlayProfile(activeSystem)
        val displayMode = romFilterOverrideState.intValue.takeIf { it >= 0 } ?: overlayProf.shaderOverlay
        val ghosting = 0f
        val ccStrength = if (cfg.colorCorrectionMode == NativeCore.CC_DISABLED) 0f else 1f
        val isGray = false
        val effectiveAspect = romAspectOverrideState.intValue.takeIf { it >= 0 } ?: cfg.aspectMode
        val intScale = effectiveAspect == 1
        var rendered = true
        vkLock.withLock {
            if (vulkanReady.get()) {
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        rendered = NativeCore.nativeVkRender(
                            nativeHandle,
                            glVpX,
                            vkVpY,
                            glVpW,
                            glVpH,
                            displayMode,
                            activeRotationDeg,
                            ghosting,
                            ccStrength,
                            isGray,
                            intScale,
                        )
                    }
                }
            }
        }
        if (rendered) {
            vkRenderFailures.set(0)
        } else if (vkRenderFailures.incrementAndGet() >= 45) {
            fallbackToOpenGlFromVulkan()
        }
    }

    private fun requestVideoRender() {
        if (useVulkanState.value) {
            if (Thread.currentThread() === emuThread) {
                renderVulkanFrame()
            } else {
                pendingVkRender.set(true)
            }
        } else {
            glView?.requestRender()
        }
    }

    private fun bootNativeCore(rom: RomEntry) {
        isBootCompleted.set(false)
        val seedLoggedIn = RetroAchievementsClient.isLoggedIn()
        val seedHc = seedLoggedIn && GcwPrefs.isRaHardcore()
        lastRaLoggedInState = seedLoggedIn
        raHardcoreActive.set(seedHc)
        raHardcoreActiveState.value = seedHc
        activityScope.launch(Dispatchers.IO) {
            val cachedRom = RomRepository.materializeRomToCache(this@EmulatorActivity, rom)
            if (cachedRom == null) {
                activityScope.launch(Dispatchers.Main) {
                    Toast.makeText(this@EmulatorActivity, getString(R.string.toast_rom_read_error), Toast.LENGTH_LONG).show()
                    finish()
                }
                return@launch
            }

            val patchFile = if (rom.softPatchUri.isNotBlank()) {
                RomRepository.materializeUriToCache(
                    this@EmulatorActivity,
                    Uri.parse(rom.softPatchUri),
                    "patches",
                )
            } else null

            NativeCore.nativeSetCacheDir(cacheDir.absolutePath)
            GcwPrefs.ensureBundledBiosExtracted(this@EmulatorActivity)
            java.io.File(filesDir, "bios").mkdirs()
            java.io.File(filesDir, "storm_user/User/GC").mkdirs()
            java.io.File(filesDir, "storm_user/User/Wii").mkdirs()
            if (useVulkanState.value) {
                var waited = 0
                while (useVulkanState.value && !vulkanReady.get() && waited < 30) {
                    delay(20L)
                    waited++
                }
            }
            val h = globalLifecycleLock.withLock {
                if (activeSessionGen.get() != sessionGen || isFinishing || isDestroyed) 0L
                else NativeCore.nativeCreate()
            }
            if (h == 0L) {
                activityScope.launch(Dispatchers.Main) { finish() }
                return@launch
            }

            val raActiveHardcore = RetroAchievementsClient.isLoggedIn() && RetroAchievementsClient.isHardcore()
            raHardcoreActive.set(raActiveHardcore)
            runOnUiThread { raHardcoreActiveState.value = raActiveHardcore }

            val loadRc = globalLifecycleLock.withLock {
                coreLock.withLock {
                    if (activeSessionGen.get() != sessionGen || isFinishing || isDestroyed) {
                        NativeCore.nativeDestroy(h)
                        return@withLock -99
                    }
                    nativeHandle = h
                    applyCoreConfigLocked(h, rom)
                    val rc = NativeCore.nativeLoadRomFile(h, cachedRom.absolutePath)
                    if (rc != 0) {
                        NativeCore.nativeDestroy(h)
                        nativeHandle = 0L
                        return@withLock rc
                    }
                    0
                }
            }
            if (loadRc != 0) {
                if (loadRc != -99) {
                    val headHex = runCatching {
                        java.io.FileInputStream(cachedRom).use { fis ->
                            val b = ByteArray(16)
                            val n = fis.read(b)
                            if (n > 0) b.take(n).joinToString("") { "%02x".format(it) } else "empty"
                        }
                    }.getOrDefault("err")
                    android.util.Log.e(
                        "StormGcwBoot",
                        "nativeLoadRomFile failed rc=$loadRc file=${cachedRom.absolutePath} size=${cachedRom.length()} head=$headHex",
                    )
                    activityScope.launch(Dispatchers.Main) {
                        Toast.makeText(this@EmulatorActivity, getString(R.string.toast_core_start_fail), Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                return@launch
            }

            coreLock.withLock {
                if (nativeHandle != h) return@launch

                if (patchFile != null) {
                    NativeCore.nativeApplyPatchFile(h, patchFile.absolutePath)
                }

                val sramFile = RomRepository.getSramFile(this@EmulatorActivity, rom)
                if (sramFile.exists() && sramFile.length() > 0L) {
                    NativeCore.nativeLoadSramFile(h, sramFile.absolutePath)
                }

                val wh = IntArray(2)
                val nativeFps = NativeCore.nativeGetVideoInfo(h, wh)
                if (wh[0] > 0 && wh[1] > 0) {
                    videoWidthState.intValue = wh[0]
                    videoHeightState.intValue = wh[1]
                }
                if (nativeFps in 30f..120f) {
                    targetFrameDurationNs = (1_000_000_000.0 / nativeFps.toDouble()).toLong()
                } else {
                    targetFrameDurationNs = FRAME_DURATION_NS
                }

                NativeCore.getRomInfo(h)?.let { info ->
                    val coreName = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
                    activeCoreLabelState.value = coreName
                    RetroAchievementsClient.currentCoreName = coreName
                }

                // Sync Hardcore gatekeeper BEFORE running any frames (never load save states or cheats in Hardcore)
                NativeCore.setHardcoreMode(h, raActiveHardcore)
                if (raActiveHardcore) {
                    NativeCore.nativeCheatsClear(h)
                } else {
                    val cheats = GcwPrefs.getCheatsForRom(RomRepository.getRomStorageKey(rom))
                    applyCheatsLocked(h, cheats)
                }

                val bootPg = perGameConfigState.value
                val effBootLatency = if (bootPg.audioLatencyMsOverride > 0) bootPg.audioLatencyMsOverride else GcwPrefs.coreConfigState.value.audioLatencyMs
                val effBootPanorama = if (bootPg.audioStereoPanoramaOverride >= 0) bootPg.audioStereoPanoramaOverride else GcwPrefs.coreConfigState.value.audioStereoPanorama
                val effBootMuted = when (bootPg.audioMutedOverride) {
                    0 -> true
                    1 -> false
                    else -> GcwPrefs.coreConfigState.value.audioMuted
                }
                NativeCore.nativeSetAudioLatencyMs(h, effBootLatency)
                NativeCore.nativeSetAudioStereoPanorama(h, effBootPanorama)
                NativeCore.nativeAudioStart(h)
                if (effBootMuted) {
                    NativeCore.nativeAudioPause(true)
                }
                val bootCfg = GcwPrefs.coreConfigState.value
                lastPeriodicSaveMs = System.currentTimeMillis()
                autoSavedOnExit.set(false)
                if (bootCfg.autoLoadOnStart && !raActiveHardcore) {
                    val autoFile = RomRepository.getStateFile(this@EmulatorActivity, rom, 0)
                    if (autoFile.exists() && autoFile.length() > 0L) {
                        if (NativeCore.nativeLoadStateFile(h, autoFile.absolutePath) == 0) {
                            requestVideoRender()
                        }
                    }
                }
            }

            sessionStartMs = System.currentTimeMillis()
            syncPostProcessConfig()
            startEmulationLoop()
                isBootCompleted.set(true)

            // Lookup RetroAchievements & activate live rcheevos runtime if signed in
            lastRaLoggedInState = RetroAchievementsClient.isLoggedIn()
            if (lastRaLoggedInState) {
                val loadedHash = coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.raGetLoadedRomHash(nativeHandle) else null
                }
                val raHash = loadedHash?.takeIf { it.isNotBlank() }
                    ?: NativeCore.nativeComputeRaHash(cachedRom.absolutePath, rom.platform)
                if (!raHash.isNullOrBlank()) {
                    activeRaHash = raHash
                    val session = RetroAchievementsClient.lookupGameSession(raHash)
                    if (session != null) {
                        raSessionState.value = session
                        val activeHc = raHardcoreActive.get()
                        RetroAchievementsClient.startSession(session.gameId, raHash, activeHc)
                        coreLock.withLock {
                            if (nativeHandle != 0L) {
                                activateRaRuntimeLocked(nativeHandle, session, activeHc)
                            }
                        }
                        showRaStartupBanner(session, activeHc)
                        startRaLoops()
                    }
                }
            }
        }
    }

    private fun refreshRaSessionAsync() {
        val rom = romEntry ?: return
        if (!RetroAchievementsClient.isLoggedIn()) {
            raPollJob?.cancel()
            raPingJob?.cancel()
            raSessionState.value = null
            if (raHardcoreActive.get()) {
                raHardcoreActive.set(false)
                runOnUiThread { raHardcoreActiveState.value = false }
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.setHardcoreMode(nativeHandle, false)
                        NativeCore.raClearAll(nativeHandle)
                    }
                }
            }
            return
        }
        activityScope.launch(Dispatchers.IO) {
            val loadedHash = coreLock.withLock {
                if (nativeHandle != 0L) NativeCore.raGetLoadedRomHash(nativeHandle) else null
            }
            val raHash = loadedHash?.takeIf { it.isNotBlank() }
                ?: RomRepository.materializeRomToCache(this@EmulatorActivity, rom)?.let { cachedRom ->
                    NativeCore.nativeComputeRaHash(cachedRom.absolutePath, rom.platform)
                }
                ?: return@launch
            activeRaHash = raHash
            val session = RetroAchievementsClient.lookupGameSession(raHash) ?: return@launch
            val wasNull = raSessionState.value == null
            raSessionState.value = session
            if (wasNull) {
                val activeHc = RetroAchievementsClient.isHardcore()
                raHardcoreActive.set(activeHc)
                runOnUiThread { raHardcoreActiveState.value = activeHc }
                RetroAchievementsClient.startSession(session.gameId, raHash, activeHc)
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.setHardcoreMode(nativeHandle, activeHc)
                        applyCoreConfigLocked(nativeHandle, rom)
                        if (activeHc) NativeCore.nativeCheatsClear(nativeHandle)
                        activateRaRuntimeLocked(nativeHandle, session, activeHc)
                    }
                }
                showRaStartupBanner(session, activeHc)
                startRaLoops()
            }
        }
    }

    private fun sleepUntilNs(targetNs: Long, thermalThrottle: Boolean) {
        var remainingNs = targetNs - System.nanoTime()
        if (remainingNs <= 0L) return
        if (thermalThrottle) {
            LockSupport.parkNanos(remainingNs)
            return
        }
        if (remainingNs > 2_000_000L) {
            LockSupport.parkNanos(remainingNs - 1_500_000L)
        }
        while (isRunning.get() && !isPaused.get()) {
            remainingNs = targetNs - System.nanoTime()
            if (remainingNs <= 0L) break
            if (remainingNs > 400_000L) {
                Thread.yield()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Thread.onSpinWait()
            } else {
                Thread.yield()
            }
        }
    }

    @Volatile private var lastHintedFrameRate: Float = -1f

    private fun updateSurfaceFrameRateHint(frameGenEnabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || displayRefreshHz < 75f) return
        val targetRate = if (frameGenEnabled) 120f else 60f
        if (lastHintedFrameRate == targetRate) return
        runOnUiThread {
            val activeSurface = if (useVulkanState.value) {
                vkView?.holder?.surface
            } else {
                glView?.holder?.surface
            }
            if (activeSurface != null && activeSurface.isValid) {
                runCatching {
                    activeSurface.setFrameRate(targetRate, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                    lastHintedFrameRate = targetRate
                }
            }
        }
    }

    private fun syncPostProcessConfig() {
        val cfg = GcwPrefs.coreConfigState.value
        val overlayProf = GcwPrefs.getOverlayProfile(activeSystem)
        val effectiveFilter = romFilterOverrideState.intValue.takeIf { it >= 0 } ?: overlayProf.shaderOverlay
        val fsrMode = when (effectiveFilter) {
            NativeCore.FILTER_FSR1 -> 1
            NativeCore.FILTER_FSR3 -> 2
            else -> 0
        }
        runCatching {
            NativeCore.nativeSetPostProcess(
                fsrMode,
                cfg.fsrSharpness.coerceIn(0, 100) / 100f,
                cfg.fsrQualityMode.coerceIn(0, 5),
                cfg.frameGenerationEnabled,
            )
        }
        if (!cfg.frameGenerationEnabled) {
            runCatching { NativeCore.nativeSetFrameGenAlpha(0.0f) }
        }
        val dMode = cfg.depth3dMode.coerceIn(0, 3)
        val dStrength = cfg.depth3dStrength.coerceIn(25, 100) / 100f
        runCatching { NativeCore.nativeSetDepth3d(dMode, dStrength) }
        if (dMode != NativeCore.DEPTH_3D_GYRO_PARALLAX) {
            smoothDepthTiltX = 0f
            smoothDepthTiltY = 0f
            hasDepthBaseline = false
            runCatching { NativeCore.nativeSetDepth3dTilt(0f, 0f) }
        }
        if (dMode != activeDepth3dMode) {
            activeDepth3dMode = dMode
            if (isActivityResumed) {
                registerMotionSensorsIfNeeded()
            }
        }
        updateSurfaceFrameRateHint(cfg.frameGenerationEnabled)
    }

    private fun startEmulationLoop() {
        isRunning.set(true)
        emuThread = Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
            NativeCore.nativeSetEmulationThreadTuning(pinBigCores = true, adpfEnabled = true)
            var nextTickNs = System.nanoTime()
            var frameCounter = 0
            var fpsFrameCount = 0
            var fpsLastMs = System.currentTimeMillis()
            var wasRewinding = false
            var lastFastForwardMult = 1.0f
            var ffStepAccum = 0f

            while (isRunning.get()) {
                if (isPaused.get() || nativeHandle == 0L) {
                    if (nativeHandle != 0L && useVulkanState.value && pendingVkRender.compareAndSet(true, false)) {
                        renderVulkanFrame()
                    }
                    try {
                        Thread.sleep(16)
                    } catch (_: InterruptedException) {
                        break
                    }
                    nextTickNs = System.nanoTime()
                    continue
                }

                val ff = fastForward.get()
                val isSlowMo = slowMotion.get() && !ff
                val cfg = GcwPrefs.coreConfigState.value
                val fm = cfg.fastForwardMultiplier
                val ffIsMax = ff && (fm <= 0f || fm >= 10f)
                val ffIsSlow = ff && !ffIsMax && fm < 0.75f
                val mult = when {
                    ffIsMax -> 8
                    ffIsSlow -> 1
                    ff -> {
                        ffStepAccum += fm.coerceIn(1.0f, 6.0f)
                        val s = ffStepAccum.toInt().coerceIn(1, 6)
                        ffStepAccum -= s.toFloat()
                        s.coerceAtLeast(1)
                    }
                    else -> {
                        ffStepAccum = 0f
                        1
                    }
                }
                val isRewindingHeld = rewindHeld.get() && !raHardcoreActive.get()

                if (isRewindingHeld) {
                    if (!wasRewinding) {
                        wasRewinding = true
                        coreLock.withLock {
                            if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, true)
                        }
                        NativeCore.nativeAudioPause(shouldMuteAudio())
                    }
                    val m = cfg.rewindSpeedMultiplier.coerceIn(0.5f, 4.0f)
                    val rwRate = when {
                        m <= 0.55f -> 0.10f
                        m <= 1.05f -> 0.25f
                        m <= 1.55f -> 0.50f
                        m <= 2.05f -> 1.00f
                        m <= 3.05f -> 2.00f
                        else -> 3.50f
                    }
                    val effInterval = cfg.rewindInterval.coerceAtLeast(1).toFloat()
                    val rewindSpeed = rwRate / effInterval
                    var didRewind = false
                    var remainingFrames = 0
                    coreLock.withLock {
                        if (nativeHandle != 0L) {
                            val rc = NativeCore.nativeRewindStepSpeed(nativeHandle, rewindSpeed)
                            remainingFrames = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                            if (rc == 0) {
                                didRewind = true
                                rewindFramesState.intValue = remainingFrames
                            } else {
                                rewindFramesState.intValue = remainingFrames
                            }
                        }
                    }
                    if (didRewind) {
                        requestVideoRender()
                    }
                    if (!didRewind || remainingFrames <= 0) {
                        rewindHeld.set(false)
                        runOnUiThread { rewindHeldState.value = false }
                    }
                    frameCounter++
                    val remainingNs = nextTickNs + targetFrameDurationNs - System.nanoTime()
                    if (remainingNs > 0L) {
                        sleepUntilNs(System.nanoTime() + remainingNs.coerceAtMost(targetFrameDurationNs), isThermalThrottled.get())
                    }
                    nextTickNs = System.nanoTime()
                    continue
                }
                if (wasRewinding) {
                    wasRewinding = false
                    coreLock.withLock {
                        if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, false)
                    }
                    NativeCore.nativeAudioPause(shouldMuteAudio())
                }

                val effFfMult = when {
                    ffIsMax -> 16.0f
                    ffIsSlow || isSlowMo -> 0.5f
                    ff -> fm.coerceIn(1.0f, 6.0f)
                    else -> 1.0f
                }
                if (effFfMult != lastFastForwardMult) {
                    lastFastForwardMult = effFfMult
                    coreLock.withLock {
                        if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, effFfMult)
                    }
                }

                val turboHz = cfg.turboRateHz.coerceIn(5, 30)
                val halfPeriod = (30 / turboHz).coerceAtLeast(1)
                val turboPulse = ((frameCounter / halfPeriod) % 2) == 0
                val p1Keys = inputHelper.getPlayerCombinedKeys(
                    player = 0,
                    touchKeys = touchKeyMask.get(),
                    sensorKeys = sensorKeyMask.get(),
                    turboPulse = turboPulse,
                    touchTurbo = touchTurboMask.get(),
                )
                val p2Keys = inputHelper.getPlayerCombinedKeys(
                    player = 1,
                    touchKeys = 0,
                    sensorKeys = 0,
                    turboPulse = turboPulse,
                    touchTurbo = 0,
                )

                val rumbleStrength = coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.nativeSetPlayerKeys(nativeHandle, 0, p1Keys)
                        NativeCore.nativeSetPlayerKeys(nativeHandle, 1, p2Keys)
                        for (i in 0 until mult) {
                            NativeCore.nativeRunFrame(nativeHandle)
                        }
                        if (!ff && !isSlowMo) NativeCore.nativeGetRumbleStrength(nativeHandle, 0) else 0f
                    } else {
                        0f
                    }
                }
                updateControllerRumble(rumbleStrength)

                val skip = cfg.frameSkip.coerceIn(0, 4)
                val thermalThrottle = isThermalThrottled.get()
                val shouldRender = skip == 0 || (frameCounter % (skip + 1)) == 0
                val canHalfFrameGen = !useVulkanState.value || displayRefreshHz >= 85f
                val frameGenActive = cfg.frameGenerationEnabled && canHalfFrameGen && !ff && !isSlowMo && !thermalThrottle && skip == 0

                if (shouldRender) {
                    pendingVkRender.set(false)
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    requestVideoRender()
                } else if (useVulkanState.value && pendingVkRender.compareAndSet(true, false)) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    renderVulkanFrame()
                } else if (!frameGenActive) {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                }

                frameCounter++
                fpsFrameCount++
                val nowFpsMs = System.currentTimeMillis()
                val elapsedFpsMs = nowFpsMs - fpsLastMs
                if (elapsedFpsMs >= 500L) {
                    val measured = ((fpsFrameCount * 1000L) / elapsedFpsMs).toInt().coerceAtLeast(0)
                    fpsValueState.intValue = measured
                    fpsFrameCount = 0
                    fpsLastMs = nowFpsMs
                }
                if (frameCounter % 300 == 0) {
                    flushSramIfDirty()
                    performAutoSaveIfConfigured(force = false)
                }

                val stepDurationNs = if (isSlowMo || ffIsSlow) targetFrameDurationNs * 2L else targetFrameDurationNs
                if (!ffIsMax) {
                    nextTickNs += stepDurationNs
                    val remainingBefore = nextTickNs - System.nanoTime()
                    if (remainingBefore < -stepDurationNs * 4) {
                        nextTickNs = System.nanoTime()
                    } else if (remainingBefore > 0L) {
                        if (frameGenActive) {
                            val midTickNs = nextTickNs - (stepDurationNs / 2L)
                            sleepUntilNs(midTickNs, thermalThrottle)
                            if (isRunning.get() && !isPaused.get() && !fastForward.get()) {
                                NativeCore.nativeSetFrameGenAlpha(0.5f)
                                requestVideoRender()
                            }
                        }
                        sleepUntilNs(nextTickNs, thermalThrottle)
                    }
                } else {
                    NativeCore.nativeSetFrameGenAlpha(0.0f)
                    nextTickNs = System.nanoTime()
                }
            }
        }, "StormGcwEmuThread").apply { start() }
    }

    private fun updateControllerRumble(strength: Float) {
        val vib = vibrator ?: return
        val enabled = GcwPrefs.getOverlayProfile(activeSystem).hapticsEnabled
        if (!enabled || strength <= 0.05f) {
            if (lastRumbleTimeMs != 0L) {
                lastRumbleTimeMs = 0L
                runCatching { vib.cancel() }
            }
            return
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastRumbleTimeMs < 48L) return
        lastRumbleTimeMs = nowMs
        runCatching {
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = (strength.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(1, 255)
                vib.vibrate(VibrationEffect.createOneShot(60L, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(50L)
            }
        }
    }

    private fun applyCoreConfig() {
        val rom = romEntry ?: return
        refreshRomOverrides()
        coreLock.withLock {
            if (nativeHandle != 0L) applyCoreConfigLocked(nativeHandle, rom)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        syncPostProcessConfig()
        requestVideoRender()
    }

    private fun applyCoreConfigLocked(h: Long, @Suppress("UNUSED_PARAMETER") rom: RomEntry) {
        val cfg = GcwPrefs.coreConfigState.value
        val overlayProf = GcwPrefs.getOverlayProfile(activeSystem)
        val pg = perGameConfigState.value
        val effFilter = romFilterOverrideState.intValue.takeIf { it >= 0 } ?: overlayProf.shaderOverlay
        val hc = raHardcoreActive.get()
        val thermalThrottle = isThermalThrottled.get()
        val effRunAhead = if (thermalThrottle) 0 else cfg.runAheadFrames
        val effRewindEnabled = if (hc) false else cfg.rewindEnabled
        val effCompilerMode = when {
            pg.compilerModeOverride >= 0 -> pg.compilerModeOverride
            cfg.enableStormCompiler -> cfg.stormCompilerMode
            else -> NativeCore.COMPILER_ACCURACY
        }
        val effCpuCore = if (pg.cpuCoreOverride >= 0) pg.cpuCoreOverride else cfg.cpuCore
        val effResScale = if (thermalThrottle) 1 else if (pg.resolutionScaleOverride in 1..4) pg.resolutionScaleOverride else cfg.resolutionScale
        val effLatency = if (pg.audioLatencyMsOverride > 0) pg.audioLatencyMsOverride else cfg.audioLatencyMs
        val effPanorama = if (pg.audioStereoPanoramaOverride >= 0) pg.audioStereoPanoramaOverride else cfg.audioStereoPanorama
        val effBiosDir = cfg.biosDir.ifBlank { java.io.File(filesDir, "bios").absolutePath }
        val effSaveDir = java.io.File(filesDir, "storm_user").apply { mkdirs() }.absolutePath
        val effCtrl1 = if (cfg.wiimoteControllerMode != NativeCore.CTRL_AUTO) {
            cfg.wiimoteControllerMode
        } else {
            overlayProf.wiimoteControllerMode
        }
        val effFsrMode = when (effFilter) {
            NativeCore.FILTER_FSR1 -> 1
            NativeCore.FILTER_FSR3 -> 2
            else -> 0
        }

        NativeCore.nativeSetConfig(
            h,
            effCompilerMode,
            cfg.regionMode,
            effCpuCore,
            effResScale,
            cfg.dualCore,
            cfg.fastDiscSpeed,
            cfg.skipGcBios,
            cfg.widescreen169,
            cfg.progressiveScan,
            cfg.wiiLanguage,
            cfg.sensorBarTop,
            effCtrl1,
            NativeCore.CTRL_AUTO,
            NativeCore.CTRL_AUTO,
            NativeCore.CTRL_AUTO,
            effFsrMode,
            cfg.fsrQualityMode,
            effBiosDir,
            effSaveDir,
            cfg.colorCorrectionMode,
            effFilter,
            cfg.audioHighpassMode,
            cfg.audioInterpMode,
            cfg.channelVolumes.toFloatArray(),
            cfg.masterVolume,
            effRunAhead,
            effRewindEnabled,
            cfg.rewindBufferMb,
            cfg.rewindInterval,
            cfg.dynamicRateControl,
            cfg.drcMaxSkew,
            GcwPrefs.getEffectiveOptimizationProfile(),
        )
        NativeCore.nativeSetUpscale(
            h,
            effResScale,
            if (thermalThrottle) NativeCore.UPSCALE_NONE else cfg.upscaleMode,
        )
        NativeCore.nativeSetAudioLatencyMs(h, effLatency)
        NativeCore.nativeSetAudioStereoPanorama(h, effPanorama)
        NativeCore.nativeSetPerformance(h, if (hc) 100 else cfg.cpuOverclockPct, cfg.frameSkip)
        val wh = IntArray(2)
        val nativeFps = NativeCore.nativeGetVideoInfo(h, wh)
        if (nativeFps in 30f..120f) {
            targetFrameDurationNs = (1_000_000_000.0 / nativeFps.toDouble()).toLong()
        }
        NativeCore.getRomInfo(h)?.let { info ->
            val coreName = info.activeCore.ifBlank { NativeCore.CORE_BRAND_NAME }
            activeCoreLabelState.value = coreName
            RetroAchievementsClient.currentCoreName = coreName
        }
    }

    private fun refreshLinkStatus(): LinkStatusInfo {
        val st = LinkStatusInfo()
        linkStatusState.value = st
        return st
    }

    private fun applyCheats(cheats: List<CheatItem>) {
        if (raHardcoreActive.get()) {
            coreLock.withLock {
                if (nativeHandle != 0L) NativeCore.nativeCheatsClear(nativeHandle)
            }
            showToast(getString(R.string.ra_hardcore_blocked_cheats))
            return
        }
        coreLock.withLock {
            if (nativeHandle != 0L) applyCheatsLocked(nativeHandle, cheats)
        }
    }

    private fun applyCheatsLocked(h: Long, cheats: List<CheatItem>) {
        NativeCore.nativeCheatsClear(h)
        cheats.forEach { c ->
            if (c.enabled) {
                c.code.split(Regex("\r?\n"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { line ->
                        NativeCore.nativeCheatAdd(h, c.name, line, true)
                    }
            }
        }
    }

    private fun saveStateSlot(slot: Int) {
        val rom = romEntry ?: return
        val file = RomRepository.getStateFile(this, rom, slot)
        val thumbFile = RomRepository.getStateThumbFile(this, rom, slot)
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val rc = NativeCore.nativeSaveStateFile(nativeHandle, file.absolutePath)
            if (rc == 0) {
                val progFile = java.io.File("${file.absolutePath}.raprog")
                if (raSessionState.value != null) {
                    val progBytes = NativeCore.raSerializeProgress(nativeHandle)
                    if (progBytes != null && progBytes.isNotEmpty()) {
                        runCatching { progFile.writeBytes(progBytes) }
                    } else if (progFile.exists()) {
                        progFile.delete()
                    }
                }
                val wh = IntArray(2)
                NativeCore.nativeGetVideoInfo(nativeHandle, wh)
                val w = wh[0].coerceAtLeast(160)
                val h = wh[1].coerceAtLeast(144)
                val px = IntArray(w * h)
                if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) == 0) {
                    for (i in px.indices) {
                        val v = px[i]
                        val r = v and 0xFF
                        val g = (v ushr 8) and 0xFF
                        val b = (v ushr 16) and 0xFF
                        px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.setPixels(px, 0, w, 0, 0, w, h)
                    runCatching {
                        FileOutputStream(thumbFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                    }
                    bmp.recycle()
                }
                showToast(if (slot == 0) getString(R.string.toast_quicksave_ok) else getString(R.string.toast_slot_saved_fmt, slot))
            }
        }
    }

    private fun captureLiveFrameBitmap(): Bitmap? {
        return coreLock.withLock {
            if (nativeHandle == 0L) return@withLock null
            val wh = IntArray(2)
            NativeCore.nativeGetVideoInfo(nativeHandle, wh)
            val w = wh[0].coerceAtLeast(160)
            val h = wh[1].coerceAtLeast(144)
            val px = IntArray(w * h)
            if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) != 0) {
                return@withLock null
            }
            for (i in px.indices) {
                val v = px[i]
                val r = v and 0xFF
                val g = (v ushr 8) and 0xFF
                val b = (v ushr 16) and 0xFF
                px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            runCatching {
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(px, 0, w, 0, 0, w, h)
                }
            }.getOrNull()
        }
    }

    private fun captureScreenshot() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val wh = IntArray(2)
            NativeCore.nativeGetVideoInfo(nativeHandle, wh)
            val w = wh[0].coerceAtLeast(160)
            val h = wh[1].coerceAtLeast(144)
            val px = IntArray(w * h)
            if (NativeCore.nativeCopyFrame(nativeHandle, px, w, NativeCore.PIXEL_FORMAT_RGBA8888) == 0) {
                for (i in px.indices) {
                    val v = px[i]
                    val r = v and 0xFF
                    val g = (v ushr 8) and 0xFF
                    val b = (v ushr 16) and 0xFF
                    px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.setPixels(px, 0, w, 0, 0, w, h)
                val dir = StormUserStorage.resolveSubdir(this, "screenshots")
                val safeTitle = rom.displayTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "shot" }
                val outFile = java.io.File(dir, "${safeTitle}_${System.currentTimeMillis()}.png")
                val saved = runCatching {
                    FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    true
                }.getOrDefault(false)
                bmp.recycle()
                showToast(if (saved) getString(R.string.toast_screenshot_saved_fmt, outFile.name) else getString(R.string.toast_screenshot_fail))
            }
        }
    }

    private fun applySoftPatchFromUri(uri: Uri) {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_patch))
            return
        }
        val cachePatch = java.io.File(cacheDir, "active_soft_patch_${System.currentTimeMillis()}.patch")
        val copied = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cachePatch).use { output -> input.copyTo(output) }
            }
            cachePatch.exists() && cachePatch.length() > 4L
        }.getOrDefault(false)
        if (!copied) {
            cachePatch.delete()
            showToast(getString(R.string.toast_patch_read_fail))
            return
        }
        val rc = coreLock.withLock {
            if (nativeHandle == 0L) -1 else NativeCore.nativeApplyPatchFile(nativeHandle, cachePatch.absolutePath)
        }
        cachePatch.delete()
        if (rc == 0) {
            setPaused(false)
            showToast(getString(R.string.toast_patch_applied))
        } else {
            showToast(getString(R.string.toast_patch_incompatible))
        }
    }

    private fun loadStateSlot(slot: Int) {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_load_state))
            return
        }
        val rom = romEntry ?: return
        val file = RomRepository.getStateFile(this, rom, slot)
        if (!file.exists()) {
            showToast(getString(R.string.toast_slot_empty_fmt, slot))
            return
        }
        coreLock.withLock {
            if (nativeHandle == 0L) return
            val rc = NativeCore.nativeLoadStateFile(nativeHandle, file.absolutePath)
            if (rc == NativeCore.STORM_ERR_HARDCORE_BLOCKED) {
                showToast(getString(R.string.ra_hardcore_blocked_load_state))
            } else if (rc == 0) {
                val progFile = java.io.File("${file.absolutePath}.raprog")
                if (progFile.exists() && raSessionState.value != null) {
                    runCatching {
                        val bytes = progFile.readBytes()
                        if (bytes.isNotEmpty()) {
                            NativeCore.raDeserializeProgress(nativeHandle, bytes)
                        }
                    }
                }
                requestVideoRender()
                showToast(if (slot == 0) getString(R.string.toast_quickload_ok) else getString(R.string.toast_slot_loaded_fmt, slot))
            }
        }
    }

    private fun performRewindStep() {
        if (raHardcoreActive.get()) {
            showToast(getString(R.string.ra_hardcore_blocked_rewind))
            return
        }
        coreLock.withLock {
            if (nativeHandle == 0L) return
            NativeCore.nativeFlushRewindAudio(nativeHandle)
            val rc = NativeCore.nativeRewindStep(nativeHandle)
            if (rc == NativeCore.STORM_ERR_HARDCORE_BLOCKED) {
                showToast(getString(R.string.ra_hardcore_blocked_rewind))
            } else if (rc == 0) {
                rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                requestVideoRender()
            } else {
                showToast(getString(R.string.toast_rewind_empty))
            }
        }
    }

    private fun shouldMuteAudio(): Boolean {
        val cfg = GcwPrefs.coreConfigState.value
        val pgMuted = when (perGameConfigState.value.audioMutedOverride) {
            0 -> true
            1 -> false
            else -> cfg.audioMuted
        }
        return isPaused.get() || pgMuted || rewindHeld.get() || (fastForward.get() && cfg.muteAudioOnFastForward)
    }

    private fun applyRewindState(enabled: Boolean): Boolean {
        if (enabled && raHardcoreActive.get()) {
            rewindHeld.set(false)
            rewindHeldState.value = false
            showToast(getString(R.string.ra_hardcore_blocked_rewind))
            return false
        }
        if (enabled && fastForward.get()) {
            applyFastForwardState(false)
        }
        if (enabled && nativeHandle != 0L) {
            val avail = coreLock.withLock { NativeCore.nativeRewindAvailableFrames(nativeHandle) }
            if (avail <= 0) {
                rewindHeld.set(false)
                rewindHeldState.value = false
                showToast(getString(R.string.toast_rewind_empty))
                return false
            }
        }
        rewindHeld.set(enabled)
        rewindHeldState.value = enabled
        coreLock.withLock {
            if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, enabled)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        return enabled
    }

    private fun performAutoSaveIfConfigured(force: Boolean) {
        val rom = romEntry ?: return
        if (nativeHandle == 0L || raHardcoreActive.get()) return
        val cfg = GcwPrefs.coreConfigState.value
        val now = System.currentTimeMillis()
        val shouldSave = if (force) {
            cfg.autoSaveOnExit && autoSavedOnExit.compareAndSet(false, true)
        } else {
            val min = cfg.periodicAutoSaveMin
            min > 0 && (now - lastPeriodicSaveMs) >= min * 60_000L
        }
        if (!shouldSave) return
        val autoFile = RomRepository.getStateFile(this, rom, 0)
        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.nativeSaveStateFile(nativeHandle, autoFile.absolutePath)
                lastPeriodicSaveMs = now
            }
        }
    }

    private fun applyFastForwardState(enabled: Boolean): Float {
        if (enabled && rewindHeld.get()) {
            applyRewindState(false)
        }
        fastForward.set(enabled)
        fastForwardState.value = enabled
        val cfg = GcwPrefs.coreConfigState.value
        val rawMult = if (enabled) cfg.fastForwardMultiplier else 1.0f
        val mult = if (raHardcoreActive.get() && rawMult in 0.01f..0.99f) 1.0f else rawMult
        val nativeMult = when {
            !enabled -> 1.0f
            mult <= 0f || mult >= 10.0f -> 16.0f
            mult < 0.75f -> 0.5f
            else -> mult.coerceIn(1.0f, 6.0f)
        }
        coreLock.withLock {
            if (nativeHandle != 0L) NativeCore.nativeSetFastForward(nativeHandle, nativeMult)
        }
        NativeCore.nativeAudioPause(shouldMuteAudio())
        return mult
    }

    private fun togglePauseMenu() {
        setPaused(!showPauseMenuState.value)
    }

    private fun setPaused(paused: Boolean) {
        if (paused && rewindHeld.get()) {
            applyRewindState(false)
        }
        isPaused.set(paused)
        showPauseMenuState.value = paused
        NativeCore.nativeAudioPause(shouldMuteAudio())
        if (paused) {
            coreLock.withLock {
                if (nativeHandle != 0L) {
                    rewindFramesState.intValue = NativeCore.nativeRewindAvailableFrames(nativeHandle)
                }
            }
            livePauseFrameState.value = captureLiveFrameBitmap()
            flushSramIfDirty()
        } else if (!showOverlayPickerState.value) {
            livePauseFrameState.value = null
        }
    }

    private fun pushCombinedKeys(player: Int = -1) {
        coreLock.withLock {
            if (nativeHandle == 0L) return
            if (player < 0 || player == 0) {
                NativeCore.nativeSetPlayerKeys(
                    nativeHandle,
                    0,
                    inputHelper.getPlayerImmediateKeys(0, touchKeyMask.get(), sensorKeyMask.get()),
                )
            }
            if (player < 0 || player == 1) {
                NativeCore.nativeSetPlayerKeys(
                    nativeHandle,
                    1,
                    inputHelper.getPlayerImmediateKeys(1, 0, 0),
                )
            }
        }
    }

    private fun flushSramIfDirty() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle != 0L && NativeCore.nativeIsSramDirty(nativeHandle)) {
                val sramFile = RomRepository.getSramFile(this, rom)
                NativeCore.nativeSaveSramFile(nativeHandle, sramFile.absolutePath)
            }
        }
    }

    private fun flushSram() {
        val rom = romEntry ?: return
        coreLock.withLock {
            if (nativeHandle != 0L) {
                val sramFile = RomRepository.getSramFile(this, rom)
                NativeCore.nativeSaveSramFile(nativeHandle, sramFile.absolutePath)
            }
        }
        if (sessionStartMs > 0L) {
            val deltaSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceAtLeast(0L)
            sessionStartMs = System.currentTimeMillis()
            val list = GcwPrefs.getCachedRoms().map {
                if (it.uriString == rom.uriString) {
                    it.copy(
                        lastPlayedEpochMs = System.currentTimeMillis(),
                        totalPlaySeconds = it.totalPlaySeconds + deltaSec,
                    )
                } else it
            }
            GcwPrefs.saveCachedRoms(list)
        }
    }

    private fun showToast(msg: String) {
        activityScope.launch(Dispatchers.Main) {
            statusToastState.value = msg
            kotlinx.coroutines.delay(1800)
            if (statusToastState.value == msg) statusToastState.value = null
        }
    }

    private fun registerMotionSensorsIfNeeded() {
        val mgr = sensorManager ?: return
        mgr.unregisterListener(this)
        depthUsesRotationVector = false
        hasDepthBaseline = false
        smoothDepthTiltX = 0f
        smoothDepthTiltY = 0f
        val cfg = GcwPrefs.coreConfigState.value
        val wantDepthParallax = cfg.depth3dMode == NativeCore.DEPTH_3D_GYRO_PARALLAX
        val wantWiimoteMotion = cfg.wiimoteGyroEnabled &&
            (activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED)

        val rotSensor = if (wantDepthParallax) {
            mgr.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        } else null
        if (rotSensor != null) {
            depthUsesRotationVector = true
            mgr.registerListener(this, rotSensor, SensorManager.SENSOR_DELAY_GAME)
        }

        if ((wantDepthParallax && !depthUsesRotationVector) || wantWiimoteMotion) {
            mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                mgr.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        if (wantWiimoteMotion) {
            mgr.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
                mgr.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun registerThermalListenerApi29() {
        val pm = powerManager ?: return
        val initialThrottled = pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        if (isThermalThrottled.getAndSet(initialThrottled) != initialThrottled) {
            applyCoreConfig()
        }
        val listener = (thermalListenerObj as? PowerManager.OnThermalStatusChangedListener)
            ?: PowerManager.OnThermalStatusChangedListener { status ->
                val throttle = status >= PowerManager.THERMAL_STATUS_MODERATE
                if (isThermalThrottled.getAndSet(throttle) != throttle) {
                    activityScope.launch(Dispatchers.IO) { applyCoreConfig() }
                }
            }.also { thermalListenerObj = it }
        runCatching { pm.addThermalStatusListener(listener) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun unregisterThermalListenerApi29() {
        val pm = powerManager ?: return
        val listener = thermalListenerObj as? PowerManager.OnThermalStatusChangedListener ?: return
        runCatching { pm.removeThermalStatusListener(listener) }
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        supportActionBar?.hide()
        if (AppOrientationManager.isLocked()) {
            AppOrientationManager.applyToActivity(this)
        }
        AppThemeManager.applyImmersiveFullscreen(this)
        refreshDisplayHz()
        refreshConnectedGamepadState()
        inputHelper.refresh(this@EmulatorActivity)
        val resumeCfg = GcwPrefs.coreConfigState.value
        val vkSupported = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL) ||
            java.io.File("/system/lib64/libvulkan.so").exists() ||
            java.io.File("/system/lib/libvulkan.so").exists() ||
            java.io.File("/vendor/lib64/libvulkan.so").exists()
        val wantVulkanResume = resumeCfg.graphicsBackend == 1 && vkSupported
        val backendChanged = resumeCfg.graphicsBackend != activeGraphicsBackend
        val driverChanged = resumeCfg.customVulkanDriverPath != activeCustomDriverPath
        if (backendChanged || driverChanged) {
            activeGraphicsBackend = resumeCfg.graphicsBackend
            activeCustomDriverPath = resumeCfg.customVulkanDriverPath
            if (wantVulkanResume) {
                if (!useVulkanState.value) {
                    glView?.onPause()
                    useVulkanState.value = true
                    activeBackendLabelState.value = "Vulkan"
                    refreshTelemetryAsync(true)
                } else if (driverChanged) {
                    val surface = vkView?.holder?.surface
                    if (surface != null && surface.isValid) {
                        val ok = vkLock.withLock {
                            NativeCore.nativeVkDestroy()
                            NativeCore.nativeVkInit(
                                surface,
                                resumeCfg.customVulkanDriverPath,
                                applicationInfo.nativeLibraryDir,
                                cacheDir.absolutePath,
                            )
                        }
                        vkRenderFailures.set(0)
                        vulkanReady.set(ok)
                        if (ok) {
                            vkLock.withLock { NativeCore.nativeVkResize(glSurfaceW, glSurfaceH) }
                            pendingVkRender.set(true)
                            refreshTelemetryAsync(true)
                        } else {
                            useVulkanState.value = false
                            activeBackendLabelState.value = "GLES"
                            showToast(getString(R.string.toast_vulkan_fallback))
                            refreshTelemetryAsync(false)
                        }
                    } else {
                        showToast(getString(R.string.toast_vulkan_fallback))
                    }
                }
            } else if (useVulkanState.value) {
                vulkanReady.set(false)
                vkLock.withLock { NativeCore.nativeVkDestroy() }
                useVulkanState.value = false
                activeBackendLabelState.value = "GLES"
                refreshTelemetryAsync(false)
            }
        }
        if (!useVulkanState.value) glView?.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            registerThermalListenerApi29()
        }
        if (isBootCompleted.get() && nativeHandle != 0L) {
            val isLoggedInNow = RetroAchievementsClient.isLoggedIn()
            val wantHardcore = isLoggedInNow && GcwPrefs.isRaHardcore()
            val wasHardcore = raHardcoreActive.get()
            if (wantHardcore && !wasHardcore) {
                executeSwitchToHardcore()
            } else if (!wantHardcore && wasHardcore) {
                performSwitchToCasual(persistPref = false)
            } else if (!isLoggedInNow && raSessionState.value != null) {
                refreshRaSessionAsync()
            } else if (isLoggedInNow && !lastRaLoggedInState && raSessionState.value == null) {
                refreshRaSessionAsync()
            }
            lastRaLoggedInState = isLoggedInNow
        }
        val playableResumeShader = ShaderRepository.resolvePlayableSlangpPath(
            this,
            GcwPrefs.getOverlayProfile(activeSystem).retroArchShaderPath,
        )
        NativeCore.nativeSetRetroArchShader(playableResumeShader)
        applyCoreConfig()
        requestVideoRender()
        if (!showPauseMenuState.value) {
            isPaused.set(false)
            NativeCore.nativeAudioPause(shouldMuteAudio())
        }
        registerMotionSensorsIfNeeded()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppThemeManager.applyImmersiveFullscreen(this)
        }
    }

    override fun onPause() {
        super.onPause()
        isActivityResumed = false
        isPaused.set(true)
        lastRumbleTimeMs = 0L
        runCatching { vibrator?.cancel() }
        shakeReleaseJob?.cancel()
        rewindHeld.set(false)
        rewindHeldState.value = false
        sensorKeyMask.set(0)
        touchKeyMask.set(0)
        touchTurboMask.set(0)
        inputHelper.resetRuntimeMasks()
        pushCombinedKeys()
        NativeCore.nativeAudioPause(true)
        if (isFinishing) {
            performAutoSaveIfConfigured(force = true)
        }
        flushSram()
        sensorManager?.unregisterListener(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            unregisterThermalListenerApi29()
        }
        if (!useVulkanState.value) {
            if (isFinishing) {
                glView?.queueEvent { NativeCore.nativeGlesDestroy() }
            }
            glView?.onPause()
        }
    }

    override fun onStop() {
        super.onStop()
        flushSram()
    }

    override fun onDestroy() {
        performAutoSaveIfConfigured(force = true)
        shakeReleaseJob?.cancel()
        lastRumbleTimeMs = 0L
        runCatching { vibrator?.cancel() }
        sensorKeyMask.set(0)
        rewindHeld.set(false)
        isRunning.set(false)
        isPaused.set(false)
        pendingVkRender.set(false)
        val thread = emuThread
        emuThread = null
        thread?.interrupt()
        val handleToDestroy = nativeHandle
        nativeHandle = 0L
        val romForFlush = romEntry
        val myGen = sessionGen
        // Serialize nativeDestroy with any newly-created EmulatorActivity off the UI thread; only tear down global Vulkan if still current.
        Thread({
            runCatching { thread?.join(2500L) }
            globalLifecycleLock.withLock {
                if (handleToDestroy != 0L) {
                    coreLock.withLock {
                        if (romForFlush != null) {
                            runCatching {
                                val sramFile = RomRepository.getSramFile(applicationContext, romForFlush)
                                NativeCore.nativeSaveSramFile(handleToDestroy, sramFile.absolutePath)
                            }
                        }
                        runCatching { NativeCore.nativeDestroy(handleToDestroy) }
                    }
                }
                if (activeSessionGen.get() == myGen) {
                    vulkanReady.set(false)
                    vkLock.withLock { runCatching { NativeCore.nativeVkDestroy() } }
                }
            }
        }, "StormCoreTeardown").start()
        RetroAchievementsClient.currentCoreName = null
        activityScope.cancel()
        inputDeviceListener?.let { l -> inputManagerRef?.unregisterInputDeviceListener(l) }
        super.onDestroy()
    }

    private fun updateDepthParallaxTilt(rawRoll: Float, rawPitch: Float) {
        if (!hasDepthBaseline) {
            baseDepthRoll = rawRoll
            baseDepthPitch = rawPitch
            hasDepthBaseline = true
            return
        }
        val targetX = ((rawRoll - baseDepthRoll) / 0.42f).coerceIn(-1f, 1f)
        val targetY = ((rawPitch - baseDepthPitch) / 0.42f).coerceIn(-1f, 1f)
        smoothDepthTiltX += (targetX - smoothDepthTiltX) * 0.18f
        smoothDepthTiltY += (targetY - smoothDepthTiltY) * 0.18f
        NativeCore.nativeSetDepth3dTilt(
            smoothDepthTiltX.coerceIn(-1f, 1f),
            smoothDepthTiltY.coerceIn(-1f, 1f),
        )
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || nativeHandle == 0L) return
        val cfg = GcwPrefs.coreConfigState.value
        val wantDepthParallax = cfg.depth3dMode == NativeCore.DEPTH_3D_GYRO_PARALLAX
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> if (wantDepthParallax) {
                SensorManager.getRotationMatrixFromVector(depthRotMatrix, event.values)
                val dispRot = @Suppress("DEPRECATION") windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                val (axisX, axisY) = when (dispRot) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(depthRotMatrix, axisX, axisY, depthRemappedMatrix)
                SensorManager.getOrientation(depthRemappedMatrix, depthOrientAngles)
                updateDepthParallaxTilt(depthOrientAngles[2], depthOrientAngles[1])
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (wantDepthParallax && !depthUsesRotationVector) {
                    val dispRot = @Suppress("DEPRECATION") windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                    val ax = event.values[0] / 9.81f
                    val ay = event.values[1] / 9.81f
                    val (rx, ry) = when (dispRot) {
                        Surface.ROTATION_90 -> -ay to ax
                        Surface.ROTATION_180 -> -ax to -ay
                        Surface.ROTATION_270 -> ay to -ax
                        else -> ax to ay
                    }
                    updateDepthParallaxTilt(rx.coerceIn(-1f, 1f), ry.coerceIn(-1f, 1f))
                }
                if (cfg.wiimoteGyroEnabled && (activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED)) {
                    coreLock.withLock {
                        if (nativeHandle != 0L) {
                            NativeCore.nativeSetWiimoteMotion(
                                nativeHandle,
                                0,
                                event.values[0],
                                event.values[1],
                                event.values[2],
                                0f,
                                0f,
                                0f,
                            )
                        }
                    }
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (cfg.wiimoteGyroEnabled && (activeSystem == ConsoleSystem.WII || activeSystem == ConsoleSystem.WII_BASED)) {
                    coreLock.withLock {
                        if (nativeHandle != 0L) {
                            NativeCore.nativeSetWiimoteMotion(
                                nativeHandle,
                                0,
                                0f,
                                9.81f,
                                0f,
                                event.values[0],
                                event.values[1],
                                event.values[2],
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun hasActiveModalUi(): Boolean =
        showPauseMenuState.value ||
            showSkinPickerState.value ||
            showOverlayPickerState.value ||
            showRamFinderState.value ||
            showMultiplayerState.value ||
            showRaAccountState.value ||
            showSwitchToHardcoreDialogState.value

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyDown(keyCode, event)
        if (hasActiveModalUi() && keyCode != KeyEvent.KEYCODE_MENU) {
            return super.onKeyDown(keyCode, event)
        }
        val handled = inputHelper.onKeyEvent(
            keyCode = keyCode,
            isDown = true,
            repeatCount = event?.repeatCount ?: 0,
            deviceId = event?.deviceId ?: -1,
            onTogglePause = { togglePauseMenu() },
            onHotkey = { action, pressed -> handleHotkey(action, pressed) },
            onMaskUpdated = { player -> pushCombinedKeys(player) },
        )
        return if (handled) true else super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return super.onKeyUp(keyCode, event)
        if (hasActiveModalUi() && keyCode != KeyEvent.KEYCODE_MENU) {
            return super.onKeyUp(keyCode, event)
        }
        val handled = inputHelper.onKeyEvent(
            keyCode = keyCode,
            isDown = false,
            repeatCount = event?.repeatCount ?: 0,
            deviceId = event?.deviceId ?: -1,
            onTogglePause = { togglePauseMenu() },
            onHotkey = { action, pressed -> handleHotkey(action, pressed) },
            onMaskUpdated = { player -> pushCombinedKeys(player) },
        )
        return if (handled) true else super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && !hasActiveModalUi()) {
            val handled = inputHelper.onGenericMotionEvent(
                event = event,
                nativeHandle = nativeHandle,
                coreLock = coreLock,
                onHotkey = { action, pressed -> handleHotkey(action, pressed) },
                onMaskUpdated = { player -> pushCombinedKeys(player) },
            )
            if (handled) return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun handleHotkey(action: PhysicalAction, pressed: Boolean) {
        val cfg = GcwPrefs.coreConfigState.value
        when (action) {
            PhysicalAction.FAST_FORWARD -> {
                if (cfg.fastForwardMode == com.stormgcw.emulator.model.FastForwardMode.HOLD.prefValue) {
                    applyFastForwardState(pressed)
                } else if (pressed) {
                    val next = !fastForward.get()
                    val mult = applyFastForwardState(next)
                    showToast(if (next) getString(R.string.toast_ff_on_fmt, mult.toInt()) else getString(R.string.toast_ff_off))
                }
            }
            PhysicalAction.HOLD_FAST_FORWARD -> applyFastForwardState(pressed)
            PhysicalAction.OPEN_MENU, PhysicalAction.PAUSE_TOGGLE -> if (pressed) togglePauseMenu()
            PhysicalAction.TOGGLE_SOFT_INPUT -> if (pressed) {
                GcwPrefs.updateCoreConfig { it.copy(showTouchControls = !it.showTouchControls) }
            }
            PhysicalAction.SCREEN_VIEW_LOCK -> if (pressed) {
                GcwPrefs.updateCoreConfig { it.copy(screenViewLocked = !it.screenViewLocked) }
                showToast(getString(if (GcwPrefs.coreConfigState.value.screenViewLocked) R.string.screen_view_locked_toast else R.string.screen_view_unlocked_toast))
            }
            PhysicalAction.LOCK_ROTATION -> if (pressed) {
                val nextOrient = if (AppOrientationManager.isLocked()) AppOrientation.AUTO else AppOrientation.LANDSCAPE
                AppOrientationManager.applyAll(nextOrient)
                showToast(
                    getString(
                        if (nextOrient == AppOrientation.AUTO) R.string.app_orientation_auto else R.string.app_orientation_landscape,
                    ),
                )
            }
            PhysicalAction.CYCLE_LAYOUT -> if (pressed) {
                val cur = OverlayLayoutPreset.fromKey(GcwPrefs.getOverlayProfile(activeSystem).layoutPreset)
                val presets = listOf(
                    OverlayLayoutPreset.CLASSIC_HANDHELD,
                    OverlayLayoutPreset.WIDE_GRIP,
                    OverlayLayoutPreset.COMPACT_MINIMAL,
                    OverlayLayoutPreset.FLOATING_GLASS,
                )
                val next = presets[(presets.indexOf(cur).coerceAtLeast(0) + 1) % presets.size]
                GcwPrefs.updateOverlayProfile(activeSystem) { it.copy(layoutPreset = next.key) }
                showToast(next.name.lowercase().replace('_', ' '))
            }
            PhysicalAction.TAKE_SCREENSHOT -> if (pressed) captureScreenshot()
            PhysicalAction.RESET_ROM -> if (pressed) {
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.nativeReset(nativeHandle)
                        NativeCore.raReset(nativeHandle)
                    }
                }
                raPrimedMapState.value = emptyMap()
                raMeasuredMapState.value = emptyMap()
                raActiveLeaderboardState.value = null
            }
            PhysicalAction.REWIND -> {
                val allowed = !pressed || !raHardcoreActive.get()
                if (!allowed) {
                    showToast(getString(R.string.ra_hardcore_blocked_rewind))
                    return
                }
                rewindHeld.set(pressed)
                rewindHeldState.value = pressed
                coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.nativeSetRewindActive(nativeHandle, pressed)
                }
                NativeCore.nativeAudioPause(shouldMuteAudio())
                if (pressed) performRewindStep()
            }
            PhysicalAction.SLOW_MOTION -> if (pressed) {
                val next = !slowMotion.get()
                slowMotion.set(next)
                showToast(if (next) "0.5x" else getString(R.string.toast_ff_off))
            }
            PhysicalAction.FRAME_ADVANCE -> if (pressed) {
                setPaused(true)
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        NativeCore.nativeRunFrame(nativeHandle)
                    }
                }
                requestVideoRender()
            }
            PhysicalAction.QUICK_SAVE -> if (pressed) saveStateSlot(0)
            PhysicalAction.QUICK_LOAD -> if (pressed) loadStateSlot(0)
            PhysicalAction.SAVE_SLOT_PREV -> if (pressed) {
                val cur = GcwPrefs.getActiveQuickSlot()
                val prev = if (cur <= 1) 10 else cur - 1
                GcwPrefs.setActiveQuickSlot(prev)
                showToast(getString(R.string.pause_quick_slot_fmt, prev))
            }
            PhysicalAction.SAVE_SLOT_NEXT -> if (pressed) {
                val cur = GcwPrefs.getActiveQuickSlot()
                val next = if (cur >= 10) 1 else cur + 1
                GcwPrefs.setActiveQuickSlot(next)
                showToast(getString(R.string.pause_quick_slot_fmt, next))
            }
            else -> {}
        }
    }

    private fun activateRaRuntimeLocked(h: Long, session: RaGameSession, hardcore: Boolean) {
        NativeCore.raClearAll(h)
        for (ach in session.achievements) {
            val alreadyUnlocked = if (hardcore) ach.unlockedHardcore else ach.unlocked
            if (ach.flags == 3 && ach.memAddr.isNotBlank() && !alreadyUnlocked) {
                NativeCore.raActivateAchievement(h, ach.id, ach.memAddr)
            }
        }
        for (lb in session.leaderboards) {
            if (!lb.hidden && lb.mem.isNotBlank()) {
                NativeCore.raActivateLeaderboard(h, lb.id, lb.mem, lb.format)
            }
        }
        if (session.richPresencePatch.isNotBlank() && (hardcore || GcwPrefs.isRaRichPresence())) {
            NativeCore.raActivateRichPresence(h, session.richPresencePatch)
        }
    }

    private fun showRaStartupBanner(session: RaGameSession, hardcore: Boolean) {
        raBannerJob?.cancel()
        raBannerJob = activityScope.launch(Dispatchers.Main) {
            raStartupBannerState.value = session to hardcore
            delay(4000L)
            raStartupBannerState.value = null
        }
    }

    private fun showRaUnlockToast(ach: RaAchievementBadge, hardcore: Boolean) {
        if (!GcwPrefs.isRaNotifications()) return
        raUnlockToastJob?.cancel()
        raUnlockToastJob = activityScope.launch(Dispatchers.Main) {
            raUnlockToastState.value = RaUnlockToastData(ach, hardcore)
            delay(5000L)
            raUnlockToastState.value = null
        }
    }

    private fun showRaMeasuredPill(text: String) {
        if (!GcwPrefs.isRaProgressIndicators()) return
        raMeasuredPillJob?.cancel()
        raMeasuredPillJob = activityScope.launch(Dispatchers.Main) {
            raMeasuredPillState.value = text
            delay(2800L)
            raMeasuredPillState.value = null
        }
    }

    private fun startRaLoops() {
        raPollJob?.cancel()
        raPingJob?.cancel()

        raPollJob = activityScope.launch(Dispatchers.Default) {
            while (isActive && isRunning.get()) {
                delay(100L)
                if (isPaused.get() || nativeHandle == 0L) continue
                val events = mutableListOf<String>()
                var rpText = ""
                coreLock.withLock {
                    if (nativeHandle != 0L) {
                        while (true) {
                            val ev = NativeCore.raPollEvent(nativeHandle) ?: break
                            events.add(ev)
                        }
                        rpText = NativeCore.raGetRichPresence(nativeHandle).orEmpty()
                    }
                }
                if (rpText.isNotBlank() || events.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (rpText.isNotBlank()) {
                            raRichPresenceState.value = rpText
                        }
                        for (ev in events) {
                            handleRaEvent(ev)
                        }
                    }
                }
            }
        }

        raPingJob = activityScope.launch(Dispatchers.IO) {
            delay(5_000L)
            while (isActive && isRunning.get()) {
                val sess = raSessionState.value
                val hash = activeRaHash
                if (sess != null && hash.isNotBlank() && nativeHandle != 0L) {
                    val rp = coreLock.withLock {
                        if (nativeHandle != 0L) NativeCore.raGetRichPresence(nativeHandle).orEmpty() else ""
                    }
                    if (rp.isNotBlank()) {
                        runOnUiThread { raRichPresenceState.value = rp }
                    }
                    runCatching { RetroAchievementsClient.sendPing(sess.gameId, hash, rp, raHardcoreActive.get()) }
                }
                delay(120_000L)
            }
        }
    }

    private fun handleRaEvent(rawEvent: String) {
        val parts = rawEvent.split('|', limit = 5)
        val type = parts.getOrNull(0)?.toIntOrNull() ?: return
        val id = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val value = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        val target = parts.getOrNull(3)?.toLongOrNull() ?: 0L
        val formatted = parts.getOrNull(4) ?: ""
        val sess = raSessionState.value ?: return
        val isHc = raHardcoreActive.get()

        when (type) {
            NativeCore.RA_EVT_ACH_TRIGGERED -> {
                val ach = sess.achievements.firstOrNull { it.id == id } ?: return
                val updatedList = sess.achievements.map {
                    if (it.id == id) {
                        it.copy(
                            unlocked = true,
                            unlockedCasual = true,
                            unlockedHardcore = it.unlockedHardcore || isHc,
                        )
                    } else it
                }
                raSessionState.value = sess.copy(achievements = updatedList)
                raPrimedMapState.value = raPrimedMapState.value - id
                raMeasuredMapState.value = raMeasuredMapState.value - id
                coreLock.withLock {
                    if (nativeHandle != 0L) NativeCore.raDeactivateAchievement(nativeHandle, id)
                }
                showRaUnlockToast(ach, isHc)
                val hash = activeRaHash.ifBlank { sess.gameHash }
                activityScope.launch(Dispatchers.IO) {
                    RetroAchievementsClient.awardAchievement(id, isHc, hash)
                }
            }
            NativeCore.RA_EVT_ACH_PRIMED -> {
                val ach = sess.achievements.firstOrNull { it.id == id } ?: return
                raPrimedMapState.value = raPrimedMapState.value + (id to ach)
            }
            NativeCore.RA_EVT_ACH_UNPRIMED, NativeCore.RA_EVT_ACH_RESET -> {
                raPrimedMapState.value = raPrimedMapState.value - id
            }
            NativeCore.RA_EVT_ACH_MEASURED -> {
                val ach = sess.achievements.firstOrNull { it.id == id }
                raMeasuredMapState.value = raMeasuredMapState.value + (id to RaMeasuredProgress(value, target, formatted))
                val label = formatted.ifBlank { "$value/$target" }
                showRaMeasuredPill(if (ach != null) "${ach.title}: $label" else label)
            }
            NativeCore.RA_EVT_LBOARD_STARTED, NativeCore.RA_EVT_LBOARD_UPDATED -> {
                if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                    val lb = sess.leaderboards.firstOrNull { it.id == id }
                    val scoreLabel = formatted.ifBlank { value.toString() }
                    raActiveLeaderboardState.value = RaActiveLeaderboardData(
                        id = id,
                        title = lb?.title ?: getString(R.string.ra_leaderboard_fallback_fmt, id),
                        scoreText = scoreLabel,
                    )
                }
            }
            NativeCore.RA_EVT_LBOARD_CANCELED -> {
                if (raActiveLeaderboardState.value?.id == id) {
                    raActiveLeaderboardState.value = null
                }
            }
            NativeCore.RA_EVT_LBOARD_TRIGGERED -> {
                if (raActiveLeaderboardState.value?.id == id) {
                    raActiveLeaderboardState.value = null
                }
                val lb = sess.leaderboards.firstOrNull { it.id == id }
                val scoreLabel = formatted.ifBlank { value.toString() }
                if (isHc) {
                    val hash = activeRaHash.ifBlank { sess.gameHash }
                    activityScope.launch(Dispatchers.IO) {
                        RetroAchievementsClient.submitLeaderboard(id, value.toInt(), hash, true)
                    }
                    if (RetroAchievementsClient.isLeaderboardPopupsEnabled()) {
                        showToast(getString(R.string.ra_lb_submitted_fmt, lb?.title ?: getString(R.string.ra_leaderboard_fallback_fmt, id), scoreLabel))
                    }
                }
            }
        }
    }

    private fun requestRaModeSwitch(targetHardcore: Boolean) {
        if (targetHardcore == raHardcoreActive.get()) {
            GcwPrefs.setRaHardcore(targetHardcore)
            return
        }
        if (!targetHardcore) {
            // Hardcore -> Casual allowed immediately without console reset
            performSwitchToCasual(persistPref = true)
        } else {
            // Casual -> Hardcore MUST confirm full console reset
            showSwitchToHardcoreDialogState.value = true
        }
    }

    private fun performSwitchToCasual(persistPref: Boolean = true) {
        if (persistPref) {
            GcwPrefs.setRaHardcore(false)
        }
        raHardcoreActive.set(false)
        raHardcoreActiveState.value = false
        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.setHardcoreMode(nativeHandle, false)
                romEntry?.let { rom ->
                    applyCoreConfigLocked(nativeHandle, rom)
                    val cheats = GcwPrefs.getCheatsForRom(RomRepository.getRomStorageKey(rom))
                    applyCheatsLocked(nativeHandle, cheats)
                }
                raSessionState.value?.let { activateRaRuntimeLocked(nativeHandle, it, false) }
            }
        }
        showToast(getString(R.string.ra_switched_casual_toast))
        val sess = raSessionState.value
        if (RetroAchievementsClient.isLoggedIn()) {
            if (sess != null) {
                showRaStartupBanner(sess, false)
                val hash = activeRaHash.ifBlank { sess.gameHash }
                if (hash.isNotBlank()) {
                    activityScope.launch(Dispatchers.IO) {
                        RetroAchievementsClient.startSession(sess.gameId, hash, false)
                    }
                }
            } else {
                refreshRaSessionAsync()
            }
        } else {
            refreshRaSessionAsync()
        }
    }

    private fun executeSwitchToHardcore() {
        GcwPrefs.setRaHardcore(true)
        GcwPrefs.setRaRichPresence(true)
        raHardcoreActive.set(true)
        raHardcoreActiveState.value = true
        raPrimedMapState.value = emptyMap()
        raMeasuredMapState.value = emptyMap()
        raActiveLeaderboardState.value = null

        coreLock.withLock {
            if (nativeHandle != 0L) {
                NativeCore.nativeCheatsClear(nativeHandle)
                if (fastForward.get()) {
                    val clamped = GcwPrefs.coreConfigState.value.fastForwardMultiplier.coerceAtLeast(1.0f)
                    NativeCore.nativeSetFastForward(nativeHandle, clamped)
                }
                romEntry?.let { applyCoreConfigLocked(nativeHandle, it) }
                NativeCore.setHardcoreMode(nativeHandle, true)
                NativeCore.nativeReset(nativeHandle)
                NativeCore.raReset(nativeHandle)
                raSessionState.value?.let { activateRaRuntimeLocked(nativeHandle, it, true) }
            }
        }

        refreshLinkStatus()
        requestVideoRender()
        showToast(getString(R.string.ra_switched_hardcore_toast))
        val sess = raSessionState.value
        if (sess != null) {
            showRaStartupBanner(sess, true)
            val hash = activeRaHash.ifBlank { sess.gameHash }
            if (hash.isNotBlank()) {
                activityScope.launch(Dispatchers.IO) {
                    RetroAchievementsClient.startSession(sess.gameId, hash, true)
                }
            }
            startRaLoops()
        } else if (RetroAchievementsClient.isLoggedIn()) {
            refreshRaSessionAsync()
        }
    }
}

@Composable
private fun EmulatorFpsBadge(
    fpsState: androidx.compose.runtime.IntState,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xAA05070E))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = "${fpsState.intValue} FPS",
            color = Color(0xFF00E5FF),
            fontFamily = WatermelonMono,
            fontSize = 11.sp,
        )
    }
}
