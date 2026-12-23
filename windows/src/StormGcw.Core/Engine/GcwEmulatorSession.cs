// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Buffers.Binary;
using System.Diagnostics;
using System.IO.Compression;
using System.Net.Sockets;
using StormGcw.Core.Audio;
using StormGcw.Core.Configuration;
using StormGcw.Core.Input;
using StormGcw.Core.Library;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.Core.Paths;
using StormGcw.Core.Subsystems;

namespace StormGcw.Core.Engine;

public readonly record struct GcwFrameMetrics(
    int Width,
    int Height,
    float TargetFps,
    double MeasuredFps,
    double FrameTimeMs,
    float RumbleIntensity,
    int RewindAvailableFrames,
    string ActiveCore
);

/// <summary>
/// Thread-safe emulation session driving storm_gcw_core.dll (Dolphin Libretro) at 59.94 Hz NTSC / 50 Hz PAL
/// with Stopwatch pacing, WinMM 48kHz audio output, XInput gamepad/analog/rumble forwarding, 10 savestate slots,
/// auto-SRAM/Memory Card flush, IPS/UPS/BPS soft patching, rewind, run-ahead, fast-forward 1x..8x,
/// Wiimote IR/Gyro/Nunchuk, Disc Swap, and Triforce/Wii Arcade Coin/Service/Test peripherals.
/// </summary>
public sealed unsafe class GcwEmulatorSession : IDisposable
{
    public const double NominalGbaFps = 60.0988;
    public const int SavestateSlotCount = 10;

    private readonly object _coreLock = new();
    private readonly object _frameLock = new();
    private readonly WinMmAudioOutput _audioOut = new();
    private readonly XInputGamepadService _gamepad = new();
    private readonly short[] _audioScratch = new short[4096 * 2];

    private nint _ctx;
    private Thread? _runnerThread;
    private volatile bool _stopRequested;
    private volatile bool _isPaused;
    private volatile bool _isRunning;

    private uint _keyboardMask;
    private uint _overlayMask;
    private uint _keyboardTurboMask;
    private uint _overlayTurboMask;
    private int _turboRateHz = 15;
    private bool _xInputXyAsTurbo = true;
    private string _rsLeftAction = "Rewind";
    private string _rsRightAction = "FastForward";
    private string _rsUpAction = "None";
    private string _rsDownAction = "None";
    private bool _rsFastForwardActive;
    private bool _rsQuickSaveLatch;
    private bool _rsQuickLoadLatch;
    private float _fastForwardMult = 1.0f;
    private float _rewindSpeedMult = 1.0f;
    private volatile bool _uiRewindHeld;
    private volatile bool _uiRewindLatched;
    private volatile bool _muteAudioOnFastForward;
    private int _xInputP1Index;
    private int _xInputP2Index = 1;
    private Dictionary<string, string> _xInputHotkeys = new();
    private readonly HashSet<string> _xInputHotkeyLatch = [];

    private byte[] _frameBgra = new byte[240 * 160 * 4];
    private byte[] _prevFrameBgra = new byte[240 * 160 * 4];
    private int _frameWidth = 240;
    private int _frameHeight = 240;
    private float _targetFps = (float)NominalGbaFps;
    private long _frameCounter;
    private long _frameSeq;
    private long _lastFrameTicks;
    private long _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / NominalGbaFps);
    private double _measuredFps = NominalGbaFps;
    private double _lastFrameMs = 16.64;
    private float _lastRumble;
    private string _activeCoreName = "STORM CORE";
    private string _activeRomKey = string.Empty;
    private GcwRomRecord? _activeRom;
    private string _activeSramPath = string.Empty;
    private bool _sramLoaded;

    private bool _hardcoreMode;
    private RetroAchievementsService? _raService;
    private RaGameSessionInfo? _activeRaSession;
    private string _activeGameHash = string.Empty;
    private string _currentRichPresence = string.Empty;
    private Timer? _raPingTimer;
    private readonly Dictionary<uint, (int Value, int Target, string Formatted)> _measuredProgress = new();
    private readonly HashSet<uint> _primedAchievements = [];
    private readonly object _raStateLock = new();

    private bool _fastForwardActive;

    public bool IsRunning => _isRunning;
    public bool IsPaused => _isPaused;
    public bool IsFastForward => _fastForwardActive;
    public bool IsRewindActive => _uiRewindHeld || _uiRewindLatched;
    public bool IsHardcoreMode => _hardcoreMode;
    public float FastForwardMultiplier => _fastForwardMult;
    public float RewindSpeedMultiplier => _rewindSpeedMult;
    public nint NativeContext => _ctx;
    public StormPlatform ActivePlatform { get; private set; } = StormPlatform.None;
    public StormHwFlags ActiveHardwareFlags { get; private set; } = StormHwFlags.None;
    public string ActiveRomKey => _activeRomKey;
    public GcwRomRecord? ActiveRom => _activeRom;
    public StormVideoFilter ResolveEffectiveVideoFilter(GcwAppSettings settings) => _activeRom?.OverrideVideoFilter ?? settings.VideoFilter;
    public GcwScaleMode ResolveEffectiveScaleMode(GcwAppSettings settings) => _activeRom?.OverrideScaleMode ?? settings.ScaleMode;
    public string LoadedRaHash { get; private set; } = string.Empty;
    public string CurrentRichPresence => _currentRichPresence;
    public XInputGamepadService Gamepad => _gamepad;

    public event Action<GcwFrameMetrics>? FrameCompleted;
    public event Action<string>? StatusMessage;
    public event Action<string>? HotkeyTriggered;
    public event Action<RaAchievementInfo, bool>? RaAchievementUnlocked;
    public event Action<uint, string, bool>? RaChallengePrimedChanged;
    public event Action<uint, string, int, int, string>? RaMeasuredProgressUpdated;
    public event Action<uint, string, int, string, StormRaEventType>? RaLeaderboardUpdated;
    public event Action<string>? RaRichPresenceUpdated;
    public event Action<RaGameSessionInfo, bool>? RaSessionActivated;

    public IReadOnlyDictionary<uint, (int Value, int Target, string Formatted)> GetMeasuredProgressSnapshot()
    {
        lock (_raStateLock) return new Dictionary<uint, (int, int, string)>(_measuredProgress);
    }

    public IReadOnlySet<uint> GetPrimedAchievementsSnapshot()
    {
        lock (_raStateLock) return new HashSet<uint>(_primedAchievements);
    }

    public GcwEmulatorSession()
    {
        if (NativeCoreBindings.IsAvailable)
        {
            _ctx = NativeCoreBindings.storm_gcw_create();
        }
    }

    public void ApplySettings(GcwAppSettings settings, bool hardcoreActive = false)
    {
        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable) return;

        StormGcwConfig cfg = default;
        NativeCoreBindings.storm_gcw_get_default_config(&cfg);

        cfg.compiler_mode = settings.EnableStormCompiler
            ? Math.Clamp(settings.StormCompilerMode, 0, 5)
            : (int)StormCompilerMode.Accuracy;
        cfg.region_mode = (int)settings.RegionMode;
        cfg.cpu_core = (int)settings.CpuCore;
        cfg.resolution_scale = Math.Clamp(settings.ResolutionScale, 1, 4);
        cfg.dual_core = settings.DualCore ? 1 : 0;
        cfg.fast_disc_speed = settings.FastDiscSpeed ? 1 : 0;
        cfg.skip_gc_bios = settings.SkipGcBios ? 1 : 0;
        cfg.widescreen_16_9 = settings.Widescreen169 ? 1 : 0;
        cfg.progressive_scan = settings.ProgressiveScan ? 1 : 0;
        cfg.wii_language = Math.Clamp(settings.WiiLanguage, 0, 9);
        cfg.sensor_bar_top = settings.SensorBarTop ? 1 : 0;
        cfg.controller_mode[0] = (int)settings.WiimoteControllerMode;
        cfg.controller_mode[1] = (int)StormGcwControllerMode.Auto;
        cfg.controller_mode[2] = (int)StormGcwControllerMode.Auto;
        cfg.controller_mode[3] = (int)StormGcwControllerMode.Auto;
        var effVideoFilter = _activeRom?.OverrideVideoFilter ?? settings.VideoFilter;
        cfg.fsr_mode = effVideoFilter switch
        {
            StormVideoFilter.Fsr1 => 1,
            StormVideoFilter.Fsr3 => 2,
            _ => 0,
        };
        cfg.fsr_quality = Math.Clamp(settings.FsrQualityMode, 0, 5);
        string effBiosDir = !string.IsNullOrWhiteSpace(settings.BiosDir) && Directory.Exists(settings.BiosDir)
            ? settings.BiosDir
            : StormGcwPaths.BiosDirectory;
        cfg.SetBiosDir(effBiosDir);
        cfg.SetSaveDir(StormGcwPaths.DolphinUserDirectory);
        cfg.color_correction_mode = (int)settings.ColorCorrectionMode;
        cfg.video_filter = (int)effVideoFilter;
        cfg.audio_highpass_mode = (int)settings.AudioHighpassMode;
        cfg.audio_interp_mode = (int)settings.AudioInterpMode;
        for (int i = 0; i < 6; i++)
        {
            cfg.channel_volumes[i] = Math.Clamp(settings.ChannelVolumes[i], 0f, 1.5f);
        }
        cfg.master_volume = Math.Clamp(settings.MasterVolume, 0f, 2.0f);
        bool effHardcore = hardcoreActive || _hardcoreMode;
        cfg.run_ahead_frames = Math.Clamp(settings.RunAheadFrames, 0, 2);
        bool effRewindEnabled = _activeRom?.OverrideRewindEnabled ?? settings.RewindEnabled;
        cfg.rewind_enabled = (effRewindEnabled && !effHardcore) ? 1 : 0;
        cfg.rewind_buffer_mb = Math.Clamp(settings.RewindBufferMb, 4, 128);
        cfg.rewind_interval = Math.Clamp(settings.RewindInterval, 1, 10);
        cfg.dynamic_rate_control = settings.DynamicRateControl ? 1 : 0;
        cfg.drc_max_skew = Math.Clamp(settings.DrcMaxSkew, 0.001f, 0.05f);
        cfg.optimization_profile = (int)settings.OptimizationProfile;

        int effectiveOverclock = effHardcore ? 100 : Math.Clamp(settings.CpuOverclockPct, 50, 400);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_gcw_set_config(_ctx, &cfg);
            NativeCoreBindings.storm_gcw_set_controller_mode(_ctx, 0, cfg.controller_mode[0]);
            NativeCoreBindings.storm_gcw_set_upscale(_ctx, Math.Clamp(settings.ResolutionScale, 1, 4), (int)settings.UpscaleMode);
            NativeCoreBindings.storm_gcw_set_performance(_ctx, effectiveOverclock, Math.Clamp(settings.FrameSkip, 0, 4));
            RefreshVideoInfoLocked();
        }

        _muteAudioOnFastForward = settings.MuteAudioOnFastForward;
        _audioOut.IsMuted = settings.AudioMuted;
        _audioOut.Volume = 1.0f;
        _audioOut.StereoPanoramaLevel = Math.Clamp(settings.AudioStereoPanorama, 0, 12);
        _turboRateHz = Math.Clamp(settings.TurboRateHz, 5, 30);
        _xInputXyAsTurbo = settings.XInputXYAsTurbo;
        _xInputP1Index = Math.Clamp(settings.XInputPlayer1Index, 0, 3);
        _xInputP2Index = Math.Clamp(settings.XInputPlayer2Index, 0, 3);
        _xInputHotkeys = settings.XInputHotkeyBindings != null
            ? new Dictionary<string, string>(settings.XInputHotkeyBindings, StringComparer.OrdinalIgnoreCase)
            : new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        _rewindSpeedMult = Math.Clamp(settings.RewindSpeedMultiplier, 0.5f, 4.0f);
        _rsLeftAction = string.IsNullOrWhiteSpace(settings.RightStickLeftAction) ? "Rewind" : settings.RightStickLeftAction;
        _rsRightAction = string.IsNullOrWhiteSpace(settings.RightStickRightAction) ? "FastForward" : settings.RightStickRightAction;
        _rsUpAction = string.IsNullOrWhiteSpace(settings.RightStickUpAction) ? "None" : settings.RightStickUpAction;
        _rsDownAction = string.IsNullOrWhiteSpace(settings.RightStickDownAction) ? "None" : settings.RightStickDownAction;
        float effFastForwardMult = _activeRom?.OverrideFastForwardMultiplier ?? settings.FastForwardMultiplier;
        _fastForwardMult = Math.Clamp(effFastForwardMult, 1f, 8f);
    }

    public void SetRewindHold(bool active)
    {
        if (active && _hardcoreMode) return;
        if (active && _fastForwardActive)
        {
            SetFastForward(false, _fastForwardMult);
        }
        _uiRewindHeld = active;
    }

    public void SetRewindLatched(bool active)
    {
        if (active && _hardcoreMode) return;
        if (active && _fastForwardActive)
        {
            SetFastForward(false, _fastForwardMult);
        }
        _uiRewindLatched = active;
        if (!active) _uiRewindHeld = false;
    }

    public void SetRewindSpeedMultiplier(float mult) => _rewindSpeedMult = Math.Clamp(mult, 0.5f, 4.0f);

    public bool LoadAndStartRom(
        GcwRomRecord rom,
        GcwAppSettings settings,
        GcwCheatService cheatService,
        RetroAchievementsService raService)
    {
        Stop();
        if (_ctx == nint.Zero || !File.Exists(rom.FilePath)) return false;

        _activeRom = rom;
        _raService = raService;
        _hardcoreMode = raService.IsEnabled && raService.IsHardcoreMode;
        LoadedRaHash = string.Empty;
        ApplySettings(settings, _hardcoreMode);

        int rc = -1;
        StormGcwRomInfo info = default;
        bool is7z = string.Equals(Path.GetExtension(rom.FilePath), ".7z", StringComparison.OrdinalIgnoreCase);
        bool isZip = is7z || string.Equals(Path.GetExtension(rom.FilePath), ".zip", StringComparison.OrdinalIgnoreCase);

        lock (_coreLock)
        {
            NativeCoreBindings.storm_gcw_ra_clear_all(_ctx);
            NativeCoreBindings.storm_gcw_set_hardcore_mode(_ctx, 0);

            if (isZip)
            {
                if (!GcwRomLibrary.TryExtractArchiveToCacheFile(rom.FilePath, out string extractedPath, out _))
                {
                    return false;
                }
                rc = NativeCoreBindings.storm_gcw_load_rom_file(_ctx, extractedPath);
            }
            else
            {
                rc = NativeCoreBindings.storm_gcw_load_rom_file(_ctx, rom.FilePath);
                if (rc != 0)
                {
                    byte[] raw = File.ReadAllBytes(rom.FilePath);
                    fixed (byte* p = raw)
                    {
                        rc = NativeCoreBindings.storm_gcw_load_rom_buffer(_ctx, p, (nuint)raw.Length, rom.FilePath);
                    }
                }
            }
            if (rc != 0) return false;

            // Auto-apply matching .ips / .ups / .bps soft patch if present alongside ROM (pre-boot only, before Hardcore lock)
            TryAutoApplyAdjacentPatchLocked(rom.FilePath);

            NativeCoreBindings.storm_gcw_set_hardcore_mode(_ctx, _hardcoreMode ? 1 : 0);

            NativeCoreBindings.storm_gcw_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            ActiveHardwareFlags = (StormHwFlags)info.hw_flags;
            _gamepad.CurrentPlatform = ActivePlatform;
            string activeCore = info.GetActiveCore();
            _activeCoreName = string.IsNullOrWhiteSpace(activeCore) ? "STORM GCW" : activeCore;
            _raService.SetActiveCore(_activeCoreName);

            string? loadedHash = NativeCoreBindings.GetLoadedRaHash(_ctx);
            LoadedRaHash = !string.IsNullOrWhiteSpace(loadedHash)
                ? loadedHash
                : raService.ComputeRomHash(rom.FilePath, ActivePlatform);
            _activeRomKey = !string.IsNullOrWhiteSpace(rom.FileName) ? rom.FileName : rom.GameCode;
            _activeSramPath = StormGcwPaths.GetSaveFilePath(_activeRomKey);

            if (File.Exists(_activeSramPath))
            {
                _sramLoaded = NativeCoreBindings.storm_gcw_load_sram_file(_ctx, _activeSramPath) == 0;
            }
            else
            {
                _sramLoaded = false;
            }

            RefreshVideoInfoLocked();

            bool cheatsAllowed = !_hardcoreMode && raService.IsFeatureAllowedInCurrentMode("cheats");
            cheatService.LoadCheatsForRom(_activeRomKey);
            cheatService.ApplyToNative(_ctx, cheatsAllowed);
        }

        _frameCounter = 0;
        _isPaused = false;
        _fastForwardActive = false;
        _stopRequested = false;
        _isRunning = true;
        _audioOut.BeginHighResTimer();

        _runnerThread = new Thread(EmulationLoop)
        {
            IsBackground = true,
            Name = "STORM_GCW_EmuLoop",
            Priority = ThreadPriority.AboveNormal
        };
        _runnerThread.Start();
        return true;
    }

    public bool LoadRomBufferForTest(byte[] romBytes, string virtualName, StormCompilerMode compilerMode = StormCompilerMode.Auto)
    {
        if (_ctx == nint.Zero || romBytes.Length == 0) return false;
        lock (_coreLock)
        {
            StormGcwConfig cfg = default;
            NativeCoreBindings.storm_gcw_get_default_config(&cfg);
            cfg.compiler_mode = (int)compilerMode;
            cfg.rewind_enabled = 1;
            cfg.SetBiosDir(StormGcwPaths.BiosDirectory);
            cfg.SetSaveDir(StormGcwPaths.DolphinUserDirectory);
            NativeCoreBindings.storm_gcw_set_config(_ctx, &cfg);

            int rc;
            fixed (byte* p = romBytes)
            {
                rc = NativeCoreBindings.storm_gcw_load_rom_buffer(_ctx, p, (nuint)romBytes.Length, virtualName);
            }
            if (rc != 0) return false;

            StormGcwRomInfo info = default;
            NativeCoreBindings.storm_gcw_get_rom_info(_ctx, &info);
            ActivePlatform = (StormPlatform)info.platform;
            _gamepad.CurrentPlatform = ActivePlatform;
            _activeCoreName = info.GetActiveCore();
            RefreshVideoInfoLocked();
            return true;
        }
    }

    public bool RunSingleFrameForTest(out int width, out int height)
    {
        width = _frameWidth;
        height = _frameHeight;
        if (_ctx == nint.Zero) return false;

        lock (_coreLock)
        {
            if (NativeCoreBindings.storm_gcw_run_frame(_ctx) != 0) return false;
            RefreshVideoInfoLocked();
            CopyFrameLocked();
            width = _frameWidth;
            height = _frameHeight;
            return true;
        }
    }

    public void Stop()
    {
        StopRaPingTimer();
        _stopRequested = true;
        _isRunning = false;
        if (_runnerThread != null && _runnerThread.IsAlive)
        {
            _runnerThread.Join(1500);
        }
        _runnerThread = null;
        _activeRom = null;
        _gamepad.CurrentPlatform = StormPlatform.None;
        _gamepad.StopRumble();
        _audioOut.ResetQueue();
        _audioOut.EndHighResTimer();

        lock (_raStateLock)
        {
            _activeRaSession = null;
            _activeGameHash = string.Empty;
            _currentRichPresence = string.Empty;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        LoadedRaHash = string.Empty;

        lock (_coreLock)
        {
            FlushSramLocked();
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_gcw_ra_clear_all(_ctx);
                NativeCoreBindings.storm_gcw_unload_rom(_ctx);
            }
        }
    }

    public void SetPaused(bool paused)
    {
        _isPaused = paused;
        if (paused)
        {
            _uiRewindLatched = false;
            _uiRewindHeld = false;
            _gamepad.StopRumble();
            _audioOut.ResetQueue();
            lock (_coreLock)
            {
                FlushSramLocked();
            }
        }
    }

    public void Reset()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                FlushSramLocked();
                NativeCoreBindings.storm_gcw_reset(_ctx);
                NativeCoreBindings.storm_gcw_ra_reset(_ctx);
            }
        }
        lock (_raStateLock)
        {
            _measuredProgress.Clear();
            _primedAchievements.Clear();
        }
        StatusMessage?.Invoke(GcwLoc.T("CoreConsoleReset"));
    }

    public void SetKeyboardMask(uint mask) => _keyboardMask = mask;
    public void SetOverlayMask(uint mask) => _overlayMask = mask;
    public void SetKeyboardTurboMask(uint mask) => _keyboardTurboMask = mask;
    public void SetOverlayTurboMask(uint mask) => _overlayTurboMask = mask;

    public void SetFastForward(bool enabled, float multiplier = 3.0f)
    {
        if (_hardcoreMode && enabled && multiplier < 1.0f)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreSlowdownHardcoreBlocked"));
            multiplier = 1.0f;
            enabled = false;
        }
        if (enabled)
        {
            _uiRewindLatched = false;
            _uiRewindHeld = false;
        }
        _fastForwardActive = enabled;
        _fastForwardMult = _hardcoreMode
            ? Math.Clamp(multiplier, 1.0f, 8.0f)
            : Math.Clamp(multiplier, 0.25f, 8.0f);
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_gcw_set_fast_forward(_ctx, enabled ? _fastForwardMult : 1.0f);
            }
        }
    }

    public bool StepFrame()
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreStepHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_gcw_run_frame(_ctx);
            if (rc == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }

    public void SetWiimoteIr(float normX, float normY, bool offscreen)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_set_wiimote_ir(_ctx, 0, normX, normY, offscreen ? 1 : 0);
        }
    }

    public void SetWiimoteMotion(float ax, float ay, float az, float gx, float gy, float gz)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_set_wiimote_motion(_ctx, 0, ax, ay, az, gx, gy, gz);
        }
    }

    public void SetControllerMode(int playerIndex, StormGcwControllerMode mode)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_set_controller_mode(_ctx, Math.Clamp(playerIndex, 0, 3), (int)mode);
        }
    }

    public int DiscSwapNext()
    {
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_gcw_disc_swap_next(_ctx) : -1;
        }
    }

    public bool TryGetDiscStatus(out int discIndex, out int totalDiscs)
    {
        discIndex = 0;
        totalDiscs = 1;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return false;
            int cur = 0, total = 1;
            int rc = NativeCoreBindings.storm_gcw_disc_get_status(_ctx, &cur, &total);
            if (rc != 0) return false;
            discIndex = cur;
            totalDiscs = Math.Max(1, total);
            return true;
        }
    }

    public void InsertCoin(int slot = 0)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_insert_coin(_ctx, slot);
        }
    }

    public void PressService()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_press_service(_ctx);
        }
    }

    public void PressTest()
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_press_test(_ctx);
        }
    }

    public void SetPlayerAnalog(short sx, short sy, short cx, short cy, byte tl, byte tr)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_set_player_analog(_ctx, 0, sx, sy, cx, cy, tl, tr);
        }
    }

    public bool ApplyPatchFile(string patchPath)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CorePatchHardcoreBlocked"));
            return false;
        }
        if (string.IsNullOrWhiteSpace(patchPath) || !File.Exists(patchPath)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            int rc = NativeCoreBindings.storm_gcw_apply_patch_file(_ctx, patchPath);
            if (rc == 0)
            {
                RefreshVideoInfoLocked();
                StatusMessage?.Invoke(GcwLoc.Format("CorePatchAppliedFmt", Path.GetFileName(patchPath)));
                return true;
            }
            return false;
        }
    }

    public bool SaveState(int slot)
    {
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        Directory.CreateDirectory(StormGcwPaths.StatesDirectory);
        string path = StormGcwPaths.GetSaveStateFilePath(_activeRomKey, slot);
        bool ok;
        byte[]? raProg = null;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            ok = NativeCoreBindings.storm_gcw_save_state_file(_ctx, path) == 0;
            FlushSramLocked();
            if (ok)
            {
                if (!_hardcoreMode)
                {
                    raProg = NativeCoreBindings.SerializeRaProgress(_ctx);
                }
                CopyFrameLocked();
                try
                {
                    string thumbPath = StormGcwPaths.GetSaveStateThumbnailPath(_activeRomKey, slot);
                    lock (_frameLock)
                    {
                        if (_frameBgra.Length >= _frameWidth * _frameHeight * 4 && _frameWidth > 0 && _frameHeight > 0)
                        {
                            WriteBgraPng(thumbPath, _frameBgra, _frameWidth, _frameHeight);
                        }
                    }
                }
                catch
                {
                }
            }
        }
        if (ok && !_hardcoreMode && raProg is { Length: > 0 })
        {
            try { File.WriteAllBytes(path + ".raprog", raProg); } catch { }
        }
        if (ok) StatusMessage?.Invoke(GcwLoc.Format("CoreStateSavedFmt", slot + 1));
        return ok;
    }

    public bool LoadState(int slot)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreLoadHardcoreBlocked"));
            return false;
        }
        if (slot < 0 || slot >= SavestateSlotCount || string.IsNullOrWhiteSpace(_activeRomKey)) return false;
        string path = StormGcwPaths.GetSaveStateFilePath(_activeRomKey, slot);
        if (!File.Exists(path)) return false;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            bool ok = NativeCoreBindings.storm_gcw_load_state_file(_ctx, path) == 0;
            if (ok)
            {
                string progPath = path + ".raprog";
                if (File.Exists(progPath))
                {
                    try
                    {
                        byte[] progBytes = File.ReadAllBytes(progPath);
                        NativeCoreBindings.DeserializeRaProgress(_ctx, progBytes);
                    }
                    catch { }
                }
                CopyFrameLocked();
                StatusMessage?.Invoke(GcwLoc.Format("CoreStateLoadedFmt", slot + 1));
            }
            return ok;
        }
    }

    public bool RewindStep()
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreRewindHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return false;
            NativeCoreBindings.storm_gcw_flush_rewind_audio(_ctx);
            _audioOut.ResetQueue();
            if (NativeCoreBindings.storm_gcw_rewind_step(_ctx) == 0)
            {
                CopyFrameLocked();
                return true;
            }
            return false;
        }
    }

    public int GetRewindAvailableFrames()
    {
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_gcw_rewind_available_frames(_ctx) : 0;
        }
    }

    public int CopyCurrentFrameBgra(ref byte[] dst, out int width, out int height)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            int need = width * height * 4;
            if (dst.Length != need) dst = new byte[need];
            Buffer.BlockCopy(_frameBgra, 0, dst, 0, Math.Min(need, _frameBgra.Length));
            return need;
        }
    }

    public bool CopyFramePairBgra(ref byte[] prevDst, ref byte[] currDst, out int width, out int height, out long seq, out float progress)
    {
        lock (_frameLock)
        {
            width = _frameWidth;
            height = _frameHeight;
            seq = _frameSeq;
            int need = width * height * 4;
            if (need <= 0 || _frameBgra.Length < need || _frameSeq <= 0)
            {
                progress = 0f;
                return false;
            }

            if (currDst.Length != need) currDst = new byte[need];
            if (prevDst.Length != need) prevDst = new byte[need];

            Buffer.BlockCopy(_frameBgra, 0, currDst, 0, need);
            if (_prevFrameBgra.Length >= need)
            {
                Buffer.BlockCopy(_prevFrameBgra, 0, prevDst, 0, need);
            }
            else
            {
                Buffer.BlockCopy(_frameBgra, 0, prevDst, 0, need);
            }

            if (_isPaused || _fastForwardActive || !_isRunning)
            {
                progress = 0f;
            }
            else
            {
                long now = Stopwatch.GetTimestamp();
                long period = Math.Max(1L, _framePeriodTicks);
                progress = Math.Clamp((float)((now - _lastFrameTicks) / (double)period), 0f, 1f);
            }
            return true;
        }
    }

    private static void ApplyRightStickAction(
        string action,
        ref bool rsRewind,
        ref bool rsFf,
        ref bool rsQuickSave,
        ref bool rsQuickLoad,
        ref uint rsKeyMask,
        ref uint rsTurboMask,
        ref bool rsDiscNext)
    {
        switch (action)
        {
            case "Rewind": rsRewind = true; break;
            case "FastForward": rsFf = true; break;
            case "QuickSave": rsQuickSave = true; break;
            case "QuickLoad": rsQuickLoad = true; break;
            case "DiscNext":
            case "DiskFlip":
            case "DiscSwap": rsDiscNext = true; break;
            case "TurboA": rsTurboMask |= (uint)StormKeyMask.A; break;
            case "TurboB": rsTurboMask |= (uint)StormKeyMask.B; break;
            case "TurboL": rsTurboMask |= (uint)StormKeyMask.L; break;
            case "TurboR": rsTurboMask |= (uint)StormKeyMask.R; break;
            case "A": rsKeyMask |= (uint)StormKeyMask.A; break;
            case "B": rsKeyMask |= (uint)StormKeyMask.B; break;
            case "X": rsKeyMask |= (uint)StormKeyMask.X; break;
            case "Y": rsKeyMask |= (uint)StormKeyMask.Y; break;
            case "Z": rsKeyMask |= (uint)StormKeyMask.Z; break;
            case "L": rsKeyMask |= (uint)StormKeyMask.L; break;
            case "R": rsKeyMask |= (uint)StormKeyMask.R; break;
            case "Coin": rsKeyMask |= (uint)StormKeyMask.Coin; break;
            case "Service": rsKeyMask |= (uint)StormKeyMask.Service; break;
            case "Test": rsKeyMask |= (uint)StormKeyMask.Test; break;
            case "Start": rsKeyMask |= (uint)StormKeyMask.Start; break;
            case "Minus": rsKeyMask |= (uint)StormKeyMask.Minus; break;
        }
    }

    private void EmulationLoop()
    {
        var sw = Stopwatch.StartNew();
        double nextFrameDueSec = sw.Elapsed.TotalSeconds;
        long fpsSampleStartTicks = sw.ElapsedTicks;
        int fpsSampleFrames = 0;
        int sramFlushTick = 0;
        bool wasRewinding = false;

        while (!_stopRequested)
        {
            if (_isPaused)
            {
                Thread.Sleep(16);
                nextFrameDueSec = sw.Elapsed.TotalSeconds;
                continue;
            }

            double frameStartMs = sw.Elapsed.TotalMilliseconds;
            var gp = _gamepad.PollFullState((uint)_xInputP1Index, _xInputXyAsTurbo);
            bool p2Connected = _xInputP2Index != _xInputP1Index && _gamepad.IsSlotConnected((uint)_xInputP2Index);
            var gp2 = p2Connected ? _gamepad.PollFullState((uint)_xInputP2Index, _xInputXyAsTurbo) : default;
            float stickX = gp.LeftThumbX;
            float stickY = gp.LeftThumbY;

            bool rsRewind = _uiRewindHeld || _uiRewindLatched;
            bool rsFf = false;
            bool rsQuickSave = false;
            bool rsQuickLoad = false;
            bool rsDiscNext = false;
            uint rsKeyMask = 0;
            uint rsTurboMask = 0;

            bool p1HasRsBinding = !string.Equals(_rsLeftAction, "None", StringComparison.OrdinalIgnoreCase)
                || !string.Equals(_rsRightAction, "None", StringComparison.OrdinalIgnoreCase)
                || !string.Equals(_rsUpAction, "None", StringComparison.OrdinalIgnoreCase)
                || !string.Equals(_rsDownAction, "None", StringComparison.OrdinalIgnoreCase);

            if (_gamepad.IsConnected && (Math.Abs(gp.RightThumbX) > 0.45f || Math.Abs(gp.RightThumbY) > 0.45f))
            {
                if (gp.RightThumbX < -0.45f) ApplyRightStickAction(_rsLeftAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask, ref rsDiscNext);
                if (gp.RightThumbX > 0.45f) ApplyRightStickAction(_rsRightAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask, ref rsDiscNext);
                if (gp.RightThumbY > 0.45f) ApplyRightStickAction(_rsUpAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask, ref rsDiscNext);
                if (gp.RightThumbY < -0.45f) ApplyRightStickAction(_rsDownAction, ref rsRewind, ref rsFf, ref rsQuickSave, ref rsQuickLoad, ref rsKeyMask, ref rsTurboMask, ref rsDiscNext);
            }

            if (_gamepad.IsConnected && _xInputHotkeys.Count > 0)
            {
                foreach (var kv in _xInputHotkeys)
                {
                    bool active = _gamepad.IsTokenPressed((uint)_xInputP1Index, kv.Value);
                    if (string.Equals(kv.Key, "Rewind", StringComparison.OrdinalIgnoreCase))
                    {
                        if (active) rsRewind = true;
                        continue;
                    }
                    if (string.Equals(kv.Key, "FastForward", StringComparison.OrdinalIgnoreCase))
                    {
                        if (active) rsFf = true;
                        continue;
                    }
                    bool was = _xInputHotkeyLatch.Contains(kv.Key);
                    if (active && !was)
                    {
                        _xInputHotkeyLatch.Add(kv.Key);
                        if (string.Equals(kv.Key, "QuickSave", StringComparison.OrdinalIgnoreCase)) rsQuickSave = true;
                        else if (string.Equals(kv.Key, "QuickLoad", StringComparison.OrdinalIgnoreCase)) rsQuickLoad = true;
                        else HotkeyTriggered?.Invoke(kv.Key);
                    }
                    else if (!active && was)
                    {
                        _xInputHotkeyLatch.Remove(kv.Key);
                    }
                }
            }

            if (rsDiscNext)
            {
                lock (_coreLock)
                {
                    if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_disc_swap_next(_ctx);
                }
            }

            if (rsQuickSave && !_rsQuickSaveLatch) SaveState(0);
            _rsQuickSaveLatch = rsQuickSave;

            if (rsQuickLoad && !_rsQuickLoadLatch) LoadState(0);
            _rsQuickLoadLatch = rsQuickLoad;

            if (rsFf && !_rsFastForwardActive)
            {
                SetFastForward(true, Math.Max(_fastForwardMult, 2.0f));
                _rsFastForwardActive = true;
            }
            else if (!rsFf && _rsFastForwardActive)
            {
                SetFastForward(false, _fastForwardMult);
                _rsFastForwardActive = false;
            }

            int steps = _fastForwardActive ? Math.Clamp((int)Math.Round(_fastForwardMult), 2, 8) : 1;
            uint turboSources = _keyboardTurboMask | _overlayTurboMask | gp.TurboMask | rsTurboMask;
            double turboPeriodMs = 1000.0 / Math.Clamp(_turboRateHz, 5, 30);
            bool turboOn = turboSources != 0 && ((sw.Elapsed.TotalMilliseconds % turboPeriodMs) < (turboPeriodMs * 0.5));
            uint combinedMask = _keyboardMask | _overlayMask | gp.ButtonMask | rsKeyMask | (turboOn ? turboSources : 0u);
            uint p2Mask = p2Connected ? gp2.ButtonMask : 0u;

            int rwAvail = 0;
            float rumble = 0f;

            lock (_coreLock)
            {
                if (_ctx == nint.Zero || _stopRequested) break;

                if (rsRewind && !_hardcoreMode)
                {
                    if (!wasRewinding)
                    {
                        wasRewinding = true;
                        NativeCoreBindings.storm_gcw_set_rewind_active(_ctx, 1);
                        NativeCoreBindings.storm_gcw_flush_rewind_audio(_ctx);
                        _audioOut.ResetQueue();
                    }
                    float rwM = Math.Clamp(_rewindSpeedMult, 0.5f, 4.0f);
                    float rwRate = rwM <= 0.55f ? 0.10f
                        : rwM <= 1.05f ? 0.25f
                        : rwM <= 1.55f ? 0.50f
                        : rwM <= 2.05f ? 1.00f
                        : rwM <= 3.05f ? 2.00f
                        : 3.50f;
                    int rwRc = NativeCoreBindings.storm_gcw_rewind_step_speed(_ctx, rwRate);
                    if (rwRc == 0)
                    {
                        CopyFrameLocked();
                    }
                    rumble = 0f;
                    _lastRumble = 0f;
                    rwAvail = NativeCoreBindings.storm_gcw_rewind_available_frames(_ctx);
                    if ((rwRc != 0 || rwAvail <= 0) && _uiRewindLatched)
                    {
                        _uiRewindLatched = false;
                    }
                }
                else
                {
                    if (wasRewinding)
                    {
                        wasRewinding = false;
                        NativeCoreBindings.storm_gcw_set_rewind_active(_ctx, 0);
                    }
                    NativeCoreBindings.storm_gcw_set_player_keys(_ctx, 0, combinedMask);
                    NativeCoreBindings.storm_gcw_set_player_keys(_ctx, 1, p2Mask);
                    if (_gamepad.IsConnected)
                    {
                        short cX = p1HasRsBinding ? (short)0 : (short)Math.Clamp(gp.RightThumbX * 32767f, -32767f, 32767f);
                        short cY = p1HasRsBinding ? (short)0 : (short)Math.Clamp(-gp.RightThumbY * 32767f, -32767f, 32767f);
                        NativeCoreBindings.storm_gcw_set_player_analog(
                            _ctx,
                            0,
                            (short)Math.Clamp(stickX * 32767f, -32767f, 32767f),
                            (short)Math.Clamp(-stickY * 32767f, -32767f, 32767f),
                            cX,
                            cY,
                            gp.LeftTrigger,
                            gp.RightTrigger);
                    }
                    if (p2Connected)
                    {
                        NativeCoreBindings.storm_gcw_set_player_analog(
                            _ctx,
                            1,
                            (short)Math.Clamp(gp2.LeftThumbX * 32767f, -32767f, 32767f),
                            (short)Math.Clamp(-gp2.LeftThumbY * 32767f, -32767f, 32767f),
                            (short)Math.Clamp(gp2.RightThumbX * 32767f, -32767f, 32767f),
                            (short)Math.Clamp(-gp2.RightThumbY * 32767f, -32767f, 32767f),
                            gp2.LeftTrigger,
                            gp2.RightTrigger);
                    }

                    for (int s = 0; s < steps; s++)
                    {
                        NativeCoreBindings.storm_gcw_run_frame(_ctx);
                    }

                    NativeCoreBindings.storm_gcw_set_audio_buffer_level(_ctx, _audioOut.GetQueueFillRatio());
                    fixed (short* aPtr = _audioScratch)
                    {
                        bool submitAudio = !_fastForwardActive || (!_muteAudioOnFastForward && steps <= 4);
                        while (true)
                        {
                            int gotFrames = NativeCoreBindings.storm_gcw_read_audio(_ctx, aPtr, 4096);
                            if (gotFrames <= 0) break;
                            if (submitAudio)
                            {
                                _audioOut.SubmitSamples(_audioScratch.AsSpan(0, gotFrames * 2), gotFrames);
                            }
                            if (gotFrames < 4096) break;
                        }
                    }

                    CopyFrameLocked();
                    rumble = NativeCoreBindings.storm_gcw_get_rumble_strength(_ctx, 0);
                    _gamepad.UpdateRumble(rumble);
                    _lastRumble = rumble;

                    rwAvail = NativeCoreBindings.storm_gcw_rewind_available_frames(_ctx);

                    sramFlushTick++;
                    if (sramFlushTick >= 180)
                    {
                        sramFlushTick = 0;
                        FlushSramLocked();
                    }
                }
            }

            _frameCounter++;
            fpsSampleFrames++;
            _lastFrameMs = sw.Elapsed.TotalMilliseconds - frameStartMs;

            double elapsedFpsWindow = (double)(sw.ElapsedTicks - fpsSampleStartTicks) / Stopwatch.Frequency;
            if (elapsedFpsWindow >= 0.5)
            {
                _measuredFps = fpsSampleFrames / elapsedFpsWindow;
                fpsSampleFrames = 0;
                fpsSampleStartTicks = sw.ElapsedTicks;
            }

            FrameCompleted?.Invoke(new GcwFrameMetrics(
                _frameWidth,
                _frameHeight,
                _targetFps,
                _measuredFps,
                _lastFrameMs,
                rumble,
                rwAvail,
                _activeCoreName));

            // High-precision Stopwatch 59.7275 Hz frame pacing
            double stepPeriod = 1.0 / Math.Max(30.0, _targetFps);
            nextFrameDueSec += stepPeriod;
            double now = sw.Elapsed.TotalSeconds;
            if (now - nextFrameDueSec > 0.1)
            {
                nextFrameDueSec = now;
            }

            while (true)
            {
                double rem = nextFrameDueSec - sw.Elapsed.TotalSeconds;
                if (rem <= 0 || _stopRequested) break;
                if (rem > 0.0025)
                {
                    Thread.Sleep(1);
                }
                else
                {
                    Thread.SpinWait(64);
                }
            }
        }
    }


    public void SetPlayerKeys(int player0To3, uint mask)
    {
        lock (_coreLock)
        {
            if (_ctx != nint.Zero) NativeCoreBindings.storm_gcw_set_player_keys(_ctx, player0To3, mask);
        }
    }

    private static void WriteRgbaPng(string path, uint[] rgbaPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0; // filter None
            for (int x = 0; x < w; x++)
            {
                uint px = rgbaPixels[y * w + x];
                int o = rowOff + 1 + x * 4;
                raw[o] = (byte)(px & 0xFF);
                raw[o + 1] = (byte)((px >> 8) & 0xFF);
                raw[o + 2] = (byte)((px >> 16) & 0xFF);
                raw[o + 3] = (byte)((px >> 24) & 0xFF);
            }
        });
    }

    private static void WriteBgraPng(string path, byte[] bgraPixels, int w, int h)
    {
        WritePngCore(path, w, h, (raw, y) =>
        {
            int rowOff = y * (1 + w * 4);
            raw[rowOff] = 0;
            for (int x = 0; x < w; x++)
            {
                int srcOff = (y * w + x) * 4;
                int o = rowOff + 1 + x * 4;
                raw[o] = bgraPixels[srcOff + 2];     // R
                raw[o + 1] = bgraPixels[srcOff + 1]; // G
                raw[o + 2] = bgraPixels[srcOff];     // B
                raw[o + 3] = bgraPixels[srcOff + 3]; // A
            }
        });
    }

    private static void WritePngCore(string path, int w, int h, Action<byte[], int> fillRow)
    {
        using var fs = File.Create(path);
        fs.Write([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);

        byte[] ihdr = new byte[13];
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(0, 4), w);
        BinaryPrimitives.WriteInt32BigEndian(ihdr.AsSpan(4, 4), h);
        ihdr[8] = 8; // bit depth
        ihdr[9] = 6; // RGBA
        WritePngChunk(fs, "IHDR", ihdr);

        byte[] raw = new byte[h * (1 + w * 4)];
        for (int y = 0; y < h; y++)
        {
            fillRow(raw, y);
        }
        using var compMs = new MemoryStream();
        using (var zs = new ZLibStream(compMs, CompressionLevel.Fastest, leaveOpen: true))
        {
            zs.Write(raw, 0, raw.Length);
        }
        WritePngChunk(fs, "IDAT", compMs.ToArray());
        WritePngChunk(fs, "IEND", []);
    }

    private static void WritePngChunk(Stream s, string type, byte[] data)
    {
        Span<byte> len = stackalloc byte[4];
        BinaryPrimitives.WriteInt32BigEndian(len, data.Length);
        s.Write(len);
        byte[] t = System.Text.Encoding.ASCII.GetBytes(type);
        s.Write(t);
        if (data.Length > 0) s.Write(data);
        uint crc = 0xFFFFFFFFu;
        crc = UpdateCrc32(crc, t);
        crc = UpdateCrc32(crc, data);
        crc ^= 0xFFFFFFFFu;
        Span<byte> cb = stackalloc byte[4];
        BinaryPrimitives.WriteUInt32BigEndian(cb, crc);
        s.Write(cb);
    }

    private static uint UpdateCrc32(uint crc, ReadOnlySpan<byte> buf)
    {
        foreach (byte b in buf)
        {
            crc ^= b;
            for (int k = 0; k < 8; k++)
            {
                crc = (crc & 1) != 0 ? (crc >> 1) ^ 0xEDB88320u : (crc >> 1);
            }
        }
        return crc;
    }

    public int MemSearchReset(StormMemoryRegion region, int valueSizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreRamHardcoreBlocked"));
            return 0;
        }
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_gcw_mem_search_reset(_ctx, (int)region, valueSizeBytes) : 0;
        }
    }

    public int MemSearchFilter(StormSearchCmp cmpOp, uint targetValue)
    {
        if (_hardcoreMode) return 0;
        lock (_coreLock)
        {
            return _ctx != nint.Zero ? NativeCoreBindings.storm_gcw_mem_search_filter(_ctx, (int)cmpOp, targetValue) : 0;
        }
    }

    public List<(uint Offset, uint Value)> MemSearchGetResults(int maxResults = 64)
    {
        var list = new List<(uint, uint)>();
        if (_hardcoreMode) return list;
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return list;
            int cap = Math.Clamp(maxResults, 1, 256);
            uint* addrs = stackalloc uint[cap];
            uint* vals = stackalloc uint[cap];
            int count = NativeCoreBindings.storm_gcw_mem_search_get_results(_ctx, addrs, vals, cap);
            for (int i = 0; i < count; i++) list.Add((addrs[i], vals[i]));
        }
        return list;
    }

    public bool WriteMemoryValue(StormMemoryRegion region, uint offset, uint value, int sizeBytes)
    {
        if (_hardcoreMode)
        {
            StatusMessage?.Invoke(GcwLoc.T("CoreWriteRamHardcoreBlocked"));
            return false;
        }
        lock (_coreLock)
        {
            if (_ctx == nint.Zero) return false;
            int sz = Math.Clamp(sizeBytes, 1, 4);
            byte* buf = stackalloc byte[4];
            buf[0] = (byte)(value & 0xFF);
            buf[1] = (byte)((value >> 8) & 0xFF);
            buf[2] = (byte)((value >> 16) & 0xFF);
            buf[3] = (byte)((value >> 24) & 0xFF);
            return NativeCoreBindings.storm_gcw_write_memory(_ctx, (int)region, offset, buf, (nuint)sz) == 0;
        }
    }

    public void SetHardcoreMode(bool enabled, GcwAppSettings settings, GcwCheatService cheatService, RetroAchievementsService raService)
    {
        _raService = raService;
        bool wasHardcore = _hardcoreMode;
        _hardcoreMode = enabled && raService.IsEnabled;
        raService.IsHardcoreMode = enabled;
        settings.RetroAchievementsHardcoreMode = enabled;

        if (_ctx == nint.Zero || !NativeCoreBindings.IsAvailable)
        {
            return;
        }

        if (_hardcoreMode)
        {
            bool needsReset = false;
            lock (_coreLock)
            {
                if (_isRunning)
                {
                    NativeCoreBindings.storm_gcw_cheats_clear(_ctx);
                    if (_fastForwardActive && _fastForwardMult < 1.0f)
                    {
                        _fastForwardActive = false;
                        _fastForwardMult = 1.0f;
                        NativeCoreBindings.storm_gcw_set_fast_forward(_ctx, 1.0f);
                    }
                }
                int rc = NativeCoreBindings.storm_gcw_set_hardcore_mode(_ctx, 1);
                needsReset = _isRunning && (rc == 1 || !wasHardcore);
                if (needsReset)
                {
                    FlushSramLocked();
                    NativeCoreBindings.storm_gcw_reset(_ctx);
                    NativeCoreBindings.storm_gcw_ra_reset(_ctx);
                }
            }
            ApplySettings(settings, hardcoreActive: true);
            if (needsReset)
            {
                lock (_raStateLock)
                {
                    _measuredProgress.Clear();
                    _primedAchievements.Clear();
                }
                if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
                {
                    _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
                }
                StatusMessage?.Invoke(GcwLoc.T("CoreHardcoreActivated"));
            }
        }
        else
        {
            lock (_coreLock)
            {
                NativeCoreBindings.storm_gcw_set_hardcore_mode(_ctx, 0);
                if (_isRunning)
                {
                    cheatService.ApplyToNative(_ctx, cheatsAllowed: true);
                }
            }
            ApplySettings(settings, hardcoreActive: false);
            if (_activeRaSession != null && !string.IsNullOrWhiteSpace(_activeGameHash))
            {
                _ = ActivateRaSessionAsync(_activeRaSession, _activeGameHash);
            }
            if (wasHardcore && _isRunning)
            {
                StatusMessage?.Invoke(GcwLoc.T("CoreSwitchedCasual"));
            }
        }
    }

    public Task ActivateRaSessionAsync(RaGameSessionInfo session, string gameHash, CancellationToken ct = default)
    {
        var raService = _raService;
        if (_ctx == nint.Zero || !_isRunning || raService == null || !raService.IsEnabled)
        {
            return Task.CompletedTask;
        }

        bool hardcore = _hardcoreMode;
        lock (_raStateLock)
        {
            _activeRaSession = session;
            _activeGameHash = gameHash;
            _measuredProgress.Clear();
            _primedAchievements.Clear();
            _currentRichPresence = string.Empty;
        }

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return Task.CompletedTask;
            NativeCoreBindings.storm_gcw_ra_clear_all(_ctx);
            NativeCoreBindings.storm_gcw_set_hardcore_mode(_ctx, hardcore ? 1 : 0);

            foreach (var ach in session.Achievements)
            {
                bool isCore = ach.Flags == 3 || ach.Flags == 0;
                if (!isCore && (hardcore || !raService.IsUnofficialEnabled)) continue;

                bool alreadyEarned = hardcore ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                if (alreadyEarned && !raService.IsEncoreMode) continue;
                if (string.IsNullOrWhiteSpace(ach.MemAddr)) continue;

                NativeCoreBindings.storm_gcw_ra_activate_achievement(_ctx, (uint)ach.Id, ach.MemAddr);
            }

            if (hardcore || raService.LeaderboardsEnabled)
            {
                foreach (var lb in session.Leaderboards)
                {
                    if (string.IsNullOrWhiteSpace(lb.Mem)) continue;
                    NativeCoreBindings.storm_gcw_ra_activate_leaderboard(_ctx, (uint)lb.Id, lb.Mem, lb.Format);
                }
            }

            if ((hardcore || raService.IsRichPresenceEnabled) && !string.IsNullOrWhiteSpace(session.RichPresencePatch))
            {
                NativeCoreBindings.storm_gcw_ra_activate_rich_presence(_ctx, session.RichPresencePatch);
            }
        }

        return raService.StartSessionAsync(session.GameId, gameHash, hardcore, ct).ContinueWith(_ =>
        {
            RaSessionActivated?.Invoke(session, hardcore);
            StartRaPingTimer();
        }, TaskScheduler.Default);
    }

    public void PollRaEvents()
    {
        if (_ctx == nint.Zero || !_isRunning || _isPaused || _raService == null || !_raService.IsEnabled) return;

        List<StormGcwRaEvent>? events = null;
        string? rpSnapshot = null;

        lock (_coreLock)
        {
            if (_ctx == nint.Zero || !_isRunning) return;
            for (int i = 0; i < 32; i++)
            {
                if (!NativeCoreBindings.PollRaEvent(_ctx, out var ev)) break;
                events ??= [];
                events.Add(ev);
            }

            if ((_frameCounter % 120) == 0)
            {
                string rp = NativeCoreBindings.GetRichPresence(_ctx);
                if (!string.Equals(rp, _currentRichPresence, StringComparison.Ordinal))
                {
                    _currentRichPresence = rp;
                    rpSnapshot = rp;
                }
            }
        }

        if (rpSnapshot != null)
        {
            RaRichPresenceUpdated?.Invoke(rpSnapshot);
        }

        if (events == null) return;

        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }

        foreach (var ev in events)
        {
            var type = (StormRaEventType)ev.type;
            string fmt = ev.GetFormatted();
            switch (type)
            {
                case StormRaEventType.AchTriggered:
                {
                    var ach = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)
                        ?? new RaAchievementInfo((int)ev.id, GcwLoc.Format("CoreAchFallbackFmt", ev.id), string.Empty, 0, string.Empty, string.Empty, false, false);
                    bool hc = _hardcoreMode;
                    if (hc && ach.Flags != 3 && ach.Flags != 0) break;
                    bool alreadyEarned = hc ? ach.UnlockedHardcore : (ach.Unlocked || ach.UnlockedHardcore);
                    lock (_raStateLock)
                    {
                        _primedAchievements.Remove(ev.id);
                    }
                    RaChallengePrimedChanged?.Invoke(ev.id, ach.Title, false);
                    RaAchievementUnlocked?.Invoke(ach, hc);
                    if (!alreadyEarned)
                    {
                        _ = Task.Run(() => _raService.AwardAchievementAsync((int)ev.id, hc, gameHash));
                    }
                    break;
                }
                case StormRaEventType.AchPrimed:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? GcwLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Add(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, true);
                    break;
                }
                case StormRaEventType.AchUnprimed:
                case StormRaEventType.AchReset:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? GcwLoc.Format("CoreChallengeFallbackFmt", ev.id);
                    lock (_raStateLock) _primedAchievements.Remove(ev.id);
                    RaChallengePrimedChanged?.Invoke(ev.id, title, false);
                    break;
                }
                case StormRaEventType.AchMeasured:
                {
                    string title = session?.Achievements.FirstOrDefault(a => a.Id == (int)ev.id)?.Title ?? GcwLoc.Format("CoreAchFallbackFmt", ev.id);
                    lock (_raStateLock)
                    {
                        _measuredProgress[ev.id] = (ev.value, ev.target, fmt);
                    }
                    RaMeasuredProgressUpdated?.Invoke(ev.id, title, ev.value, ev.target, fmt);
                    break;
                }
                case StormRaEventType.LboardStarted:
                case StormRaEventType.LboardUpdated:
                case StormRaEventType.LboardCanceled:
                case StormRaEventType.LboardTriggered:
                {
                    string title = session?.Leaderboards.FirstOrDefault(l => l.Id == (int)ev.id)?.Title ?? GcwLoc.Format("CoreLbFallbackFmt", ev.id);
                    RaLeaderboardUpdated?.Invoke(ev.id, title, ev.value, fmt, type);
                    if (type == StormRaEventType.LboardTriggered && _hardcoreMode)
                    {
                        int score = ev.value;
                        uint lbId = ev.id;
                        _ = Task.Run(() => _raService.SubmitLeaderboardAsync((int)lbId, score, gameHash, true));
                    }
                    break;
                }
            }
        }
    }

    private void StartRaPingTimer()
    {
        StopRaPingTimer();
        _raPingTimer = new Timer(_ => _ = SendRaPingTickAsync(), null, TimeSpan.FromSeconds(5), TimeSpan.FromMinutes(2));
    }

    private void StopRaPingTimer()
    {
        _raPingTimer?.Dispose();
        _raPingTimer = null;
    }

    private Task SendRaPingTickAsync()
    {
        var raService = _raService;
        if (!_isRunning || raService == null || !raService.IsLoggedIn) return Task.CompletedTask;
        RaGameSessionInfo? session;
        string gameHash;
        lock (_raStateLock)
        {
            session = _activeRaSession;
            gameHash = _activeGameHash;
        }
        if (session == null || session.GameId <= 0) return Task.CompletedTask;

        string rp = string.Empty;
        lock (_coreLock)
        {
            if (_ctx != nint.Zero && _isRunning)
            {
                rp = NativeCoreBindings.GetRichPresence(_ctx);
                _currentRichPresence = rp;
            }
        }
        if (!string.IsNullOrEmpty(rp)) RaRichPresenceUpdated?.Invoke(rp);
        return raService.SendPingAsync(session.GameId, gameHash, rp, _hardcoreMode);
    }

    private void RefreshVideoInfoLocked()
    {
        if (_ctx == nint.Zero) return;
        int w = 0, h = 0;
        float fps = 0f;
        if (NativeCoreBindings.storm_gcw_get_video_info(_ctx, &w, &h, &fps) == 0 && w > 0 && h > 0)
        {
            int upW = w, upH = h;
            NativeCoreBindings.storm_gcw_get_upscaled_size(_ctx, &upW, &upH);
            if (upW > 0 && upH > 0) { w = upW; h = upH; }
            lock (_frameLock)
            {
                _frameWidth = w;
                _frameHeight = h;
                _targetFps = fps > 10f ? fps : (float)NominalGbaFps;
                _framePeriodTicks = (long)Math.Round(Stopwatch.Frequency / Math.Max(30.0, _targetFps));
                int bytes = w * h * 4;
                if (_frameBgra.Length != bytes)
                {
                    _frameBgra = new byte[bytes];
                    _prevFrameBgra = new byte[bytes];
                    _frameSeq = 0;
                }
                else if (_prevFrameBgra.Length != bytes)
                {
                    _prevFrameBgra = new byte[bytes];
                }
            }
        }
    }

    private void CopyFrameLocked()
    {
        if (_ctx == nint.Zero) return;
        int upW = 0, upH = 0;
        NativeCoreBindings.storm_gcw_get_upscaled_size(_ctx, &upW, &upH);
        lock (_frameLock)
        {
            int w = upW > 0 ? upW : _frameWidth;
            int h = upH > 0 ? upH : _frameHeight;
            _frameWidth = w;
            _frameHeight = h;
            int need = w * h * 4;
            if (_frameBgra.Length == need)
            {
                if (_prevFrameBgra.Length != need)
                {
                    _prevFrameBgra = new byte[need];
                }
                if (_frameSeq > 0)
                {
                    (_prevFrameBgra, _frameBgra) = (_frameBgra, _prevFrameBgra);
                }
            }
            else
            {
                _frameBgra = new byte[need];
                _prevFrameBgra = new byte[need];
                _frameSeq = 0;
            }
            fixed (byte* dst = _frameBgra)
            {
                NativeCoreBindings.storm_gcw_copy_upscaled_frame(_ctx, (uint*)dst, w, (int)StormPixelFormat.Bgra8888);
            }
            if (_frameSeq == 0)
            {
                Buffer.BlockCopy(_frameBgra, 0, _prevFrameBgra, 0, need);
            }
            _frameSeq++;
            _lastFrameTicks = Stopwatch.GetTimestamp();
        }
    }

    private void FlushSramLocked()
    {
        if (_ctx == nint.Zero || string.IsNullOrWhiteSpace(_activeSramPath)) return;
        if (NativeCoreBindings.storm_gcw_is_sram_dirty(_ctx) != 0 || !_sramLoaded)
        {
            Directory.CreateDirectory(StormGcwPaths.SavesDirectory);
            if (NativeCoreBindings.storm_gcw_save_sram_file(_ctx, _activeSramPath) == 0)
            {
                _sramLoaded = true;
            }
        }
    }

    private void TryAutoApplyAdjacentPatchLocked(string romPath)
    {
        string dir = Path.GetDirectoryName(romPath) ?? string.Empty;
        string stem = Path.GetFileNameWithoutExtension(romPath);
        string[] exts = [".bps", ".ups", ".ips"];
        foreach (string ext in exts)
        {
            string candidate = Path.Combine(dir, stem + ext);
            if (File.Exists(candidate))
            {
                NativeCoreBindings.storm_gcw_apply_patch_file(_ctx, candidate);
                return;
            }
        }
    }

    public void Dispose()
    {
        Stop();
        _audioOut.Dispose();
        lock (_coreLock)
        {
            if (_ctx != nint.Zero)
            {
                NativeCoreBindings.storm_gcw_destroy(_ctx);
                _ctx = nint.Zero;
            }
        }
    }
}
