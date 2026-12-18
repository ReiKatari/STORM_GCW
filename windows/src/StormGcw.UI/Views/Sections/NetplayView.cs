// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Controls;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Services;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.UI.Common;

namespace StormGcw.UI.Views.Sections;

/// <summary>
/// GCW Peripherals & Local Co-Op panel: Wiimote controller profiles, IR/Gyro motion,
/// multi-disc swap, and Triforce / Wii Based arcade Coin, Service, and Test buttons.
/// </summary>
public class NetplayView : ScrollViewer
{
    private readonly TextBlock _titleBlock;
    private readonly TextBlock _linkStatusText;
    private readonly TextBlock _modeSummaryText;
    private readonly TextBlock _actionNoteText;
    private readonly ComboBox _wiimoteModeCombo;
    private readonly AuroraNeonCheckBox _gyroCheck;

    public NetplayView()
    {
        Margin = new Thickness(16, 8, 16, 8);
        Padding = new Thickness(0, 0, 14, 0);

        var rootStack = new StackPanel { Spacing = 14 };
        rootStack.Children.Add(new UnifiedNetplay4ModeCard());

        var card = new AuroraGlassCard { Padding = new Thickness(18), SpotlightEnabled = true };
        var stack = new StackPanel { Spacing = 10 };

        var titleRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        titleRow.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.GamepadController, Size = 22, VerticalAlignment = VerticalAlignment.Center });
        _titleBlock = new TextBlock { Text = GcwLoc.T("MpSectionTitle"), FontSize = 15, FontWeight = FontWeight.Bold, TextWrapping = TextWrapping.Wrap };
        titleRow.Children.Add(_titleBlock);
        stack.Children.Add(titleRow);

        _linkStatusText = new TextBlock { FontSize = 12.5, FontWeight = FontWeight.SemiBold, TextWrapping = TextWrapping.Wrap };
        _modeSummaryText = new TextBlock { Text = GcwLoc.T("MpUiBannerDesc"), FontSize = 11.5, TextWrapping = TextWrapping.Wrap };
        _actionNoteText = new TextBlock { FontSize = 11.5, TextWrapping = TextWrapping.Wrap };
        stack.Children.Add(_linkStatusText);
        stack.Children.Add(_modeSummaryText);

        var s = StormGcwUiState.Instance.Settings;

        _wiimoteModeCombo = new ComboBox
        {
            HorizontalAlignment = HorizontalAlignment.Right,
            MinWidth = 220,
            MaxWidth = 340,
            Width = 300,
            ItemsSource = new[]
            {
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
            },
            SelectedIndex = Math.Clamp((int)s.WiimoteControllerMode, 0, 10)
        };
        _wiimoteModeCombo.SelectionChanged += (_, _) =>
        {
            if (_wiimoteModeCombo.SelectedIndex < 0) return;
            StormGcwUiState.Instance.Settings.WiimoteControllerMode = (StormGcwControllerMode)Math.Clamp(_wiimoteModeCombo.SelectedIndex, 0, 10);
            StormGcwUiState.Instance.Emulator.ApplySettings(StormGcwUiState.Instance.Settings);
            StormGcwUiState.Instance.SaveSettings();
            RefreshData();
        };
        stack.Children.Add(CreateInputRow(GcwLoc.T("MpWiimoteModeLabel"), _wiimoteModeCombo));

        _gyroCheck = new AuroraNeonCheckBox { Label = GcwLoc.T("MpWiimoteGyroLabel"), IsChecked = s.WiimoteGyroEnabled };
        _gyroCheck.IsCheckedChanged += (_, v) =>
        {
            StormGcwUiState.Instance.Settings.WiimoteGyroEnabled = v;
            StormGcwUiState.Instance.Emulator.ApplySettings(StormGcwUiState.Instance.Settings);
            StormGcwUiState.Instance.SaveSettings();
            RefreshData();
        };
        stack.Children.Add(_gyroCheck);

        var btnRow = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 0) };
        btnRow.Children.Add(CreateBtn(AuroraIconKind.SaveSlotRibbon, GcwLoc.T("HudDiscSwapBtn"), () =>
        {
            StormGcwUiState.Instance.Emulator.DiscSwapNext();
            _actionNoteText.Text = GcwLoc.T("HudDiscSwapDone");
        }, isHero: true));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.SpeedGauge, GcwLoc.T("HudInsertCoinBtn"), () =>
        {
            StormGcwUiState.Instance.Emulator.InsertCoin(0);
            _actionNoteText.Text = GcwLoc.T("HudInsertCoinDone");
        }));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.LoadSlotArrow, GcwLoc.T("HudServiceBtn"), () =>
        {
            StormGcwUiState.Instance.Emulator.PressService();
            _actionNoteText.Text = GcwLoc.T("HudServiceDone");
        }));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.SettingsCore, GcwLoc.T("HudTestBtn"), () =>
        {
            StormGcwUiState.Instance.Emulator.PressTest();
            _actionNoteText.Text = GcwLoc.T("HudTestDone");
        }));

        btnRow.Children.Add(CreateBtn(AuroraIconKind.SettingsCore, GcwLoc.T("NavSettings"), () =>
            StormGcwUiState.Instance.SetNavSection(NavSectionKind.Settings)));
        stack.Children.Add(btnRow);
        stack.Children.Add(_actionNoteText);

        card.Content = stack;
        rootStack.Children.Add(card);
        Content = rootStack;

        StormThemeBrushes.BindTheme(this, RefreshData);
        GcwLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(RefreshData);
        RefreshData();
    }

    public void RefreshData()
    {
        if (!Dispatcher.UIThread.CheckAccess())
        {
            Dispatcher.UIThread.Post(RefreshData);
            return;
        }
        var s = StormGcwUiState.Instance.Settings;
        _titleBlock.Text = GcwLoc.T("MpSectionTitle");
        _modeSummaryText.Text = GcwLoc.T("MpUiBannerDesc");
        _linkStatusText.Text = s.WiimoteGyroEnabled
            ? GcwLoc.T("MpStatusGyroActive")
            : GcwLoc.T("MpStatusStandard");
        _linkStatusText.Foreground = StormThemeBrushes.Accent;
    }

    private static Grid CreateInputRow(string labelText, Control inputCtrl)
    {
        var g = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("*,Auto"),
            ColumnSpacing = 12
        };
        g.Children.Add(new TextBlock
        {
            Text = labelText,
            FontSize = 11.5,
            Foreground = StormThemeBrushes.BodyText,
            VerticalAlignment = VerticalAlignment.Center,
            TextWrapping = TextWrapping.Wrap
        });
        g.Children.Add(inputCtrl);
        Grid.SetColumn(inputCtrl, 1);
        return g;
    }

    private AuroraVolumetricButton CreateBtn(AuroraIconKind icon, string text, Action onClick, bool isHero = false)
    {
        var btn = new AuroraVolumetricButton
        {
            IsHero = isHero,
            Height = 32,
            Padding = new Thickness(12, 2),
            Margin = new Thickness(0, 0, 8, 6)
        };
        var sp = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        sp.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        sp.Children.Add(new TextBlock
        {
            Text = text,
            FontSize = 11.5,
            FontWeight = FontWeight.SemiBold,
            Foreground = isHero ? Brushes.White : StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center
        });
        btn.Content = sp;
        btn.Click += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            onClick();
        };
        return btn;
    }
}
