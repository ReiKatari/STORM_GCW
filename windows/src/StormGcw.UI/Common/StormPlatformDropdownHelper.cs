// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Collections.Concurrent;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Templates;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Storm.AuroraFluid.Kit.Icons;
using StormGcw.Core.Native;

namespace StormGcw.UI.Common;

public sealed class StormDropdownOptionItem
{
    public string Key { get; init; } = string.Empty;
    public string Label { get; init; } = string.Empty;
    public string? IconFile { get; init; } = "ic_plat_all.png";
    public AuroraIconKind? FallbackIcon { get; init; }
    public Color? FallbackTint { get; init; }
    public Bitmap? IconBitmap => !string.IsNullOrWhiteSpace(IconFile) ? StormPlatformDropdownHelper.LoadIconBitmap(IconFile) : null;
}

public static class StormPlatformDropdownHelper
{
    private static readonly ConcurrentDictionary<string, Bitmap?> s_iconCache = new(StringComparer.OrdinalIgnoreCase);

    public static string GetPlatformIconFile(StormPlatform platform) => StormDropdownIcons.IconFileNameFor(platform);

    public static string GetRegionIconFile(string? regionCode) => StormDropdownIcons.IconFileNameForRegion(regionCode);

    public static string GetSourceTeamIconFile(string? sourceKeyOrTeam) => StormDropdownIcons.IconFileNameForSource(sourceKeyOrTeam);

    public static Bitmap? LoadIconBitmap(string? iconFile)
    {
        if (string.IsNullOrWhiteSpace(iconFile)) return null;
        return s_iconCache.GetOrAdd(iconFile, static name => StormDropdownIcons.LoadBitmap(name));
    }

    public static ComboBox CreateIconDropdown(double minWidth = 220, double maxWidth = 340)
    {
        return new ComboBox
        {
            MinWidth = minWidth,
            MaxWidth = maxWidth,
            Height = 36,
            VerticalAlignment = VerticalAlignment.Center,
            HorizontalAlignment = HorizontalAlignment.Left,
            Cursor = new Cursor(StandardCursorType.Hand),
            ItemTemplate = new FuncDataTemplate<StormDropdownOptionItem>((item, _) => BuildRow(item), supportsRecycling: true)
        };
    }

    private static Control BuildRow(StormDropdownOptionItem? item)
    {
        var row = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 8,
            VerticalAlignment = VerticalAlignment.Center
        };
        if (item?.IconBitmap is { } bmp)
        {
            row.Children.Add(new Image
            {
                Source = bmp,
                Width = 18,
                Height = 18,
                Stretch = Stretch.Uniform,
                VerticalAlignment = VerticalAlignment.Center
            });
        }
        else if (item?.FallbackIcon is { } fk)
        {
            row.Children.Add(new AuroraVectorIcon
            {
                Kind = fk,
                Size = 15,
                CustomColorOverride = item.FallbackTint.HasValue ? new SolidColorBrush(item.FallbackTint.Value) : null,
                VerticalAlignment = VerticalAlignment.Center
            });
        }
        row.Children.Add(new TextBlock
        {
            Text = item?.Label ?? string.Empty,
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            Foreground = StormThemeBrushes.PrimaryText,
            VerticalAlignment = VerticalAlignment.Center,
            TextTrimming = TextTrimming.CharacterEllipsis
        });
        return row;
    }
}
