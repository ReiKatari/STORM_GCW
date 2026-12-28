# Open-Source Cores, Libraries and Licenses - STORM GCW

**STORM GCW** is free, open-source cross-platform software. All original wrapper, frontend, and UI sources (Kotlin/Jetpack Compose, Rust/WebView2, C++ JNI/ABI bridge) are authored under the **Mozilla Public License 2.0 (MPL-2.0)** and integrated cleanly with **GPL-2.0-or-later** emulation cores (**Dolphin**). Under **MPL-2.0 Section 3.3** and **GPL-2.0-or-later**, any combined binary distribution incorporating **Dolphin (`dolphin-libretro`)** is governed by the **GPL-2.0-or-later** terms as a whole, with full source code for both the core and STORM wrapper available at `https://github.com/ReiKatari/STORM_GCW` (see [LICENSE](LICENSE) and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)).

## 1. Emulation Cores & Native Libraries (`core/`)

| Component | Purpose | License | Upstream Repository |
| :--- | :--- | :--- | :--- |
| **Dolphin (`dolphin-libretro`)** | Nintendo GameCube, Panasonic Q, Nintendo Wii & Triforce core | GPL-2.0-or-later | `https://github.com/libretro/dolphin` |
| **libretro-common** | Cross-platform libretro helper utilities | MIT | `https://github.com/libretro/libretro-common` |
| **rcheevos** | RetroAchievements hashing, memory evaluation & leaderboards | MIT | `https://github.com/RetroAchievements/rcheevos` |
| **librashader** | RetroArch `.slangp` multi-pass GPU shader pipeline | MPL-2.0 / GPL-3.0 | `https://github.com/SnowflakePowered/librashader` |
| **AMD FidelityFX Super Resolution 3.1** | Spatial/temporal upscaling & RCAS sharpening | MIT | `https://github.com/GPUOpen-Effects/FidelityFX-SDK` |
| **zlib-ng & Zstandard (`zstd`)** | High-speed compression and disc image decompression | zlib / BSD-3-Clause / GPL-2.0 | `https://github.com/facebook/zstd` |

## 2. Audio, Graphics & GPU Drivers

| Component | Purpose | License | Upstream Repository |
| :--- | :--- | :--- | :--- |
| **Google Oboe** | Low-latency Android `AAudio` / `OpenSL ES` audio output | Apache-2.0 | `https://github.com/google/oboe` |
| **libadrenotools** | Custom Vulkan driver loader for Adreno & Arm Mali (`PanVK` / `malisx2`) | BSD-3-Clause / MIT | `https://github.com/bylaws/libadrenotools` |
| **Vulkan-Headers** | Khronos Vulkan API headers | Apache-2.0 | `https://github.com/KhronosGroup/Vulkan-Headers` |

## 3. UI Frameworks & Supporting Libraries

| Component | Purpose | License | Upstream Repository |
| :--- | :--- | :--- | :--- |
| **AndroidX, Jetpack Compose & Material** | Android UI framework (`STORM` design system) | Apache-2.0 | `https://github.com/androidx/androidx` |
| **OkHttp, Coil & Markwon** | HTTP client, cover loading & release notes Markdown rendering | Apache-2.0 | `https://github.com/square/okhttp` |
| **Apache Commons Compress & XZ for Java** | Archive extraction (`.zip`, `.7z`, `.tar.*`, `.gz`, `.bz2`, `.xz`) | Apache-2.0 / 0BSD | `https://github.com/apache/commons-compress` |
| **Avalonia UI & SkiaSharp** | Cross-platform desktop UI & 2D rendering references | MIT | `https://github.com/AvaloniaUI/Avalonia` |
