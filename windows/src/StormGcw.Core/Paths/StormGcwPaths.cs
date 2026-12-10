// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

namespace StormGcw.Core.Paths;

/// <summary>
/// Resolves user data directories for STORM GCW (%APPDATA%\STORM_GCW or portable mode)
/// and ensures bundled BIOS / Dolphin Sys files are extracted.
/// </summary>
public static class StormGcwPaths
{
    private const string AppFolderName = "STORM_GCW";
    private const string PortableMarkerFileName = "portable.txt";

    private static readonly Lazy<string> s_rootDirectory = new(ResolveRootDirectory);
    private static bool s_biosExtracted;

    public static string RootDirectory => s_rootDirectory.Value;
    public static string SettingsFilePath => Path.Combine(RootDirectory, "settings.json");

    public static string RomsDirectory => Path.Combine(RootDirectory, "roms");
    public static string SavesDirectory => Path.Combine(RootDirectory, "saves");
    public static string StatesDirectory => Path.Combine(RootDirectory, "states");
    public static string BiosDirectory => Path.Combine(RootDirectory, "bios");
    public static string DolphinUserDirectory => Path.Combine(RootDirectory, "dolphin_user");
    public static string PatchesDirectory => Path.Combine(RootDirectory, "patches");
    public static string CheatsDirectory => Path.Combine(RootDirectory, "cheats");
    public static string ConfigDirectory => Path.Combine(RootDirectory, "config");
    public static string CacheDirectory => Path.Combine(RootDirectory, "cache");
    public static string CoversDirectory => Path.Combine(CacheDirectory, "covers");
    public static string ScreenshotsDirectory => Path.Combine(RootDirectory, "screenshots");
    public static string LogsDirectory => Path.Combine(RootDirectory, "logs");

    public static string RetroAchievementsQueuePath => Path.Combine(ConfigDirectory, "ra_offline_queue.json");
    public static string LibraryCachePath => Path.Combine(CacheDirectory, "rom_library.json");

    public static void EnsureDirectories()
    {
        try
        {
            Directory.CreateDirectory(RootDirectory);
            Directory.CreateDirectory(RomsDirectory);
            Directory.CreateDirectory(SavesDirectory);
            Directory.CreateDirectory(StatesDirectory);
            Directory.CreateDirectory(BiosDirectory);
            Directory.CreateDirectory(DolphinUserDirectory);
            Directory.CreateDirectory(PatchesDirectory);
            Directory.CreateDirectory(CheatsDirectory);
            Directory.CreateDirectory(ConfigDirectory);
            Directory.CreateDirectory(CacheDirectory);
            Directory.CreateDirectory(CoversDirectory);
            Directory.CreateDirectory(ScreenshotsDirectory);
            Directory.CreateDirectory(LogsDirectory);
            EnsureBundledBiosExtracted();
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"[StormGcwPaths] Warning: Failed to create directories: {ex.Message}");
        }
    }

    public static void EnsureBundledBiosExtracted()
    {
        if (s_biosExtracted) return;
        s_biosExtracted = true;
        try
        {
            string srcBios = Path.Combine(AppContext.BaseDirectory, "assets", "bios");
            if (!Directory.Exists(srcBios))
            {
                string repoBios = @"F:\STORM GCW\windows\assets\bios";
                if (Directory.Exists(repoBios)) srcBios = repoBios;
                else return;
            }

            CopyDirectoryRecursive(srcBios, BiosDirectory, overwrite: false);

            // Mirror dolphin-emu/Sys into User/Sys as well for direct Dolphin lookup
            string dolphinSysSrc = Path.Combine(BiosDirectory, "dolphin-emu", "Sys");
            if (Directory.Exists(dolphinSysSrc))
            {
                CopyDirectoryRecursive(dolphinSysSrc, Path.Combine(DolphinUserDirectory, "Sys"), overwrite: false);
            }
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"[StormGcwPaths] Warning: Failed to extract bundled BIOS/Sys: {ex.Message}");
        }
    }

    private static void CopyDirectoryRecursive(string srcDir, string dstDir, bool overwrite)
    {
        Directory.CreateDirectory(dstDir);
        foreach (string file in Directory.EnumerateFiles(srcDir))
        {
            string dst = Path.Combine(dstDir, Path.GetFileName(file));
            if (overwrite || !File.Exists(dst) || new FileInfo(dst).Length == 0)
            {
                File.Copy(file, dst, overwrite: true);
            }
        }
        foreach (string subDir in Directory.EnumerateDirectories(srcDir))
        {
            CopyDirectoryRecursive(subDir, Path.Combine(dstDir, Path.GetFileName(subDir)), overwrite);
        }
    }

    public static string GetSaveFilePath(string romPathOrKey)
    {
        string safe = SanitizeFileKey(Path.GetFileNameWithoutExtension(romPathOrKey));
        return Path.Combine(SavesDirectory, $"{safe}.sav");
    }

    public static string GetSaveStateFilePath(string romPathOrKey, int slotIndex)
    {
        string safe = SanitizeFileKey(Path.GetFileNameWithoutExtension(romPathOrKey));
        return Path.Combine(StatesDirectory, $"{safe}.st{slotIndex}");
    }

    public static string GetSaveStateThumbnailPath(string romPathOrKey, int slotIndex)
    {
        string safe = SanitizeFileKey(Path.GetFileNameWithoutExtension(romPathOrKey));
        return Path.Combine(StatesDirectory, $"{safe}.st{slotIndex}.png");
    }

    public static string GetCheatsFilePath(string romKey)
    {
        string safe = SanitizeFileKey(romKey);
        return Path.Combine(CheatsDirectory, $"{safe}.json");
    }

    public static string SanitizeFileKey(string raw)
    {
        if (string.IsNullOrWhiteSpace(raw)) return "STORM_ROM";
        char[] invalid = Path.GetInvalidFileNameChars();
        var chars = raw.Trim().ToCharArray();
        for (int i = 0; i < chars.Length; i++)
        {
            if (Array.IndexOf(invalid, chars[i]) >= 0) chars[i] = '_';
        }
        return new string(chars);
    }

    public static IReadOnlyList<string> DiscoverRomDirectories()
    {
        var discovered = new List<string> { RomsDirectory };

        if (OperatingSystem.IsWindows())
        {
            string userProfile = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            string documents = Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments);
            string downloads = Path.Combine(userProfile, "Downloads");

            string[] candidates =
            [
                Path.Combine(downloads, "GameCube"),
                Path.Combine(downloads, "Panasonic Q"),
                Path.Combine(downloads, "Wii"),
                Path.Combine(downloads, "Triforce"),
                Path.Combine(downloads, "Wii Based"),
                Path.Combine(documents, "ROMs", "GameCube"),
                Path.Combine(documents, "ROMs", "Wii"),
                Path.Combine(documents, "ROMs", "Triforce"),
                Path.Combine(userProfile, "Emulation", "roms", "gc"),
                Path.Combine(userProfile, "Emulation", "roms", "gamecube"),
                Path.Combine(userProfile, "Emulation", "roms", "wii"),
                Path.Combine(userProfile, "Emulation", "roms", "triforce"),
                @"D:\ROMs\GameCube",
                @"D:\ROMs\Wii",
                @"D:\ROMs\Triforce",
                @"E:\ROMs\GameCube",
                @"F:\ROMs\GameCube"
            ];

            foreach (string candidate in candidates)
            {
                if (Directory.Exists(candidate) && !discovered.Contains(candidate, StringComparer.OrdinalIgnoreCase))
                {
                    discovered.Add(candidate);
                }
            }
        }

        return discovered;
    }

    private static string ResolveRootDirectory()
    {
        string baseDirectory = AppContext.BaseDirectory;
        string dotPortableMarker = Path.Combine(baseDirectory, ".portable");
        if (File.Exists(dotPortableMarker))
        {
            return Path.Combine(baseDirectory, "data");
        }

        string portableMarker = Path.Combine(baseDirectory, PortableMarkerFileName);
        if (File.Exists(portableMarker))
        {
            return Path.Combine(baseDirectory, "data");
        }

        string appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        if (string.IsNullOrWhiteSpace(appData))
        {
            return Path.Combine(baseDirectory, "data");
        }

        return Path.Combine(appData, AppFolderName);
    }
}
