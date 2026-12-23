// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Globalization;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Primitives;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using StormGcw.Core.Configuration;
using StormGcw.Core.Library;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.Core.Subsystems;
using StormGcw.UI.Common;
using StormGcw.UI.Views.Bento;

namespace StormGcw.UI.Views.Sections;

public sealed class CatalogView : Grid
{
    private enum CatalogFilterKind
    {
        All = 0,
        GameCube = 1,
        PanasonicQ = 2,
        Wii = 3,
        Triforce = 4,
        WiiBased = 5,
        Translations = 6,
        Updates = 7,
    }

    private readonly Border _headerIconBox;
    private readonly TextBlock _titleText;
    private readonly Border _headerUpdatesBadge;
    private readonly TextBlock _headerUpdatesBadgeText;
    private readonly TextBlock _subtitleText;
    private readonly AuroraSearchBox _searchBox;
    private readonly Border _refreshBtn;
    private readonly TextBlock _refreshLabel;
    private readonly Border _folderBtn;
    private readonly TextBlock _folderLabel;
    private readonly ComboBox _filterDropdown;
    private readonly ComboBox _sourceDropdown;
    private readonly ComboBox _regionDropdown;
    private readonly Border _downloadBanner;
    private readonly TextBlock _dlTitleText;
    private readonly ProgressBar _dlProgressBar;
    private readonly TextBlock _dlStatsText;
    private readonly TextBlock _dlSpeedText;
    private readonly TextBlock _dlPercentText;
    private readonly Border _dlCancelBtn;
    private readonly TextBlock _dlCancelLabel;
    private readonly WrapPanel _cardsWrap;
    private readonly TextBlock _emptyLabel;
    private readonly ScrollViewer _scrollViewer;

    private readonly CatalogFilterKind[] _filterKinds =
    [
        CatalogFilterKind.All,
        CatalogFilterKind.GameCube,
        CatalogFilterKind.PanasonicQ,
        CatalogFilterKind.Wii,
        CatalogFilterKind.Triforce,
        CatalogFilterKind.WiiBased,
        CatalogFilterKind.Translations,
        CatalogFilterKind.Updates,
    ];
    private readonly (string Code, string? LocKey, string? FixedLabel)[] _regionOptions =
    [
        ("ALL", "CatalogRegionAll", null),
        ("US", null, "USA"),
        ("EU", null, "EUR"),
        ("JP", null, "JPN"),
        ("WW", null, "WW"),
        ("BR", null, "BRA"),
        ("KR", null, "KOR"),
    ];
    private readonly List<string> _sourceKeys = [];
    private bool _suppressFilterEvents;
    private readonly SemaphoreSlim _coverSemaphore = new(4, 4);
    private CancellationTokenSource? _coverCts;
    private CatalogFilterKind _activeFilter = CatalogFilterKind.All;
    private string _activeSourceKey = "ALL";
    private string _activeRegionCode = "ALL";
    private string _searchQuery = string.Empty;
    private bool _isLoading;
    private bool _isDownloading;
    private CancellationTokenSource? _downloadCts;

    public CatalogView()
    {
        Margin = new Thickness(16, 0, 16, 0);
        RowDefinitions = new RowDefinitions("Auto,Auto,Auto,*");

        // 1. Top Bar: Icon + Title + Update Badge, Search, Download Folder Picker, Refresh
        var topBar = new Grid
        {
            Margin = new Thickness(0, 8, 0, 8),
            ColumnDefinitions = new ColumnDefinitions("*,Auto,Auto,Auto"),
            ColumnSpacing = 8
        };

        var headerLeft = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 10,
            VerticalAlignment = VerticalAlignment.Center
        };

        _headerIconBox = new Border
        {
            Width = 38,
            Height = 38,
            CornerRadius = new CornerRadius(10),
            BorderThickness = new Thickness(1),
            VerticalAlignment = VerticalAlignment.Center,
            Child = new AuroraVectorIcon
            {
                Kind = AuroraIconKind.WifiGlobe,
                Size = 20,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center
            }
        };
        headerLeft.Children.Add(_headerIconBox);

        var titleCol = new StackPanel { Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
        var titleRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        _titleText = new TextBlock
        {
            Text = GcwLoc.T("CatalogTitle"),
            FontSize = 18,
            FontWeight = FontWeight.Black,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        titleRow.Children.Add(_titleText);

        _headerUpdatesBadgeText = new TextBlock
        {
            Text = "0",
            FontSize = 10.5,
            FontWeight = FontWeight.Bold,
            Foreground = Brushes.White,
            VerticalAlignment = VerticalAlignment.Center
        };
        _headerUpdatesBadge = new Border
        {
            IsVisible = false,
            Padding = new Thickness(7, 2),
            CornerRadius = new CornerRadius(10),
            Background = new SolidColorBrush(Color.Parse("#10B981")),
            VerticalAlignment = VerticalAlignment.Center,
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = _headerUpdatesBadgeText
        };
        _headerUpdatesBadge.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            OpenUpdatesTab();
        };
        titleRow.Children.Add(_headerUpdatesBadge);
        titleCol.Children.Add(titleRow);

        _subtitleText = new TextBlock
        {
            Text = GcwLoc.T("CatalogSubtitle"),
            FontSize = 11.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextTrimming = TextTrimming.CharacterEllipsis
        };
        titleCol.Children.Add(_subtitleText);
        headerLeft.Children.Add(titleCol);
        topBar.Children.Add(headerLeft);

        _searchBox = new AuroraSearchBox
        {
            PlaceholderText = GcwLoc.T("CatalogSearchPlaceholder"),
            Width = 250,
            VerticalAlignment = VerticalAlignment.Center
        };
        _searchBox.TextChanged += (_, _) =>
        {
            _searchQuery = _searchBox.Text ?? string.Empty;
            RebuildCards();
        };
        topBar.Children.Add(_searchBox);
        Grid.SetColumn(_searchBox, 1);

        (_folderBtn, _folderLabel) = CreateHeaderButton(AuroraIconKind.FolderVault, BuildFolderButtonText(), async () => await PickDownloadFolderAsync());
        topBar.Children.Add(_folderBtn);
        Grid.SetColumn(_folderBtn, 2);

        (_refreshBtn, _refreshLabel) = CreateHeaderButton(AuroraIconKind.ResetCycle, GcwLoc.T("CatalogRefreshBtn"), () => _ = LoadCatalogAsync(forceRefresh: true));
        topBar.Children.Add(_refreshBtn);
        Grid.SetColumn(_refreshBtn, 3);

        Children.Add(topBar);

        // 2. Platform, Source/Team & Region Dropdown Selector Row (exact STORM DREAM parity)
        var dropdownRow = new WrapPanel
        {
            Orientation = Orientation.Horizontal,
            Margin = new Thickness(0, 0, 0, 8),
            HorizontalAlignment = HorizontalAlignment.Left
        };
        _filterDropdown = StormPlatformDropdownHelper.CreateIconDropdown(minWidth: 230, maxWidth: 320);
        _filterDropdown.Margin = new Thickness(0, 0, 8, 4);
        _filterDropdown.SelectionChanged += (_, _) =>
        {
            if (_suppressFilterEvents) return;
            int idx = _filterDropdown.SelectedIndex;
            if (idx < 0 || idx >= _filterKinds.Length) return;
            AuroraTactileFeedbackService.Instance.PlayClick();
            _activeFilter = _filterKinds[idx];
            RebuildCards();
        };
        _sourceDropdown = StormPlatformDropdownHelper.CreateIconDropdown(minWidth: 200, maxWidth: 280);
        _sourceDropdown.Margin = new Thickness(0, 0, 8, 4);
        _sourceDropdown.SelectionChanged += (_, _) =>
        {
            if (_suppressFilterEvents) return;
            int idx = _sourceDropdown.SelectedIndex;
            if (idx < 0 || idx >= _sourceKeys.Count) return;
            AuroraTactileFeedbackService.Instance.PlayClick();
            _activeSourceKey = _sourceKeys[idx];
            RebuildCards();
        };
        _regionDropdown = StormPlatformDropdownHelper.CreateIconDropdown(minWidth: 180, maxWidth: 240);
        _regionDropdown.Margin = new Thickness(0, 0, 0, 4);
        _regionDropdown.SelectionChanged += (_, _) =>
        {
            if (_suppressFilterEvents) return;
            int idx = _regionDropdown.SelectedIndex;
            if (idx < 0 || idx >= _regionOptions.Length) return;
            AuroraTactileFeedbackService.Instance.PlayClick();
            _activeRegionCode = _regionOptions[idx].Code;
            RebuildCards();
        };
        dropdownRow.Children.Add(_filterDropdown);
        dropdownRow.Children.Add(_sourceDropdown);
        dropdownRow.Children.Add(_regionDropdown);
        Children.Add(dropdownRow);
        Grid.SetRow(dropdownRow, 1);

        // 3. Active Download Banner
        _downloadBanner = new Border
        {
            IsVisible = false,
            Margin = new Thickness(0, 0, 0, 8),
            Padding = new Thickness(14, 10),
            CornerRadius = new CornerRadius(12),
            BorderThickness = new Thickness(1)
        };
        var dlGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), RowDefinitions = new RowDefinitions("Auto,Auto,Auto"), ColumnSpacing = 12, RowSpacing = 6 };
        _dlTitleText = new TextBlock { FontSize = 12.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, TextTrimming = TextTrimming.CharacterEllipsis };
        dlGrid.Children.Add(_dlTitleText);

        (_dlCancelBtn, _dlCancelLabel) = CreateHeaderButton(AuroraIconKind.WindowClose, GcwLoc.T("CatalogCancelBtn"), () => _downloadCts?.Cancel());
        _dlCancelBtn.Height = 28;
        dlGrid.Children.Add(_dlCancelBtn);
        Grid.SetColumn(_dlCancelBtn, 1);
        Grid.SetRowSpan(_dlCancelBtn, 3);

        _dlProgressBar = new ProgressBar { Minimum = 0, Maximum = 100, Value = 0, Height = 7 };
        dlGrid.Children.Add(_dlProgressBar);
        Grid.SetRow(_dlProgressBar, 1);

        var statsRow = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto,Auto"), ColumnSpacing = 10 };
        _dlStatsText = new TextBlock { FontSize = 11, Foreground = StormThemeBrushes.SecondaryText };
        _dlSpeedText = new TextBlock { FontSize = 11, Foreground = StormThemeBrushes.SecondaryText };
        _dlPercentText = new TextBlock { FontSize = 11, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.Accent };
        statsRow.Children.Add(_dlStatsText);
        statsRow.Children.Add(_dlSpeedText);
        Grid.SetColumn(_dlSpeedText, 1);
        statsRow.Children.Add(_dlPercentText);
        Grid.SetColumn(_dlPercentText, 2);
        dlGrid.Children.Add(statsRow);
        Grid.SetRow(statsRow, 2);

        _downloadBanner.Child = dlGrid;
        Children.Add(_downloadBanner);
        Grid.SetRow(_downloadBanner, 2);

        // 4. Responsive Cards Host
        _cardsWrap = new WrapPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Left };
        _emptyLabel = new TextBlock
        {
            Text = GcwLoc.T("CatalogEmptyMsg"),
            FontSize = 13,
            Foreground = StormThemeBrushes.SecondaryText,
            Margin = new Thickness(4, 20, 4, 20),
            IsVisible = false
        };
        var bodyStack = new StackPanel { Spacing = 8 };
        bodyStack.Children.Add(_emptyLabel);
        bodyStack.Children.Add(_cardsWrap);

        _scrollViewer = new ScrollViewer
        {
            Padding = new Thickness(0, 0, 18, 16),
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
            Content = bodyStack
        };
        Children.Add(_scrollViewer);
        Grid.SetRow(_scrollViewer, 3);

        StormGcwUiState.Instance.RomUpdatesChanged += () => Dispatcher.UIThread.Post(() =>
        {
            UpdateChipLabelsAndStyles();
            RebuildCards();
        });
        StormGcwUiState.Instance.Library.LibraryChanged += () => Dispatcher.UIThread.Post(RebuildCards);
        StormGcwUiState.Instance.SettingsSaved += () => Dispatcher.UIThread.Post(() =>
        {
            _folderLabel.Text = BuildFolderButtonText();
        });
        GcwLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(ApplyLocalization);
        StormThemeBrushes.BindTheme(this, ApplyThemeStyles);

        ApplyLocalization();
        ApplyThemeStyles();
    }

    public void OpenUpdatesTab()
    {
        _activeFilter = CatalogFilterKind.Updates;
        UpdateChipLabelsAndStyles();
        RebuildCards();
        _ = EnsureLoadedAsync();
    }

    public async Task EnsureLoadedAsync(bool forceRefresh = false)
    {
        if (!forceRefresh && StormGcwUiState.Instance.CatalogGames.Count > 0)
        {
            UpdateChipLabelsAndStyles();
            RebuildCards();
            return;
        }
        await LoadCatalogAsync(forceRefresh);
    }

    private async Task LoadCatalogAsync(bool forceRefresh)
    {
        if (_isLoading) return;
        _isLoading = true;
        Dispatcher.UIThread.Post(() =>
        {
            _emptyLabel.Text = GcwLoc.T("CatalogLoadingMsg");
            _emptyLabel.IsVisible = StormGcwUiState.Instance.CatalogGames.Count == 0;
        });

        try
        {
            await StormGcwUiState.Instance.RefreshCatalogAndUpdatesAsync(forceRefresh);
        }
        catch (Exception ex)
        {
            Dispatcher.UIThread.Post(() => StormGcwUiState.Instance.NotifyStatus(ex.Message));
        }
        finally
        {
            _isLoading = false;
            Dispatcher.UIThread.Post(() =>
            {
                UpdateChipLabelsAndStyles();
                RebuildCards();
            });
        }
    }

    private void ApplyLocalization()
    {
        _titleText.Text = GcwLoc.T("CatalogTitle");
        _subtitleText.Text = GcwLoc.T("CatalogSubtitle");
        _searchBox.PlaceholderText = GcwLoc.T("CatalogSearchPlaceholder");
        _refreshLabel.Text = GcwLoc.T("CatalogRefreshBtn");
        _folderLabel.Text = BuildFolderButtonText();
        _dlCancelLabel.Text = GcwLoc.T("CatalogCancelBtn");
        UpdateChipLabelsAndStyles();
        RebuildCards();
    }

    private void ApplyThemeStyles()
    {
        _headerIconBox.Background = StormThemeBrushes.RowSurface;
        _headerIconBox.BorderBrush = StormThemeBrushes.SubtleBorder;
        _titleText.Foreground = StormThemeBrushes.PrimaryText;
        _subtitleText.Foreground = StormThemeBrushes.SecondaryText;
        _emptyLabel.Foreground = StormThemeBrushes.SecondaryText;
        _refreshBtn.Background = StormThemeBrushes.RowSurface;
        _refreshBtn.BorderBrush = StormThemeBrushes.SubtleBorder;
        _refreshLabel.Foreground = StormThemeBrushes.PrimaryText;
        _folderBtn.Background = StormThemeBrushes.RowSurface;
        _folderBtn.BorderBrush = StormThemeBrushes.SubtleBorder;
        _folderLabel.Foreground = StormThemeBrushes.PrimaryText;
        _downloadBanner.Background = StormThemeBrushes.CardSurface;
        _downloadBanner.BorderBrush = new SolidColorBrush(StormThemeBrushes.AccentPrimaryColor);
        _dlProgressBar.Foreground = StormThemeBrushes.Accent;
        _dlTitleText.Foreground = StormThemeBrushes.PrimaryText;
        _dlStatsText.Foreground = StormThemeBrushes.SecondaryText;
        _dlSpeedText.Foreground = StormThemeBrushes.SecondaryText;
        _dlPercentText.Foreground = StormThemeBrushes.Accent;
        _dlCancelBtn.Background = StormThemeBrushes.RowSurface;
        _dlCancelBtn.BorderBrush = StormThemeBrushes.SubtleBorder;
        _dlCancelLabel.Foreground = StormThemeBrushes.PrimaryText;
        UpdateChipLabelsAndStyles();
        RebuildCards();
    }

    private string BuildFolderButtonText()
    {
        string dir = SgwCatalogService.ResolveTargetDirectory(StormGcwUiState.Instance.Settings);
        string leaf = Path.GetFileName(dir.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar));
        if (string.IsNullOrWhiteSpace(leaf)) leaf = dir;
        return $"{GcwLoc.T("CatalogFolderLabel")} {leaf}";
    }

    private async Task PickDownloadFolderAsync()
    {
        var top = TopLevel.GetTopLevel(this);
        if (top?.StorageProvider == null) return;

        var folders = await top.StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions
        {
            Title = GcwLoc.T("MenuScanFolder"),
            AllowMultiple = false
        });
        string? folder = folders.Count > 0 ? folders[0].TryGetLocalPath() : null;
        if (!string.IsNullOrWhiteSpace(folder) && Directory.Exists(folder))
        {
            var s = StormGcwUiState.Instance.Settings;
            s.RomDirectories.RemoveAll(d => string.Equals(d, folder, StringComparison.OrdinalIgnoreCase));
            s.RomDirectories.Insert(0, folder);
            StormGcwUiState.Instance.SaveSettings(notify: true);
            _folderLabel.Text = BuildFolderButtonText();
        }
    }

    private void UpdateChipLabelsAndStyles()
    {
        var allGames = StormGcwUiState.Instance.CatalogGames;
        int gcCount = allGames.Count(g => g.Platform == StormPlatform.GameCube);
        int qCount = allGames.Count(g => g.Platform == StormPlatform.PanasonicQ);
        int wiiCount = allGames.Count(g => g.Platform == StormPlatform.Wii);
        int triCount = allGames.Count(g => g.Platform == StormPlatform.Triforce);
        int wbCount = allGames.Count(g => g.Platform == StormPlatform.WiiBased);
        int transCount = allGames.Count(g => g.IsTranslationRelease || g.HasTranslation || g.IsRussianTranslation);
        int updateCount = StormGcwUiState.Instance.AvailableRomUpdates.Count;
        _headerUpdatesBadge.IsVisible = updateCount > 0;
        _headerUpdatesBadgeText.Text = updateCount > 99 ? "99+" : updateCount.ToString(CultureInfo.InvariantCulture);

        _suppressFilterEvents = true;
        try
        {
            var items = new List<StormDropdownOptionItem>(_filterKinds.Length);
            foreach (var kind in _filterKinds)
            {
                (string text, string? png, AuroraIconKind icon, Color color) = kind switch
                {
                    CatalogFilterKind.All => ($"{GcwLoc.T("FilterAllPlatforms")} ({allGames.Count})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.None), AuroraIconKind.RomCartridge, Color.Parse("#10B981")),
                    CatalogFilterKind.GameCube => ($"Nintendo GameCube ({gcCount})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.GameCube), AuroraIconKind.RomCartridge, Color.Parse("#6366F1")),
                    CatalogFilterKind.PanasonicQ => ($"Panasonic Q ({qCount})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.PanasonicQ), AuroraIconKind.RomCartridge, Color.Parse("#64748B")),
                    CatalogFilterKind.Wii => ($"Nintendo Wii ({wiiCount})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.Wii), AuroraIconKind.GamepadController, Color.Parse("#06B6D4")),
                    CatalogFilterKind.Triforce => ($"Sega Triforce ({triCount})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.Triforce), AuroraIconKind.SpeedGauge, Color.Parse("#EA580C")),
                    CatalogFilterKind.WiiBased => ($"Nintendo Wii Based ({wbCount})", StormPlatformDropdownHelper.GetPlatformIconFile(StormPlatform.WiiBased), AuroraIconKind.SpeedGauge, Color.Parse("#8B5CF6")),
                    CatalogFilterKind.Translations => ($"{GcwLoc.T("CatalogFilterTranslations")} ({transCount})", "ic_cat_translations.png", AuroraIconKind.AiTranslatorSpark, Color.Parse("#EC4899")),
                    _ => (string.Format(CultureInfo.InvariantCulture, GcwLoc.T("CatalogFilterUpdatesFmt"), updateCount), "ic_cat_all_games.png", AuroraIconKind.UpdateRocket, Color.Parse("#10B981")),
                };
                items.Add(new StormDropdownOptionItem { Key = kind.ToString(), Label = text, IconFile = png, FallbackIcon = icon, FallbackTint = color });
            }
            _filterDropdown.ItemsSource = items;
            int selIdx = Array.IndexOf(_filterKinds, _activeFilter);
            _filterDropdown.SelectedIndex = Math.Clamp(selIdx, 0, Math.Max(0, items.Count - 1));

            // Source / Team Dropdown (exact STORM DREAM parity with TEAM: prefix and auto-reset)
            _sourceKeys.Clear();
            var srcItems = new List<StormDropdownOptionItem>();
            void AddSourceOption(string key, string label, Color color)
            {
                _sourceKeys.Add(key);
                string png = StormPlatformDropdownHelper.GetSourceTeamIconFile(key);
                srcItems.Add(new StormDropdownOptionItem { Key = key, Label = label, IconFile = png, FallbackIcon = AuroraIconKind.FilterFunnel, FallbackTint = color });
            }
            AddSourceOption("ALL", GcwLoc.T("CatalogFilterAll"), Color.Parse("#10B981"));
            AddSourceOption("STORM_TEAM", "STORM TEAM", Color.Parse("#10B981"));
            AddSourceOption("TRANSLATIONS", GcwLoc.T("CatalogFilterTranslations"), Color.Parse("#EC4899"));
            AddSourceOption("INSTALLED", GcwLoc.T("CatalogFilterInstalled"), Color.Parse("#38BDF8"));

            var otherTeams = allGames
                .Where(g => !g.IsStormTeam && !string.IsNullOrWhiteSpace(g.EffectiveTranslator))
                .Select(g => g.EffectiveTranslator.Trim())
                .Where(t => !string.Equals(t, "STORM TEAM", StringComparison.OrdinalIgnoreCase))
                .Distinct(StringComparer.OrdinalIgnoreCase)
                .OrderBy(t => t, StringComparer.OrdinalIgnoreCase)
                .ToList();
            foreach (string team in otherTeams)
            {
                AddSourceOption("TEAM:" + team, team, Color.Parse("#A855F7"));
            }
            _sourceDropdown.ItemsSource = srcItems;
            int srcIdx = _sourceKeys.FindIndex(k => k.Equals(_activeSourceKey, StringComparison.OrdinalIgnoreCase));
            if (srcIdx < 0)
            {
                _activeSourceKey = "ALL";
                srcIdx = 0;
            }
            _sourceDropdown.SelectedIndex = srcIdx;

            // Region Dropdown
            var regItems = new List<StormDropdownOptionItem>(_regionOptions.Length);
            foreach (var (code, locKey, fixedLabel) in _regionOptions)
            {
                string label = locKey != null ? GcwLoc.T(locKey) : (fixedLabel ?? code);
                string png = StormPlatformDropdownHelper.GetRegionIconFile(code);
                regItems.Add(new StormDropdownOptionItem { Key = code, Label = label, IconFile = png, FallbackIcon = AuroraIconKind.WifiGlobe, FallbackTint = Color.Parse("#38BDF8") });
            }
            _regionDropdown.ItemsSource = regItems;
            int regIdx = Array.FindIndex(_regionOptions, r => r.Code.Equals(_activeRegionCode, StringComparison.OrdinalIgnoreCase));
            _regionDropdown.SelectedIndex = Math.Clamp(regIdx, 0, Math.Max(0, regItems.Count - 1));
        }
        finally
        {
            _suppressFilterEvents = false;
        }
    }

    private void RebuildCards()
    {
        _coverCts?.Cancel();
        _coverCts?.Dispose();
        _coverCts = new CancellationTokenSource();
        var coverCt = _coverCts.Token;

        _cardsWrap.Children.Clear();

        var state = StormGcwUiState.Instance;
        var allGames = state.CatalogGames;
        var updatesList = state.AvailableRomUpdates.Values.ToList();
        var library = state.Library.AllRoms;

        static bool MatchesUpdate(SgwGameUpdateInfo u, SgwCatalogGame g) =>
            u.RemoteGame.Platform == g.Platform &&
            u.RemoteGame.GameId == g.GameId &&
            u.RemoteGame.IsTranslationRelease == g.IsTranslationRelease &&
            (g.TranslationReleaseId <= 0 || u.RemoteGame.TranslationReleaseId <= 0 || u.RemoteGame.TranslationReleaseId == g.TranslationReleaseId);

        IEnumerable<SgwCatalogGame> filtered = _activeFilter switch
        {
            CatalogFilterKind.All => allGames,
            CatalogFilterKind.GameCube => allGames.Where(g => g.Platform == StormPlatform.GameCube),
            CatalogFilterKind.PanasonicQ => allGames.Where(g => g.Platform == StormPlatform.PanasonicQ),
            CatalogFilterKind.Wii => allGames.Where(g => g.Platform == StormPlatform.Wii),
            CatalogFilterKind.Triforce => allGames.Where(g => g.Platform == StormPlatform.Triforce),
            CatalogFilterKind.WiiBased => allGames.Where(g => g.Platform == StormPlatform.WiiBased),
            CatalogFilterKind.Translations => allGames.Where(g => g.IsTranslationRelease || g.HasTranslation || g.IsRussianTranslation),
            CatalogFilterKind.Updates => updatesList.GroupBy(u => $"{u.RemoteGame.Platform}|{u.RemoteGame.GameId}|{u.RemoteGame.IsTranslationRelease}|{u.RemoteGame.TranslationReleaseId}").Select(g => g.First().RemoteGame),
            _ => allGames
        };

        if (!_activeSourceKey.Equals("ALL", StringComparison.OrdinalIgnoreCase))
        {
            if (string.Equals(_activeSourceKey, "STORM_TEAM", StringComparison.OrdinalIgnoreCase))
            {
                filtered = filtered.Where(g => g.IsStormTeam);
            }
            else if (string.Equals(_activeSourceKey, "TRANSLATIONS", StringComparison.OrdinalIgnoreCase))
            {
                filtered = filtered.Where(g => g.IsTranslationRelease || g.HasTranslation || g.IsRussianTranslation);
            }
            else if (string.Equals(_activeSourceKey, "INSTALLED", StringComparison.OrdinalIgnoreCase))
            {
                filtered = filtered.Where(g =>
                {
                    var st = state.CatalogService.EvaluateGameStatus(g, library, updatesList);
                    return st == SgwEntryStatus.Installed || st == SgwEntryStatus.UpdateAvailable || updatesList.Any(u => MatchesUpdate(u, g));
                });
            }
            else if (_activeSourceKey.StartsWith("TEAM:", StringComparison.OrdinalIgnoreCase))
            {
                string targetTeam = _activeSourceKey.Substring("TEAM:".Length);
                filtered = filtered.Where(g => !g.IsStormTeam &&
                    string.Equals(g.EffectiveTranslator?.Trim(), targetTeam, StringComparison.OrdinalIgnoreCase));
            }
        }

        if (!_activeRegionCode.Equals("ALL", StringComparison.OrdinalIgnoreCase))
        {
            filtered = filtered.Where(g =>
                SgwCatalogService.NormalizeRegions(g.Regions).Any(r => r.Equals(_activeRegionCode, StringComparison.OrdinalIgnoreCase)));
        }

        if (!string.IsNullOrWhiteSpace(_searchQuery))
        {
            string q = _searchQuery.Trim();
            filtered = filtered.Where(g => MatchesQuery(g, q));
        }

        var list = filtered.Take(240).ToList();
        if (list.Count == 0)
        {
            string? err = state.CatalogService.LastCatalogError;
            _emptyLabel.Text = _isLoading
                ? GcwLoc.T("CatalogLoadingMsg")
                : (!string.IsNullOrWhiteSpace(err) && allGames.Count == 0 ? err : GcwLoc.T("CatalogEmptyMsg"));
            _emptyLabel.IsVisible = true;
            return;
        }

        _emptyLabel.IsVisible = false;

        foreach (var game in list)
        {
            var updateInfo = updatesList.FirstOrDefault(u => MatchesUpdate(u, game));
            var status = state.CatalogService.EvaluateGameStatus(game, library, updatesList);
            if (updateInfo != null && status != SgwEntryStatus.UpdateAvailable)
            {
                status = SgwEntryStatus.UpdateAvailable;
            }
            _cardsWrap.Children.Add(BuildCatalogCard(game, updateInfo, status, coverCt));
        }
    }

    private static bool MatchesQuery(SgwCatalogGame g, string q)
    {
        return g.Title.Contains(q, StringComparison.OrdinalIgnoreCase) ||
               g.CodeName.Contains(q, StringComparison.OrdinalIgnoreCase) ||
               g.SerialId.Contains(q, StringComparison.OrdinalIgnoreCase) ||
               g.EffectiveTranslator.Contains(q, StringComparison.OrdinalIgnoreCase) ||
               g.OriginalTitle.Contains(q, StringComparison.OrdinalIgnoreCase);
    }

    private Control BuildCatalogCard(SgwCatalogGame game, SgwGameUpdateInfo? updateInfo, SgwEntryStatus status, CancellationToken coverCt)
    {
        Color platColor = BentoRomCard.GetPlatformBadgeColor(game.Platform);
        Color stormGreen = Color.Parse("#10B981");

        var card = new AuroraGlassCard
        {
            Width = 368,
            Margin = new Thickness(0, 0, 12, 12),
            Padding = new Thickness(14),
            SpotlightEnabled = true
        };

        var root = new StackPanel { Spacing = 10 };

        // 1. Header Row: Cover + Title + Badges
        var topRow = new Grid { ColumnDefinitions = new ColumnDefinitions("72,*"), ColumnSpacing = 12 };

        var coverBox = new Border
        {
            Width = 72,
            Height = 86,
            CornerRadius = new CornerRadius(10),
            ClipToBounds = true,
            BorderThickness = new Thickness(1),
            BorderBrush = new SolidColorBrush(Color.FromArgb(140, platColor.R, platColor.G, platColor.B)),
            Background = new LinearGradientBrush
            {
                StartPoint = new RelativePoint(0, 0, RelativeUnit.Relative),
                EndPoint = new RelativePoint(1, 1, RelativeUnit.Relative),
                GradientStops =
                {
                    new GradientStop(Color.FromArgb(80, platColor.R, platColor.G, platColor.B), 0.0),
                    new GradientStop(StormThemeBrushes.IsDark ? Color.FromArgb(180, 12, 16, 28) : Color.FromArgb(225, 241, 245, 249), 1.0)
                }
            }
        };

        var coverLayer = new Grid();
        var placeholderIcon = new AuroraVectorIcon
        {
            Kind = game.HasTranslation ? AuroraIconKind.AiTranslatorSpark : AuroraIconKind.RomCartridge,
            Size = 26,
            CustomColorOverride = new SolidColorBrush(game.IsStormTeam ? stormGreen : platColor),
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center
        };
        coverLayer.Children.Add(placeholderIcon);
        var coverImg = new Image { Stretch = Stretch.UniformToFill };
        coverLayer.Children.Add(coverImg);
        coverBox.Child = coverLayer;
        topRow.Children.Add(coverBox);

        LoadCoverAsync(game, coverImg, placeholderIcon, coverCt);

        var infoCol = new StackPanel { Spacing = 5, VerticalAlignment = VerticalAlignment.Center };
        infoCol.Children.Add(new TextBlock
        {
            Text = game.Title,
            FontSize = 13.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.PrimaryText,
            MaxLines = 2,
            TextWrapping = TextWrapping.Wrap,
            TextTrimming = TextTrimming.CharacterEllipsis
        });

        var badges = new WrapPanel { Orientation = Orientation.Horizontal };
        badges.Children.Add(BentoRomCard.CreateTagBadge(game.PlatformName, platColor, true));
        if (game.IsStormTeam)
        {
            badges.Children.Add(BentoRomCard.CreateTagBadge("STORM TEAM", stormGreen, true));
        }
        else if (game.HasTranslation || game.IsRussianTranslation)
        {
            badges.Children.Add(BentoRomCard.CreateTagBadge("RUS", Color.Parse("#EC4899"), true));
        }
        if (game.HasRetroAchievements)
        {
            badges.Children.Add(BentoRomCard.CreateTagBadge("RA", Color.Parse("#F59E0B"), true));
        }
        infoCol.Children.Add(badges);

        if (updateInfo != null)
        {
            string reasonKey = updateInfo.Kind switch
            {
                SgwUpdateKind.TranslationAvailable => "CatalogReasonRusAvailable",
                SgwUpdateKind.TranslationUpdate => "CatalogReasonTransUpdate",
                _ => game.IsTranslationRelease ? "CatalogReasonTransUpdate" : "CatalogReasonNewVersion",
            };
            infoCol.Children.Add(new TextBlock
            {
                Text = $"{GcwLoc.T(reasonKey)} ({updateInfo.LocalVersion} -> {updateInfo.RemoteVersion})",
                FontSize = 11,
                FontWeight = FontWeight.SemiBold,
                Foreground = new SolidColorBrush(stormGreen),
                TextWrapping = TextWrapping.Wrap
            });
        }

        topRow.Children.Add(infoCol);
        Grid.SetColumn(infoCol, 1);
        root.Children.Add(topRow);

        // 2. Separator
        root.Children.Add(new Border
        {
            Height = 1,
            Background = StormThemeBrushes.SubtleBorder
        });

        // 3. Aligned Metadata Table (Exact 7 SGW Fields, hiding empty rows)
        var metaGrid = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("142,*"),
            ColumnSpacing = 8,
            RowSpacing = 3
        };

        void AddMetaRow(string label, string? value, IBrush? valueBrush = null)
        {
            if (string.IsNullOrWhiteSpace(value)) return;
            int r = metaGrid.RowDefinitions.Count;
            metaGrid.RowDefinitions.Add(new RowDefinition(GridLength.Auto));

            var lbl = new TextBlock
            {
                Text = label,
                FontSize = 11,
                Foreground = StormThemeBrushes.SecondaryText,
                TextTrimming = TextTrimming.CharacterEllipsis,
                VerticalAlignment = VerticalAlignment.Top
            };
            var val = new TextBlock
            {
                Text = value,
                FontSize = 11,
                FontWeight = FontWeight.SemiBold,
                Foreground = valueBrush ?? StormThemeBrushes.PrimaryText,
                TextWrapping = TextWrapping.Wrap,
                VerticalAlignment = VerticalAlignment.Top
            };
            metaGrid.Children.Add(lbl);
            Grid.SetRow(lbl, r);
            metaGrid.Children.Add(val);
            Grid.SetRow(val, r);
            Grid.SetColumn(val, 1);
        }

        var splitRegions = SgwCatalogService.SplitRegionStrings(game.Regions);
        if (splitRegions.Count > 0)
        {
            AddMetaRow(GcwLoc.T("CatalogMetaRegion"), string.Join(", ", splitRegions.Select(GcwLoc.LocalizeRegion)));
        }
        AddMetaRow(GcwLoc.T("CatalogMetaVersion"), game.CleanVersion);
        AddMetaRow(GcwLoc.T("CatalogMetaCodeName"), game.CodeName);
        AddMetaRow(GcwLoc.T("CatalogMetaTitleId"), game.SerialId);

        string translatorBase = game.EffectiveTranslator;
        if (!string.IsNullOrWhiteSpace(translatorBase))
        {
            string translatorDisplay = translatorBase;
            if (game.IsStormTeam || game.HasTranslation)
            {
                string transType = game.DisplayTranslationType;
                string? pctPart = game.TranslationProgress.HasValue ? $"{game.TranslationProgress.Value}%" : null;
                string coverage = string.Join(" ", new[] { transType, pctPart }.Where(x => !string.IsNullOrWhiteSpace(x)));
                if (!string.IsNullOrWhiteSpace(coverage))
                {
                    translatorDisplay = $"{translatorBase} ({coverage})";
                }
            }
            AddMetaRow(
                GcwLoc.T("CatalogMetaTranslator"),
                translatorDisplay,
                (game.IsStormTeam || game.HasTranslation) ? new SolidColorBrush(stormGreen) : null);
        }

        AddMetaRow(GcwLoc.T("CatalogMetaTranslationVersion"), game.CleanTranslationVersion);
        if (game.FileSizeBytes > 0 || (!string.IsNullOrWhiteSpace(game.SizeText) && game.DisplaySize != "-"))
        {
            AddMetaRow(GcwLoc.T("CatalogMetaSize"), game.DisplaySize);
        }

        root.Children.Add(metaGrid);

        // 4. Expandable Translation Notes / Changelog / Fixes (for STORM TEAM & translated releases)
        string notes = !string.IsNullOrWhiteSpace(game.TranslationNotes)
            ? game.TranslationNotes
            : string.Join("\n", new[] { game.Changelog, game.Fixes }.Where(s => !string.IsNullOrWhiteSpace(s)).Distinct());

        if (!string.IsNullOrWhiteSpace(notes) && (game.IsStormTeam || game.IsTranslationRelease))
        {
            var notesCard = new Border
            {
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(10, 7),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand)
            };
            var notesStack = new StackPanel { Spacing = 6 };
            var notesHeader = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
            var notesToggleLabel = new TextBlock
            {
                Text = GcwLoc.T("CatalogNotesShow"),
                FontSize = 11,
                FontWeight = FontWeight.SemiBold,
                Foreground = new SolidColorBrush(stormGreen),
                VerticalAlignment = VerticalAlignment.Center
            };
            var chevron = new TextBlock
            {
                Text = "+",
                FontSize = 12,
                FontWeight = FontWeight.Bold,
                Foreground = new SolidColorBrush(stormGreen),
                VerticalAlignment = VerticalAlignment.Center
            };
            notesHeader.Children.Add(notesToggleLabel);
            notesHeader.Children.Add(chevron);
            Grid.SetColumn(chevron, 1);

            var notesBody = new TextBlock
            {
                Text = notes,
                FontSize = 11,
                Foreground = StormThemeBrushes.BodyText,
                TextWrapping = TextWrapping.Wrap,
                IsVisible = false
            };

            notesStack.Children.Add(notesHeader);
            notesStack.Children.Add(notesBody);
            notesCard.Child = notesStack;

            notesCard.PointerPressed += (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                bool expanded = !notesBody.IsVisible;
                notesBody.IsVisible = expanded;
                notesToggleLabel.Text = GcwLoc.T(expanded ? "CatalogNotesHide" : "CatalogNotesShow");
                chevron.Text = expanded ? "-" : "+";
            };
            root.Children.Add(notesCard);
        }

        // 5. Action Button Row (UpdateAvailable: green "Обновить", Installed: green-tinted "Установлена", NotInstalled: red "Скачать")
        bool canDownload = !_isDownloading && (game.FileExists || !string.IsNullOrWhiteSpace(game.DownloadUrl));
        Color stormRed = Color.Parse("#EF4444");

        IBrush btnBg;
        IBrush btnBorder;
        IBrush btnFg;
        string btnLabel;

        switch (status)
        {
            case SgwEntryStatus.UpdateAvailable:
                btnBg = new SolidColorBrush(stormGreen);
                btnBorder = new SolidColorBrush(stormGreen);
                btnFg = Brushes.White;
                btnLabel = GcwLoc.T("CatalogUpdateBtn");
                break;
            case SgwEntryStatus.Installed:
                btnBg = new SolidColorBrush(Color.FromArgb(36, stormGreen.R, stormGreen.G, stormGreen.B));
                btnBorder = new SolidColorBrush(stormGreen);
                btnFg = new SolidColorBrush(stormGreen);
                btnLabel = GcwLoc.T("CatalogInstalledBadge");
                break;
            default:
                btnBg = new SolidColorBrush(stormRed);
                btnBorder = new SolidColorBrush(stormRed);
                btnFg = Brushes.White;
                btnLabel = GcwLoc.T("CatalogDownloadBtn");
                break;
        }

        var actionBtn = new Border
        {
            Height = 36,
            HorizontalAlignment = HorizontalAlignment.Stretch,
            CornerRadius = new CornerRadius(9),
            Background = btnBg,
            BorderBrush = btnBorder,
            BorderThickness = new Thickness(1),
            Opacity = canDownload ? 1.0 : 0.5,
            Cursor = canDownload ? new Cursor(StandardCursorType.Hand) : new Cursor(StandardCursorType.Arrow),
            Child = new TextBlock
            {
                Text = btnLabel,
                FontSize = 12,
                FontWeight = FontWeight.Bold,
                Foreground = btnFg,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center
            }
        };

        if (status == SgwEntryStatus.UpdateAvailable && updateInfo != null)
        {
            ToolTip.SetTip(actionBtn, GcwLoc.T("CatalogUpdateTooltip"));
        }

        if (canDownload)
        {
            actionBtn.PointerPressed += async (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                await StartCatalogDownloadAsync(game, updateInfo?.LocalRom);
            };
        }

        if (StormGcwUiState.Instance.Settings.SgwDirectPlayEnabled && status == SgwEntryStatus.NotInstalled && canDownload)
        {
            var btnRow = new Grid { ColumnDefinitions = new ColumnDefinitions("*,*"), ColumnSpacing = 8 };
            btnRow.Children.Add(actionBtn);
            var playBtn = new Border
            {
                Height = 36,
                HorizontalAlignment = HorizontalAlignment.Stretch,
                CornerRadius = new CornerRadius(9),
                Background = new SolidColorBrush(Color.Parse("#0EA5E9")),
                BorderBrush = new SolidColorBrush(Color.Parse("#38BDF8")),
                BorderThickness = new Thickness(1),
                Cursor = new Cursor(StandardCursorType.Hand),
                Child = new TextBlock
                {
                    Text = GcwLoc.T("LaunchGame"),
                    FontSize = 12,
                    FontWeight = FontWeight.Bold,
                    Foreground = Brushes.White,
                    HorizontalAlignment = HorizontalAlignment.Center,
                    VerticalAlignment = VerticalAlignment.Center
                }
            };
            playBtn.PointerPressed += async (_, _) =>
            {
                AuroraTactileFeedbackService.Instance.PlayClick();
                await StormGcwUiState.Instance.DirectPlaySgwGameAsync(game);
            };
            btnRow.Children.Add(playBtn);
            Grid.SetColumn(playBtn, 1);
            root.Children.Add(btnRow);
        }
        else
        {
            root.Children.Add(actionBtn);
        }

        card.Content = root;
        return card;
    }

    protected override void OnDetachedFromVisualTree(VisualTreeAttachmentEventArgs e)
    {
        _coverCts?.Cancel();
        _coverCts?.Dispose();
        _coverCts = null;
        _downloadCts?.Cancel();
        base.OnDetachedFromVisualTree(e);
    }

    private void LoadCoverAsync(SgwCatalogGame game, Image targetImage, Control fallback, CancellationToken ct)
    {
        if (game.GameId <= 0 || ct.IsCancellationRequested) return;
        _ = Task.Run(async () =>
        {
            bool acquired = false;
            try
            {
                await _coverSemaphore.WaitAsync(ct).ConfigureAwait(false);
                acquired = true;
                if (ct.IsCancellationRequested) return;
                string? path = await StormGcwUiState.Instance.CatalogService.GetOrDownloadCoverPathAsync(game, ct).ConfigureAwait(false);
                if (ct.IsCancellationRequested || string.IsNullOrWhiteSpace(path)) return;
                await Dispatcher.UIThread.InvokeAsync(() =>
                {
                    if (ct.IsCancellationRequested) return;
                    var bmp = BitmapHelper.LoadBitmapCached(path);
                    if (bmp != null)
                    {
                        targetImage.Source = bmp;
                        fallback.IsVisible = false;
                    }
                });
            }
            catch (OperationCanceledException)
            {
            }
            finally
            {
                if (acquired) _coverSemaphore.Release();
            }
        }, ct);
    }

    private async Task StartCatalogDownloadAsync(SgwCatalogGame game, GcwRomRecord? replacingRom)
    {
        if (_isDownloading) return;
        _isDownloading = true;
        _downloadCts = new CancellationTokenSource();

        _dlTitleText.Text = string.Format(CultureInfo.InvariantCulture, GcwLoc.T("CatalogDownloadingFmt"), game.Title);
        _dlProgressBar.Value = 0;
        _dlProgressBar.IsIndeterminate = game.FileSizeBytes <= 0;
        _dlStatsText.Text = game.DisplaySize;
        _dlSpeedText.Text = string.Empty;
        _dlPercentText.Text = string.Empty;
        _downloadBanner.IsVisible = true;
        RebuildCards();

        var progress = new Progress<SgwDownloadProgress>(p =>
        {
            Dispatcher.UIThread.Post(() =>
            {
                long total = p.TotalBytes > 0 ? p.TotalBytes : game.FileSizeBytes;
                if (total > 1)
                {
                    _dlProgressBar.IsIndeterminate = false;
                    double pct = Math.Clamp((double)p.DownloadedBytes * 100.0 / total, 0.0, 100.0);
                    _dlProgressBar.Value = pct;
                    _dlStatsText.Text = GcwLoc.Format(
                        "ProgressMbOfMbFmt",
                        p.DownloadedBytes / (1024.0 * 1024.0),
                        total / (1024.0 * 1024.0));
                    _dlPercentText.Text = $"{(int)pct}%";
                }
                else if (!string.IsNullOrWhiteSpace(p.StatusText))
                {
                    _dlStatsText.Text = p.StatusText;
                }
                _dlSpeedText.Text = p.SpeedMbPerSec > 0.05
                    ? string.Format(CultureInfo.InvariantCulture, GcwLoc.T("UpdateSpeedMbFmt"), p.SpeedMbPerSec)
                    : string.Empty;
            });
        });

        try
        {
            var res = await StormGcwUiState.Instance.DownloadCatalogGameAsync(game, replacingRom, progress, _downloadCts.Token);
            if (!res.Success)
            {
                string errText = res.HttpStatusCode == 404
                    ? GcwLoc.T("CatalogHttp404Error")
                    : (res.ErrorMessage ?? GcwLoc.T("CommonError"));
                StormGcwUiState.Instance.NotifyStatus(errText);
            }
        }
        catch (OperationCanceledException)
        {
            StormGcwUiState.Instance.NotifyStatus(GcwLoc.T("CatalogCancelBtn"));
        }
        catch (Exception ex)
        {
            StormGcwUiState.Instance.NotifyStatus(ex.Message);
        }
        finally
        {
            _isDownloading = false;
            _downloadBanner.IsVisible = false;
            _downloadCts?.Dispose();
            _downloadCts = null;
            UpdateChipLabelsAndStyles();
            RebuildCards();
        }
    }

    private static (Border Btn, TextBlock Label) CreateHeaderButton(AuroraIconKind icon, string label, Action onClick)
    {
        var btn = new Border
        {
            Height = 32,
            Padding = new Thickness(10, 4),
            CornerRadius = new CornerRadius(8),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        row.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        var tb = new TextBlock
        {
            Text = label,
            FontSize = 11.5,
            FontWeight = FontWeight.Medium,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        };
        row.Children.Add(tb);
        btn.Child = row;
        btn.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return (btn, tb);
    }
}
