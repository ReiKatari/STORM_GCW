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

            // Mirror GC/, Wii/, triforce.zip, ApprovedInis.json, triforcetdb-en.txt into dolphin-emu/Sys/ & User/
            string dolphinSysDir = Path.Combine(BiosDirectory, "dolphin-emu", "Sys");
            Directory.CreateDirectory(dolphinSysDir);
            string gcSrc = Path.Combine(BiosDirectory, "GC");
            string wiiSrc = Path.Combine(BiosDirectory, "Wii");
            if (Directory.Exists(gcSrc))
            {
                CopyDirectoryRecursive(gcSrc, Path.Combine(dolphinSysDir, "GC"), overwrite: false);
                CopyDirectoryRecursive(gcSrc, Path.Combine(DolphinUserDirectory, "User", "GC"), overwrite: false);
            }
            if (Directory.Exists(wiiSrc))
            {
                CopyDirectoryRecursive(wiiSrc, Path.Combine(dolphinSysDir, "Wii"), overwrite: false);
                CopyDirectoryRecursive(wiiSrc, Path.Combine(DolphinUserDirectory, "User", "Wii"), overwrite: false);
            }
            foreach (string rootFile in new[] { "triforce.zip", "ApprovedInis.json", "triforcetdb-en.txt" })
            {
                string rfSrc = Path.Combine(BiosDirectory, rootFile);
                string rfDst = Path.Combine(dolphinSysDir, rootFile);
                if (File.Exists(rfSrc) && (!File.Exists(rfDst) || new FileInfo(rfDst).Length == 0))
                {
                    File.Copy(rfSrc, rfDst, overwrite: true);
                }
            }

            // Ensure Triforce segaboot.gcm is extracted in both Sys/Triforce/segaboot.gcm and Sys/segaboot.gcm
            string segaSub = Path.Combine(dolphinSysDir, "Triforce", "segaboot.gcm");
            string segaRoot = Path.Combine(dolphinSysDir, "segaboot.gcm");
            string triforceZip = Path.Combine(BiosDirectory, "triforce.zip");
            if ((!File.Exists(segaSub) || new FileInfo(segaSub).Length == 0 ||
                 !File.Exists(segaRoot) || new FileInfo(segaRoot).Length == 0) && File.Exists(triforceZip))
            {
                try
                {
                    using var archive = System.IO.Compression.ZipFile.OpenRead(triforceZip);
                    var entry = archive.Entries.FirstOrDefault(e => e.Name.Equals("triforce_bootrom.bin", StringComparison.OrdinalIgnoreCase));
                    if (entry != null)
                    {
                        using var es = entry.Open();
                        using var ms = new MemoryStream();
                        es.CopyTo(ms);
                        byte[] bootBytes = ms.ToArray();
                        if (bootBytes.Length > 0)
                        {
                            Directory.CreateDirectory(Path.GetDirectoryName(segaSub)!);
                            if (!File.Exists(segaSub) || new FileInfo(segaSub).Length == 0) File.WriteAllBytes(segaSub, bootBytes);
                            if (!File.Exists(segaRoot) || new FileInfo(segaRoot).Length == 0) File.WriteAllBytes(segaRoot, bootBytes);
                        }
                    }
                }
                catch
                {
                }
            }

            // Mirror dolphin-emu/Sys into User/Sys as well for direct Dolphin lookup
            if (Directory.Exists(dolphinSysDir))
            {
                CopyDirectoryRecursive(dolphinSysDir, Path.Combine(DolphinUserDirectory, "Sys"), overwrite: false);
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

            var candidates = new List<string>
            {
                Path.Combine(downloads, "GameCube"),
                Path.Combine(downloads, "Panasonic Q"),
                Path.Combine(downloads, "Wii"),
                Path.Combine(downloads, "Triforce"),
                Path.Combine(downloads, "Wii Based"),
                Path.Combine(downloads, "GAMES", "CONSOLES", "Nintendo GameCube"),
                Path.Combine(downloads, "GAMES", "CONSOLES", "Panasonic Q"),
                Path.Combine(downloads, "GAMES", "CONSOLES", "Nintendo Wii"),
                Path.Combine(downloads, "GAMES", "ARCADES", "Sega Triforce"),
                Path.Combine(downloads, "GAMES", "ARCADES", "Nintendo Wii Based"),
                Path.Combine(userProfile, "GAMES", "CONSOLES", "Nintendo GameCube"),
                Path.Combine(userProfile, "GAMES", "CONSOLES", "Panasonic Q"),
                Path.Combine(userProfile, "GAMES", "CONSOLES", "Nintendo Wii"),
                Path.Combine(userProfile, "GAMES", "ARCADES", "Sega Triforce"),
                Path.Combine(userProfile, "GAMES", "ARCADES", "Nintendo Wii Based"),
                Path.Combine(documents, "ROMs", "GameCube"),
                Path.Combine(documents, "ROMs", "Panasonic Q"),
                Path.Combine(documents, "ROMs", "Wii"),
                Path.Combine(documents, "ROMs", "Triforce"),
                Path.Combine(documents, "ROMs", "Wii Based"),
                Path.Combine(userProfile, "Emulation", "roms", "gc"),
                Path.Combine(userProfile, "Emulation", "roms", "gamecube"),
                Path.Combine(userProfile, "Emulation", "roms", "panasonicq"),
                Path.Combine(userProfile, "Emulation", "roms", "wii"),
                Path.Combine(userProfile, "Emulation", "roms", "triforce"),
                Path.Combine(userProfile, "Emulation", "roms", "wiibased"),
                @"D:\ROMs\GameCube",
                @"D:\ROMs\Wii",
                @"D:\ROMs\Triforce",
                @"E:\ROMs\GameCube",
                @"F:\ROMs\GameCube"
            };

            try
            {
                foreach (var drive in DriveInfo.GetDrives())
                {
                    if (drive.DriveType is not (DriveType.Fixed or DriveType.Removable) || !drive.IsReady) continue;
                    string root = drive.RootDirectory.FullName;
                    candidates.Add(Path.Combine(root, "GAMES", "CONSOLES", "Nintendo GameCube"));
                    candidates.Add(Path.Combine(root, "GAMES", "CONSOLES", "Panasonic Q"));
                    candidates.Add(Path.Combine(root, "GAMES", "CONSOLES", "Nintendo Wii"));
                    candidates.Add(Path.Combine(root, "GAMES", "ARCADES", "Sega Triforce"));
                    candidates.Add(Path.Combine(root, "GAMES", "ARCADES", "Nintendo Wii Based"));
                }
            }
            catch
            {
            }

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
