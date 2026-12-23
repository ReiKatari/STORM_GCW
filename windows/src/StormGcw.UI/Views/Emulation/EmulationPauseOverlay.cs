// Copyright (c) 2026 STORM TEAM. All rights reserved.

// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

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
using StormGcw.Core.Engine;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.Core.Paths;
using StormGcw.UI.Common;

namespace StormGcw.UI.Views.Emulation;

/// <summary>
/// Full-featured In-Game Quick Pause & Tuning Overlay:
/// 10 Savestate Slots with Screenshot Thumbnails, Rewind, Fast-Forward 1x..8x,
/// Instant Skin/Overlay switcher, Video/Color Correction/DMG Palettes, 6-Channel Audio Mixer,
/// Cheats, Solar LUX 0..10, Gyro/Tilt/Rumble, STORM CORE Controls, IPS/UPS/BPS Patcher, Reset, Exit.
/// </summary>
public class EmulationPauseOverlay : Border
{
    private readonly StackPanel _bodyPanel;
    private readonly WrapPanel _tabBar;
    private readonly TextBlock _bannerGameTitle;
    private readonly TextBlock _bannerTelemetry;
    private readonly TextBlock _pausedBadgeLabel;
    private readonly TextBlock _resumeBtnLabel;
    private readonly List<TextBlock> _tabLabels = [];
    private readonly List<Border> _bottomPills = [];
    private readonly Border _bottomRewindBtn;
    private readonly TextBlock _bottomRewindLabel;
    private readonly TextBlock _bottomResetLabel;
    private readonly TextBlock _bottomExitLabel;
    private int _activeTab;
    private bool _pendingHardcoreConfirm;
    private bool _fsr3BlockedNotice;
    private DateTime _sessionOpenedUtc = DateTime.UtcNow;

    public event Action? ResumeRequested;
    public event Action? StopRequested;
    public event Action<int>? SaveSlotRequested;
    public event Action<int>? LoadSlotRequested;
    public event Action? RewindRequested;
    public event Action? ResetRequested;

    public EmulationPauseOverlay()
    {
        Background = new SolidColorBrush(Color.FromArgb(215, 8, 10, 18));
        HorizontalAlignment = HorizontalAlignment.Stretch;
        VerticalAlignment = VerticalAlignment.Stretch;
        Padding = new Thickness(24, 16);

        var card = new AuroraGlassCard
        {
            MaxWidth = 760,
            HorizontalAlignment = HorizontalAlignment.Stretch,
            VerticalAlignment = VerticalAlignment.Center,
            Padding = new Thickness(20, 16),
            SpotlightEnabled = true
        };

        var root = new Grid { RowDefinitions = new RowDefinitions("Auto,Auto,*,Auto") };

        // STORM DS-Style Top Game Banner with PAUSED Badge + Live Telemetry
        var header = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 12, Margin = new Thickness(0, 0, 0, 10) };
        var titleStack = new StackPanel { Spacing = 4 };
        var titleRow = new WrapPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        _bannerGameTitle = new TextBlock { Text = "STORM GCW", FontSize = 16, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(0, 0, 8, 2), TextWrapping = TextWrapping.Wrap };
        _pausedBadgeLabel = new TextBlock { Text = GcwLoc.T("PauseBadge"), FontSize = 10, FontWeight = FontWeight.Black, Foreground = Brushes.White };
        var pausedBadge = new Border
        {
            CornerRadius = new CornerRadius(6),
            Background = new SolidColorBrush(Color.Parse("#EF4444")),
            Padding = new Thickness(8, 2),
            VerticalAlignment = VerticalAlignment.Center,
            Child = _pausedBadgeLabel
        };
        titleRow.Children.Add(_bannerGameTitle);
        titleRow.Children.Add(pausedBadge);
        titleStack.Children.Add(titleRow);
        _bannerTelemetry = new TextBlock { Text = GcwLoc.T("PauseEscResume"), FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        titleStack.Children.Add(_bannerTelemetry);
        header.Children.Add(titleStack);

        var resumeBtn = new AuroraVolumetricButton { IsHero = true, Height = 36, MinWidth = 136, Padding = new Thickness(14, 0) };
        _resumeBtnLabel = new TextBlock { Text = GcwLoc.T("PauseBtnResume"), FontSize = 12.5, FontWeight = FontWeight.Bold, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        resumeBtn.Content = _resumeBtnLabel;
        resumeBtn.Click += (_, _) => ResumeRequested?.Invoke();
        header.Children.Add(resumeBtn);
        Grid.SetColumn(resumeBtn, 1);
        root.Children.Add(header);

        // Tabs (WrapPanel: ZERO horizontal scrolling!)
        _tabBar = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 0, 0, 10) };
        AddTab(0, GcwLoc.T("PauseTabSlots"));
        AddTab(1, GcwLoc.T("PauseTabSkins"));
        AddTab(2, GcwLoc.T("PauseTabVideo"));
        AddTab(3, GcwLoc.T("PauseTabAudio"));
        AddTab(4, GcwLoc.T("PauseTabLink"));
        AddTab(5, GcwLoc.T("PauseTabSensors"));
        AddTab(6, GcwLoc.T("PauseTabRam"));
        AddTab(7, "RetroAchievements");
        root.Children.Add(_tabBar);
        Grid.SetRow(_tabBar, 1);

        var scroll = new ScrollViewer
        {
            Padding = new Thickness(0, 0, 10, 0),
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto
        };
        _bodyPanel = new StackPanel { Spacing = 10 };
        scroll.Content = _bodyPanel;
        root.Children.Add(scroll);
        Grid.SetRow(scroll, 2);

        // Bottom bar (WrapPanel-safe)
        var bottom = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Margin = new Thickness(0, 12, 0, 0), ColumnSpacing = 8 };
        var leftBottom = new WrapPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        var rwBtn = CreateActionPill(GcwLoc.T("PauseBtnRewind"), Color.Parse("#38BDF8"), () =>
        {
            if (StormGcwUiState.Instance.Emulator.IsHardcoreMode) return;
            RewindRequested?.Invoke();
        });
        _bottomRewindBtn = rwBtn;
        _bottomRewindLabel = (TextBlock)rwBtn.Child!;
        rwBtn.Margin = new Thickness(0, 0, 8, 4);
        var rstBtn = CreateActionPill(GcwLoc.T("PauseBtnReset"), Color.Parse("#F59E0B"), () => ResetRequested?.Invoke());
        _bottomResetLabel = (TextBlock)rstBtn.Child!;
        rstBtn.Margin = new Thickness(0, 0, 8, 4);
        leftBottom.Children.Add(rwBtn);
        leftBottom.Children.Add(rstBtn);
        bottom.Children.Add(leftBottom);

        var exitBtn = CreateActionPill(GcwLoc.T("PauseBtnExitLib"), Color.Parse("#EF4444"), () => StopRequested?.Invoke());
        _bottomExitLabel = (TextBlock)exitBtn.Child!;
        exitBtn.Margin = new Thickness(0, 0, 0, 4);
        bottom.Children.Add(exitBtn);
        Grid.SetColumn(exitBtn, 1);

        _bottomPills.Add(rwBtn);
        _bottomPills.Add(rstBtn);
        _bottomPills.Add(exitBtn);

        root.Children.Add(bottom);

        Grid.SetRow(bottom, 3);

        card.Content = root;

        Child = card;

        GcwLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(RefreshLanguage);
        StormThemeBrushes.BindTheme(this, () =>
        {
            _bannerGameTitle.Foreground = StormThemeBrushes.PrimaryText;
            _bannerTelemetry.Foreground = StormThemeBrushes.SecondaryText;
            foreach (var p in _bottomPills)
            {
                if (p.Child is TextBlock tb) tb.Foreground = StormThemeBrushes.PrimaryText;
            }
            RefreshTab();
        });
        RefreshTab();
    }

    private void RefreshLanguage()
    {
        _pausedBadgeLabel.Text = GcwLoc.T("PauseBadge");
        _resumeBtnLabel.Text = GcwLoc.T("PauseBtnResume");
        if (_tabLabels.Count >= 7)
        {
            _tabLabels[0].Text = GcwLoc.T("PauseTabSlots");
            _tabLabels[1].Text = GcwLoc.T("PauseTabSkins");
            _tabLabels[2].Text = GcwLoc.T("PauseTabVideo");
            _tabLabels[3].Text = GcwLoc.T("PauseTabAudio");
            _tabLabels[4].Text = GcwLoc.T("PauseTabLink");
            _tabLabels[5].Text = GcwLoc.T("PauseTabSensors");
            _tabLabels[6].Text = GcwLoc.T("PauseTabRam");
        }
        _bottomRewindLabel.Text = GcwLoc.T("PauseBtnRewind");
        _bottomResetLabel.Text = GcwLoc.T("PauseBtnReset");
        _bottomExitLabel.Text = GcwLoc.T("PauseBtnExitLib");
        UpdateBannerTelemetry();
        RefreshTab();
    }

    private void UpdateBannerTelemetry()
    {
        var s = StormGcwUiState.Instance.Settings;
        string periTag = s.WiimoteControllerMode != StormGcwControllerMode.Auto ? $"  |  {s.WiimoteControllerMode}" : (s.WiimoteGyroEnabled ? "  |  Wiimote Gyro" : "");
        string hcTag = StormGcwUiState.Instance.Emulator.IsHardcoreMode ? GcwLoc.T("PauseHardcoreTag") : "";
        _bannerTelemetry.Text = $"{DateTime.Now:HH:mm}  |  {StormGcwUiState.Instance.Emulator.ActivePlatform}  |  {GcwLoc.T("PauseEscResume")}{hcTag}{periTag}";
    }

    public void RefreshOnOpen()
    {
        _pendingHardcoreConfirm = false;
        _fsr3BlockedNotice = false;
        var rom = StormGcwUiState.Instance.SelectedRom;
        _bannerGameTitle.Text = rom?.GetDisplayTitle() ?? "STORM GCW";
        UpdateBannerTelemetry();
        RefreshTab();
    }

    private void AddTab(int idx, string title)
    {
        var tabLabel = new TextBlock { Text = title, FontSize = 11, FontWeight = FontWeight.SemiBold, VerticalAlignment = VerticalAlignment.Center };
        _tabLabels.Add(tabLabel);
        var b = new Border
        {
            Height = 30,
            Margin = new Thickness(0, 0, 6, 6),
            Padding = new Thickness(10, 4),
            CornerRadius = new CornerRadius(8),
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = tabLabel
        };
        b.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            _activeTab = idx;
            RefreshTab();
        };
        _tabBar.Children.Add(b);
    }

    private void RefreshTab()
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        for (int i = 0; i < _tabBar.Children.Count; i++)
        {
            if (_tabBar.Children[i] is Border b)
            {
                bool sel = i == _activeTab;
                b.Background = sel ? StormThemeBrushes.HoverSurface : StormThemeBrushes.RowSurface;
                b.BorderBrush = sel ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder;
                if (b.Child is TextBlock tb) tb.Foreground = sel ? StormThemeBrushes.PrimaryText : StormThemeBrushes.BodyText;
            }
        }

        bool hc = StormGcwUiState.Instance.Emulator.IsHardcoreMode;
        _bottomRewindBtn.IsEnabled = !hc;
        _bottomRewindBtn.Opacity = hc ? 0.42 : 1.0;
        ToolTip.SetTip(_bottomRewindBtn, hc ? GcwLoc.T("CoreRewindHardcoreBlocked") : null);

        _bodyPanel.Children.Clear();
        switch (_activeTab)
        {
            case 0: BuildSlotsTab(); break;
            case 1: BuildSkinOverlayTab(); break;
            case 2: BuildVideoTab(); break;
            case 3: BuildAudioMixerTab(); break;
            case 4: BuildLinkTab(); break;
            case 5: BuildSensorsCoreTab(); break;
            case 6: BuildRamFinderTab(); break;
            case 7: BuildRetroAchievementsTab(); break;
        }
    }

    private void BuildSlotsTab()
    {
        bool hc = StormGcwUiState.Instance.Emulator.IsHardcoreMode;
        if (hc)
        {
            _bodyPanel.Children.Add(new Border
            {
                Padding = new Thickness(10, 7),
                CornerRadius = new CornerRadius(8),
                Background = new SolidColorBrush(Color.FromArgb(40, 250, 204, 21)),
                BorderBrush = new SolidColorBrush(Color.Parse("#FACC15")),
                BorderThickness = new Thickness(1),
                Child = new TextBlock
                {
                    Text = GcwLoc.T("CoreLoadHardcoreBlocked"),
                    FontSize = 11.5,
                    FontWeight = FontWeight.SemiBold,
                    Foreground = StormThemeBrushes.PrimaryText,
                    TextWrapping = TextWrapping.Wrap
                }
            });
        }

        string romKey = StormGcwUiState.Instance.Emulator.ActiveRomKey;

        var grid = new UniformGrid { Columns = 2 };

        for (int i = 0; i < 10; i++)
        {
            int slot = i;
            string stPath = StormGcwPaths.GetSaveStateFilePath(romKey, slot);
            string thumbPath = StormGcwPaths.GetSaveStateThumbnailPath(romKey, slot);
            bool exists = File.Exists(stPath);

            var card = new Border
            {
                Margin = new Thickness(4),
                Padding = new Thickness(8),
                CornerRadius = new CornerRadius(10),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1)
            };

            var row = new Grid { ColumnDefinitions = new ColumnDefinitions("76,*,Auto") };
            var thumb = new Border
            {
                Width = 68,
                Height = 46,
                CornerRadius = new CornerRadius(6),
                Background = new SolidColorBrush(Color.FromArgb(140, 0, 0, 0)),
                ClipToBounds = true,
                Child = new Image
                {
                    Stretch = Stretch.Uniform,
                    Source = BitmapHelper.LoadBitmapCached(thumbPath)
                }
            };
            row.Children.Add(thumb);

            var info = new StackPanel { VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(8, 0), Spacing = 2 };
            info.Children.Add(new TextBlock { Text = GcwLoc.Format("SlotNumberFmt", slot + 1), FontSize = 12, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText });
            info.Children.Add(new TextBlock
            {
                Text = exists ? $"{File.GetLastWriteTime(stPath):dd.MM.yyyy HH:mm}" : GcwLoc.T("SlotEmptyLabel"),
                FontSize = 10,
                Foreground = StormThemeBrushes.SecondaryText
            });
            row.Children.Add(info);
            Grid.SetColumn(info, 1);

            var btns = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, VerticalAlignment = VerticalAlignment.Center };
            btns.Children.Add(CreateMiniBtn(GcwLoc.T("PauseSaveBtn"), Color.Parse("#10B981"), () =>
            {
                SaveSlotRequested?.Invoke(slot);
                RefreshTab();
            }));
            var loadBtn = CreateMiniBtn(GcwLoc.T("PauseLoadBtn"), Color.Parse("#38BDF8"), () =>
            {
                if (!hc)
                {
                    LoadSlotRequested?.Invoke(slot);
                    ResumeRequested?.Invoke();
                }
            });
            if (hc)
            {
                loadBtn.IsEnabled = false;
                loadBtn.Opacity = 0.42;
                ToolTip.SetTip(loadBtn, GcwLoc.T("CoreLoadHardcoreBlocked"));
            }
            btns.Children.Add(loadBtn);
            row.Children.Add(btns);
            Grid.SetColumn(btns, 2);

            card.Child = row;
            grid.Children.Add(card);
        }
        _bodyPanel.Children.Add(grid);
    }

    private static string[] LocalizeSkinNames(string[] names)
        => names.Select(n => n == "None" ? GcwLoc.T("SkinNoneLabel") : n).ToArray();
    private void BuildSkinOverlayTab()
    {
        var s = StormGcwUiState.Instance.Settings;
        var plat = StormGcwUiState.Instance.Emulator.ActivePlatform;
        var prof = s.GetOverlayProfileForPlatform(plat);

        _bodyPanel.Children.Add(new TextBlock { Text = GcwLoc.Format("PauseActivePlatFmt", plat), FontSize = 12, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.Accent });

        var enableSkinCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("SetSkinEnable3d"), IsChecked = s.ConsoleSkinEnabled };
        enableSkinCheck.IsCheckedChanged += (_, v) =>
        {
            s.ConsoleSkinEnabled = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(enableSkinCheck);

        if (plat == StormPlatform.PanasonicQ)
        {
            _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetSkinQLabel"), LocalizeSkinNames(Enum.GetNames<PanasonicQConsoleSkin>()), (int)s.PanasonicQConsoleSkin, idx =>
            {
                s.PanasonicQConsoleSkin = (PanasonicQConsoleSkin)idx;
                if (idx != 0) s.ConsoleSkinEnabled = true;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            }));
        }
        else if (plat == StormPlatform.Wii)
        {
            _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetSkinWiiLabel"), LocalizeSkinNames(Enum.GetNames<WiiConsoleSkin>()), (int)s.WiiConsoleSkin, idx =>
            {
                s.WiiConsoleSkin = (WiiConsoleSkin)idx;
                if (idx != 0) s.ConsoleSkinEnabled = true;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            }));
        }
        else if (plat == StormPlatform.Triforce)
        {
            _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetSkinTriforceLabel"), LocalizeSkinNames(Enum.GetNames<TriforceConsoleSkin>()), (int)s.TriforceConsoleSkin, idx =>
            {
                s.TriforceConsoleSkin = (TriforceConsoleSkin)idx;
                if (idx != 0) s.ConsoleSkinEnabled = true;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            }));
        }
        else if (plat == StormPlatform.WiiBased)
        {
            _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetSkinWiiBasedLabel"), LocalizeSkinNames(Enum.GetNames<WiiBasedConsoleSkin>()), (int)s.WiiBasedConsoleSkin, idx =>
            {
                s.WiiBasedConsoleSkin = (WiiBasedConsoleSkin)idx;
                if (idx != 0) s.ConsoleSkinEnabled = true;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            }));
        }
        else
        {
            _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetSkinGcLabel"), LocalizeSkinNames(Enum.GetNames<GameCubeConsoleSkin>()), (int)s.GameCubeConsoleSkin, idx =>
            {
                s.GameCubeConsoleSkin = (GameCubeConsoleSkin)idx;
                if (idx != 0) s.ConsoleSkinEnabled = true;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            }));
        }

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("StudioOverlayLayoutLabel"), LocalizeSkinNames(Enum.GetNames<OverlayBezelStyle>()), (int)prof.OverlayLayout, idx =>
        {
            prof.OverlayLayout = (OverlayBezelStyle)idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        string[] bezelNames =
        [
            GcwLoc.T("BezelStyleNone"),
            GcwLoc.T("BezelStyleHardwareArt"),
            GcwLoc.T("BezelStyleCartridge"),
            GcwLoc.T("BezelStyleSuperBorder"),
            GcwLoc.T("BezelStyleCyberArcade"),
            GcwLoc.T("BezelStyleMuseumDark"),
            GcwLoc.T("BezelStyleRetroMagazine"),
            GcwLoc.T("BezelStyleCustom")
        ];
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("BezelThemeLabel"), bezelNames, (int)prof.BezelTheme, idx =>
        {
            prof.BezelTheme = (SystemBezelTheme)idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("StudioBtnStyleLabel"), Enum.GetNames<OverlayButtonStyle>(), (int)prof.ButtonStyle, idx =>
        {
            prof.ButtonStyle = (OverlayButtonStyle)idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        var deckCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowButtonsChk"), IsChecked = prof.ShowControlsDeck };
        deckCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowControlsDeck = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(deckCheck);

        var lrCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowShouldersChk"), IsChecked = prof.ShowPlatformActions };
        lrCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowPlatformActions = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(lrCheck);

        var turboCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowTurboChk"), IsChecked = prof.ShowTurboButtons };
        turboCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowTurboButtons = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(turboCheck);

        var dimCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("SetSkinDimLabel"), IsChecked = s.SkinNightDimming };
        dimCheck.IsCheckedChanged += (_, v) =>
        {
            s.SkinNightDimming = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(dimCheck);

        bool isArcadePlat = plat is StormPlatform.Triforce or StormPlatform.WiiBased;
        string[] leftCtrlLabels = isArcadePlat
            ? ["Arcade Lever (8-Way)", "Floating Arcade Stick"]
            : ["D-Pad", "Virtual Stick", "Floating Stick"];
        int effLeftCtrl = prof.GetEffectiveLeftControlMode(plat);
        int leftCtrlIdx = isArcadePlat ? Math.Clamp(effLeftCtrl - 1, 0, 1) : Math.Clamp(effLeftCtrl, 0, 2);
        _bodyPanel.Children.Add(CreateCombo("Left Control", leftCtrlLabels, leftCtrlIdx, idx =>
        {
            prof.LeftControlMode = isArcadePlat ? (idx + 1) : idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        var lhCheck = new AuroraNeonCheckBox { Label = "Left-Handed Layout", IsChecked = prof.UseLeftHandedMode };
        lhCheck.IsCheckedChanged += (_, v) =>
        {
            prof.UseLeftHandedMode = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        _bodyPanel.Children.Add(lhCheck);
    }

    private void BuildVideoTab()
    {
        var s = StormGcwUiState.Instance.Settings;
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetVidInternalScale"), [GcwLoc.T("SetScale1xShort"), "2x HD", "3x Full HD", "4x Ultra HD"], Math.Clamp(s.ResolutionScale - 1, 0, 3), idx =>
        {
            s.ResolutionScale = idx + 1;
            if (s.ResolutionScale > 1 && s.UpscaleMode == StormUpscaleMode.None) s.UpscaleMode = StormUpscaleMode.Xbrz;
            StormGcwUiState.Instance.SaveSettings();
        }));
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("UpscalingAlgorithmLabel"),
        [
            GcwLoc.T("SetUpscalerNearestDesc"),
            GcwLoc.T("SetUpscalerXbrzDesc"),
            GcwLoc.T("SetUpscalerScale2xDesc"),
            GcwLoc.T("SetUpscalerMmpxDesc"),
            GcwLoc.T("SetUpscalerLcdDesc"),
            GcwLoc.T("SetUpscalerCrtDesc")
        ], (int)s.UpscaleMode, idx =>
        {
            s.UpscaleMode = (StormUpscaleMode)idx;
            if (s.UpscaleMode == StormUpscaleMode.None) s.ResolutionScale = 1;
            else if (s.ResolutionScale < 2) s.ResolutionScale = 2;
            StormGcwUiState.Instance.SaveSettings();
        }));
        bool hc = StormGcwUiState.Instance.Emulator.IsHardcoreMode;
        var ocSlider = CreateSlider(hc ? GcwLoc.T("SetCpuOverclockHardcore") : GcwLoc.T("SetCpuOverclockLabel"), 50, 400, hc ? 100 : s.CpuOverclockPct, "%", v =>
        {
            if (hc) return;
            s.CpuOverclockPct = Math.Clamp((int)v, 50, 400);
            StormGcwUiState.Instance.SaveSettings();
        }, v => Math.Clamp(Math.Round(v / 25.0) * 25.0, 50, 400));
        if (hc)
        {
            ocSlider.IsEnabled = false;
            ocSlider.Opacity = 0.45;
            ToolTip.SetTip(ocSlider, GcwLoc.T("CoreHardcoreActivated"));
        }
        _bodyPanel.Children.Add(ocSlider);
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetFrameSkipLabel"),
        [
            GcwLoc.T("SetFrameSkip0"),
            GcwLoc.T("SetFrameSkip1"),
            GcwLoc.T("SetFrameSkip2"),
            GcwLoc.T("SetFrameSkip3"),
            GcwLoc.T("SetFrameSkip4")
        ], Math.Clamp(s.FrameSkip, 0, 4), idx =>
        {
            s.FrameSkip = idx;
            StormGcwUiState.Instance.SaveSettings();
        }));
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetColorModesLabel"),
        [
            GcwLoc.T("SetColorOff"),
            GcwLoc.T("SetColorCurves"),
            GcwLoc.T("SetColorModBal"),
            GcwLoc.T("SetColorModBoost"),
            GcwLoc.T("SetColorReduce"),
            GcwLoc.T("SetColorLow"),
            GcwLoc.T("SetColorModAcc")
        ], Math.Clamp((int)s.ColorCorrectionMode, 0, 6), idx =>
        {
            s.ColorCorrectionMode = (StormColorCorrectionMode)idx;
            StormGcwUiState.Instance.SaveSettings();
        }));
        bool isLiteProfile = s.OptimizationProfile == StormOptimizationProfile.Lite;
        if (isLiteProfile)
        {
            s.FrameGeneration = false;
            if (s.VideoFilter == StormVideoFilter.Fsr3)
            {
                s.VideoFilter = StormVideoFilter.Bilinear;
                foreach (var p in new[] { s.GameCubeOverlayProfile, s.PanasonicQOverlayProfile, s.WiiOverlayProfile, s.TriforceOverlayProfile, s.WiiBasedOverlayProfile })
                    p.LcdFilter = StormVideoFilter.Bilinear;
            }
        }
        var activePlat = StormGcwUiState.Instance.Emulator.ActivePlatform;
        var activeProf = s.GetOverlayProfileForPlatform(activePlat);
        string activeShaderPath = activeProf.RetroArchShaderPath ?? string.Empty;
        bool hasCustomShader = !string.IsNullOrWhiteSpace(activeShaderPath);
        bool isFsrFilter = s.VideoFilter is StormVideoFilter.Fsr1 or StormVideoFilter.Fsr3;
        bool canTuneFsr = isFsrFilter && !hasCustomShader;

        _bodyPanel.Children.Add(BuildVideoInterlockNote(s, activeProf, isLiteProfile, activeShaderPath, canTuneFsr, out var interlockSummaryText));

        string fsr3OptionLabel = isLiteProfile
            ? $"{GcwLoc.T("FilterFsr3")} [{GcwLoc.T("FsrInterlockLockedTag")}]"
            : GcwLoc.T("FilterFsr3");

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetVideoFilterLabel"),
        [
            GcwLoc.T("FilterNearest"),
            GcwLoc.T("FilterBilinear"),
            GcwLoc.T("FilterLcdGrid"),
            GcwLoc.T("FilterRgbSubpixel"),
            GcwLoc.T("FilterXbrzLite"),
            GcwLoc.T("FilterCrtScanlines"),
            GcwLoc.T("FilterSharpBilinear"),
            GcwLoc.T("FilterFsr1"),
            fsr3OptionLabel
        ], (int)s.VideoFilter, idx =>
        {
            var filter = (StormVideoFilter)idx;
            if (s.OptimizationProfile == StormOptimizationProfile.Lite && filter == StormVideoFilter.Fsr3)
            {
                filter = StormVideoFilter.Bilinear;
                _fsr3BlockedNotice = true;
            }
            else
            {
                _fsr3BlockedNotice = false;
            }
            s.VideoFilter = filter;
            foreach (var p in new[] { s.GameCubeOverlayProfile, s.PanasonicQOverlayProfile, s.WiiOverlayProfile, s.TriforceOverlayProfile, s.WiiBasedOverlayProfile })
                p.LcdFilter = filter;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            StormGcwUiState.Instance.SaveSettings();
            Dispatcher.UIThread.Post(RefreshTab);
        }));
        if (isLiteProfile)
        {
            _bodyPanel.Children.Add(new TextBlock
            {
                Text = _fsr3BlockedNotice ? GcwLoc.T("FsrInterlockFsr3RejectedMsg") : GcwLoc.T("FsrInterlockFsr3LockHint"),
                FontSize = 10.5,
                FontWeight = _fsr3BlockedNotice ? FontWeight.SemiBold : FontWeight.Normal,
                Foreground = new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309")),
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(4, -2, 0, 2)
            });
        }
        var fsrQualityRow = CreateCombo(GcwLoc.T("FsrQualityLabel"),
        [
            GcwLoc.T("FsrQuality0"),
            GcwLoc.T("FsrQuality1"),
            GcwLoc.T("FsrQuality2"),
            GcwLoc.T("FsrQuality3")
        ], Math.Clamp(s.FsrQualityMode, 0, 3), idx =>
        {
            s.FsrQualityMode = idx;
            StormGcwUiState.Instance.SaveSettings();
            if (canTuneFsr && interlockSummaryText != null)
            {
                interlockSummaryText.Text = FormatActiveFsrSummary(s);
            }
        });
        fsrQualityRow.IsEnabled = canTuneFsr;
        fsrQualityRow.Opacity = canTuneFsr ? 1.0 : 0.48;
        _bodyPanel.Children.Add(fsrQualityRow);

        var fsrSharpnessRow = CreateSlider(GcwLoc.T("FsrSharpnessLabel"), 0, 100, s.FsrSharpness, "%", v =>
        {
            s.FsrSharpness = Math.Clamp((int)Math.Round(v), 0, 100);
            StormGcwUiState.Instance.SaveSettings();
            if (canTuneFsr && interlockSummaryText != null)
            {
                interlockSummaryText.Text = FormatActiveFsrSummary(s);
            }
        });
        fsrSharpnessRow.IsEnabled = canTuneFsr;
        fsrSharpnessRow.Opacity = canTuneFsr ? 1.0 : 0.48;
        _bodyPanel.Children.Add(fsrSharpnessRow);

        if (!canTuneFsr)
        {
            _bodyPanel.Children.Add(new TextBlock
            {
                Text = hasCustomShader ? GcwLoc.T("FsrInterlockControlsShaderDisabled") : GcwLoc.T("FsrInterlockRequiresFsrHint"),
                FontSize = 10.5,
                Foreground = hasCustomShader
                    ? new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309"))
                    : StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(4, -2, 0, 2)
            });
        }

        var fgCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("FrameGenToggle"), IsChecked = !isLiteProfile && s.FrameGeneration };
        fgCheck.IsEnabled = !isLiteProfile;
        fgCheck.Opacity = isLiteProfile ? 0.5 : 1.0;
        fgCheck.IsCheckedChanged += (_, v) =>
        {
            if (s.OptimizationProfile == StormOptimizationProfile.Lite)
            {
                s.FrameGeneration = false;
                return;
            }
            s.FrameGeneration = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            StormGcwUiState.Instance.SaveSettings();
            Dispatcher.UIThread.Post(RefreshTab);
        };
        _bodyPanel.Children.Add(fgCheck);
        if (isLiteProfile)
        {
            _bodyPanel.Children.Add(new TextBlock
            {
                Text = GcwLoc.T("FsrInterlockFrameGenLockReason"),
                FontSize = 10.5,
                FontWeight = FontWeight.SemiBold,
                Foreground = new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309")),
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(24, -4, 0, 2)
            });
        }
        _bodyPanel.Children.Add(new TextBlock
        {
            Text = GcwLoc.T("FrameGenNote"),
            FontSize = 10.5,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(24, -4, 0, 4)
        });
        _bodyPanel.Children.Add(new TextBlock
        {
            Text = GcwLoc.T("Depth3dSection"),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            Margin = new Thickness(0, 6, 0, 2)
        });

        _bodyPanel.Children.Add(CreateCombo(
            GcwLoc.T("Depth3dModeLabel"),
            [
                GcwLoc.T("Depth3dMode0"),
                GcwLoc.T("Depth3dMode1"),
                GcwLoc.T("Depth3dMode2"),
                GcwLoc.T("Depth3dMode3")
            ],
            Math.Clamp(s.Depth3dMode, 0, 3),
            idx =>
            {
                s.Depth3dMode = Math.Clamp(idx, 0, 3);
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                StormGcwUiState.Instance.SaveSettings();
                Dispatcher.UIThread.Post(RefreshTab);
            }));

        var pauseDepthValues = new[] { 25, 50, 75, 100 };
        int pauseDepthIdx = Array.IndexOf(pauseDepthValues, s.Depth3dStrength);
        if (pauseDepthIdx < 0) pauseDepthIdx = 1;
        var pauseDepthStrengthRow = CreateCombo(
            GcwLoc.T("Depth3dStrengthLabel"),
            ["25%", "50%", "75%", "100%"],
            pauseDepthIdx,
            idx =>
            {
                s.Depth3dStrength = pauseDepthValues[Math.Clamp(idx, 0, 3)];
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                StormGcwUiState.Instance.SaveSettings();
            });
        pauseDepthStrengthRow.IsEnabled = s.Depth3dMode != 0;
        pauseDepthStrengthRow.Opacity = s.Depth3dMode != 0 ? 1.0 : 0.48;
        _bodyPanel.Children.Add(pauseDepthStrengthRow);
        var wideChk = new AuroraNeonCheckBox { Label = GcwLoc.T("SetGcwWidescreen"), IsChecked = s.Widescreen169 };
        wideChk.IsCheckedChanged += (_, v) => { s.Widescreen169 = v; StormGcwUiState.Instance.Emulator.ApplySettings(s); StormGcwUiState.Instance.SaveSettings(); };
        _bodyPanel.Children.Add(wideChk);
        var progChk = new AuroraNeonCheckBox { Label = GcwLoc.T("SetGcwProgressive"), IsChecked = s.ProgressiveScan };
        progChk.IsCheckedChanged += (_, v) => { s.ProgressiveScan = v; StormGcwUiState.Instance.Emulator.ApplySettings(s); StormGcwUiState.Instance.SaveSettings(); };
        _bodyPanel.Children.Add(progChk);
        _bodyPanel.Children.Add(CreateSlider(GcwLoc.T("SetFastForwardLabel"), 1, 8, s.FastForwardMultiplier, "x", v =>
        {
            s.FastForwardMultiplier = (float)v;
            StormGcwUiState.Instance.SaveSettings();
        }));
    }

    private static string FormatActiveFsrSummary(GcwAppSettings s)
    {
        string baseText = s.VideoFilter == StormVideoFilter.Fsr3
            ? GcwLoc.T("FsrInterlockActiveFsr3")
            : GcwLoc.T("FsrInterlockActiveFsr1");
        string qualityLabel = GcwLoc.T($"FsrQuality{Math.Clamp(s.FsrQualityMode, 0, 3)}");
        string summary = $"{baseText} | {qualityLabel} | {s.FsrSharpness}%";
        return s.FrameGeneration
            ? $"{summary} + {GcwLoc.T("FsrInterlockFrameGenActive")}"
            : summary;
    }

    private Border BuildVideoInterlockNote(GcwAppSettings s, SystemOverlayProfile activeProf, bool isLiteProfile, string activeShaderPath, bool canTuneFsr, out TextBlock? summaryText)
    {
        summaryText = null;
        bool hasCustomShader = !string.IsNullOrWhiteSpace(activeShaderPath);
        Color borderColor;
        Color bgColor;
        IBrush textBrush;
        string message;
        string? actionLabel = null;
        Action? actionCallback = null;

        if (isLiteProfile)
        {
            borderColor = Color.Parse("#F59E0B");
            bgColor = Color.FromArgb(40, 245, 158, 11);
            textBrush = new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309"));
            message = GcwLoc.T("FsrInterlockLiteBanner");
            actionLabel = GcwLoc.T("FsrInterlockSwitchBalancedBtn");
            actionCallback = () =>
            {
                s.OptimizationProfile = StormOptimizationProfile.Balanced;
                s.RewindEnabled = true;
                _fsr3BlockedNotice = false;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                StormGcwUiState.Instance.SaveSettings();
                Dispatcher.UIThread.Post(RefreshTab);
            };
        }
        else if (hasCustomShader)
        {
            borderColor = Color.Parse("#F59E0B");
            bgColor = Color.FromArgb(40, 245, 158, 11);
            textBrush = new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#FBBF24") : Color.Parse("#B45309"));
            message = string.Format(GcwLoc.T("FsrInterlockShaderBanner"), Path.GetFileName(activeShaderPath));
            actionLabel = GcwLoc.T("FsrInterlockResetShaderBtn");
            actionCallback = () =>
            {
                activeProf.RetroArchShaderPath = string.Empty;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                StormGcwUiState.Instance.SaveSettings();
                Dispatcher.UIThread.Post(RefreshTab);
            };
        }
        else if (canTuneFsr)
        {
            borderColor = Color.Parse("#10B981");
            bgColor = Color.FromArgb(38, 16, 185, 129);
            textBrush = new SolidColorBrush(StormThemeBrushes.IsDark ? Color.Parse("#34D399") : Color.Parse("#047857"));
            message = FormatActiveFsrSummary(s);
        }
        else
        {
            return new Border
            {
                Padding = new Thickness(10, 6),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                Child = new TextBlock
                {
                    Text = GcwLoc.T("FsrInterlockSelectFsrHint"),
                    FontSize = 10.5,
                    Foreground = StormThemeBrushes.SecondaryText,
                    TextWrapping = TextWrapping.Wrap
                }
            };
        }

        var rowPanel = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };
        summaryText = new TextBlock
        {
            Text = message,
            FontSize = 11,
            FontWeight = FontWeight.SemiBold,
            Foreground = textBrush,
            TextWrapping = TextWrapping.Wrap,
            VerticalAlignment = VerticalAlignment.Center
        };
        rowPanel.Children.Add(summaryText);
        if (!string.IsNullOrEmpty(actionLabel) && actionCallback != null)
        {
            var btn = CreateMiniBtn(actionLabel, borderColor, actionCallback);
            rowPanel.Children.Add(btn);
            Grid.SetColumn(btn, 1);
        }

        return new Border
        {
            Padding = new Thickness(10, 6),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(bgColor),
            BorderBrush = new SolidColorBrush(borderColor),
            BorderThickness = new Thickness(1),
            Child = rowPanel
        };
    }

    private void BuildAudioMixerTab()
    {
        var s = StormGcwUiState.Instance.Settings;
        _bodyPanel.Children.Add(CreateSlider(GcwLoc.T("AudMasterVolLabel"), 0.0, 2.0, s.MasterVolume, "x", v =>
        {
            s.MasterVolume = (float)v;
            StormGcwUiState.Instance.SaveSettings();
        }));
        string[] chNames =
        [
            GcwLoc.T("AudCh1"),
            GcwLoc.T("AudCh2"),
            GcwLoc.T("AudCh3"),
            GcwLoc.T("AudCh4"),
            GcwLoc.T("AudCh5"),
            GcwLoc.T("AudCh6")
        ];
        for (int i = 0; i < 6; i++)
        {
            int ch = i;
            _bodyPanel.Children.Add(CreateSlider(chNames[ch], 0.0, 1.5, s.ChannelVolumes[ch], "x", v =>
            {
                s.ChannelVolumes[ch] = (float)v;
                StormGcwUiState.Instance.SaveSettings();
            }));
        }
    }

    private void BuildLinkTab()
    {
        var s = StormGcwUiState.Instance.Settings;
        var emu = StormGcwUiState.Instance.Emulator;

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("MpWiimoteModeLabel"),
        [
            GcwLoc.T("MpWiiAuto"),
            GcwLoc.T("MpWiiGameCube"),
            GcwLoc.T("MpWiiUpright"),
            GcwLoc.T("MpWiiSideways"),
            GcwLoc.T("MpWiiNunchuk"),
            GcwLoc.T("MpWiiClassic"),
            GcwLoc.T("MpWiiClassicPro"),
            GcwLoc.T("MpWiiMotionPlus"),
            GcwLoc.T("MpWiiMotionPlusNunchuk"),
            GcwLoc.T("MpWiiTriforce"),
            GcwLoc.T("MpWiiArcade")
        ], Math.Clamp((int)s.WiimoteControllerMode, 0, 10), idx =>
        {
            s.WiimoteControllerMode = (StormGcwControllerMode)idx;
            emu.ApplySettings(s);
            StormGcwUiState.Instance.SaveSettings();
        }));
        var gyroChk = new AuroraNeonCheckBox { Label = GcwLoc.T("MpWiimoteGyroLabel"), IsChecked = s.WiimoteGyroEnabled };
        gyroChk.IsCheckedChanged += (_, v) => { s.WiimoteGyroEnabled = v; emu.ApplySettings(s); StormGcwUiState.Instance.SaveSettings(); };
        _bodyPanel.Children.Add(gyroChk);

        var quickWrap = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 0) };
        void AddQuick(string label, Color col, Action act)
        {
            var p = CreateActionPill(label, col, act);
            p.Margin = new Thickness(0, 0, 8, 8);
            quickWrap.Children.Add(p);
        }
        AddQuick(GcwLoc.T("HudDiscSwapBtn"), Color.Parse("#6366F1"), () => emu.DiscSwapNext());
        AddQuick(GcwLoc.T("HudInsertCoinBtn"), Color.Parse("#EA580C"), () => emu.InsertCoin(0));
        AddQuick(GcwLoc.T("HudServiceBtn"), Color.Parse("#7C3AED"), () => emu.PressService());
        AddQuick(GcwLoc.T("HudTestBtn"), Color.Parse("#06B6D4"), () => emu.PressTest());
        _bodyPanel.Children.Add(quickWrap);
    }

    private void BuildSensorsCoreTab()
    {
        var s = StormGcwUiState.Instance.Settings;
        var emu = StormGcwUiState.Instance.Emulator;

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetGcwRegionLabel"), [GcwLoc.T("RegionAuto"), "NTSC-U (USA)", "NTSC-J (JPN)", "PAL (EUR)"], Math.Clamp((int)s.RegionMode, 0, 3), idx =>
        {
            s.RegionMode = (StormGcwRegion)idx;
            emu.ApplySettings(s);
            StormGcwUiState.Instance.SaveSettings();
        }));
        float[] rwSpeedVals = [0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f];
        string[] rwSpeedLabels = ["0.5x", "1x", "1.5x", "2x", "3x", "4x"];
        int rwSpeedIdx = Array.FindIndex(rwSpeedVals, x => Math.Abs(x - s.RewindSpeedMultiplier) < 0.05f);
        if (rwSpeedIdx < 0) rwSpeedIdx = 1;
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("SetRewindSpeedLabel"), rwSpeedLabels, rwSpeedIdx, idx =>
        {
            s.RewindSpeedMultiplier = rwSpeedVals[Math.Clamp(idx, 0, rwSpeedVals.Length - 1)];
            emu.SetRewindSpeedMultiplier(s.RewindSpeedMultiplier);
            StormGcwUiState.Instance.SaveSettings();
        }));

        bool hc = StormGcwUiState.Instance.Emulator.IsHardcoreMode;
        var row = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 0) };
        var patchPill = CreateActionPill(GcwLoc.T("PauseApplyPatchBtn"), Color.Parse("#8B5CF6"), async () =>
        {
            if (hc) return;
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var files = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
            {
                Title = GcwLoc.T("PausePickPatchTitle"),
                AllowMultiple = false,
                FileTypeFilter = [new FilePickerFileType(GcwLoc.T("PausePatchesTitle")) { Patterns = ["*.ips", "*.ups", "*.bps"] }]
            });
            string? path = files.Count > 0 ? files[0].TryGetLocalPath() : null;
            if (!string.IsNullOrWhiteSpace(path)) emu.ApplyPatchFile(path);
        });
        patchPill.Margin = new Thickness(0, 0, 8, 6);
        if (hc)
        {
            patchPill.IsEnabled = false;
            patchPill.Opacity = 0.42;
            ToolTip.SetTip(patchPill, GcwLoc.T("CorePatchHardcoreBlocked"));
        }
        row.Children.Add(patchPill);

        var cheatPill = CreateActionPill(GcwLoc.T("PauseCheatMgrBtn"), Color.Parse("#10B981"), () =>
        {
            if (hc) return;
            var rom = StormGcwUiState.Instance.SelectedRom;
            if (rom != null) StormGcwUiState.Instance.RequestRomModal(rom, 1);
        });
        cheatPill.Margin = new Thickness(0, 0, 8, 6);
        if (hc)
        {
            cheatPill.IsEnabled = false;
            cheatPill.Opacity = 0.42;
            ToolTip.SetTip(cheatPill, GcwLoc.T("CheatsHardcoreLocked"));
        }
        row.Children.Add(cheatPill);
        _bodyPanel.Children.Add(row);
    }

    private StormMemoryRegion _ramRegion = StormMemoryRegion.SystemRam;
    private int _ramValSize = 1;
    private string _ramSearchInput = "0";
    private string _ramWriteInput = "99";
    private Func<string> _ramStatusProvider = () => GcwLoc.T("RamTapNewSearch");
    private List<(uint Offset, uint Value)> _ramHits = [];

    private void BuildRamFinderTab()
    {
        var emu = StormGcwUiState.Instance.Emulator;
        if (emu.IsHardcoreMode)
        {
            _bodyPanel.Children.Add(new Border
            {
                Padding = new Thickness(12, 10),
                CornerRadius = new CornerRadius(10),
                Background = new SolidColorBrush(Color.FromArgb(40, 250, 204, 21)),
                BorderBrush = new SolidColorBrush(Color.Parse("#FACC15")),
                BorderThickness = new Thickness(1),
                Child = new TextBlock
                {
                    Text = GcwLoc.T("CoreRamHardcoreBlocked"),
                    FontSize = 12,
                    FontWeight = FontWeight.SemiBold,
                    Foreground = StormThemeBrushes.PrimaryText,
                    TextWrapping = TextWrapping.Wrap
                }
            });
            return;
        }
        StormMemoryRegion[] regions = [StormMemoryRegion.SystemRam, StormMemoryRegion.SaveRam, StormMemoryRegion.DiscImage];
        string unitKb = GcwLoc.T("UnitKb");
        string[] regionNames = ["MEM1/MEM2 RAM", "SRAM / MemCard", $"Disc / Bus ({unitKb})"];
        int regIdx = Array.IndexOf(regions, _ramRegion);
        if (regIdx < 0) { regIdx = 0; _ramRegion = regions[0]; }

        _bodyPanel.Children.Add(new TextBlock { Text = _ramStatusProvider(), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.Accent });

        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("RamRegionLabel"), regionNames, regIdx, idx => _ramRegion = regions[idx]));
        int szIdx = _ramValSize == 4 ? 2 : (_ramValSize == 2 ? 1 : 0);
        _bodyPanel.Children.Add(CreateCombo(GcwLoc.T("RamSizeLabel"), [GcwLoc.T("Ram8Bit"), GcwLoc.T("Ram16Bit"), GcwLoc.T("Ram32Bit")], szIdx, idx => _ramValSize = idx == 2 ? 4 : (idx == 1 ? 2 : 1)));

        var inputs = new Grid { ColumnDefinitions = new ColumnDefinitions("*,*"), ColumnSpacing = 10 };
        var searchBox = new TextBox { Text = _ramSearchInput, PlaceholderText = GcwLoc.T("RamSearchValueHint"), Height = 30 };
        searchBox.TextChanged += (_, _) => _ramSearchInput = searchBox.Text ?? "0";
        var writeBox = new TextBox { Text = _ramWriteInput, PlaceholderText = GcwLoc.T("RamWriteValueHint"), Height = 30 };
        writeBox.TextChanged += (_, _) => _ramWriteInput = writeBox.Text ?? "99";
        inputs.Children.Add(searchBox);
        inputs.Children.Add(writeBox);
        Grid.SetColumn(writeBox, 1);
        _bodyPanel.Children.Add(inputs);

        var row1 = new WrapPanel { Orientation = Orientation.Horizontal };
        void AddSearchPill(string text, Color col, Action act)
        {
            var p = CreateActionPill(text, col, act);
            p.Margin = new Thickness(0, 0, 6, 6);
            row1.Children.Add(p);
        }
        AddSearchPill(GcwLoc.T("RamBtnNewSearch"), Color.Parse("#10B981"), () =>
        {
            int n = emu.MemSearchReset(_ramRegion, _ramValSize);
            _ramHits = n <= 64 ? emu.MemSearchGetResults(48) : [];
            _ramStatusProvider = () => GcwLoc.Format("RamSnapshotFmt", n);
            RefreshTab();
        });
        AddSearchPill(GcwLoc.T("RamEq"), Color.Parse("#38BDF8"), () => RunRamFilter(StormSearchCmp.Eq));
        AddSearchPill(GcwLoc.T("RamGt"), Color.Parse("#38BDF8"), () => RunRamFilter(StormSearchCmp.Gt));
        AddSearchPill(GcwLoc.T("RamLt"), Color.Parse("#38BDF8"), () => RunRamFilter(StormSearchCmp.Lt));
        AddSearchPill(GcwLoc.T("RamInc"), Color.Parse("#A855F7"), () => RunRamFilter(StormSearchCmp.Increased));
        AddSearchPill(GcwLoc.T("RamDec"), Color.Parse("#F59E0B"), () => RunRamFilter(StormSearchCmp.Decreased));
        _bodyPanel.Children.Add(row1);

        foreach (var hit in _ramHits.Take(24))
        {
            uint baseAddr = _ramRegion switch
            {
                StormMemoryRegion.SaveRam => 0x6000u,
                StormMemoryRegion.DiscImage => 0x80000000u,
                _ => 0x80000000u,
            };
            uint fullAddr = baseAddr + hit.Offset;
            string hexAddr = $"0x{fullAddr:X4}";

            var rCard = new Border
            {
                Padding = new Thickness(10, 6),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1)
            };
            var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
            g.Children.Add(new TextBlock
            {
                Text = GcwLoc.Format("RamHitRowFmt", hexAddr, hit.Value, hit.Value),
                FontSize = 11.5,
                FontFamily = new FontFamily("Consolas, monospace"),
                Foreground = StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center
            });
            var wBtn = CreateMiniBtn(GcwLoc.T("RamBtnWrite"), Color.Parse("#10B981"), () =>
            {
                uint wv = uint.TryParse(_ramWriteInput.Trim(), out uint parsed) ? parsed : 0;
                if (emu.WriteMemoryValue(_ramRegion, hit.Offset, wv, _ramValSize))
                {
                    _ramStatusProvider = () => GcwLoc.Format("RamWroteFmt", wv, hexAddr);
                    _ramHits = emu.MemSearchGetResults(48);
                    RefreshTab();
                }
            });
            g.Children.Add(wBtn);
            Grid.SetColumn(wBtn, 1);
            rCard.Child = g;
            _bodyPanel.Children.Add(rCard);
        }
    }

    private void RunRamFilter(StormSearchCmp op)
    {
        uint val = uint.TryParse(_ramSearchInput.Trim(), out uint parsed) ? parsed : 0;
        int n = StormGcwUiState.Instance.Emulator.MemSearchFilter(op, val);
        _ramHits = StormGcwUiState.Instance.Emulator.MemSearchGetResults(48);
        _ramStatusProvider = () => GcwLoc.Format("RamMatchesFmt", n);
        RefreshTab();
    }

    private void BuildRetroAchievementsTab()
    {
        var emu = StormGcwUiState.Instance.Emulator;
        var ra = StormGcwUiState.Instance.RetroAchievements;
        bool hc = emu.IsHardcoreMode;

        Color modeColor = hc ? Color.Parse("#FACC15") : Color.Parse("#38BDF8");
        var modeBanner = new Border
        {
            Padding = new Thickness(12, 9),
            CornerRadius = new CornerRadius(10),
            Background = new SolidColorBrush(Color.FromArgb(35, modeColor.R, modeColor.G, modeColor.B)),
            BorderBrush = new SolidColorBrush(modeColor),
            BorderThickness = new Thickness(1)
        };
        var modeGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };
        var modeCol = new StackPanel { Spacing = 2 };
        modeCol.Children.Add(new TextBlock
        {
            Text = hc ? GcwLoc.T("RaBannerHardcore") : GcwLoc.T("RaBannerCasual"),
            FontSize = 13,
            FontWeight = FontWeight.Bold,
            Foreground = new SolidColorBrush(modeColor)
        });
        modeCol.Children.Add(new TextBlock
        {
            Text = hc
                ? GcwLoc.T("RaUiModeHardcoreLong")
                : GcwLoc.T("RaUiModeCasualLong"),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap
        });
        modeGrid.Children.Add(modeCol);

        var toggleBtn = CreateActionPill(
            hc ? GcwLoc.T("RaBadgeCasual") : GcwLoc.T("RaBadgeHardcore"),
            hc ? Color.Parse("#38BDF8") : Color.Parse("#FACC15"),
            () =>
            {
                if (hc)
                {
                    StormGcwUiState.Instance.SetHardcoreModeFromUi(false);
                    _pendingHardcoreConfirm = false;
                    RefreshOnOpen();
                }
                else
                {
                    _pendingHardcoreConfirm = true;
                    RefreshTab();
                }
            });
        modeGrid.Children.Add(toggleBtn);
        Grid.SetColumn(toggleBtn, 1);
        modeBanner.Child = modeGrid;
        _bodyPanel.Children.Add(modeBanner);

        if (_pendingHardcoreConfirm && !hc)
        {
            var confirmCard = new Border
            {
                Padding = new Thickness(12, 9),
                CornerRadius = new CornerRadius(10),
                Background = new SolidColorBrush(Color.FromArgb(45, 245, 158, 11)),
                BorderBrush = new SolidColorBrush(Color.Parse("#F59E0B")),
                BorderThickness = new Thickness(1)
            };
            var cStack = new StackPanel { Spacing = 8 };
            cStack.Children.Add(new TextBlock
            {
                Text = GcwLoc.T("SetRaConfirmTitleMsg"),
                FontSize = 11.5,
                FontWeight = FontWeight.SemiBold,
                Foreground = StormThemeBrushes.PrimaryText,
                TextWrapping = TextWrapping.Wrap
            });
            var cBtns = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
            cBtns.Children.Add(CreateActionPill(GcwLoc.T("SetBtnConfirmRestart"), Color.Parse("#FACC15"), () =>
            {
                _pendingHardcoreConfirm = false;
                StormGcwUiState.Instance.SetHardcoreModeFromUi(true);
                RefreshOnOpen();
            }));
            cBtns.Children.Add(CreateActionPill(GcwLoc.T("ActionCancel"), Color.Parse("#64748B"), () =>
            {
                _pendingHardcoreConfirm = false;
                RefreshTab();
            }));
            cStack.Children.Add(cBtns);
            confirmCard.Child = cStack;
            _bodyPanel.Children.Add(confirmCard);
        }

        if (!string.IsNullOrWhiteSpace(emu.CurrentRichPresence))
        {
            _bodyPanel.Children.Add(new TextBlock
            {
                Text = $"Rich Presence: {emu.CurrentRichPresence}",
                FontSize = 11.5,
                FontWeight = FontWeight.SemiBold,
                Foreground = StormThemeBrushes.AccentSecondary,
                TextWrapping = TextWrapping.Wrap
            });
        }

        var session = ra.ActiveSession;
        if (session == null)
        {
            _bodyPanel.Children.Add(new TextBlock
            {
                Text = ra.IsLoggedIn
                    ? GcwLoc.T("RaUiSelectAnyHint")
                    : GcwLoc.T("RaUiSignInFirst"),
                FontSize = 12,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            });
            return;
        }

        _bodyPanel.Children.Add(new TextBlock
        {
            Text = $"{session.GameTitle}  |  {session.UnlockedCount}/{session.TotalCount} ({session.CompletionPercent}%)  |  {session.EarnedPoints}/{session.TotalPoints} {GcwLoc.T("UnitPts")}",
            FontSize = 12.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            TextWrapping = TextWrapping.Wrap
        });

        var measured = emu.GetMeasuredProgressSnapshot();

        var primed = emu.GetPrimedAchievementsSnapshot();

        foreach (var ach in session.Achievements)
        {
            bool earned = ach.Unlocked || ach.UnlockedHardcore;
            bool isPrimed = primed.Contains((uint)ach.Id);
            bool hasMeasured = measured.TryGetValue((uint)ach.Id, out var mInfo);

            Color accent = ach.UnlockedHardcore
                ? Color.Parse("#FACC15")
                : (ach.Unlocked ? Color.Parse("#10B981") : (isPrimed ? Color.Parse("#F59E0B") : Color.Parse("#38BDF8")));

            var card = new Border
            {
                Padding = new Thickness(10, 7),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = new SolidColorBrush(Color.FromArgb(earned || isPrimed ? (byte)185 : (byte)65, accent.R, accent.G, accent.B)),
                BorderThickness = new Thickness(1)
            };
            var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };
            var col = new StackPanel { Spacing = 2 };
            string extraTag = isPrimed ? GcwLoc.T("RaUiChallengeTag") : (hasMeasured ? $" [{(!string.IsNullOrWhiteSpace(mInfo.Formatted) ? mInfo.Formatted : $"{mInfo.Value}/{mInfo.Target}")}]" : string.Empty);
            col.Children.Add(new TextBlock
            {
                Text = ach.Title + extraTag,
                FontSize = 12,
                FontWeight = FontWeight.Bold,
                Foreground = StormThemeBrushes.PrimaryText,
                TextWrapping = TextWrapping.Wrap
            });
            col.Children.Add(new TextBlock
            {
                Text = ach.Description,
                FontSize = 11,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            });
            g.Children.Add(col);

            var right = new StackPanel { Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
            right.Children.Add(new TextBlock
            {
                Text = $"{ach.Points} {GcwLoc.T("UnitPts")}",
                FontSize = 11,
                FontWeight = FontWeight.Bold,
                Foreground = new SolidColorBrush(Color.Parse("#FACC15")),
                HorizontalAlignment = HorizontalAlignment.Right
            });
            right.Children.Add(new TextBlock
            {
                Text = ach.UnlockedHardcore ? GcwLoc.T("RaBadgeHardcore") : (ach.Unlocked ? GcwLoc.T("RaBadgeCasual") : GcwLoc.T("RaBadgeLocked")),
                FontSize = 9.5,
                FontWeight = FontWeight.Bold,
                Foreground = new SolidColorBrush(accent),
                HorizontalAlignment = HorizontalAlignment.Right
            });
            g.Children.Add(right);
            Grid.SetColumn(right, 1);

            card.Child = g;
            _bodyPanel.Children.Add(card);
        }
    }

    private static Border CreateMiniBtn(string text, Color accent, Action onClick, string? tooltip = null)
    {
        var b = new Border
        {
            Height = 26,
            Padding = new Thickness(8, 2),
            CornerRadius = new CornerRadius(6),
            Background = new SolidColorBrush(Color.FromArgb(StormThemeBrushes.IsDark ? (byte)45 : (byte)32, accent.R, accent.G, accent.B)),
            BorderBrush = new SolidColorBrush(accent),
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = new TextBlock { Text = text, FontSize = 10, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center }
        };
        b.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return StormTooltipHelper.Apply(b, string.IsNullOrWhiteSpace(tooltip) ? text : tooltip, revealOnFocus: true);
    }

    private static Border CreateActionPill(string text, Color accent, Action onClick, string? tooltip = null)
    {
        var b = new Border
        {
            Height = 32,
            Padding = new Thickness(12, 4),
            CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Color.FromArgb(StormThemeBrushes.IsDark ? (byte)45 : (byte)32, accent.R, accent.G, accent.B)),
            BorderBrush = new SolidColorBrush(accent),
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand),
            Child = new TextBlock { Text = text, FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center }
        };
        b.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return StormTooltipHelper.Apply(b, string.IsNullOrWhiteSpace(tooltip) ? text : tooltip, revealOnFocus: true);
    }

    private static Grid CreateCombo(string label, string[] options, int selectedIdx, Action<int> onChanged, string? tooltip = null)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,230"), Margin = new Thickness(0, 2) };
        g.Children.Add(new TextBlock { Text = label, FontSize = 11.5, Foreground = StormThemeBrushes.BodyText, VerticalAlignment = VerticalAlignment.Center });
        var combo = new ComboBox { ItemsSource = options, SelectedIndex = Math.Clamp(selectedIdx, 0, Math.Max(0, options.Length - 1)), HorizontalAlignment = HorizontalAlignment.Stretch };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedIndex >= 0) onChanged(combo.SelectedIndex);
        };
        StormTooltipHelper.Apply(combo, string.IsNullOrWhiteSpace(tooltip) ? label : tooltip, revealOnFocus: true);
        g.Children.Add(combo);
        Grid.SetColumn(combo, 1);
        return StormTooltipHelper.Apply(g, string.IsNullOrWhiteSpace(tooltip) ? label : tooltip);
    }

    private static Grid CreateSlider(string label, double min, double max, double val, string unit, Action<double> onChanged, Func<double, double>? quantize = null, string? tooltip = null)
    {
        double init = quantize != null ? quantize(val) : val;
        var g = new Grid { RowDefinitions = new RowDefinitions("Auto,Auto"), Margin = new Thickness(0, 2) };
        var lbl = new TextBlock { Text = $"{label} {init:0.##} {unit}", FontSize = 11, Foreground = StormThemeBrushes.BodyText };
        g.Children.Add(lbl);
        var sld = new AuroraVolumetricSlider { Minimum = min, Maximum = max, Value = Math.Clamp(init, min, max), Height = 22 };
        sld.ValueChanged += (_, v) =>
        {
            double qv = quantize != null ? quantize(v) : v;
            lbl.Text = $"{label} {qv:0.##} {unit}";
            onChanged(qv);
        };
        StormTooltipHelper.Apply(sld, string.IsNullOrWhiteSpace(tooltip) ? label : tooltip, revealOnFocus: true);
        g.Children.Add(sld);
        Grid.SetRow(sld, 1);
        return StormTooltipHelper.Apply(g, string.IsNullOrWhiteSpace(tooltip) ? label : tooltip);
    }
}
