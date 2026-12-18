// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Collections.Concurrent;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Storm.AuroraFluid.Kit.Icons;
using StormGcw.Core.Native;

namespace StormGcw.UI.Common;

public static class StormDropdownIcons
{
    private static readonly ConcurrentDictionary<string, Bitmap?> s_cache = new(StringComparer.OrdinalIgnoreCase);

    public static string IconFileNameFor(StormPlatform? platform) => platform switch
    {
        null or StormPlatform.None => "ic_plat_all.png",
        StormPlatform.GameCube => "ic_plat_gamecube.png",
        StormPlatform.PanasonicQ => "ic_plat_panasonic_q.png",
        StormPlatform.Wii => "ic_plat_wii.png",
        StormPlatform.Triforce => "ic_plat_triforce.png",
        StormPlatform.WiiBased => "ic_plat_wii_based.png",
        _ => "ic_plat_all.png",
    };

    public static string IconFileNameForRegion(string? regionCode) => (regionCode ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "" or "ALL" => "ic_reg_all.png",
        "US" or "USA" or "U" => "ic_reg_usa.png",
        "EU" or "EUR" or "EUROPE" or "E" => "ic_reg_eur.png",
        "JP" or "JPN" or "JAPAN" or "J" => "ic_reg_jpn.png",
        "WW" or "WLD" or "WORLD" or "W" => "ic_reg_ww.png",
        "BR" or "BRA" or "BRAZIL" => "ic_reg_bra.png",
        "KR" or "KOR" or "KOREA" => "ic_reg_kor.png",
        _ => "ic_reg_ww.png",
    };

    public static string IconFileNameForSource(string? sourceOrTeam) => (sourceOrTeam ?? string.Empty).Trim().ToUpperInvariant() switch
    {
        "" or "ALL" => "ic_src_all.png",
        "STORM_TEAM" or "STORM TEAM" => "ic_src_storm_team.png",
        "TRANSLATIONS" => "ic_cat_translations.png",
        "INSTALLED" => "ic_src_installed.png",
        _ => "ic_src_other_team.png",
    };

    public static Bitmap? LoadBitmap(string fileName)
    {
        return s_cache.GetOrAdd(fileName, key =>
        {
            try
            {
                var uri = new Uri($"avares://StormGcw.UI/Assets/Icons/Dropdowns/{key}");
                if (AssetLoader.Exists(uri))
                {
                    using var s = AssetLoader.Open(uri);
                    return new Bitmap(s);
                }
            }
            catch { }

            string disk = Path.Combine(AppContext.BaseDirectory, "assets", "icons", "dropdowns", key);
            if (File.Exists(disk))
            {
                try { return new Bitmap(disk); } catch { }
            }
            return null;
        });
    }

    public static Control BuildOptionContent(string label, string? iconFileName = null, AuroraIconKind? fallbackIcon = null, Color? tint = null)
    {
        var row = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            Spacing = 8,
            VerticalAlignment = VerticalAlignment.Center,
        };
        Bitmap? bmp = !string.IsNullOrWhiteSpace(iconFileName) ? LoadBitmap(iconFileName) : null;
        if (bmp != null)
        {
            row.Children.Add(new Image
            {
                Source = bmp,
                Width = 18,
                Height = 18,
                Stretch = Stretch.Uniform,
                VerticalAlignment = VerticalAlignment.Center,
            });
        }
        else if (fallbackIcon.HasValue)
        {
            row.Children.Add(new AuroraVectorIcon
            {
                Kind = fallbackIcon.Value,
                Size = 15,
                CustomColorOverride = tint.HasValue ? new SolidColorBrush(tint.Value) : null,
                VerticalAlignment = VerticalAlignment.Center,
            });
        }
        row.Children.Add(new TextBlock
        {
            Text = label,
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            VerticalAlignment = VerticalAlignment.Center,
        });
        return row;
    }
}
