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
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.UI.Common;
using StormGcw.UI.Views.Emulation;

namespace StormGcw.UI.Views.Skins;

/// <summary>
/// Dedicated per-system [GB] / [GBC] / [GBA] 3D Skin and Overlay customization studio
/// with live SkiaSharp mini-renders for every chassis skin and button/bezel overlay profile.
/// </summary>
public class GcwSkinAndOverlayViews : Grid
{
    private readonly ComboBox _platformCombo;
    private readonly StackPanel _bodyStack;
    private readonly TextBlock _titleText;
    private readonly TextBlock _subtitleText;
    private Image? _overlayLivePreview;
    private Grid? _ovGrid;
    private Border? _previewFrame;
    private bool _suppressPlatformEvents;
    private int _selectedSystemTab; // 0 = GameCube, 1 = Panasonic Q, 2 = Wii, 3 = Triforce, 4 = Wii Based

    public GcwSkinAndOverlayViews()
    {
        Margin = new Thickness(16, 8, 16, 12);
        RowDefinitions = new RowDefinitions("Auto,*");

        var headerCard = new AuroraGlassCard { Padding = new Thickness(16, 12), Margin = new Thickness(0, 0, 0, 10), SpotlightEnabled = true };
        var hGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 12, RowSpacing = 8 };
        var titleCol = new StackPanel { Spacing = 3 };
        _titleText = new TextBlock { Text = GcwLoc.T("StudioTitle"), FontSize = 14.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.Accent, TextWrapping = TextWrapping.Wrap };
        _subtitleText = new TextBlock { Text = GcwLoc.T("StudioSubtitle"), FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        titleCol.Children.Add(_titleText);
        titleCol.Children.Add(_subtitleText);
        hGrid.Children.Add(titleCol);

        var platformOptions = new List<ComboBoxItem>
        {
            new() { Content = StormDropdownIcons.BuildOptionContent("Nintendo GameCube", StormDropdownIcons.IconFileNameFor(StormPlatform.GameCube)) },
            new() { Content = StormDropdownIcons.BuildOptionContent("Panasonic Q", StormDropdownIcons.IconFileNameFor(StormPlatform.PanasonicQ)) },
            new() { Content = StormDropdownIcons.BuildOptionContent("Nintendo Wii", StormDropdownIcons.IconFileNameFor(StormPlatform.Wii)) },
            new() { Content = StormDropdownIcons.BuildOptionContent("Sega Triforce", StormDropdownIcons.IconFileNameFor(StormPlatform.Triforce)) },
            new() { Content = StormDropdownIcons.BuildOptionContent("Nintendo Wii Based", StormDropdownIcons.IconFileNameFor(StormPlatform.WiiBased)) },
        };
        _platformCombo = new ComboBox
        {
            MinWidth = 220,
            Height = 36,
            VerticalAlignment = VerticalAlignment.Center,
            ItemsSource = platformOptions,
            SelectedIndex = 0
        };
        _platformCombo.SelectionChanged += (_, _) =>
        {
            if (_suppressPlatformEvents || _platformCombo.SelectedIndex < 0) return;
            AuroraTactileFeedbackService.Instance.PlayClick();
            _selectedSystemTab = _platformCombo.SelectedIndex;
            RefreshBody();
        };
        hGrid.Children.Add(_platformCombo);
        Grid.SetColumn(_platformCombo, 1);

        headerCard.Content = hGrid;
        Children.Add(headerCard);

        var scroll = new ScrollViewer
        {
            Padding = new Thickness(0, 0, 14, 0),
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled
        };
        _bodyStack = new StackPanel { Spacing = 14 };
        scroll.Content = _bodyStack;
        Children.Add(scroll);
        Grid.SetRow(scroll, 1);

        PropertyChanged += (_, ch) =>
        {
            if (ch.Property == BoundsProperty && Bounds.Width > 0)
            {
                bool narrowHeader = Bounds.Width < 700;
                if (narrowHeader)
                {
                    hGrid.ColumnDefinitions = new ColumnDefinitions("*");
                    hGrid.RowDefinitions = new RowDefinitions("Auto,Auto");
                    Grid.SetColumn(_platformCombo, 0);
                    Grid.SetRow(_platformCombo, 1);
                }
                else
                {
                    hGrid.ColumnDefinitions = new ColumnDefinitions("*,Auto");
                    hGrid.RowDefinitions = new RowDefinitions("Auto");
                    Grid.SetColumn(_platformCombo, 1);
                    Grid.SetRow(_platformCombo, 0);
                }
                ApplyOvGridLayout();
            }
        };

        GcwLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(() =>
        {
            _titleText.Text = GcwLoc.T("StudioTitle");
            _subtitleText.Text = GcwLoc.T("StudioSubtitle");
            RefreshBody();
        });
        StormThemeBrushes.BindTheme(this, RefreshBody);
        RefreshBody();
    }

    private void ApplyOvGridLayout()
    {
        if (_ovGrid == null || _previewFrame == null) return;
        bool stackVert = Bounds.Width > 0 && Bounds.Width < 860;
        if (stackVert)
        {
            _ovGrid.ColumnDefinitions = new ColumnDefinitions("*");
            _ovGrid.RowDefinitions = new RowDefinitions("Auto,Auto");
            Grid.SetColumn(_previewFrame, 0);
            Grid.SetRow(_previewFrame, 1);
        }
        else
        {
            _ovGrid.ColumnDefinitions = new ColumnDefinitions("*,300");
            _ovGrid.RowDefinitions = new RowDefinitions("Auto");
            Grid.SetColumn(_previewFrame, 1);
            Grid.SetRow(_previewFrame, 0);
        }
    }

    public void RefreshBody()
    {
        _titleText.Foreground = StormThemeBrushes.Accent;
        _subtitleText.Foreground = StormThemeBrushes.SecondaryText;
        _suppressPlatformEvents = true;
        try
        {
            if (_platformCombo.SelectedIndex != _selectedSystemTab)
            {
                _platformCombo.SelectedIndex = Math.Clamp(_selectedSystemTab, 0, 4);
            }
        }
        finally
        {
            _suppressPlatformEvents = false;
        }

        _bodyStack.Children.Clear();
        var s = StormGcwUiState.Instance.Settings;
        StormPlatform plat = _selectedSystemTab switch
        {
            0 => StormPlatform.GameCube,
            1 => StormPlatform.PanasonicQ,
            2 => StormPlatform.Wii,
            3 => StormPlatform.Triforce,
            _ => StormPlatform.WiiBased,
        };

        // 1. 3D Console Skins Catalog with Live SkiaSharp Mini-Renders
        var skinCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var skinStack = new StackPanel { Spacing = 10 };
        skinStack.Children.Add(new TextBlock
        {
            Text = GcwLoc.Format("StudioPickSkinFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        var enable3dCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("SetSkinEnable3d"), IsChecked = s.ConsoleSkinEnabled };
        enable3dCheck.IsCheckedChanged += (_, v) =>
        {
            s.ConsoleSkinEnabled = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            RefreshBody();
        };
        skinStack.Children.Add(enable3dCheck);

        var skinsWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        if (_selectedSystemTab == 0)
        {
            foreach (var skin in Enum.GetValues<GameCubeConsoleSkin>())
            {
                var pal = GcwConsoleSkinRenderer.GetGameCubePalette(skin);
                bool active = skin == GameCubeConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.GameCubeConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.GameCubeConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != GameCubeConsoleSkin.None;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else if (_selectedSystemTab == 1)
        {
            foreach (var skin in Enum.GetValues<PanasonicQConsoleSkin>())
            {
                var pal = GcwConsoleSkinRenderer.GetPanasonicQPalette(skin);
                bool active = skin == PanasonicQConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.PanasonicQConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.PanasonicQConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != PanasonicQConsoleSkin.None;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else if (_selectedSystemTab == 2)
        {
            foreach (var skin in Enum.GetValues<WiiConsoleSkin>())
            {
                var pal = GcwConsoleSkinRenderer.GetWiiPalette(skin);
                bool active = skin == WiiConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.WiiConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.WiiConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != WiiConsoleSkin.None;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else if (_selectedSystemTab == 3)
        {
            foreach (var skin in Enum.GetValues<TriforceConsoleSkin>())
            {
                var pal = GcwConsoleSkinRenderer.GetTriforcePalette(skin);
                bool active = skin == TriforceConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.TriforceConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.TriforceConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != TriforceConsoleSkin.None;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        else
        {
            foreach (var skin in Enum.GetValues<WiiBasedConsoleSkin>())
            {
                var pal = GcwConsoleSkinRenderer.GetWiiBasedPalette(skin);
                bool active = skin == WiiBasedConsoleSkin.None ? !s.ConsoleSkinEnabled : (s.ConsoleSkinEnabled && s.WiiBasedConsoleSkin == skin);
                skinsWrap.Children.Add(CreateSkinTile(plat, pal, active, () =>
                {
                    s.WiiBasedConsoleSkin = skin;
                    s.ConsoleSkinEnabled = skin != WiiBasedConsoleSkin.None;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }));
            }
        }
        skinStack.Children.Add(skinsWrap);

        var nightCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioSkinDimmingLong"), IsChecked = s.SkinNightDimming };
        nightCheck.IsCheckedChanged += (_, v) =>
        {
            s.SkinNightDimming = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        skinStack.Children.Add(nightCheck);
        skinCard.Content = skinStack;
        _bodyStack.Children.Add(skinCard);

        // 1b. Per-System Auto-Adapting Bezels & Custom PNG Import
        var prof = s.GetOverlayProfileForPlatform(plat);
        var bezelCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var bezelStack = new StackPanel { Spacing = 10 };
        var bezelHeader = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
        bezelHeader.Children.Add(new TextBlock
        {
            Text = GcwLoc.Format("StudioPickBezelFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            VerticalAlignment = VerticalAlignment.Center
        });
        var importBezelBtn = new AuroraVolumetricButton { Height = 30, Padding = new Thickness(12, 0) };
        importBezelBtn.Content = new TextBlock { Text = GcwLoc.T("BezelImportPngBtn"), FontSize = 11, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText };
        importBezelBtn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var picked = await top.StorageProvider.OpenFilePickerAsync(new Avalonia.Platform.Storage.FilePickerOpenOptions
            {
                AllowMultiple = false,
                Title = GcwLoc.T("BezelImportPngBtn"),
                FileTypeFilter = [new Avalonia.Platform.Storage.FilePickerFileType("PNG / Image") { Patterns = ["*.png", "*.jpg", "*.jpeg", "*.webp"] }]
            });
            if (picked.Count > 0)
            {
                string? localPath = picked[0].TryGetLocalPath();
                string? imported = localPath != null ? GcwBezelRenderer.ImportCustomBezelPng(localPath, plat) : null;
                if (imported != null)
                {
                    prof.CustomBezelPath = imported;
                    prof.BezelTheme = SystemBezelTheme.CustomPng;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }
            }
        };
        bezelHeader.Children.Add(importBezelBtn);
        Grid.SetColumn(importBezelBtn, 1);
        bezelStack.Children.Add(bezelHeader);

        var bezelWrap = new WrapPanel { Orientation = Orientation.Horizontal };
        foreach (var bTheme in Enum.GetValues<SystemBezelTheme>())
        {
            if (bTheme == SystemBezelTheme.CustomPng && string.IsNullOrWhiteSpace(prof.CustomBezelPath)) continue;
            bool bActive = prof.BezelTheme == bTheme;
            bezelWrap.Children.Add(CreateBezelTile(plat, bTheme, prof.CustomBezelPath, bActive, () =>
            {
                prof.BezelTheme = bTheme;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                RefreshBody();
            }));
        }
        bezelStack.Children.Add(bezelWrap);
        bezelStack.Children.Add(CreateSlider(GcwLoc.T("BezelDimmingSlider"), 30, 100, prof.BezelDimmingPercent, "%", v =>
        {
            prof.BezelDimmingPercent = (int)Math.Round(v);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        bezelCard.Content = bezelStack;
        _bodyStack.Children.Add(bezelCard);

        // 2. Per-System Overlay Profile & Live SkiaSharp Preview
        var overlayCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        _ovGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("*,300"), ColumnSpacing = 16, RowSpacing = 12 };

        var controlsCol = new StackPanel { Spacing = 8 };
        controlsCol.Children.Add(new TextBlock
        {
            Text = GcwLoc.Format("StudioOverlayProfileFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        controlsCol.Children.Add(CreateCombo(GcwLoc.T("StudioOverlayLayoutLabel"), Enum.GetNames<OverlayBezelStyle>(), (int)prof.OverlayLayout, idx =>
        {
            prof.OverlayLayout = (OverlayBezelStyle)idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateCombo(GcwLoc.T("StudioBtnStyleLabel"), Enum.GetNames<OverlayButtonStyle>(), (int)prof.ButtonStyle, idx =>
        {
            prof.ButtonStyle = (OverlayButtonStyle)idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateCombo(GcwLoc.T("SystemLcdFilterLabel"),
        [
            GcwLoc.T("FilterNearest"),
            GcwLoc.T("FilterBilinear"),
            GcwLoc.T("FilterLcdGrid"),
            GcwLoc.T("FilterRgbSubpixel"),
            GcwLoc.T("FilterXbrzLite"),
            GcwLoc.T("FilterCrtScanlines"),
            GcwLoc.T("FilterSharpBilinear"),
            GcwLoc.T("FilterFsr1"),
            GcwLoc.T("FilterFsr3")
        ], (int)prof.LcdFilter, idx =>
        {
            prof.LcdFilter = (StormVideoFilter)idx;
            s.VideoFilter = prof.LcdFilter;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        controlsCol.Children.Add(CreateSlider(GcwLoc.T("StudioOverlayOpacityLabel"), 0.15, 1.0, prof.Opacity, "", v =>
        {
            prof.Opacity = (float)v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        controlsCol.Children.Add(CreateSlider(GcwLoc.T("StudioOverlayScaleLabel"), 0.6, 1.6, prof.Scale, "x", v =>
        {
            prof.Scale = (float)v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        var deckCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowButtonsChk"), IsChecked = prof.ShowControlsDeck };
        deckCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowControlsDeck = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(deckCheck);

        var lrCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowShouldersChk"), IsChecked = prof.ShowPlatformActions };
        lrCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowPlatformActions = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(lrCheck);

        var turboCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioShowTurboChk"), IsChecked = prof.ShowTurboButtons };
        turboCheck.IsCheckedChanged += (_, v) =>
        {
            prof.ShowTurboButtons = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(turboCheck);

        var sepAbCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioSeparateABChk"), IsChecked = prof.SeparateABButtons };
        sepAbCheck.IsCheckedChanged += (_, v) =>
        {
            prof.SeparateABButtons = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(sepAbCheck);

        controlsCol.Children.Add(CreateSlider(GcwLoc.T("StudioAbSpacingLabel"), 95, 200, prof.AbSpacingPercent, "%", v =>
        {
            prof.AbSpacingPercent = (int)Math.Round(v);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        bool isArcadePlat = plat is StormPlatform.Triforce or StormPlatform.WiiBased;
        string[] leftCtrlLabels = isArcadePlat
            ? ["Arcade Lever (8-Way)", "Floating Arcade Stick"]
            : ["D-Pad", "Virtual Stick", "Floating Stick"];
        int effLeftCtrl = prof.GetEffectiveLeftControlMode(plat);
        int leftCtrlIdx = isArcadePlat ? Math.Clamp(effLeftCtrl - 1, 0, 1) : Math.Clamp(effLeftCtrl, 0, 2);
        controlsCol.Children.Add(CreateCombo("Left Control", leftCtrlLabels, leftCtrlIdx, idx =>
        {
            prof.LeftControlMode = isArcadePlat ? (idx + 1) : idx;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        }));

        var leftHandCheck = new AuroraNeonCheckBox { Label = "Left-Handed Layout", IsChecked = prof.UseLeftHandedMode };
        leftHandCheck.IsCheckedChanged += (_, v) =>
        {
            prof.UseLeftHandedMode = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            UpdateOverlayPreview(plat, prof);
        };
        controlsCol.Children.Add(leftHandCheck);

        _ovGrid.Children.Add(controlsCol);

        _overlayLivePreview = new Image { Width = 280, Height = 165, Stretch = Stretch.Uniform };
        _previewFrame = new Border
        {
            CornerRadius = new CornerRadius(12),
            Background = StormThemeBrushes.RowSurface,
            BorderBrush = StormThemeBrushes.StrongBorder,
            BorderThickness = new Thickness(1),
            Padding = new Thickness(10),
            VerticalAlignment = VerticalAlignment.Center,
            Child = new StackPanel
            {
                Spacing = 8,
                HorizontalAlignment = HorizontalAlignment.Center,
                Children =
                {
                    new TextBlock { Text = GcwLoc.T("StudioOverlayPreviewHdr"), FontSize = 10, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.SecondaryText, HorizontalAlignment = HorizontalAlignment.Center },
                    _overlayLivePreview
                }
            }
        };
        _ovGrid.Children.Add(_previewFrame);
        Grid.SetColumn(_previewFrame, 1);
        ApplyOvGridLayout();

        overlayCard.Content = _ovGrid;
        _bodyStack.Children.Add(overlayCard);
        UpdateOverlayPreview(plat, prof);

        // 3. Per-System Screen Size, Position, Rotation & RetroArch Shader Preset
        var scr = prof.ScreenRect ?? new ScreenRectSettings();
        prof.ScreenRect = scr;

        var screenCard = new AuroraGlassCard { Padding = new Thickness(16), SpotlightEnabled = true };
        var screenStack = new StackPanel { Spacing = 8 };
        screenStack.Children.Add(new TextBlock
        {
            Text = GcwLoc.Format("StudioScreenShaderHdrFmt", plat),
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent
        });

        var presetRow = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 2, 0, 4) };
        (int Id, string Label)[] screenPresets =
        [
            (0, GcwLoc.T("StudioPresetInsideSkin")),
            (1, GcwLoc.T("StudioPresetMaxAspect")),
            (2, GcwLoc.T("StudioPresetFullscreen")),
            (3, GcwLoc.T("StudioPresetPixelPerfect"))
        ];
        foreach (var pr in screenPresets)
        {
            bool activePreset = !scr.UseCustom && scr.ScreenPreset == pr.Id;
            var pBtn = new AuroraVolumetricButton { IsHero = activePreset, Height = 30, Margin = new Thickness(0, 0, 8, 6), Padding = new Thickness(12, 0) };
            pBtn.Content = new TextBlock
            {
                Text = pr.Label,
                FontSize = 11,
                FontWeight = activePreset ? FontWeight.Bold : FontWeight.SemiBold,
                Foreground = activePreset ? Brushes.White : StormThemeBrushes.PrimaryText,
                VerticalAlignment = VerticalAlignment.Center
            };
            pBtn.Click += (_, _) =>
            {
                scr.UseCustom = false;
                scr.ScreenPreset = pr.Id;
                StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                RefreshBody();
            };
            presetRow.Children.Add(pBtn);
        }
        screenStack.Children.Add(presetRow);

        var hideSkinFs = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioAutoHideSkinFs"), IsChecked = scr.HideSkinInFullscreen };
        hideSkinFs.IsCheckedChanged += (_, v) =>
        {
            scr.HideSkinInFullscreen = v;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        screenStack.Children.Add(hideSkinFs);

        var customCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("StudioCustomRectChk"), IsChecked = scr.UseCustom };
        customCheck.IsCheckedChanged += (_, v) =>
        {
            scr.UseCustom = v;
            if (v) scr.ScreenPreset = 4;
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        };
        screenStack.Children.Add(customCheck);

        screenStack.Children.Add(CreateSlider(GcwLoc.T("StudioScreenW"), 25, 100, Math.Round(scr.WidthFraction * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.WidthFraction = (float)(v / 100.0);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(GcwLoc.T("StudioScreenH"), 20, 100, Math.Round(scr.HeightFraction * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.HeightFraction = (float)(v / 100.0);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(GcwLoc.T("StudioScreenPosX"), 10, 90, Math.Round(scr.CenterX * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.CenterX = (float)(v / 100.0);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));
        screenStack.Children.Add(CreateSlider(GcwLoc.T("StudioScreenPosY"), 10, 90, Math.Round(scr.CenterY * 100), "%", v =>
        {
            scr.UseCustom = true;
            scr.CenterY = (float)(v / 100.0);
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        int[] rotAngles = [0, 90, 180, 270];
        int rotIdx = Math.Max(0, Array.IndexOf(rotAngles, scr.RotationDeg));
        screenStack.Children.Add(CreateCombo(GcwLoc.T("StudioScreenRotLabel"), [GcwLoc.T("StudioDeg0"), GcwLoc.T("StudioDeg90"), GcwLoc.T("StudioDeg180"), GcwLoc.T("StudioDeg270")], rotIdx, idx =>
        {
            scr.RotationDeg = rotAngles[Math.Clamp(idx, 0, rotAngles.Length - 1)];
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        // RetroArch shaders (.slangp / .glslp / .slang / .glsl + dot.glsl + custom packs)
        var shaderFiles = DiscoverRetroArchShaders();
        var shaderLabels = new List<string> { GcwLoc.T("StudioShaderOffBuiltin") };
        shaderLabels.AddRange(shaderFiles.Select(f =>
        {
            string fn = Path.GetFileName(f);
            return fn.Equals("dot.slangp", StringComparison.OrdinalIgnoreCase)
                ? "dot.glsl (Dot Matrix LCD)"
                : Path.GetFileNameWithoutExtension(f);
        }));
        int shaderIdx = 0;
        if (!string.IsNullOrWhiteSpace(prof.RetroArchShaderPath))
        {
            string normSaved = RetroArchSkslShaderEngine.NormalizeShaderPath(prof.RetroArchShaderPath);
            int found = shaderFiles.FindIndex(f =>
                string.Equals(RetroArchSkslShaderEngine.NormalizeShaderPath(f), normSaved, StringComparison.OrdinalIgnoreCase));
            if (found >= 0) shaderIdx = found + 1;
        }
        screenStack.Children.Add(CreateCombo(GcwLoc.T("StudioShaderLabel"), shaderLabels.ToArray(), shaderIdx, idx =>
        {
            prof.RetroArchShaderPath = idx == 0 ? string.Empty : shaderFiles[idx - 1];
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
        }));

        var importShaderBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(14, 0), HorizontalAlignment = HorizontalAlignment.Left };
        importShaderBtn.Content = new TextBlock { Text = GcwLoc.T("StudioImportShaderBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        importShaderBtn.Click += async (_, _) =>
        {
            var top = TopLevel.GetTopLevel(this);
            if (top?.StorageProvider == null) return;
            var picked = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
            {
                AllowMultiple = false,
                Title = GcwLoc.T("StudioImportShaderBtn"),
                FileTypeFilter = [new FilePickerFileType("SLANG Shader") { Patterns = ["*.glsl", "*.glslp", "*.slang", "*.slangp", "*.zip"] }]
            });
            if (picked.Count > 0)
            {
                string? localPath = picked[0].TryGetLocalPath();
                string? imported = localPath != null ? RetroArchSkslShaderEngine.ImportCustomShader(localPath) : null;
                if (imported != null)
                {
                    prof.RetroArchShaderPath = imported;
                    StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
                    RefreshBody();
                }
            }
        };
        screenStack.Children.Add(importShaderBtn);

        var resetBtn = new AuroraVolumetricButton { Height = 32, Width = 240, HorizontalAlignment = HorizontalAlignment.Left };
        resetBtn.Content = new TextBlock { Text = GcwLoc.T("StudioResetGeoBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        resetBtn.Click += (_, _) =>
        {
            prof.ScreenRect = new ScreenRectSettings();
            StormGcwUiState.Instance.NotifySkinOrOverlayChanged();
            RefreshBody();
        };
        screenStack.Children.Add(resetBtn);

        screenCard.Content = screenStack;
        _bodyStack.Children.Add(screenCard);
    }

    private static List<string> DiscoverRetroArchShaders() => RetroArchSkslShaderEngine.DiscoverAllShaders();

    private void UpdateOverlayPreview(StormPlatform plat, SystemOverlayProfile prof)
    {
        if (_overlayLivePreview != null)
        {
            _overlayLivePreview.Source = GcwOverlayRenderer.RenderPreviewBitmap(280, 165, plat, prof);
        }
    }

    private static Border CreateSkinTile(StormPlatform plat, ConsoleSkinPalette pal, bool isSelected, Action onSelect)
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        var tile = new Border
        {
            Width = 176,
            Margin = new Thickness(0, 0, 10, 10),
            Padding = new Thickness(8),
            CornerRadius = new CornerRadius(12),
            Background = isSelected ? StormThemeBrushes.HoverSurface : StormThemeBrushes.RowSurface,
            BorderBrush = isSelected ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(isSelected ? 2 : 1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };

        var stack = new StackPanel { Spacing = 6 };
        var imgBorder = new Border
        {
            Width = 158,
            Height = 108,
            CornerRadius = new CornerRadius(8),
            ClipToBounds = true,
            Child = new Image
            {
                Width = 158,
                Height = 108,
                Stretch = Stretch.UniformToFill,
                Source = GcwConsoleSkinRenderer.RenderPreviewBitmap(158, 108, plat, pal)
            }
        };
        stack.Children.Add(imgBorder);
        stack.Children.Add(new TextBlock
        {
            Text = pal.DisplayName == "None" ? GcwLoc.T("SkinNoneLabel") : pal.DisplayName,
            FontSize = 11.5,
            FontWeight = isSelected ? FontWeight.Bold : FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            HorizontalAlignment = HorizontalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis
        });

        tile.Child = stack;
        tile.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onSelect();
        };
        return tile;
    }

    private static Border CreateBezelTile(StormPlatform plat, SystemBezelTheme bTheme, string customPath, bool isSelected, Action onSelect)
    {
        var accent = StormThemeBrushes.AccentPrimaryColor;
        var tile = new Border
        {
            Width = 176,
            Margin = new Thickness(0, 0, 10, 10),
            Padding = new Thickness(8),
            CornerRadius = new CornerRadius(12),
            Background = isSelected ? StormThemeBrushes.HoverSurface : StormThemeBrushes.RowSurface,
            BorderBrush = isSelected ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder,
            BorderThickness = new Thickness(isSelected ? 2 : 1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var stack = new StackPanel { Spacing = 6 };
        stack.Children.Add(new Border
        {
            Width = 158,
            Height = 96,
            CornerRadius = new CornerRadius(8),
            ClipToBounds = true,
            Child = new Image
            {
                Width = 158,
                Height = 96,
                Stretch = Stretch.UniformToFill,
                Source = GcwBezelRenderer.RenderPreviewBitmap(158, 96, plat, bTheme, customPath)
            }
        });
        string bLabel = bTheme switch
        {
            SystemBezelTheme.None => GcwLoc.T("BezelStyleNone"),
            SystemBezelTheme.HardwareArt => GcwLoc.T("BezelStyleHardwareArt"),
            SystemBezelTheme.ClassicCartridge => GcwLoc.T("BezelStyleCartridge"),
            SystemBezelTheme.SuperBorder => GcwLoc.T("BezelStyleSuperBorder"),
            SystemBezelTheme.CyberArcade => GcwLoc.T("BezelStyleCyberArcade"),
            SystemBezelTheme.MuseumDark => GcwLoc.T("BezelStyleMuseumDark"),
            SystemBezelTheme.RetroMagazine => GcwLoc.T("BezelStyleRetroMagazine"),
            _ => GcwLoc.T("BezelStyleCustom"),
        };
        stack.Children.Add(new TextBlock
        {
            Text = bLabel,
            FontSize = 11.5,
            FontWeight = isSelected ? FontWeight.Bold : FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            HorizontalAlignment = HorizontalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis
        });
        tile.Child = stack;
        tile.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onSelect();
        };
        return tile;
    }

    private static Grid CreateCombo(string label, string[] options, int selectedIdx, Action<int> onChanged)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,220"), Margin = new Thickness(0, 2) };
        g.Children.Add(new TextBlock { Text = label, FontSize = 11.5, Foreground = StormThemeBrushes.BodyText, VerticalAlignment = VerticalAlignment.Center });
        var combo = new ComboBox { ItemsSource = options, SelectedIndex = Math.Clamp(selectedIdx, 0, Math.Max(0, options.Length - 1)), HorizontalAlignment = HorizontalAlignment.Stretch };
        combo.SelectionChanged += (_, _) =>
        {
            if (combo.SelectedIndex >= 0) onChanged(combo.SelectedIndex);
        };
        g.Children.Add(combo);
        Grid.SetColumn(combo, 1);
        return g;
    }

    private static Grid CreateSlider(string label, double min, double max, double val, string unit, Action<double> onChanged)
    {
        var g = new Grid { RowDefinitions = new RowDefinitions("Auto,Auto"), Margin = new Thickness(0, 2) };
        var lbl = new TextBlock { Text = $"{label} {val:0.00} {unit}".Trim(), FontSize = 11, Foreground = StormThemeBrushes.BodyText };
        g.Children.Add(lbl);
        var sld = new AuroraVolumetricSlider { Minimum = min, Maximum = max, Value = Math.Clamp(val, min, max), Height = 22 };
        sld.ValueChanged += (_, v) =>
        {
            lbl.Text = $"{label} {v:0.00} {unit}".Trim();
            onChanged(v);
        };
        g.Children.Add(sld);
        Grid.SetRow(sld, 1);
        return g;
    }
}
