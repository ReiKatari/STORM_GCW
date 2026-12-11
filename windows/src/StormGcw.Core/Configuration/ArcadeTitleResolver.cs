using System;
using System.Collections.Generic;
using System.IO;

namespace StormGcw.Core.Configuration;

public static class ArcadeTitleResolver
{
    private static readonly Dictionary<string, string> s_titles = new(StringComparer.OrdinalIgnoreCase)
    {
        ["fzeroax"] = "F-Zero AX",
        ["fzeroaxm"] = "F-Zero AX Monster Ride",
        ["gekitou"] = "Gekitou Pro Yakyuu",
        ["gpkart"] = "Mario Kart Arcade GP",
        ["mkartag2"] = "Mario Kart Arcade GP 2",
        ["mkartagp"] = "Mario Kart Arcade GP",
        ["vs2002"] = "Virtua Striker 2002",
        ["vs4"] = "Virtua Striker 4",
        ["vs42006"] = "Virtua Striker 4 Ver. 2006",
    };

    public static string? ResolveOrNull(string? fileNameOrStem)
    {
        if (string.IsNullOrWhiteSpace(fileNameOrStem)) return null;
        string stem = Path.GetFileNameWithoutExtension(fileNameOrStem).Trim();
        if (stem.Length == 0) return null;
        if (s_titles.TryGetValue(stem, out string? exact)) return exact;
        int cut = stem.IndexOfAny(['(', '[']);
        if (cut > 0)
        {
            string baseStem = stem[..cut].Trim();
            if (baseStem.Length > 0 && s_titles.TryGetValue(baseStem, out string? mapped)) return mapped;
        }
        return null;
    }
}
