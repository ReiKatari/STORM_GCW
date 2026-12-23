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
using StormGcw.Core.Configuration;
using StormGcw.Core.Library;
using StormGcw.Core.Localization;
using StormGcw.Core.Native;
using StormGcw.Core.Paths;
using StormGcw.Core.Subsystems;
using StormGcw.UI.Common;
using StormGcw.UI.Views.Bento;

namespace StormGcw.UI.Views.Modals;

public class RomDetailsModal : AuroraGlassCard
{
    private readonly GcwRomRecord _rom;
    private readonly WrapPanel _tabBar;
    private readonly ContentControl _tabContent;
    private readonly TextBlock _headerTitle;
    private readonly List<TextBlock> _tabLabels = [];
    private RaGameSessionInfo? _raModalSession;
    private int _selectedTab;

    public event Action? CloseRequested;

    public RomDetailsModal(GcwRomRecord rom, int initialTab = 0)
    {
        _rom = rom;
        _selectedTab = initialTab;
        MaxWidth = 660;
        MaxHeight = 560;
        Margin = new Thickness(24, 18);
        HorizontalAlignment = HorizontalAlignment.Stretch;
        VerticalAlignment = VerticalAlignment.Center;
        Padding = new Thickness(20);
        SpotlightEnabled = true;

        var mainGrid = new Grid { RowDefinitions = new RowDefinitions("Auto,Auto,*") };

        var header = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*,Auto"), ColumnSpacing = 8, Margin = new Thickness(0, 0, 0, 10) };
        header.Children.Add(new AuroraVectorIcon { Kind = AuroraIconKind.RomCartridge, Size = 20, VerticalAlignment = VerticalAlignment.Center });
        _headerTitle = new TextBlock
        {
            Text = $"{_rom.GetCleanTitleBeforeYear()} ({_rom.PlatformShortName})",
            FontSize = 14,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            VerticalAlignment = VerticalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis
        };
        header.Children.Add(_headerTitle);
        Grid.SetColumn(_headerTitle, 1);

        var closeBtn = new Button
        {
            Width = 30,
            Height = 30,
            Background = Brushes.Transparent,
            BorderThickness = new Thickness(0),
            Cursor = new Cursor(StandardCursorType.Hand),
            Content = new AuroraVectorIcon { Kind = AuroraIconKind.WindowClose, Size = 13 }
        };
        closeBtn.Click += (_, _) => CloseRequested?.Invoke();
        header.Children.Add(closeBtn);
        Grid.SetColumn(closeBtn, 2);
        mainGrid.Children.Add(header);

        _tabBar = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 0, 0, 12) };
        AddTabHeader(0, AuroraIconKind.InfoCrystal, GcwLoc.T("RomDetailsTabInfo"));
        AddTabHeader(1, AuroraIconKind.CheatMatrix, GcwLoc.T("InspectorBtnCheats"));
        AddTabHeader(2, AuroraIconKind.TrophyCrown, GcwLoc.T("RomDetailsTabAchievements"));
        AddTabHeader(3, AuroraIconKind.SaveSlotRibbon, GcwLoc.T("RomDetailsTabSaves"));
        AddTabHeader(4, AuroraIconKind.SettingsCore, GcwLoc.T("NavSettings"));
        mainGrid.Children.Add(_tabBar);
        Grid.SetRow(_tabBar, 1);

        _tabContent = new ContentControl();
        mainGrid.Children.Add(_tabContent);
        Grid.SetRow(_tabContent, 2);

        Content = mainGrid;

        GcwLoc.LanguageChanged += _ => Dispatcher.UIThread.Post(() =>
        {
            if (_tabLabels.Count >= 5)
            {
                _tabLabels[0].Text = GcwLoc.T("RomDetailsTabInfo");
                _tabLabels[1].Text = GcwLoc.T("InspectorBtnCheats");
                _tabLabels[2].Text = GcwLoc.T("RomDetailsTabAchievements");
                _tabLabels[3].Text = GcwLoc.T("RomDetailsTabSaves");
                _tabLabels[4].Text = GcwLoc.T("NavSettings");
            }
            LoadTab(_selectedTab);
        });

        StormThemeBrushes.BindTheme(this, () =>
        {
            _headerTitle.Foreground = StormThemeBrushes.Accent;
            LoadTab(_selectedTab);
        });
        LoadTab(_selectedTab);
    }

    private void AddTabHeader(int idx, AuroraIconKind icon, string title)
    {
        var btn = new Border
        {
            Height = 32,
            Margin = new Thickness(0, 0, 6, 4),
            Padding = new Thickness(10, 4),
            CornerRadius = new CornerRadius(8),
            BorderThickness = new Thickness(1),
            Cursor = new Cursor(StandardCursorType.Hand)
        };
        var s = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        s.Children.Add(new AuroraVectorIcon { Kind = icon, Size = 14, VerticalAlignment = VerticalAlignment.Center });
        var lbl = new TextBlock { Text = title, FontSize = 11.5, FontWeight = FontWeight.Medium, VerticalAlignment = VerticalAlignment.Center };
        _tabLabels.Add(lbl);
        s.Children.Add(lbl);
        btn.Child = s;
        btn.PointerPressed += (_, _) =>
        {
            AuroraTactileFeedbackService.Instance.PlayClick();
            LoadTab(idx);
        };
        StormTooltipHelper.Apply(btn, title);
        _tabBar.Children.Add(btn);
    }

    private void LoadTab(int index)
    {
        _selectedTab = index;
        var accent = StormThemeBrushes.AccentPrimaryColor;

        for (int i = 0; i < _tabBar.Children.Count; i++)
        {
            if (_tabBar.Children[i] is Border b)
            {
                bool sel = i == index;
                b.Background = sel ? StormThemeBrushes.HoverSurface : Brushes.Transparent;
                b.BorderBrush = sel ? new SolidColorBrush(accent) : StormThemeBrushes.SubtleBorder;
                if (b.Child is StackPanel sp && sp.Children.Count > 1 && sp.Children[1] is TextBlock tb)
                {
                    tb.Foreground = sel ? StormThemeBrushes.PrimaryText : StormThemeBrushes.BodyText;
                }
            }
        }

        var scroll = new ScrollViewer { Padding = new Thickness(0, 0, 8, 0) };
        var stack = new StackPanel { Spacing = 8 };
        switch (index)
        {
            case 0: BuildInfoTab(stack); break;
            case 1: BuildCheatsTab(stack); break;
            case 2: BuildAchievementsTab(stack); break;
            case 3: BuildSavesTab(stack); break;
            case 4: BuildConfigTab(stack); break;
        }
        scroll.Content = stack;
        _tabContent.Content = scroll;
    }

    private void BuildInfoTab(StackPanel stack)
    {
        string sourceName = !string.IsNullOrWhiteSpace(_rom.FileName) ? _rom.FileName : _rom.FilePath;
        string ext = Path.GetExtension(sourceName).ToUpperInvariant();
        if (string.IsNullOrWhiteSpace(ext)) ext = "-";

        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldTitle"), _rom.GetCleanTitleBeforeYear()));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldFile"), _rom.FilePath));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldExtension"), ext));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldPlatform"), _rom.PlatformShortName));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldHeader"), string.IsNullOrWhiteSpace(_rom.Title) ? "-" : _rom.Title));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldCode"), string.IsNullOrWhiteSpace(_rom.GameCode) ? "-" : _rom.GameCode));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldRegion"), GcwLoc.LocalizeRegion(_rom.Region)));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldSize"), $"{BentoRomCard.FormatRomSize(_rom.RomSize)} ({_rom.RomSize} {GcwLoc.T("UnitBytes")})"));
        stack.Children.Add(CreateMetaRow("CRC32:", _rom.Crc32Hex));
        stack.Children.Add(CreateMetaRow("MD5:", _rom.Md5));

        string raHash = !string.IsNullOrWhiteSpace(_rom.RaHash)
            ? _rom.RaHash
            : StormGcwUiState.Instance.RetroAchievements.ComputeRomHash(_rom.FilePath, _rom.Platform);
        _rom.RaHash = raHash;
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldRaHash"), string.IsNullOrWhiteSpace(raHash) ? "-" : raHash));

        var badges = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 6, 0, 0) };
        badges.Children.Add(BentoRomCard.CreateTagBadge(_rom.PlatformShortName, BentoRomCard.GetPlatformBadgeColor(_rom.Platform), true));
        BentoRomCard.AddHardwareBadges(badges, _rom.HardwareFlags);
        if (badges.Children.Count > 0) stack.Children.Add(badges);

        var sgwUpdate = StormGcwUiState.Instance.GetUpdateForRom(_rom);
        if (sgwUpdate != null)
        {
            var updCard = new Border
            {
                Margin = new Thickness(0, 8, 0, 0),
                Padding = new Thickness(12, 10),
                CornerRadius = new CornerRadius(10),
                Background = new SolidColorBrush(Color.FromArgb(30, 16, 185, 129)),
                BorderBrush = new SolidColorBrush(Color.Parse("#10B981")),
                BorderThickness = new Thickness(1)
            };
            var updStack = new StackPanel { Spacing = 6 };
            updStack.Children.Add(new TextBlock
            {
                Text = $"{sgwUpdate.RemoteGame.Title} ({sgwUpdate.LocalVersion} -> {sgwUpdate.RemoteVersion})",
                FontSize = 12,
                FontWeight = FontWeight.Bold,
                Foreground = StormThemeBrushes.PrimaryText,
                TextWrapping = TextWrapping.Wrap
            });
            updStack.Children.Add(new TextBlock
            {
                Text = GcwLoc.T("SgwSaveMigrationNote"),
                FontSize = 11,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            });
            var updBtnLabel = new TextBlock
            {
                Text = GcwLoc.T("BtnUpdateFromSgw"),
                FontSize = 12,
                FontWeight = FontWeight.Bold,
                Foreground = Brushes.White,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center
            };
            var updBtn = new AuroraVolumetricButton
            {
                IsHero = true,
                Height = 36,
                HorizontalAlignment = HorizontalAlignment.Stretch,
                Content = updBtnLabel
            };
            updBtn.Click += async (_, _) =>
            {
                updBtn.IsEnabled = false;
                var progress = new Progress<SgwDownloadProgress>(p =>
                {
                    Avalonia.Threading.Dispatcher.UIThread.Post(() =>
                    {
                        if (p.TotalBytes > 1)
                        {
                            int pct = (int)Math.Clamp((double)p.DownloadedBytes * 100.0 / p.TotalBytes, 0.0, 100.0);
                            updBtnLabel.Text = $"{pct}%";
                        }
                        else if (!string.IsNullOrWhiteSpace(p.StatusText))
                        {
                            updBtnLabel.Text = p.StatusText;
                        }
                    });
                });
                var res = await StormGcwUiState.Instance.DownloadCatalogGameAsync(sgwUpdate.RemoteGame, _rom, progress);
                Avalonia.Threading.Dispatcher.UIThread.Post(() =>
                {
                    if (res.Success)
                    {
                        CloseRequested?.Invoke();
                    }
                    else
                    {
                        updBtn.IsEnabled = true;
                        updBtnLabel.Text = GcwLoc.T("BtnUpdateFromSgw");
                        if (!string.IsNullOrWhiteSpace(res.ErrorMessage))
                        {
                            StormGcwUiState.Instance.NotifyStatus(res.ErrorMessage);
                        }
                    }
                });
            };
            updStack.Children.Add(updBtn);
            updCard.Child = updStack;
            stack.Children.Add(updCard);
        }

        if (!_rom.IsCloudSgw)
        {
            var deleteBtn = new AuroraVolumetricButton
            {
                Height = 34,
                Padding = new Thickness(14, 0),
                Margin = new Thickness(0, 8, 0, 0),
                HorizontalAlignment = HorizontalAlignment.Left
            };
            deleteBtn.Content = new TextBlock
            {
                Text = GcwLoc.T("CtxDeleteGame"),
                FontSize = 11.5,
                FontWeight = FontWeight.Bold,
                Foreground = new SolidColorBrush(Color.Parse("#EF4444")),
                VerticalAlignment = VerticalAlignment.Center
            };
            deleteBtn.Click += (_, _) =>
            {
                CloseRequested?.Invoke();
                StormGcwUiState.Instance.RequestDeleteRomConfirm(_rom);
            };
            stack.Children.Add(deleteBtn);
        }
    }

    private void BuildCheatsTab(StackPanel stack)
    {
        bool cheatsBlocked = StormGcwUiState.Instance.IsEmulationActive && StormGcwUiState.Instance.Emulator.IsHardcoreMode;
        if (cheatsBlocked)
        {
            stack.Children.Add(new Border
            {
                Padding = new Thickness(10, 7),
                CornerRadius = new CornerRadius(8),
                Background = new SolidColorBrush(Color.FromArgb(40, 250, 204, 21)),
                BorderBrush = new SolidColorBrush(Color.Parse("#FACC15")),
                BorderThickness = new Thickness(1),
                Child = new TextBlock
                {
                    Text = GcwLoc.T("CheatsHardcoreLocked"),
                    FontSize = 11.5,
                    FontWeight = FontWeight.SemiBold,
                    Foreground = StormThemeBrushes.PrimaryText,
                    TextWrapping = TextWrapping.Wrap
                }
            });
        }

        string romKey = !string.IsNullOrWhiteSpace(_rom.FileName) ? _rom.FileName : _rom.GameCode;
        var cheats = StormGcwUiState.Instance.Cheats;
        cheats.LoadCheatsForRom(romKey);

        var listPanel = new StackPanel { Spacing = 6, IsEnabled = !cheatsBlocked };
        void RebuildList()
        {
            listPanel.Children.Clear();
            var list = cheats.Cheats;
            if (list.Count == 0)
            {
                listPanel.Children.Add(new TextBlock { Text = GcwLoc.T("CheatsNoneAdded"), FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText });
                return;
            }

            for (int i = 0; i < list.Count; i++)
            {
                int idx = i;
                var item = list[idx];
                var row = new Border
                {
                    Padding = new Thickness(10, 6),
                    CornerRadius = new CornerRadius(8),
                    Background = StormThemeBrushes.RowSurface,
                    BorderBrush = StormThemeBrushes.SubtleBorder,
                    BorderThickness = new Thickness(1)
                };
                var rg = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
                var cb = new AuroraNeonCheckBox { Label = $"{item.Name} ({item.Code})", IsChecked = item.Enabled };
                cb.IsCheckedChanged += (_, _) =>
                {
                    cheats.ToggleCheat(idx, romKey);
                    StormGcwUiState.Instance.ApplyLiveCheats();
                };
                rg.Children.Add(cb);

                var del = new Button { Width = 28, Height = 28, Background = Brushes.Transparent, BorderThickness = new Thickness(0), Cursor = new Cursor(StandardCursorType.Hand), Content = new AuroraVectorIcon { Kind = AuroraIconKind.TrashClean, Size = 13 } };
                del.Click += (_, _) =>
                {
                    cheats.RemoveCheat(idx, romKey);
                    StormGcwUiState.Instance.ApplyLiveCheats();
                    RebuildList();
                };
                rg.Children.Add(del);
                Grid.SetColumn(del, 1);

                row.Child = rg;
                listPanel.Children.Add(row);
            }
        }
        RebuildList();
        stack.Children.Add(listPanel);

        var nameBox = new TextBox { PlaceholderText = GcwLoc.T("CheatNamePlaceholder"), Height = 32, IsEnabled = !cheatsBlocked };
        var codeBox = new TextBox { PlaceholderText = GcwLoc.T("CheatCodePlaceholder"), Height = 68, AcceptsReturn = true, TextWrapping = TextWrapping.Wrap, FontFamily = new Avalonia.Media.FontFamily("Consolas, monospace"), IsEnabled = !cheatsBlocked };
        var statusMsg = new TextBlock { FontSize = 11, Foreground = StormThemeBrushes.AccentSecondary, TextWrapping = TextWrapping.Wrap };
        var addBtn = new AuroraVolumetricButton { Height = 32, Width = 180, HorizontalAlignment = HorizontalAlignment.Left, IsEnabled = !cheatsBlocked };
        addBtn.Content = new TextBlock { Text = GcwLoc.T("BtnAddCheatCode"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        addBtn.Click += (_, _) =>
        {
            string n = (nameBox.Text ?? string.Empty).Trim();
            string c = (codeBox.Text ?? string.Empty).Trim();
            if (string.IsNullOrWhiteSpace(n) || string.IsNullOrWhiteSpace(c))
            {
                statusMsg.Text = GcwLoc.T("CheatValidationEmpty");
                return;
            }
            cheats.AddCheat(new GcwCheatEntry { Name = n, Code = c, Enabled = true }, romKey);
            StormGcwUiState.Instance.ApplyLiveCheats();
            nameBox.Text = string.Empty;
            codeBox.Text = string.Empty;
            statusMsg.Text = string.Empty;
            RebuildList();
        };
        var addToCodeBtn = new AuroraVolumetricButton { Height = 32, MinWidth = 150, Padding = new Thickness(12, 0), Margin = new Thickness(0, 0, 8, 0), HorizontalAlignment = HorizontalAlignment.Left, IsEnabled = !cheatsBlocked };
        addToCodeBtn.Content = new TextBlock { Text = GcwLoc.T("BtnAddToCheatCode"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        addToCodeBtn.Click += (_, _) =>
        {
            string cur = codeBox.Text ?? string.Empty;
            string next = (cur.Length == 0 || cur.EndsWith("\n")) ? cur : cur + Environment.NewLine;
            codeBox.Text = next;
            codeBox.CaretIndex = next.Length;
            codeBox.Focus();
        };
        var btnRowCheats = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 0 };
        btnRowCheats.Children.Add(addToCodeBtn);
        btnRowCheats.Children.Add(addBtn);
        stack.Children.Add(nameBox);
        stack.Children.Add(codeBox);
        stack.Children.Add(btnRowCheats);
        stack.Children.Add(statusMsg);
    }

    private void BuildAchievementsTab(StackPanel stack)
    {
        var ra = StormGcwUiState.Instance.RetroAchievements;
        string raHash = !string.IsNullOrWhiteSpace(_rom.RaHash)
            ? _rom.RaHash
            : ra.ComputeRomHash(_rom.FilePath, _rom.Platform);
        _rom.RaHash = raHash;

        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomDetailsRaAccountRow"), ra.IsLoggedIn ? ra.Username : GcwLoc.T("RaUiNotConnected")));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldRaHash"), string.IsNullOrWhiteSpace(raHash) ? "-" : raHash));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomDetailsRaModeRow"), ra.IsHardcoreMode ? GcwLoc.T("RaBadgeHardcore") : GcwLoc.T("RaBadgeCasual")));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomDetailsRaRichPresenceRow"), ra.IsRichPresenceEnabled ? GcwLoc.T("CommonEnabled") : GcwLoc.T("CommonDisabled")));

        var statusLabel = new TextBlock { FontSize = 11.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        var btnRow = new WrapPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 4, 0, 2) };

        var loadBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(12, 0), Margin = new Thickness(0, 0, 8, 4) };
        loadBtn.Content = new TextBlock { Text = GcwLoc.T("RomDetailsRaLoadBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
        loadBtn.Click += async (_, _) =>
        {
            if (!ra.IsLoggedIn)
            {
                statusLabel.Text = GcwLoc.T("RaUiSignInFirst");
                return;
            }
            if (string.IsNullOrWhiteSpace(raHash))
            {
                statusLabel.Text = GcwLoc.Format("RaUiNoSetHashFmt", _rom.GetCleanTitleBeforeYear(), "-");
                return;
            }
            loadBtn.IsEnabled = false;
            var fetched = await ra.FetchGameSessionAsync(raHash);
            Dispatcher.UIThread.Post(() =>
            {
                loadBtn.IsEnabled = true;
                if (fetched != null)
                {
                    _raModalSession = fetched;
                    LoadTab(2);
                }
                else
                {
                    statusLabel.Text = GcwLoc.Format("RaUiNoSetHashFmt", _rom.GetCleanTitleBeforeYear(), raHash);
                }
            });
        };
        btnRow.Children.Add(loadBtn);

        var openHubBtn = new AuroraVolumetricButton { Height = 32, Padding = new Thickness(12, 0), Margin = new Thickness(0, 0, 0, 4) };
        openHubBtn.Content = new TextBlock { Text = GcwLoc.T("RomDetailsRaOpenHubBtn"), FontSize = 11.5, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.Accent, VerticalAlignment = VerticalAlignment.Center };
        openHubBtn.Click += (_, _) =>
        {
            CloseRequested?.Invoke();
            StormGcwUiState.Instance.SetNavSection(NavSectionKind.Achievements);
        };
        btnRow.Children.Add(openHubBtn);
        stack.Children.Add(btnRow);
        stack.Children.Add(statusLabel);

        var session = (_raModalSession != null && string.Equals(_raModalSession.GameHash, raHash, StringComparison.OrdinalIgnoreCase))
            ? _raModalSession
            : (ra.ActiveSession != null && (string.Equals(ra.ActiveSession.GameHash, raHash, StringComparison.OrdinalIgnoreCase) || (_rom.RaGameId > 0 && ra.ActiveSession.GameId == _rom.RaGameId))
                ? ra.ActiveSession
                : null);

        if (session == null)
        {
            stack.Children.Add(new TextBlock
            {
                Text = GcwLoc.T("RomDetailsRaNoSessionHint"),
                FontSize = 11.5,
                Foreground = StormThemeBrushes.SecondaryText,
                TextWrapping = TextWrapping.Wrap
            });
            return;
        }

        stack.Children.Add(new TextBlock
        {
            Text = $"{session.GameTitle}  |  {GcwLoc.Format("RomDetailsRaSummaryFmt", session.UnlockedCount, session.TotalCount, session.EarnedPoints, session.TotalPoints)}",
            FontSize = 12,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.Accent,
            TextWrapping = TextWrapping.Wrap
        });

        int softUnlocked = session.Achievements.Count(a => a.Unlocked || a.UnlockedHardcore);
        int softPoints = session.Achievements.Where(a => a.Unlocked || a.UnlockedHardcore).Sum(a => a.Points);
        int hardUnlocked = session.Achievements.Count(a => a.UnlockedHardcore);
        int hardPoints2x = session.Achievements.Where(a => a.UnlockedHardcore).Sum(a => a.Points) * 2;
        int totalPoints2x = session.TotalPoints * 2;

        var metricsGrid = new Grid
        {
            ColumnDefinitions = new ColumnDefinitions("*,*"),
            ColumnSpacing = 10,
            Margin = new Thickness(0, 2, 0, 2)
        };
        metricsGrid.Children.Add(CreateDualMetricCard(
            GcwLoc.T("RaMetricSoftcore"),
            $"{softUnlocked}/{session.TotalCount} | {softPoints}/{session.TotalPoints} {GcwLoc.T("UnitPts")}",
            Color.Parse("#38BDF8")));
        var hardCard = CreateDualMetricCard(
            GcwLoc.T("RaMetricHardcore2x"),
            $"{hardUnlocked}/{session.TotalCount} | {hardPoints2x}/{totalPoints2x} {GcwLoc.T("UnitPts")}",
            Color.Parse("#FBBF24"));
        Grid.SetColumn(hardCard, 1);
        metricsGrid.Children.Add(hardCard);
        stack.Children.Add(metricsGrid);

        stack.Children.Add(new ProgressBar
        {
            Minimum = 0,
            Maximum = Math.Max(1, session.TotalCount),
            Value = session.UnlockedCount,
            Height = 7,
            CornerRadius = new CornerRadius(4)
        });

        Color amber = StormThemeBrushes.IsDark ? Color.Parse("#FACC15") : Color.Parse("#B45309");
        foreach (var ach in session.Achievements)
        {
            bool earned = ach.Unlocked || ach.UnlockedHardcore;
            Color badgeColor = ach.UnlockedHardcore ? amber : (ach.Unlocked ? Color.Parse("#10B981") : Color.Parse("#38BDF8"));
            var row = new Border
            {
                Padding = new Thickness(10, 7),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = new SolidColorBrush(Color.FromArgb(earned ? (byte)190 : (byte)70, badgeColor.R, badgeColor.G, badgeColor.B)),
                BorderThickness = new Thickness(1)
            };
            var g = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 10 };
            var col = new StackPanel { Spacing = 2 };
            col.Children.Add(new TextBlock { Text = ach.Title, FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, TextWrapping = TextWrapping.Wrap });
            col.Children.Add(new TextBlock { Text = ach.Description, FontSize = 10.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap });
            g.Children.Add(col);

            var right = new StackPanel { Spacing = 2, HorizontalAlignment = HorizontalAlignment.Right, VerticalAlignment = VerticalAlignment.Center };
            right.Children.Add(new TextBlock { Text = $"{ach.Points} {GcwLoc.T("UnitPts")}", FontSize = 11, FontWeight = FontWeight.Bold, Foreground = new SolidColorBrush(amber), HorizontalAlignment = HorizontalAlignment.Right });
            right.Children.Add(new TextBlock { Text = ach.UnlockedHardcore ? GcwLoc.T("RaBadgeHardcore") : (ach.Unlocked ? GcwLoc.T("RaBadgeCasual") : GcwLoc.T("RaBadgeLocked")), FontSize = 9, FontWeight = FontWeight.Bold, Foreground = new SolidColorBrush(badgeColor), HorizontalAlignment = HorizontalAlignment.Right });
            g.Children.Add(right);
            Grid.SetColumn(right, 1);

            row.Child = g;
            stack.Children.Add(row);
        }
    }

    private void BuildSavesTab(StackPanel stack)
    {
        string key = !string.IsNullOrWhiteSpace(_rom.FileName) ? _rom.FileName : _rom.GameCode;
        string savPath = StormGcwPaths.GetSaveFilePath(key);
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldSavSave"), savPath));
        stack.Children.Add(CreateMetaRow(GcwLoc.T("RomFieldSavSize"), File.Exists(savPath) ? $"{new FileInfo(savPath).Length / 1024.0:0.1} {GcwLoc.T("UnitKb")}" : GcwLoc.T("RomSavNotCreated")));

        for (int i = 0; i < 10; i++)
        {
            int slot = i;
            string slotPath = StormGcwPaths.GetSaveStateFilePath(key, slot);
            string thumbPath = StormGcwPaths.GetSaveStateThumbnailPath(key, slot);
            bool exists = File.Exists(slotPath);
            var row = new Border
            {
                Padding = new Thickness(10, 6),
                CornerRadius = new CornerRadius(8),
                Background = StormThemeBrushes.RowSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1)
            };
            var g = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,78,*,Auto"), ColumnSpacing = 10 };

            var thumbBox = new Border
            {
                Width = 64,
                Height = 42,
                CornerRadius = new CornerRadius(6),
                Background = StormThemeBrushes.CardSurface,
                BorderBrush = StormThemeBrushes.SubtleBorder,
                BorderThickness = new Thickness(1),
                ClipToBounds = true,
                Child = new Image
                {
                    Stretch = Stretch.Uniform,
                    Source = File.Exists(thumbPath) ? BitmapHelper.LoadBitmapCached(thumbPath) : null
                }
            };
            g.Children.Add(thumbBox);

            var slotLbl = new TextBlock { Text = GcwLoc.Format("SlotNumberFmt", slot + 1), FontSize = 11.5, FontWeight = FontWeight.Bold, Foreground = StormThemeBrushes.PrimaryText, VerticalAlignment = VerticalAlignment.Center };
            g.Children.Add(slotLbl);
            Grid.SetColumn(slotLbl, 1);

            var dt = new TextBlock
            {
                Text = exists ? $"{new FileInfo(slotPath).Length / 1024.0:0.1} {GcwLoc.T("UnitKb")} | {File.GetLastWriteTime(slotPath):dd.MM.yyyy HH:mm}" : GcwLoc.T("SlotEmptyLabel"),
                FontSize = 11,
                Foreground = StormThemeBrushes.SecondaryText,
                VerticalAlignment = VerticalAlignment.Center,
                TextTrimming = TextTrimming.CharacterEllipsis
            };
            g.Children.Add(dt);
            Grid.SetColumn(dt, 2);

            if (exists)
            {
                var delBtn = new Button { Width = 28, Height = 28, Background = Brushes.Transparent, BorderThickness = new Thickness(0), Cursor = new Cursor(StandardCursorType.Hand), Content = new AuroraVectorIcon { Kind = AuroraIconKind.TrashClean, Size = 13 } };
                delBtn.Click += (_, _) =>
                {
                    try { File.Delete(slotPath); } catch { }
                    try { if (File.Exists(thumbPath)) File.Delete(thumbPath); } catch { }
                    LoadTab(3);
                };
                g.Children.Add(delBtn);
                Grid.SetColumn(delBtn, 3);
            }
            row.Child = g;
            stack.Children.Add(row);
        }
    }

    private static Border CreateDualMetricCard(string label, string value, Color accent)
    {
        var sp = new StackPanel { Spacing = 2 };
        sp.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 10,
            FontWeight = FontWeight.Bold,
            Foreground = new SolidColorBrush(accent)
        });
        sp.Children.Add(new TextBlock
        {
            Text = value,
            FontSize = 11.5,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.PrimaryText,
            TextTrimming = TextTrimming.CharacterEllipsis
        });
        return new Border
        {
            Padding = new Thickness(10, 7),
            CornerRadius = new CornerRadius(8),
            Background = StormThemeBrushes.BadgeFill(accent),
            BorderBrush = StormThemeBrushes.BadgeBorder(accent),
            BorderThickness = new Thickness(1),
            Child = sp
        };
    }

    private static Grid CreateMetaRow(string label, string val)
    {
        var g = new Grid { ColumnDefinitions = new ColumnDefinitions("190,*"), Margin = new Thickness(0, 2) };
        g.Children.Add(new TextBlock { Text = label, FontSize = 11, Foreground = StormThemeBrushes.SecondaryText });
        var vt = new TextBlock { Text = val, FontSize = 11, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText, TextTrimming = TextTrimming.CharacterEllipsis };
        g.Children.Add(vt);
        Grid.SetColumn(vt, 1);
        StormTooltipHelper.Apply(g, $"{label} {val}");
        return g;
    }

    private void BuildConfigTab(StackPanel stack)
    {
        var ui = StormGcwUiState.Instance;
        StormVideoFilter? pendingFilter = _rom.OverrideVideoFilter;
        GcwScaleMode? pendingScale = _rom.OverrideScaleMode;
        float? pendingFf = _rom.OverrideFastForwardMultiplier;
        bool? pendingRewind = _rom.OverrideRewindEnabled;

        stack.Children.Add(new TextBlock
        {
            Text = GcwLoc.T("NavSettings"),
            FontSize = 13,
            FontWeight = FontWeight.Bold,
            Foreground = StormThemeBrushes.PrimaryText
        });
        stack.Children.Add(new TextBlock
        {
            Text = _rom.GetCleanTitleBeforeYear(),
            FontSize = 11,
            Foreground = StormThemeBrushes.SecondaryText,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 0, 6)
        });

        string globalLbl = $"{GcwLoc.T("NavSettings")} - {GcwLoc.T("SetHwAuto")}";

        ComboBox AddComboRow(string label, string[] items, int selectedIdx, Action<int> onPick, TextBlock? liveDesc = null, string? tip = null)
        {
            var rowStack = new StackPanel { Spacing = 3, Margin = new Thickness(0, 2) };
            var g = new Grid { ColumnDefinitions = new ColumnDefinitions("200,*"), ColumnSpacing = 8 };
            g.Children.Add(new TextBlock
            {
                Text = label,
                FontSize = 11.5,
                Foreground = StormThemeBrushes.SecondaryText,
                VerticalAlignment = VerticalAlignment.Center,
                TextWrapping = TextWrapping.Wrap
            });
            var cb = new ComboBox
            {
                ItemsSource = items,
                SelectedIndex = Math.Clamp(selectedIdx, 0, Math.Max(0, items.Length - 1)),
                HorizontalAlignment = HorizontalAlignment.Stretch,
                FontSize = 11.5
            };
            cb.SelectionChanged += (_, _) =>
            {
                if (cb.SelectedIndex >= 0) onPick(cb.SelectedIndex);
            };
            StormTooltipHelper.Apply(cb, tip ?? label, revealOnFocus: true);
            g.Children.Add(cb);
            Grid.SetColumn(cb, 1);
            rowStack.Children.Add(g);
            if (liveDesc != null)
            {
                liveDesc.Margin = new Thickness(208, 0, 0, 2);
                rowStack.Children.Add(liveDesc);
            }
            stack.Children.Add(rowStack);
            return cb;
        }

        string[] filterNames =
        [
            globalLbl,
            GcwLoc.T("FilterNearest"),
            GcwLoc.T("FilterBilinear"),
            GcwLoc.T("FilterLcdGrid"),
            GcwLoc.T("FilterRgbSubpixel"),
            GcwLoc.T("FilterXbrzLite"),
            GcwLoc.T("FilterCrtScanlines"),
            GcwLoc.T("FilterSharpBilinear"),
            GcwLoc.T("FilterFsr1"),
            GcwLoc.T("FilterFsr3")
        ];
        string[] filterDescs =
        [
            string.Empty,
            GcwLoc.T("FilterNearestDesc"),
            GcwLoc.T("FilterBilinearDesc"),
            GcwLoc.T("FilterLcdGridDesc"),
            GcwLoc.T("FilterRgbSubpixelDesc"),
            GcwLoc.T("FilterXbrzLiteDesc"),
            GcwLoc.T("FilterCrtScanlinesDesc"),
            GcwLoc.T("FilterSharpBilinearDesc"),
            GcwLoc.T("FilterFsr1Desc"),
            GcwLoc.T("FilterFsr3Desc")
        ];
        var filterDescLbl = new TextBlock { FontSize = 10.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        int filterIdx = pendingFilter.HasValue ? (int)pendingFilter.Value + 1 : 0;
        filterDescLbl.Text = filterDescs[Math.Clamp(filterIdx, 0, filterDescs.Length - 1)];
        filterDescLbl.IsVisible = !string.IsNullOrEmpty(filterDescLbl.Text);
        ComboBox? filterCb = null;
        filterCb = AddComboRow(GcwLoc.T("SetVideoFilterLabel"), filterNames, filterIdx, idx =>
        {
            pendingFilter = idx == 0 ? null : (StormVideoFilter)(idx - 1);
            string desc = filterDescs[Math.Clamp(idx, 0, filterDescs.Length - 1)];
            filterDescLbl.Text = desc;
            filterDescLbl.IsVisible = !string.IsNullOrEmpty(desc);
            if (filterCb != null) StormTooltipHelper.Apply(filterCb, string.IsNullOrEmpty(desc) ? GcwLoc.T("SetVideoFilterLabel") : desc);
        }, filterDescLbl, string.IsNullOrEmpty(filterDescLbl.Text) ? GcwLoc.T("SetVideoFilterLabel") : filterDescLbl.Text);

        string[] aspectNames =
        [
            globalLbl,
            GcwLoc.T("SetAspectKeep"),
            GcwLoc.T("SetAspectInt"),
            GcwLoc.T("SetAspectStretch")
        ];
        string[] aspectDescs =
        [
            string.Empty,
            GcwLoc.T("SetAspectKeepDesc"),
            GcwLoc.T("SetAspectIntDesc"),
            GcwLoc.T("SetAspectStretchDesc")
        ];
        var aspectDescLbl = new TextBlock { FontSize = 10.5, Foreground = StormThemeBrushes.SecondaryText, TextWrapping = TextWrapping.Wrap };
        int aspectIdx = pendingScale.HasValue ? (int)pendingScale.Value + 1 : 0;
        aspectDescLbl.Text = aspectDescs[Math.Clamp(aspectIdx, 0, aspectDescs.Length - 1)];
        aspectDescLbl.IsVisible = !string.IsNullOrEmpty(aspectDescLbl.Text);
        ComboBox? aspectCb = null;
        aspectCb = AddComboRow(GcwLoc.T("SetAspectModeLabel"), aspectNames, aspectIdx, idx =>
        {
            pendingScale = idx == 0 ? null : (GcwScaleMode)(idx - 1);
            string desc = aspectDescs[Math.Clamp(idx, 0, aspectDescs.Length - 1)];
            aspectDescLbl.Text = desc;
            aspectDescLbl.IsVisible = !string.IsNullOrEmpty(desc);
            if (aspectCb != null) StormTooltipHelper.Apply(aspectCb, string.IsNullOrEmpty(desc) ? GcwLoc.T("SetAspectModeLabel") : desc);
        }, aspectDescLbl, string.IsNullOrEmpty(aspectDescLbl.Text) ? GcwLoc.T("SetAspectModeLabel") : aspectDescLbl.Text);

        float[] ffVals = [1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 8.0f];
        string[] ffNames = [globalLbl, "1.5x", "2.0x", "3.0x", "4.0x", "6.0x", "8.0x"];
        int ffIdx = 0;
        if (pendingFf.HasValue)
        {
            int best = 0;
            float bestDiff = float.MaxValue;
            for (int i = 0; i < ffVals.Length; i++)
            {
                float d = Math.Abs(ffVals[i] - pendingFf.Value);
                if (d < bestDiff) { bestDiff = d; best = i; }
            }
            ffIdx = best + 1;
        }
        AddComboRow(GcwLoc.T("SetFastForwardLabel"), ffNames, ffIdx, idx =>
        {
            pendingFf = idx == 0 ? null : ffVals[Math.Clamp(idx - 1, 0, ffVals.Length - 1)];
        }, tip: GcwLoc.T("SetFastForwardLabel"));

        string[] rwNames = [globalLbl, GcwLoc.T("CommonEnabled"), GcwLoc.T("CommonDisabled")];
        int rwIdx = pendingRewind.HasValue ? (pendingRewind.Value ? 1 : 2) : 0;
        AddComboRow(GcwLoc.T("SetRewindEnable"), rwNames, rwIdx, idx =>
        {
            pendingRewind = idx == 0 ? null : (idx == 1);
        }, tip: GcwLoc.T("SetRewindEnable"));

        var btnRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Margin = new Thickness(0, 12, 0, 4) };
        var saveBtn = new AuroraVolumetricButton
        {
            IsHero = true,
            Height = 34,
            Padding = new Thickness(16, 4),
            Content = new TextBlock { Text = GcwLoc.T("SaveSettingsBtn"), FontSize = 12, FontWeight = FontWeight.Bold, Foreground = Brushes.White }
        };
        StormTooltipHelper.Apply(saveBtn, GcwLoc.T("SaveSettingsBtn"), revealOnFocus: true);
        saveBtn.Click += (_, _) =>
        {
            _rom.OverrideVideoFilter = pendingFilter;
            _rom.OverrideScaleMode = pendingScale;
            _rom.OverrideFastForwardMultiplier = pendingFf;
            _rom.OverrideRewindEnabled = pendingRewind;
            ui.Library.PersistCache();
            if (ui.IsEmulationActive && ui.Emulator.ActiveRom == _rom)
            {
                ui.Emulator.ApplySettings(ui.Settings, ui.Emulator.IsHardcoreMode);
            }
            ui.NotifyStatus(GcwLoc.T("SettingsSavedMsg"));
        };
        var resetBtn = new AuroraVolumetricButton
        {
            Height = 34,
            Padding = new Thickness(14, 4),
            Content = new TextBlock { Text = GcwLoc.T("SetResetKeysDefaultBtn"), FontSize = 12, FontWeight = FontWeight.SemiBold, Foreground = StormThemeBrushes.PrimaryText }
        };
        StormTooltipHelper.Apply(resetBtn, GcwLoc.T("SetResetKeysDefaultBtn"), revealOnFocus: true);
        resetBtn.Click += (_, _) =>
        {
            _rom.OverrideVideoFilter = null;
            _rom.OverrideScaleMode = null;
            _rom.OverrideFastForwardMultiplier = null;
            _rom.OverrideRewindEnabled = null;
            ui.Library.PersistCache();
            if (ui.IsEmulationActive && ui.Emulator.ActiveRom == _rom)
            {
                ui.Emulator.ApplySettings(ui.Settings, ui.Emulator.IsHardcoreMode);
            }
            ui.NotifyStatus(GcwLoc.T("SettingsSavedMsg"));
            LoadTab(4);
        };
        btnRow.Children.Add(saveBtn);
        btnRow.Children.Add(resetBtn);
        stack.Children.Add(btnRow);
    }
}
