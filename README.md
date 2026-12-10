# STORM GCW

**STORM GCW 1.0.1** is a cross-platform (Android ARM64 & Windows x64) flagship emulator for 5 hardware platforms powered by a unified native Dolphin Libretro backend (`STORM CORE`), `STORM COMPILER`, AMD FSR 3.1 upscaling, 4-mode Netplay, RetroAchievements, and interactive 3D hardware shells.

- **Version:** 1.0.1 (`versionCode = 101`)
- **Platforms:** Android (`com.stormgcw.emulator`) & Windows Desktop (`.NET 10` / `Avalonia` + `SkiaSharp`)
- **Official Portal:** https://stormgamesworld.ru/programs?repo=STORM_GCW
- **Source & Releases:** https://github.com/ReiKatari/STORM_GCW

## Supported Platforms (5 Official Linked Tabs)

1. **Nintendo GameCube** (`.iso`, `.gcm`, `.gcz`, `.rvz`, `.ciso`, `.wia`, `.m3u`)
2. **Panasonic Q** (`.iso`, `.gcm`, `.gcz`, `.rvz`) - GameCube + DVD/JP-US dual region mode
3. **Nintendo Wii** (`.iso`, `.wbfs`, `.rvz`, `.wad`, `.dol`, `.elf`, `.m3u`)
4. **Sega Triforce** (`.iso`, `.gcm`, `.chd`, `.zip`) - AM-Baseboard / JVS Arcade Coin, Service & Test controls
5. **Nintendo Wii Based** (`.iso`, `.wbfs`, `.rvz`, `.zip`) - Wii Arcade board Coin, Service & Test controls

## Key Features

- **Unified Native Core (`STORM CORE`):** Real Dolphin Libretro backend (`dolphin_libretro`) paired with `storm_gcw_core`, bundled `Sys/` & BIOS assets (GameCube IPL & Triforce), AVX2/ARM64 NEON fast paths, and `StormTripleBuffer`.
- **Wiimote Motion & Full Inputs:** Virtual GameCube, Panasonic Q, Wiimote (Upright, Sideways, Nunchuk, Classic Pro, MotionPlus), Triforce & Wii Arcade decks, hardware touch IR aiming, accelerometer/gyroscope forwarding, and dual analog stick mapping.
- **AMD FSR 3.1 & Shaders:** 6-tier AMD FSR 3.1 quality presets (defaulting to Super Quality 80%), OpenGL ES 3.0 / Vulkan / Skia rendering, 3D depth parallax/anaglyph/SBS modes, and RetroArch `.slangp` shaders with live interlocks.
- **50 Interactive 3D Hardware Skins & Studio Bezels:** 10 unique 3D console shells per platform (50 total) plus Mega Bezel Studio bezels with bidirectional `3D Skin <-> Bezel` lock.
- **4-Mode Multiplayer & RetroAchievements:** Same-device multiplayer, LAN UDP/TCP discovery, Internet Relay, Local-over-Internet link, and full RetroAchievements Hardcore/Softcore integration.
- **12-Language Localization:** Complete UI & release-notes support in English, Russian, German, French, Spanish, Italian, Portuguese (BR), Japanese, Simplified Chinese, Korean, Hindi, and Indonesian.

## Building from Source

- **Native Win64 Core:** `cmake -G Ninja -B core/build_win` (Visual Studio x64 environment, outputs `storm_gcw_core.dll` and `core_smoke_test.exe`)
- **Android APK / Unit Tests:** `gradlew.bat testDebugUnitTest --max-workers=3 --no-daemon`
- **Windows Desktop:** `dotnet build windows/StormGcw.slnx -c Release`
