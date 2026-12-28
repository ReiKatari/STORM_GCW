# Third-Party Licenses & Open-Source Attributions

This application (version **1.3.17**) incorporates open-source emulation cores and libraries distributed under permissive and copyleft OSI-approved licenses (**GPL-2.0+**, **MPL-2.0**, **MIT**, **Apache-2.0**, **BSD-3-Clause**, **zlib**, and **0BSD**).

---

## Monetization & Freedom Disclosure

This software is 100% free and open-source on both Android and Windows:

- NO paid tiers or pro versions
- NO in-app purchases (IAP)
- NO subscriptions
- NO advertisements or ad SDKs
- NO proprietary or non-commercial emulation cores

---

## 1. Native Emulation Cores & C/C++ Libraries (`core/`)

| Component | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- |
| **Dolphin (dolphin-libretro)** | **GPL-2.0-or-later** | Dolphin Emulator Project & libretro contributors | https://github.com/libretro/dolphin |
| **libretro-common** | **MIT** | The RetroArch / libretro team | https://github.com/libretro/libretro-common |
| **zlib-ng** | **zlib** | zlib-ng contributors | https://github.com/zlib-ng/zlib-ng |
| **Zstandard (zstd)** | **BSD-3-Clause / GPL-2.0** | Meta Platforms, Inc. and contributors | https://github.com/facebook/zstd |
| **rcheevos** (12.5.0) | **MIT** | RetroAchievements.org (Jamiras & contributors) | https://github.com/RetroAchievements/rcheevos |
| **librashader** (0.8+) | **MPL-2.0 / MIT** | Ronny Chan (SnowflakePowered) | https://github.com/SnowflakePowered/librashader |
| **Google Oboe** (1.11.2) | **Apache-2.0** | Google LLC | https://github.com/google/oboe |
| **AMD FidelityFX Super Resolution 3.1 (AMD FSR 3.1 / EASU / RCAS)** | **MIT** | Advanced Micro Devices, Inc. | https://github.com/GPUOpen-Effects/FidelityFX-SDK |

### GPL-2.0 & MPL-2.0 Source Availability Notice

In compliance with **GPL-2.0-or-later** and **MPL-2.0 Section 3.2**:
- The upstream source repository for **Dolphin** (`dolphin-libretro`) is publicly hosted at https://github.com/libretro/dolphin and https://github.com/dolphin-emu/dolphin.
- The native C/C++ wrapper sources (`core/src/`, `core/include/`, `core/CMakeLists.txt`) are included directly in this repository.
- The MIT headers for **librashader** (`librashader.h`, `librashader_ld.h`) are vendored in `core/third_party/librashader`, with upstream source hosted at https://github.com/SnowflakePowered/librashader.

---

## 2. Windows Desktop Dependencies (`windows/`)

| Component | Version | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- | --- |
| **Avalonia UI** (`Avalonia`, `Avalonia.Desktop`, `Avalonia.Skia`, `Avalonia.Themes.Fluent`) | 12.x | **MIT** | AvaloniaUI OU & contributors | https://github.com/AvaloniaUI/Avalonia |
| **SkiaSharp** | 3.119.x | **MIT** | Mono / Microsoft Corporation | https://github.com/mono/SkiaSharp |
| **Windows Multimedia Audio (`winmm.dll`)** | Windows OS API | System API | Microsoft Corporation | Built-in OS P/Invoke (`WinMmAudioOutput.cs`) |

---

## 3. Android Application Dependencies (`app/build.gradle.kts` & `gradle/libs.versions.toml`)

| Component | Version | License | Copyright Holder | Upstream Repository |
| --- | --- | --- | --- | --- |
| **Jetpack Compose BOM** (`compose-foundation`, `compose-material`, `compose-material-icons`, `compose-ui`, `compose-ui-tooling`) | 2026.05.00 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Activity & Activity Compose** | 1.13.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX AppCompat** | 1.7.1 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Core KTX** | 1.18.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX DocumentFile** | 1.1.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Lifecycle ViewModel & Compose** | 2.10.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Preference KTX** | 1.2.1 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **AndroidX Core SplashScreen** | 1.2.0 | **Apache-2.0** | Google LLC (AOSP) | https://github.com/androidx/androidx |
| **Material Components for Android** | 1.13.0 | **Apache-2.0** | Google LLC | https://github.com/material-components/material-components-android |
| **Kotlin Coroutines Core** | 1.10.2 | **Apache-2.0** | JetBrains s.r.o. | https://github.com/Kotlin/kotlinx.coroutines |
| **Kotlinx Serialization JSON** | 1.11.0 | **Apache-2.0** | JetBrains s.r.o. | https://github.com/Kotlin/kotlinx.serialization |
| **Coil Compose** | 2.7.0 | **Apache-2.0** | Coil Contributors | https://github.com/coil-kt/coil |
| **OkHttp** | 5.3.2 | **Apache-2.0** | Square, Inc. | https://github.com/square/okhttp |
| **Apache Commons Compress** | 1.27.1 | **Apache-2.0** | The Apache Software Foundation | https://github.com/apache/commons-compress |
| **XZ for Java** | 1.11 | **0BSD (Public Domain)** | Lasse Collin | https://tukaani.org/xz/java.html |
| **Markwon** | 4.6.2 | **Apache-2.0** | Dimitry Ivanov | https://github.com/noties/Markwon |

---

## 4. Reference & Public Standards

- **RetroArch GLSL/SLANG Shaders** - Public community display shaders and CRT/LCD presets.
- **Libretro Thumbnails** (https://github.com/libretro-thumbnails) - Optional public boxart and title snapshot index (`Nintendo - GameCube` and `Nintendo - Wii`).
