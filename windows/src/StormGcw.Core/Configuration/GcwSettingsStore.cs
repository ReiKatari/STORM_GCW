// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using StormGcw.Core.Native;
using StormGcw.Core.Paths;

namespace StormGcw.Core.Configuration;

public enum GameCubeConsoleSkin
{
    None = 0,
    Indigo = 1,
    JetBlack = 2,
    Platinum = 3,
    SpiceOrange = 4,
    SymphonicGreen = 5,
    EmeraldBlue = 6,
    HanshinTigers = 7,
    TransparentCrystal = 8,
    StormAurora = 9,
    StormStyle = 10,
}

public enum PanasonicQConsoleSkin
{
    None = 0,
    SlGc10Silver = 1,
    BrushedChrome = 2,
    DvdObsidian = 3,
    OledBlue = 4,
    PlatinumAudio = 5,
    TitaniumMirror = 6,
    GoldEdition = 7,
    TransparentCrystal = 8,
    StormAurora = 9,
    StormStyle = 10,
}

public enum WiiConsoleSkin
{
    None = 0,
    ArcticWhite = 1,
    JetBlack = 2,
    CrimsonRed = 3,
    CobaltBlue = 4,
    FamilyEdition = 5,
    MiniRedBlack = 6,
    GoldEdition = 7,
    TransparentCrystal = 8,
    StormAurora = 9,
    StormStyle = 10,
}

public enum TriforceConsoleSkin
{
    None = 0,
    SegaVirtua = 1,
    FZeroAxDeluxe = 2,
    MarioKartGp = 3,
    NamcoCabinet = 4,
    SteelJvs = 5,
    CyberBlue = 6,
    GoldEdition = 7,
    TransparentCrystal = 8,
    StormAurora = 9,
    StormStyle = 10,
}

public enum WiiBasedConsoleSkin
{
    None = 0,
    TatsunokoCab = 1,
    NamcoArcade = 2,
    TaitoTypeX = 3,
    SteelCabinet = 4,
    NeonCrimson = 5,
    CobaltCab = 6,
    GoldEdition = 7,
    TransparentCrystal = 8,
    StormAurora = 9,
    StormStyle = 10,
}

public enum OverlayBezelStyle
{
    None = 0,
    MinimalFrame = 1,
    ClassicBezel = 2,
    GlassDeck = 3,
    RetroPlastic = 4,
    StormNeonDeck = 5,
    CyberGrid = 6,
    ArcadeMarquee = 7,
}

public enum SystemBezelTheme
{
    None = 0,
    HardwareArt = 1,
    ClassicCartridge = 2,
    SuperBorder = 3,
    CyberArcade = 4,
    MuseumDark = 5,
    RetroMagazine = 6,
    CustomPng = 7,
}

public enum OverlayButtonStyle
{
    GameCubeIndigo = 0,
    QPlatinum = 1,
    WiiFrost = 2,
    TriforceCrimson = 3,
    WiiArcadeBlue = 4,
    ArcadeNeonBlue = 5,
    StormNeon = 6,
    MatteDark = 7,
    CrystalGlass = 8,
    Cyberpunk = 9,
    Sakura = 10,
    CrimsonGold = 11,
    EmeraldMint = 12,
    MinimalBlack = 13,
    SmokedGlass = 14,
    StudioCyan = 15,
}

public enum GcwScaleMode
{
    AspectFit = 0,
    IntegerPixelPerfect = 1,
    StretchFill = 2,
}

public sealed class ScreenRectSettings
{
    public bool UseCustom { get; set; } = false;
    public int ScreenPreset { get; set; } = 0;
    public bool HideSkinInFullscreen { get; set; } = true;
    public float CenterX { get; set; } = 0.50f;
    public float CenterY { get; set; } = 0.46f;
    public float WidthFraction { get; set; } = 0.84f;
    public float HeightFraction { get; set; } = 0.80f;
    public int RotationDeg { get; set; } = 0;
}

public sealed class SystemOverlayProfile
{
    public OverlayBezelStyle OverlayLayout { get; set; } = OverlayBezelStyle.GlassDeck;
    public OverlayButtonStyle ButtonStyle { get; set; } = OverlayButtonStyle.StormNeon;
    public StormVideoFilter LcdFilter { get; set; } = StormVideoFilter.Fsr3;
    public string RetroArchShaderPath { get; set; } = string.Empty;
    public float Opacity { get; set; } = 0.88f;
    public float Scale { get; set; } = 1.0f;
    public bool ShowControlsDeck { get; set; } = true;
    public bool ShowPlatformActions { get; set; } = true;
    public bool SeparateABButtons { get; set; } = false;
    public int AbSpacingPercent { get; set; } = 128;
    public bool ShowTurboButtons { get; set; } = false;
    public int LeftControlMode { get; set; } = 1; // 0=D-Pad (consoles), 1=Virtual Stick/Arcade Lever, 2=Floating Stick
    public bool UseLeftHandedMode { get; set; } = false;
    public int GetEffectiveLeftControlMode(StormPlatform platform) =>
        (platform is StormPlatform.Triforce or StormPlatform.WiiBased)
            ? (LeftControlMode == 2 ? 2 : 1)
            : Math.Clamp(LeftControlMode, 0, 2);
    public SystemBezelTheme BezelTheme { get; set; } = SystemBezelTheme.None;
    public string CustomBezelPath { get; set; } = string.Empty;
    public int BezelDimmingPercent { get; set; } = 100;
    public ScreenRectSettings ScreenRect { get; set; } = new();
}

public sealed class GcwAppSettings
{
    // Appearance & Window
    public string Theme { get; set; } = "STORM MIDNIGHT";
    public string AccentName { get; set; } = "DefaultThemeAccent";
    public string TypographyName { get; set; } = "Inter";
    public string Language { get; set; } = "ru";
    public double UiScaleFactor { get; set; } = 0.0;
    public double WindowWidth { get; set; } = 1320;
    public double WindowHeight { get; set; } = 840;
    public bool WindowMaximized { get; set; } = false;
    public bool UiTactileAudioEnabled { get; set; } = true;
    public bool MinimizeToTrayOnClose { get; set; } = true;
    public bool AutoCheckUpdates { get; set; } = true;
    public string DefaultUpdateSource { get; set; } = "ask";
    [JsonIgnore]
    public int DefaultUpdateSourceSetting
    {
        get => string.Equals(DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? 2
            : (string.Equals(DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? 0 : 1);
        set => DefaultUpdateSource = value switch
        {
            0 => "ask",
            2 => "github",
            _ => "storm",
        };
    }
    public bool AutoCheckGameUpdates { get; set; } = true;
    public string UpdateChannel { get; set; } = "stable";
    public bool SgwDirectPlayEnabled { get; set; } = false;
    public string SkippedUpdateVersion { get; set; } = string.Empty;
    public bool Show3DBootSplash { get; set; } = false;
    public bool AutoFetchCovers { get; set; } = false;
    public bool ShowTranslateButton { get; set; } = false; // Hidden by default

    // Badges & Covers
    public bool ShowLibretroCovers { get; set; } = true;
    public bool ShowRaCovers { get; set; } = false;
    public bool ShowPlatformBadge { get; set; } = false;
    public bool ShowRegionBadge { get; set; } = true;
    public bool ShowHardwareBadges { get; set; } = true;
    public bool ShowRaBadge { get; set; } = true;
    public int UiBadgeDefaultsVersion { get; set; } = 2;

    // Hardware Optimization & 5-Profile STORM COMPILER
    public StormOptimizationProfile OptimizationProfile { get; set; } = StormOptimizationProfile.Balanced;
    public bool EnableStormCompiler { get; set; } = true;
    public int StormCompilerMode { get; set; } = (int)StormGcw.Core.Native.StormCompilerMode.Auto;

    // GameCube / Panasonic Q / Wii / Triforce / Wii Based Dolphin Core Settings
    public StormGcwRegion RegionMode { get; set; } = StormGcwRegion.Auto;
    public StormGcwCpuCore CpuCore { get; set; } = StormGcwCpuCore.Auto;
    public bool DualCore { get; set; } = true;
    public bool FastDiscSpeed { get; set; } = false;
    public bool SkipGcBios { get; set; } = true;
    public bool Widescreen169 { get; set; } = false;
    public bool ProgressiveScan { get; set; } = true;
    public int WiiLanguage { get; set; } = 1;
    public bool SensorBarTop { get; set; } = false;
    public StormGcwControllerMode WiimoteControllerMode { get; set; } = StormGcwControllerMode.Auto;
    public bool WiimoteGyroEnabled { get; set; } = true;
    public string BiosDir { get; set; } = string.Empty;

    public int RunAheadFrames { get; set; } = 0;
    public bool RewindEnabled { get; set; } = true;
    public int RewindBufferMb { get; set; } = 32;
    public int RewindInterval { get; set; } = 2;
    public float RewindSpeedMultiplier { get; set; } = 1.0f;
    public float FastForwardMultiplier { get; set; } = 3.0f;
    public bool ShowTouchControls { get; set; } = true;
    public bool HideTouchOnGamepad { get; set; } = true;
    public string FastForwardMode { get; set; } = "toggle";
    public bool ScreenViewLocked { get; set; } = false;

    // Video & Shaders
    public int GraphicsBackend { get; set; } = 1; // 0=OpenGL, 1=Vulkan
    public StormColorCorrectionMode ColorCorrectionMode { get; set; } = StormColorCorrectionMode.Disabled;
    public StormVideoFilter VideoFilter { get; set; } = StormVideoFilter.Fsr3;
    public int FsrSharpness { get; set; } = 65;
    public int FsrQualityMode { get; set; } = 1; // Super Quality 80% default
    public bool FrameGeneration { get; set; } = false;
    public int Depth3dMode { get; set; } = 0;
    public int Depth3dStrength { get; set; } = 50;
    public GcwScaleMode ScaleMode { get; set; } = GcwScaleMode.AspectFit;
    public int ResolutionScale { get; set; } = 2;
    public StormUpscaleMode UpscaleMode { get; set; } = StormUpscaleMode.None;
    public int CpuOverclockPct { get; set; } = 100;
    public int FrameSkip { get; set; } = 0;
    public bool ShowFpsOverlay { get; set; } = false;

    // Audio & 6-Channel Mixer
    public StormAudioHighpassMode AudioHighpassMode { get; set; } = StormAudioHighpassMode.Accurate;
    public StormAudioInterpMode AudioInterpMode { get; set; } = StormAudioInterpMode.Hermite;
    public float MasterVolume { get; set; } = 1.0f;
    public float[] ChannelVolumes { get; set; } = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
    public bool DynamicRateControl { get; set; } = true;
    public float DrcMaxSkew { get; set; } = 0.005f;
    public bool AudioMuted { get; set; } = false;
    public int AudioStereoPanorama { get; set; } = 0;
    public string TvCalibrationMode { get; set; } = "off";
    public bool TvCalibrationAsBackground { get; set; } = false;
    public bool MuteAudioOnFastForward { get; set; } = false;

    // Independent Per-System 3D Console Skins (OFF by default; 10 per platform = 50 total)
    public bool ConsoleSkinEnabled { get; set; } = false;
    public GameCubeConsoleSkin GameCubeConsoleSkin { get; set; } = GameCubeConsoleSkin.Indigo;
    public PanasonicQConsoleSkin PanasonicQConsoleSkin { get; set; } = PanasonicQConsoleSkin.SlGc10Silver;
    public WiiConsoleSkin WiiConsoleSkin { get; set; } = WiiConsoleSkin.ArcticWhite;
    public TriforceConsoleSkin TriforceConsoleSkin { get; set; } = TriforceConsoleSkin.SegaVirtua;
    public WiiBasedConsoleSkin WiiBasedConsoleSkin { get; set; } = WiiBasedConsoleSkin.TatsunokoCab;
    public bool SkinNightDimming { get; set; } = false;

    // Independent Per-System Overlay Profiles across all 5 platforms
    public SystemOverlayProfile GameCubeOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.ClassicBezel,
        ButtonStyle = OverlayButtonStyle.GameCubeIndigo,
        LcdFilter = StormVideoFilter.Fsr3,
    };

    public SystemOverlayProfile PanasonicQOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.GlassDeck,
        ButtonStyle = OverlayButtonStyle.QPlatinum,
        LcdFilter = StormVideoFilter.Fsr3,
    };

    public SystemOverlayProfile WiiOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.RetroPlastic,
        ButtonStyle = OverlayButtonStyle.WiiFrost,
        LcdFilter = StormVideoFilter.Fsr3,
    };

    public SystemOverlayProfile TriforceOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.ArcadeMarquee,
        ButtonStyle = OverlayButtonStyle.TriforceCrimson,
        LcdFilter = StormVideoFilter.Fsr3,
    };

    public SystemOverlayProfile WiiBasedOverlayProfile { get; set; } = new()
    {
        OverlayLayout = OverlayBezelStyle.CyberGrid,
        ButtonStyle = OverlayButtonStyle.WiiArcadeBlue,
        LcdFilter = StormVideoFilter.Fsr3,
    };

    // Peripherals, Turbo, Multi-Gamepad & Hotkey Bindings
    public int TurboRateHz { get; set; } = 15;
    public bool XInputXYAsTurbo { get; set; } = false;
    public int XInputPlayer1Index { get; set; } = 0;
    public int XInputPlayer2Index { get; set; } = 1;
    public string RightStickLeftAction { get; set; } = "Rewind";
    public string RightStickRightAction { get; set; } = "FastForward";
    public string RightStickUpAction { get; set; } = "None";
    public string RightStickDownAction { get; set; } = "None";

    public Dictionary<string, string> XInputHotkeyBindings { get; set; } = new()
    {
        ["Rewind"] = "LT",
        ["FastForward"] = "RT",
        ["OpenMenu"] = "None",
        ["QuickSave"] = "None",
        ["QuickLoad"] = "None",
        ["SaveSlotPrev"] = "None",
        ["SaveSlotNext"] = "None",
        ["Screenshot"] = "None",
        ["Reset"] = "None",
        ["Mute"] = "None",
        ["SlowMotion"] = "None",
        ["FrameAdvance"] = "None",
    };

    public Dictionary<string, string> KeyBindings { get; set; } = new()
    {
        ["Up"] = "Up",
        ["Down"] = "Down",
        ["Left"] = "Left",
        ["Right"] = "Right",
        ["A"] = "X",
        ["B"] = "Z",
        ["X"] = "S",
        ["Y"] = "A",
        ["Z"] = "D",
        ["L"] = "Q",
        ["R"] = "E",
        ["Start"] = "Return",
        ["Minus"] = "Back",
        ["One"] = "D1",
        ["Two"] = "D2",
        ["Home"] = "H",
        ["Shake"] = "Space",
        ["DiscSwap"] = "F4",
        ["Coin"] = "C",
        ["Service"] = "F10",
        ["Test"] = "F11",
        ["Power"] = "Enter",
        ["TurboA"] = "V",
        ["TurboB"] = "B",
        ["FastForward"] = "OemTilde",
        ["HoldFastForward"] = "Tab",
        ["OpenMenu"] = "F1",
        ["ToggleTouchControls"] = "F2",
        ["LockScreenView"] = "F3",
        ["Rewind"] = "R",
        ["QuickSave"] = "F5",
        ["QuickLoad"] = "F8",
    };

    // RetroAchievements
    public string RetroAchievementsUsername { get; set; } = string.Empty;
    public string RetroAchievementsToken { get; set; } = string.Empty;
    public bool RetroAchievementsHardcoreMode { get; set; } = false;
    public bool RetroAchievementsEnabled { get; set; } = true;
    public bool RetroAchievementsRichPresence { get; set; } = true;
    public bool RetroAchievementsEncoreMode { get; set; } = false;
    public bool RetroAchievementsUnofficial { get; set; } = false;
    public bool RetroAchievementsNotifications { get; set; } = true;
    public bool RetroAchievementsLeaderboards { get; set; } = true;
    public bool RetroAchievementsShowLeaderboardPopups { get; set; } = true;
    public bool RetroAchievementsProgressIndicators { get; set; } = true;
    public bool RetroAchievementsChallengeIndicators { get; set; } = true;
    public int RetroAchievementsPoints { get; set; } = 0;
    public int RetroAchievementsSoftcorePoints { get; set; } = 0;
    public int RetroAchievementsRank { get; set; } = 0;

    // Library
    public List<string> RomDirectories { get; set; } = [];
    public List<string> FavoriteRoms { get; set; } = [];
    public List<string> RecentRoms { get; set; } = [];

    public SystemOverlayProfile GetOverlayProfileForPlatform(StormPlatform platform) => platform switch
    {
        StormPlatform.PanasonicQ => PanasonicQOverlayProfile,
        StormPlatform.Wii => WiiOverlayProfile,
        StormPlatform.Triforce => TriforceOverlayProfile,
        StormPlatform.WiiBased => WiiBasedOverlayProfile,
        _ => GameCubeOverlayProfile,
    };

    public string GetActiveSkinName(StormPlatform platform) => platform switch
    {
        StormPlatform.PanasonicQ => PanasonicQConsoleSkin.ToString(),
        StormPlatform.Wii => WiiConsoleSkin.ToString(),
        StormPlatform.Triforce => TriforceConsoleSkin.ToString(),
        StormPlatform.WiiBased => WiiBasedConsoleSkin.ToString(),
        _ => GameCubeConsoleSkin.ToString(),
    };
}

public sealed class GcwRomRecord
{
    public string FilePath { get; set; } = string.Empty;
    public string FileName { get; set; } = string.Empty;
    public StormPlatform Platform { get; set; } = StormPlatform.GameCube;
    public string Title { get; set; } = string.Empty;
    public string GameCode { get; set; } = string.Empty;
    public string Maker { get; set; } = string.Empty;
    public string Region { get; set; } = "WW";
    public uint Crc32 { get; set; }
    public string Md5 { get; set; } = string.Empty;
    public ulong RomSize { get; set; }
    public StormHwFlags HardwareFlags { get; set; } = StormHwFlags.None;
    public int DiscNumber { get; set; } = 1;
    public int RomFormat { get; set; }
    public string ActiveCoreHint { get; set; } = string.Empty;
    public string RaHash { get; set; } = string.Empty;
    public int RaGameId { get; set; }
    public string? CoverLocalPath { get; set; }
    public bool IsFavorite { get; set; }
    public int PlayCount { get; set; }
    public long PlayTimeSeconds { get; set; }
    public DateTime? LastPlayedUtc { get; set; }
    public bool IsCloudSgw { get; set; }
    public int SgwEntryId { get; set; }
    public string SgwDownloadUrl { get; set; } = string.Empty;
    public List<string> SgwFallbackUrls { get; set; } = [];
    public StormVideoFilter? OverrideVideoFilter { get; set; }
    public GcwScaleMode? OverrideScaleMode { get; set; }
    public float? OverrideFastForwardMultiplier { get; set; }
    public bool? OverrideRewindEnabled { get; set; }

    [JsonIgnore]
    public string Crc32Hex => $"{Crc32:X8}";

    [JsonIgnore]
    public string PlatformShortName => Platform.GetDisplayName();

    [JsonIgnore]
    public string RegionBadgeCode => (Region ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "USA" or "US" or "U" => "USA",
        "EUROPE" or "EUR" or "EU" or "E" => "EUR",
        "JAPAN" or "JPN" or "JP" or "J" => "JPN",
        "RUSSIA" or "RUS" or "RU" or "R" => "RUS",
        "KOREA" or "KOR" or "KR" => "KOR",
        "CHINA" or "CHN" or "CN" => "CHN",
        "GERMANY" or "GER" or "DE" => "GER",
        "FRANCE" or "FRA" or "FR" => "FRA",
        "ITALY" or "ITA" or "IT" => "ITA",
        "SPAIN" or "SPA" or "ES" => "SPA",
        "AUSTRALIA" or "AUS" or "AU" => "AUS",
        "TAIWAN" or "TWN" or "TW" => "TWN",
        _ => "WW",
    };

    private static readonly Regex s_yearTagRegex = new(@"\s*[\(\[]\s*(?:19|20)\d{2}\b.*", RegexOptions.Compiled);
    private static readonly Regex s_metaTagRegex = new(@"\s*[\(\[].*", RegexOptions.Compiled);

    public string GetDisplayTitle()
    {
        string? arcadeTitle = ArcadeTitleResolver.ResolveOrNull(FileName);
        if (!string.IsNullOrWhiteSpace(arcadeTitle)) return arcadeTitle;
        string fileTitle = Path.GetFileNameWithoutExtension(FileName);
        if (!string.IsNullOrWhiteSpace(fileTitle)) return fileTitle;
        return !string.IsNullOrWhiteSpace(Title) ? Title : GameCode;
    }

    public string GetCleanTitleBeforeYear()
    {
        string raw = GetDisplayTitle();
        if (string.IsNullOrWhiteSpace(raw)) return raw;
        string cleaned = s_yearTagRegex.IsMatch(raw)
            ? s_yearTagRegex.Replace(raw, string.Empty)
            : s_metaTagRegex.Replace(raw, string.Empty);
        cleaned = cleaned.Trim().TrimEnd('-', '_').Trim();
        return string.IsNullOrWhiteSpace(cleaned) ? raw : cleaned;
    }
}

public sealed class GcwCheatEntry
{
    public string Name { get; set; } = string.Empty;
    public string Code { get; set; } = string.Empty;
    public bool Enabled { get; set; } = true;
}

public sealed class RetroAchievementsQueueItem
{
    public string ItemType { get; set; } = "achievement";
    public int AchievementId { get; set; }
    public int LeaderboardId { get; set; }
    public int Score { get; set; }
    public bool Hardcore { get; set; }
    public string GameHash { get; set; } = string.Empty;
    public string Username { get; set; } = string.Empty;
    public DateTime TimestampUtc { get; set; } = DateTime.UtcNow;
}

[JsonSourceGenerationOptions(WriteIndented = true)]
[JsonSerializable(typeof(GcwAppSettings))]
[JsonSerializable(typeof(SystemOverlayProfile))]
[JsonSerializable(typeof(ScreenRectSettings))]
[JsonSerializable(typeof(GameCubeConsoleSkin))]
[JsonSerializable(typeof(PanasonicQConsoleSkin))]
[JsonSerializable(typeof(WiiConsoleSkin))]
[JsonSerializable(typeof(TriforceConsoleSkin))]
[JsonSerializable(typeof(WiiBasedConsoleSkin))]
[JsonSerializable(typeof(OverlayButtonStyle))]
[JsonSerializable(typeof(List<GcwRomRecord>))]
[JsonSerializable(typeof(List<GcwCheatEntry>))]
[JsonSerializable(typeof(List<RetroAchievementsQueueItem>))]
internal partial class GcwJsonContext : JsonSerializerContext
{
}

public static class GcwSettingsStore
{
    public static GcwAppSettings Load()
    {
        StormGcwPaths.EnsureDirectories();
        string path = StormGcwPaths.SettingsFilePath;
        if (File.Exists(path))
        {
            try
            {
                string json = File.ReadAllText(path);
                var loaded = JsonSerializer.Deserialize(json, GcwJsonContext.Default.GcwAppSettings);
                if (loaded != null)
                {
                    Normalize(loaded);
                    MigrateBadgeDefaultsIfNeeded(loaded);
                    return loaded;
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"[GcwSettingsStore] Notice: Failed reading settings.json: {ex.Message}");
            }
        }

        var fresh = new GcwAppSettings();
        Normalize(fresh);
        MigrateBadgeDefaultsIfNeeded(fresh);
        return fresh;
    }

    private static void MigrateBadgeDefaultsIfNeeded(GcwAppSettings settings)
    {
        if (settings.UiBadgeDefaultsVersion < 2)
        {
            settings.ShowPlatformBadge = false;
            settings.ShowRegionBadge = true;
            settings.ShowHardwareBadges = true;
            settings.ShowRaBadge = true;
            settings.HideTouchOnGamepad = true;
            settings.UiBadgeDefaultsVersion = 2;
            Save(settings);
        }
    }

    public static void Save(GcwAppSettings settings)
    {
        try
        {
            Normalize(settings);
            StormGcwPaths.EnsureDirectories();
            string json = JsonSerializer.Serialize(settings, GcwJsonContext.Default.GcwAppSettings);
            File.WriteAllText(StormGcwPaths.SettingsFilePath, json);
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"[GcwSettingsStore] Warning: Failed saving settings.json: {ex.Message}");
        }
    }

    private static void Normalize(GcwAppSettings s)
    {
        if (s.ChannelVolumes == null || s.ChannelVolumes.Length != 6)
        {
            s.ChannelVolumes = [1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f];
        }
        s.GameCubeOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.GameCubeIndigo };
        s.PanasonicQOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.QPlatinum };
        s.WiiOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.WiiFrost };
        s.TriforceOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.TriforceCrimson };
        s.WiiBasedOverlayProfile ??= new SystemOverlayProfile { ButtonStyle = OverlayButtonStyle.WiiArcadeBlue };
        foreach (var plat in new[]
        {
            StormPlatform.GameCube, StormPlatform.PanasonicQ, StormPlatform.Wii,
            StormPlatform.Triforce, StormPlatform.WiiBased
        })
        {
            s.GetOverlayProfileForPlatform(plat).ScreenRect ??= new ScreenRectSettings();
        }
        s.GraphicsBackend = Math.Clamp(s.GraphicsBackend, 0, 1);
        s.ResolutionScale = Math.Clamp(s.ResolutionScale, 1, 4);
        s.FsrSharpness = Math.Clamp(s.FsrSharpness, 0, 100);
        s.FsrQualityMode = Math.Clamp(s.FsrQualityMode, 0, 5);
        s.Depth3dMode = Math.Clamp(s.Depth3dMode, 0, 3);
        s.Depth3dStrength = s.Depth3dStrength <= 37 ? 25 : s.Depth3dStrength <= 62 ? 50 : s.Depth3dStrength <= 87 ? 75 : 100;
        s.CpuOverclockPct = Math.Clamp(s.CpuOverclockPct, 50, 400);
        s.FrameSkip = Math.Clamp(s.FrameSkip, 0, 4);
        s.StormCompilerMode = s.EnableStormCompiler ? Math.Clamp(s.StormCompilerMode, 0, 5) : (int)StormCompilerMode.Accuracy;
        s.WiiLanguage = Math.Clamp(s.WiiLanguage, 0, 9);
        s.KeyBindings ??= new Dictionary<string, string>();
        s.KeyBindings.TryAdd("X", "S");
        s.KeyBindings.TryAdd("Y", "A");
        s.KeyBindings.TryAdd("Z", "D");
        s.KeyBindings.TryAdd("L", "Q");
        s.KeyBindings.TryAdd("R", "E");
        s.KeyBindings.TryAdd("Minus", "Back");
        s.KeyBindings.TryAdd("One", "D1");
        s.KeyBindings.TryAdd("Two", "D2");
        s.KeyBindings.TryAdd("Home", "H");
        s.KeyBindings.TryAdd("Shake", "Space");
        s.KeyBindings.TryAdd("DiscSwap", "F4");
        s.KeyBindings.TryAdd("Coin", "C");
        s.KeyBindings.TryAdd("Service", "F10");
        s.KeyBindings.TryAdd("Test", "F11");
        s.KeyBindings.TryAdd("Power", "Enter");
        s.KeyBindings.TryAdd("TurboA", "V");
        s.KeyBindings.TryAdd("TurboB", "B");
        s.TurboRateHz = Math.Clamp(s.TurboRateHz, 5, 30);
        s.RewindSpeedMultiplier = Math.Clamp(s.RewindSpeedMultiplier, 0.5f, 4.0f);
        s.UpdateChannel = "stable";
        s.XInputPlayer1Index = Math.Clamp(s.XInputPlayer1Index, 0, 3);
        s.XInputPlayer2Index = Math.Clamp(s.XInputPlayer2Index, 0, 3);
        s.XInputHotkeyBindings ??= new Dictionary<string, string>();
        s.XInputHotkeyBindings.TryAdd("Rewind", "LT");
        s.XInputHotkeyBindings.TryAdd("FastForward", "RT");
        s.XInputHotkeyBindings.TryAdd("OpenMenu", "None");
        s.XInputHotkeyBindings.TryAdd("QuickSave", "None");
        s.XInputHotkeyBindings.TryAdd("QuickLoad", "None");
        s.XInputHotkeyBindings.TryAdd("SaveSlotPrev", "None");
        s.XInputHotkeyBindings.TryAdd("SaveSlotNext", "None");
        s.XInputHotkeyBindings.TryAdd("Screenshot", "None");
        s.XInputHotkeyBindings.TryAdd("Reset", "None");
        s.XInputHotkeyBindings.TryAdd("Mute", "None");
        s.XInputHotkeyBindings.TryAdd("SlowMotion", "None");
        s.XInputHotkeyBindings.TryAdd("FrameAdvance", "None");
        if (string.IsNullOrWhiteSpace(s.RightStickLeftAction)) s.RightStickLeftAction = "Rewind";
        if (string.IsNullOrWhiteSpace(s.RightStickRightAction)) s.RightStickRightAction = "FastForward";
        if (string.IsNullOrWhiteSpace(s.RightStickUpAction)) s.RightStickUpAction = "None";
        if (string.IsNullOrWhiteSpace(s.RightStickDownAction)) s.RightStickDownAction = "None";
        // Normalize Arcade platforms: only virtual stick (1) or floating invisible stick (2)
        if (s.TriforceOverlayProfile.LeftControlMode == 0) s.TriforceOverlayProfile.LeftControlMode = 1;
        if (s.WiiBasedOverlayProfile.LeftControlMode == 0) s.WiiBasedOverlayProfile.LeftControlMode = 1;
        s.AudioStereoPanorama = Math.Clamp(s.AudioStereoPanorama, 0, 12);
        s.TvCalibrationMode = string.IsNullOrWhiteSpace(s.TvCalibrationMode) ? "off" : s.TvCalibrationMode.Trim().ToLowerInvariant();
        s.RomDirectories ??= [];
        s.FavoriteRoms ??= [];
        s.RecentRoms ??= [];
        s.DefaultUpdateSource = string.Equals(s.DefaultUpdateSource, "github", StringComparison.OrdinalIgnoreCase)
            ? "github"
            : (string.Equals(s.DefaultUpdateSource, "ask", StringComparison.OrdinalIgnoreCase) ? "ask" : "storm");
    }
}
