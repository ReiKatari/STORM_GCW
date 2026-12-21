// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia.Media;
using StormGcw.Core.Configuration;
using StormGcw.Core.Engine;
using StormGcw.Core.Library;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.Core.Subsystems;

namespace StormGcw.UI.Common;

public enum NavSectionKind
{
    Library = 0,
    Favorites = 1,
    Recent = 2,
    SkinsAndOverlays = 3,
    Achievements = 4,
    Settings = 5,
    Catalog = 6,
    Netplay = 7,
    Stats = 8,
}

public enum GcwViewMode
{
    BentoCards = 0,
    CollectorTable = 1,
}

public sealed class StormGcwUiState
{
    private static readonly Lazy<StormGcwUiState> s_instance = new(() => new StormGcwUiState());
    public static StormGcwUiState Instance => s_instance.Value;

    public GcwAppSettings Settings { get; }
    public GcwRomLibrary Library { get; }
    public GcwEmulatorSession Emulator { get; }
    public GcwCheatService Cheats { get; }
    public RetroAchievementsService RetroAchievements { get; }
    public SgwCatalogService CatalogService { get; }

    public IReadOnlyList<SgwCatalogGame> CatalogGames { get; private set; } = [];
    public IReadOnlyDictionary<string, SgwGameUpdateInfo> AvailableRomUpdates { get; private set; } =
        new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);

    public NavSectionKind ActiveNavSection { get; private set; } = NavSectionKind.Library;
    public GcwPlatformFilter ActiveFilter { get; private set; } = GcwPlatformFilter.All;
    public string? ActiveModFilter { get; private set; }
    public GcwSortMode ActiveSort { get; private set; } = GcwSortMode.Title;
    public GcwViewMode ActiveViewMode { get; private set; } = GcwViewMode.BentoCards;
    public string SearchQuery { get; private set; } = string.Empty;

    private readonly object _metricsLock = new();
    private GcwFrameMetrics _lastMetrics;

    public GcwRomRecord? SelectedRom { get; private set; }
    public bool IsEmulationActive { get; private set; }
    public bool IsPaused { get; private set; }
    public bool IsHiddenToTray { get; private set; }
    public bool IsFullscreen { get; private set; }
    public GcwFrameMetrics LastMetrics
    {
        get { lock (_metricsLock) return _lastMetrics; }
        set { lock (_metricsLock) _lastMetrics = value; }
    }

    public event Action? StateChanged;
    public event Action<GcwRomRecord?>? RomSelected;
    public event Action<GcwRomRecord>? EmulationStarted;
    public event Action? EmulationStopped;
    public event Action<NavSectionKind>? NavSectionChanged;
    public event Action? FilterChanged;
    public event Action? SkinOrOverlayChanged;
    public event Action? TvCalibrationChanged;
    public event Action? TvCalibrationPreviewRequested;
    public void NotifyTvCalibrationChanged() => TvCalibrationChanged?.Invoke();
    public void RequestTvCalibrationPreview() => TvCalibrationPreviewRequested?.Invoke();
    public event Action? UiScaleChanged;
    public event Action? FullscreenToggled;
    public event Action<bool>? FullscreenChanged;
    public event Action<bool>? UpdateCheckRequested;
    public event Action<GcwRomRecord, int>? RomModalRequested;
    public event Action<GcwRomRecord>? CoverViewerRequested;
    public event Action<bool>? HiddenToTrayChanged;
    public event Action? SettingsSaved;
    public event Action<string>? StatusNotification;
    public event Action? RomUpdatesChanged;
    public event Action<int>? SettingsTabRequested;
    public event Action? CatalogUpdatesRequested;
    public event Action<GcwRomRecord>? DeleteRomConfirmRequested;

    private StormGcwUiState()
    {
        Settings = GcwSettingsStore.Load();
        Library = new GcwRomLibrary();
        Emulator = new GcwEmulatorSession();
        Cheats = new GcwCheatService();
        RetroAchievements = new RetroAchievementsService();
        CatalogService = new SgwCatalogService();

        Library.SyncFavoritesAndRecents(Settings);
        SyncServicesFromSettings();

        Library.LibraryChanged += () =>
        {
            Library.SyncFavoritesAndRecents(Settings);
            if (Settings.ShowLibretroCovers)
            {
                _ = Library.PreloadAllMissingCoversAsync();
            }
            void NotifyOnUi()
            {
                if (SelectedRom == null && Library.AllRoms.Count > 0)
                {
                    SelectRom(Library.AllRoms[0]);
                }
                RecomputeLibraryUpdates();
                StateChanged?.Invoke();
            }
            if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
            {
                NotifyOnUi();
            }
            else
            {
                Avalonia.Threading.Dispatcher.UIThread.Post(NotifyOnUi);
            }
        };

        Emulator.FrameCompleted += metrics => LastMetrics = metrics;
        Emulator.StatusMessage += msg => NotifyStatus(msg);
    }

    public void SyncServicesFromSettings()
    {
        RetroAchievements.Username = Settings.RetroAchievementsUsername;
        RetroAchievements.Token = Settings.RetroAchievementsToken;
        RetroAchievements.IsHardcoreMode = Settings.RetroAchievementsHardcoreMode;
        RetroAchievements.IsRichPresenceEnabled = Settings.RetroAchievementsRichPresence;
        RetroAchievements.Points = Settings.RetroAchievementsPoints;
        RetroAchievements.SoftcorePoints = Settings.RetroAchievementsSoftcorePoints;
        RetroAchievements.Rank = Settings.RetroAchievementsRank;
        RetroAchievements.IsEnabled = Settings.RetroAchievementsEnabled;
        RetroAchievements.IsEncoreMode = Settings.RetroAchievementsEncoreMode;
        RetroAchievements.IsUnofficialEnabled = Settings.RetroAchievementsUnofficial;
        RetroAchievements.NotificationsEnabled = Settings.RetroAchievementsNotifications;
        RetroAchievements.LeaderboardsEnabled = Settings.RetroAchievementsLeaderboards;
        RetroAchievements.ShowLeaderboardPopups = Settings.RetroAchievementsShowLeaderboardPopups;
    }

    public void SetHardcoreModeFromUi(bool enabled)
    {
        Settings.RetroAchievementsHardcoreMode = enabled;
        if (enabled)
        {
            Settings.RetroAchievementsRichPresence = true;
            Settings.RetroAchievementsLeaderboards = true;
            Settings.RetroAchievementsUnofficial = false;
        }
        SyncServicesFromSettings();
        GcwSettingsStore.Save(Settings);
        if (IsEmulationActive)
        {
            Emulator.SetHardcoreMode(enabled, Settings, Cheats, RetroAchievements);
        }
        SettingsSaved?.Invoke();
        StateChanged?.Invoke();
    }

    public void SaveSettings(bool notify = false)
    {
        GcwSettingsStore.Save(Settings);
        SyncServicesFromSettings();
        if (IsEmulationActive)
        {
            Emulator.ApplySettings(Settings, RetroAchievements.IsHardcoreMode);
        }
        SettingsSaved?.Invoke();
        SkinOrOverlayChanged?.Invoke();
        if (notify) NotifyStatus(GcwLoc.T("UiConfigSaved"));
    }

    public void NotifyStatus(string message) => StatusNotification?.Invoke(message ?? string.Empty);

    public void SelectRom(GcwRomRecord? rom)
    {
        SelectedRom = rom;
        if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
        {
            RomSelected?.Invoke(rom);
        }
        else
        {
            Avalonia.Threading.Dispatcher.UIThread.Post(() => RomSelected?.Invoke(rom));
        }
        if (rom != null && Settings.ShowLibretroCovers && string.IsNullOrWhiteSpace(rom.CoverLocalPath))
        {
            _ = Library.EnsureCoverArtAsync(rom);
        }
    }

    public void RequestSettingsTab(int tabIndex)
    {
        if (Avalonia.Threading.Dispatcher.UIThread.CheckAccess())
        {
            SettingsTabRequested?.Invoke(tabIndex);
        }
        else
        {
            Avalonia.Threading.Dispatcher.UIThread.Post(() => SettingsTabRequested?.Invoke(tabIndex));
        }
    }

    public void SetNavSection(NavSectionKind section)
    {
        ActiveNavSection = section;
        if (section == NavSectionKind.Favorites)
        {
            ActiveFilter = GcwPlatformFilter.Favorites;
            FilterChanged?.Invoke();
        }
        else if (section is NavSectionKind.Library or NavSectionKind.Recent && ActiveFilter == GcwPlatformFilter.Favorites)
        {
            ActiveFilter = GcwPlatformFilter.All;
            FilterChanged?.Invoke();
        }
        NavSectionChanged?.Invoke(section);
        StateChanged?.Invoke();
    }

    public void SetFilter(GcwPlatformFilter filter)
    {
        ActiveFilter = filter;
        if (filter == GcwPlatformFilter.All)
        {
            ActiveModFilter = null;
        }
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetModFilter(string? modFilter)
    {
        ActiveModFilter = string.Equals(ActiveModFilter, modFilter, StringComparison.OrdinalIgnoreCase)
            ? null
            : (string.IsNullOrWhiteSpace(modFilter) ? null : modFilter);
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetSort(GcwSortMode sort)
    {
        ActiveSort = sort;
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void SetViewMode(GcwViewMode mode)
    {
        ActiveViewMode = mode;
        StateChanged?.Invoke();
    }

    public void SetSearchQuery(string query)
    {
        SearchQuery = query ?? string.Empty;
        FilterChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void ToggleFavorite(GcwRomRecord rom)
    {
        Library.ToggleFavorite(rom, Settings);
        GcwSettingsStore.Save(Settings);
        StateChanged?.Invoke();
    }

    public bool StartEmulation(GcwRomRecord? rom = null)
    {
        var target = rom ?? SelectedRom;
        if (target == null)
        {
            NotifyStatus(GcwLoc.T("UiSelectOrDropRom"));
            return false;
        }

        if (target.IsCloudSgw && (string.IsNullOrWhiteSpace(target.FilePath) || !File.Exists(target.FilePath)))
        {
            if (!Settings.SgwDirectPlayEnabled)
            {
                NotifyStatus(GcwLoc.T("OptSgwDirectPlay"));
                return false;
            }
            var sgwGame = CatalogGames.FirstOrDefault(g => g.GameId == target.SgwEntryId) ?? new SgwCatalogGame
            {
                GameId = target.SgwEntryId,
                Platform = target.Platform,
                Title = target.Title,
                DownloadUrl = target.SgwDownloadUrl,
                FallbackDownloadUrls = target.SgwFallbackUrls,
                FileSizeBytes = (long)target.RomSize,
            };
            _ = DirectPlaySgwGameAsync(sgwGame);
            return true;
        }

        SelectRom(target);
        bool ok = Emulator.LoadAndStartRom(target, Settings, Cheats, RetroAchievements);
        if (!ok)
        {
            NotifyStatus(GcwLoc.Format("UiLaunchFailedFmt", target.FileName));
            return false;
        }

        Library.RecordPlay(target, Settings);
        string raHash = !string.IsNullOrWhiteSpace(Emulator.LoadedRaHash)
            ? Emulator.LoadedRaHash
            : target.RaHash;
        if (string.IsNullOrWhiteSpace(raHash))
        {
            raHash = RetroAchievements.ComputeRomHash(target.FilePath, target.Platform);
        }
        if (!string.IsNullOrWhiteSpace(raHash))
        {
            target.RaHash = raHash;
        }
        if (RetroAchievements.IsEnabled && RetroAchievements.IsLoggedIn && !string.IsNullOrWhiteSpace(raHash))
        {
            _ = Task.Run(async () =>
            {
                var session = await RetroAchievements.FetchGameSessionAsync(raHash).ConfigureAwait(false);
                if (session != null && IsEmulationActive)
                {
                    await Emulator.ActivateRaSessionAsync(session, raHash).ConfigureAwait(false);
                    NotifyStatus(GcwLoc.Format("UiRaSummaryFmt", session.GameTitle, session.UnlockedCount, session.TotalCount, session.EarnedPoints));
                }
            });
        }

        GcwSettingsStore.Save(Settings);
        IsEmulationActive = true;
        IsPaused = false;
        EmulationStarted?.Invoke(target);
        StateChanged?.Invoke();
        return true;
    }

    public void StartRomFromPath(string romPath)
    {
        var rec = Library.ImportSingleFile(romPath);
        if (rec != null)
        {
            StartEmulation(rec);
        }
        else
        {
            NotifyStatus(GcwLoc.Format("UiUnsupportedFileFmt", Path.GetFileName(romPath)));
        }
    }

    public void StopEmulation()
    {
        Emulator.Stop();
        IsEmulationActive = false;
        IsPaused = false;
        EmulationStopped?.Invoke();
        StateChanged?.Invoke();
    }

    public void TogglePause()
    {
        if (!IsEmulationActive) return;
        IsPaused = !IsPaused;
        Emulator.SetPaused(IsPaused);
        StateChanged?.Invoke();
    }

    public void SetPaused(bool paused)
    {
        if (!IsEmulationActive) return;
        IsPaused = paused;
        Emulator.SetPaused(paused);
        StateChanged?.Invoke();
    }

    public void SetHiddenToTray(bool hidden)
    {
        if (IsHiddenToTray == hidden) return;
        IsHiddenToTray = hidden;
        if (IsEmulationActive)
        {
            Emulator.SetPaused(hidden || IsPaused);
        }
        HiddenToTrayChanged?.Invoke(hidden);
        StateChanged?.Invoke();
    }

    public void ApplyLiveCheats()
    {
        if (!IsEmulationActive || Emulator.NativeContext == nint.Zero) return;
        bool allowed = !Emulator.IsHardcoreMode && RetroAchievements.IsFeatureAllowedInCurrentMode("cheats");
        Cheats.ApplyToNative(Emulator.NativeContext, allowed);
    }

    public void NotifySkinOrOverlayChanged()
    {
        GcwSettingsStore.Save(Settings);
        if (IsEmulationActive)
        {
            Emulator.ApplySettings(Settings, RetroAchievements.IsHardcoreMode);
        }
        SkinOrOverlayChanged?.Invoke();
        StateChanged?.Invoke();
    }

    public void NotifyUiScaleChanged() => UiScaleChanged?.Invoke();
    public void RequestToggleFullscreen() => FullscreenToggled?.Invoke();

    public void SetFullscreen(bool active)
    {
        IsFullscreen = active;
        FullscreenChanged?.Invoke(active);
    }

    public void RequestUpdateCheck(bool manual = true) => UpdateCheckRequested?.Invoke(manual);
    public void RequestCatalogUpdates()
    {
        SetNavSection(NavSectionKind.Catalog);
        CatalogUpdatesRequested?.Invoke();
    }
    public void RequestRomModal(GcwRomRecord rom, int tabIndex = 0) => RomModalRequested?.Invoke(rom, tabIndex);
    public void RequestCoverViewer(GcwRomRecord rom) => CoverViewerRequested?.Invoke(rom);
    public void RequestDeleteRomConfirm(GcwRomRecord rom)
    {
        if (rom.IsCloudSgw) return;
        DeleteRomConfirmRequested?.Invoke(rom);
    }

    public bool DeleteLocalRom(GcwRomRecord rom)
    {
        if (rom.IsCloudSgw) return false;
        if (IsEmulationActive && string.Equals(Emulator.ActiveRomKey, rom.FileName, StringComparison.OrdinalIgnoreCase))
        {
            StopEmulation();
        }
        bool deleted = Library.DeleteRomFromDisk(rom);
        if (deleted)
        {
            if (SelectedRom != null && string.Equals(SelectedRom.FilePath, rom.FilePath, StringComparison.OrdinalIgnoreCase))
            {
                SelectRom(Library.AllRoms.FirstOrDefault());
            }
            RecomputeLibraryUpdates();
            StateChanged?.Invoke();
        }
        return deleted;
    }

    public async Task<SgwDownloadResult> DirectPlaySgwGameAsync(
        SgwCatalogGame game,
        IProgress<SgwDownloadProgress>? progress = null,
        CancellationToken ct = default)
    {
        NotifyStatus(string.Format(System.Globalization.CultureInfo.InvariantCulture, GcwLoc.T("CatalogDownloadingFmt"), game.Title));
        var res = await CatalogService.StreamCatalogGameToCacheAsync(game, Library, progress, ct).ConfigureAwait(false);
        if (res.Success && res.NewRecord != null)
        {
            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
            {
                StartEmulation(res.NewRecord);
            });
        }
        else if (!res.Success)
        {
            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
            {
                NotifyStatus(res.ErrorMessage ?? GcwLoc.T("CommonError"));
            });
        }
        return res;
    }

    public SgwGameUpdateInfo? GetUpdateForRom(GcwRomRecord? rom)
    {
        if (rom == null || string.IsNullOrWhiteSpace(rom.FilePath)) return null;
        return AvailableRomUpdates.TryGetValue(rom.FilePath, out var info) ? info : null;
    }

    public void RecomputeLibraryUpdates()
    {
        if (CatalogGames.Count == 0)
        {
            AvailableRomUpdates = new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);
            RomUpdatesChanged?.Invoke();
            return;
        }
        AvailableRomUpdates = CatalogService.FindUpdatesForLibrary(Library.AllRoms, CatalogGames);
        RomUpdatesChanged?.Invoke();
    }

    public async Task RefreshCatalogAndUpdatesAsync(bool forceRefresh = false, CancellationToken ct = default)
    {
        var games = await CatalogService.GetCatalogAsync(forceRefresh, ct).ConfigureAwait(false);
        CatalogGames = games;
        var updates = CatalogService.FindUpdatesForLibrary(Library.AllRoms, games);
        AvailableRomUpdates = updates;
        await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
        {
            RomUpdatesChanged?.Invoke();
            StateChanged?.Invoke();
        });
    }

    public async Task<SgwDownloadResult> DownloadCatalogGameAsync(
        SgwCatalogGame game,
        GcwRomRecord? replacingRom = null,
        IProgress<SgwDownloadProgress>? progress = null,
        CancellationToken ct = default)
    {
        if (replacingRom != null && IsEmulationActive &&
            string.Equals(Emulator.ActiveRomKey, replacingRom.FileName, StringComparison.OrdinalIgnoreCase))
        {
            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(StopEmulation);
        }

        bool wasSelected = replacingRom != null && SelectedRom != null &&
                           string.Equals(SelectedRom.FilePath, replacingRom.FilePath, StringComparison.OrdinalIgnoreCase);

        var res = await CatalogService.DownloadOrUpdateRomAsync(game, Settings, Library, replacingRom, progress, ct).ConfigureAwait(false);
        if (res.Success)
        {
            var refreshedUpdates = CatalogGames.Count > 0
                ? CatalogService.FindUpdatesForLibrary(Library.AllRoms, CatalogGames)
                : new Dictionary<string, SgwGameUpdateInfo>(StringComparer.OrdinalIgnoreCase);
            AvailableRomUpdates = refreshedUpdates;

            await Avalonia.Threading.Dispatcher.UIThread.InvokeAsync(() =>
            {
                if (wasSelected && res.NewRecord != null)
                {
                    SelectRom(res.NewRecord);
                }
                RomUpdatesChanged?.Invoke();
                StateChanged?.Invoke();
                NotifyStatus(string.Format(System.Globalization.CultureInfo.InvariantCulture,
                    StormGcw.Core.Localization.GcwLoc.T("CatalogDoneMsgFmt"),
                    res.NewRecord?.GetDisplayTitle() ?? game.Title));
            });
        }
        return res;
    }

    public (int TotalModCount, List<(string Tag, int Count)> Options) GetAvailableModOptions()
        => RomModTagExtractor.CollectAvailableModOptions(Library.AllRoms);

    public IReadOnlyList<GcwRomRecord> GetFilteredRoms()
    {
        var list = Library.Query(SearchQuery, ActiveFilter, ActiveSort);
        if (!string.IsNullOrWhiteSpace(ActiveModFilter))
        {
            list = list.Where(r => RomModTagExtractor.MatchesFilter(r.FileName, r.Title, ActiveModFilter)).ToList();
        }
        if (ActiveNavSection == NavSectionKind.Favorites)
        {
            return list.Where(r => r.IsFavorite).ToList();
        }
        if (ActiveNavSection == NavSectionKind.Recent)
        {
            return list.Where(r => r.PlayCount > 0).OrderByDescending(r => r.LastPlayedUtc).ToList();
        }
        if (Settings.SgwDirectPlayEnabled && CatalogGames.Count > 0)
        {
            var merged = list.ToList();
            var existingCodes = new HashSet<string>(Library.AllRoms.Select(r => $"{r.Platform}|{r.GameCode}"), StringComparer.OrdinalIgnoreCase);
            var existingTitles = new HashSet<string>(Library.AllRoms.Select(r => $"{r.Platform}|{r.GetDisplayTitle()}"), StringComparer.OrdinalIgnoreCase);
            foreach (var g in CatalogGames)
            {
                if (string.IsNullOrWhiteSpace(g.DownloadUrl)) continue;
                bool matchPlat = ActiveFilter switch
                {
                    GcwPlatformFilter.All => true,
                    GcwPlatformFilter.GameCube => g.Platform == StormPlatform.GameCube,
                    GcwPlatformFilter.PanasonicQ => g.Platform == StormPlatform.PanasonicQ,
                    GcwPlatformFilter.Wii => g.Platform == StormPlatform.Wii,
                    GcwPlatformFilter.Triforce => g.Platform == StormPlatform.Triforce,
                    GcwPlatformFilter.WiiBased => g.Platform == StormPlatform.WiiBased,
                    _ => false,
                };
                if (!matchPlat) continue;
                if (!string.IsNullOrWhiteSpace(g.SerialId) && existingCodes.Contains($"{g.Platform}|{g.SerialId}")) continue;
                if (existingTitles.Contains($"{g.Platform}|{g.Title}")) continue;
                if (!string.IsNullOrWhiteSpace(SearchQuery) &&
                    !g.Title.Contains(SearchQuery, StringComparison.OrdinalIgnoreCase) &&
                    !g.SerialId.Contains(SearchQuery, StringComparison.OrdinalIgnoreCase)) continue;

                merged.Add(new GcwRomRecord
                {
                    Title = g.Title,
                    FileName = $"{g.Title}.iso",
                    FilePath = string.Empty,
                    Platform = g.Platform,
                    GameCode = g.SerialId,
                    RomSize = (ulong)Math.Max(0, g.FileSizeBytes),
                    IsCloudSgw = true,
                    SgwEntryId = g.GameId,
                    SgwDownloadUrl = g.DownloadUrl,
                    SgwFallbackUrls = [.. g.FallbackDownloadUrls],
                });
            }
            return merged;
        }
        return list;
    }

    public static Color GetPlatformBadgeColor(StormPlatform platform) => platform switch
    {
        StormPlatform.GameCube => Color.Parse("#6366F1"),
        StormPlatform.PanasonicQ => Color.Parse("#64748B"),
        StormPlatform.Wii => Color.Parse("#06B6D4"),
        StormPlatform.Triforce => Color.Parse("#EA580C"),
        StormPlatform.WiiBased => Color.Parse("#8B5CF6"),
        _ => Color.Parse("#64748B"),
    };
}
