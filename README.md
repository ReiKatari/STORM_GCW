<p align="center"><img src="logo.png" width="220" alt="STORM GCW Logo" /></p>
<h1 align="center">STORM GCW</h1>
<img src="https://img.shields.io/badge/Platform-GameCube%20%7C%20Panasonic%20Q%20%7C%20Wii%20%7C%20Triforce-00E5FF?style=flat-square" alt="Platform GameCube Panasonic Q Wii Triforce" />
<img src="https://img.shields.io/badge/Core-Dolphin%20(dolphin--libretro)-7C3AED?style=flat-square" alt="Core Dolphin dolphin-libretro" />
<img src="https://img.shields.io/badge/Android-Kotlin%20%7C%20Jetpack%20Compose%20%7C%20ARM64-3DDC84?style=flat-square" alt="Android Kotlin Jetpack Compose ARM64" />
<img src="https://img.shields.io/badge/Desktop-.NET%2010%20%7C%20Avalonia%20UI%20%7C%20SkiaSharp-8B5CF6?style=flat-square" alt="Desktop .NET 10 Avalonia UI SkiaSharp" />
<img src="https://img.shields.io/badge/Graphics-Vulkan%20%7C%20GLES%203.0%20%7C%20AMD%20FSR%203.1-F97316?style=flat-square" alt="Graphics Vulkan GLES 3.0 AMD FSR 3.1" />
<img src="https://img.shields.io/badge/License-GPL--2.0%2B%20%2F%20MPL--2.0-22C55E?style=flat-square" alt="License GPL-2.0+ MPL-2.0" />

> Флагманский кроссплатформенный эмулятор Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce и Nintendo Wii Based для Android и Windows x64 на базе STORM CORE (Dolphin Libretro) с AMD FSR 3.1, 50 3D-скинами, датчиками Wiimote и 4 режимами мультиплеера.

**Версия:** `1.3.10` | **GitHub:** [STORM_GCW](https://github.com/ReiKatari/STORM_GCW) | **Релизы:** [Релиз 1.3.10](https://github.com/ReiKatari/STORM_GCW/releases/tag/1.3.10) | **STORM GAMES WORLD:** [Страница программы](https://stormgamesworld.ru/programs?repo=STORM_GCW) | **Конфиденциальность:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | **Лицензии:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

## О проекте

**STORM GCW** - это современный 100% бесплатный эмулятор с открытым исходным кодом (**GPL-2.0+ / MPL-2.0**, без рекламы, подписок и телеметрии) для **Nintendo GameCube**, **Panasonic Q**, **Nintendo Wii**, **Sega Triforce** и **Nintendo Wii Based** на **Android 8.0+ (API 26+)** и **Windows 10/11 (x64)**.

Приложение открывается в полноэкранном режиме без системных панелей, работает на нативном ядре **STORM CORE** (бэкенд **Dolphin / `dolphin-libretro`**) с ускорителем **STORM COMPILER**, поддерживает **6-уровневый AMD FSR 3.1**, шейдеры `.slangp` (`librashader`), **50 интерактивных 3D-корпусов и студийных безелов Mega Bezel Studio**, сенсорный IR-указатель и датчики движения Wiimote, 4 режима мультиплеера и 12 языков.

## Технологический стек

- **Ядро и компилятор**: C/C++20, Dolphin (dolphin-libretro), STORM COMPILER (W^X JIT, AVX2, ARM64 NEON), StormTripleBuffer
- **Android**: Kotlin, Jetpack Compose, Android NDK 28, Google Oboe, Coil, OkHttp
- **Windows x64**: .NET 10, Avalonia UI, SkiaSharp, WinMM Audio, STORM INSTALLER
- **Графика и шейдеры**: Vulkan, OpenGL ES 3.0, Skia, AMD FSR 3.1 (EASU / RCAS), librashader (.slangp)
- **Онлайн и архивы**: RetroAchievements (rcheevos 12.5.0), 4-Mode Netplay, zlib-ng, zstd, Apache Commons Compress, XZ for Java, Libretro Thumbnails
- **Сборка и качество**: CMake, Ninja, Gradle, MSVC, 317 правил EQ8 Ultra (E001-E317)

## Поддерживаемые платформы и форматы

| Платформа | Расширения | Особенности |
| --- | --- | --- |
| **Nintendo GameCube** | `.iso`, `.gcm`, `.gcz`, `.rvz`, `.ciso`, `.wia`, `.m3u` | Полная поддержка геймпада GameCube и встроенного `Sys/` |
| **Panasonic Q** | `.iso`, `.gcm`, `.gcz`, `.rvz` | Режим GameCube + DVD / двойной регион JP-US |
| **Nintendo Wii** | `.iso`, `.wbfs`, `.rvz`, `.wad`, `.dol`, `.elf`, `.m3u` | Wiimote (вертикальный, горизонтальный, Nunchuk, Classic Pro, MotionPlus), IR, гироскоп и акселерометр |
| **Sega Triforce** | `.iso`, `.gcm`, `.chd`, `.zip` | Аркадная платформа AM-Baseboard / JVS с кнопками Coin, Service и Test |
| **Nintendo Wii Based** | `.iso`, `.wbfs`, `.rvz`, `.zip` | Аркадная плата на базе Wii с кнопками Coin, Service и Test |

| Файл релиза | Платформа | Описание |
| --- | --- | --- |
| `STORM_GCW_1.3.10.apk` | Android 8.0+ (`arm64-v8a`) | Подписанный APK с ядром Dolphin Libretro, 50 3D-скинами, `/storage/emulated/0/STORM GCW/` и 12 языками |
| `STORM_GCW_1.3.10_Windows.zip` | Windows 10/11 (x64) | Портативная сборка `STORM GCW.exe` + `storm_gcw_core.dll` |
| `STORM_GCW_1.3.10_Setup.exe` | Windows 10/11 (x64) | Установщик `STORM INSTALLER` с подписью `STORM TEAM` и чистым удалением |

## Ключевые возможности

- **Ядро STORM CORE на базе Dolphin**: встроенные ресурсы `Sys/` и BIOS (GameCube IPL и Triforce), оптимизации AVX2 / ARM64 NEON, тройная буферизация `StormTripleBuffer`, `alignas(64)`, сжатие `zlib-ng` / `zstd` и флаги `-O3` / `/O2 /Gy /OPT:REF /OPT:ICF`.
- **Графика, AMD FSR 3.1 и 3D-глубина**: рендереры Vulkan, OpenGL ES 3.0 и Skia, **6-уровневый AMD FSR 3.1** (Super Quality 80% по умолчанию), режимы параллакса / анаглифа / стереопары, шейдеры RetroArch `.slangp` (`librashader`) с кэшем `slangpHintsCache` и 7 калибровочных ТВ-таблиц с живым фоном.
- **50 интерактивных 3D-скинов и безелов**: по 10 уникальных 3D-корпусов на каждую из 5 платформ, двусторонняя блокировка `3D Skin <-> Bezel` с Mega Bezel Studio, сенсорный IR-указатель Wiimote и проверенная геометрия кнопок без наложений.
- **Быстрое сохранение/загрузка и перемотка**: мгновенные слоты (`F5` / `F8`), автосохранение, перемотка времени назад (Rewind) и строгие блокировки режима RetroAchievements **Hardcore**.
- **Аудио DSP, мультиплеер и RA**: Google Oboe (Android) и WinMM (Windows), двухступенчатая стереопанорама Dual-Stage (якорь баса 140 Гц, псевдостерео >220 Гц, лимитер 0.85, кэш `std::exp`), 4 режима мультиплеера (локальный, LAN, интернет-ретранслятор, Local-over-Internet) и RetroAchievements (`rcheevos` 12.5.0).
- **Единая папка хранения `/storage/emulated/0/STORM GCW/` (E317)**: при наличии разрешения доступа к файлам создаются все 13 стандартных подпапок (`bios`, `saves`, `states`, `cheats`, `covers`, `screenshots`, `shaders`, `bezels`, `roms`, `logs`, `settings`, `drivers`, `cache`) с безопасным односторонним копированием существующих данных и откатом к Scoped Storage; драйверы Vulkan `.so` остаются в `filesDir/vulkan_drivers`.
- **Каталог SGW и 12 языков**: проверка `md5`, `crc`, `fileSizeBytes` и `chdSha1`, приоритет `/dl/<releaseId>`, безопасный диалог разрешений Android 13+, адаптивные `FlowRow`-раскладки и 100% локализация на 12 языков (`ru`, `en`, `de`, `fr`, `es`, `it`, `pt`, `ja`, `zh`, `ko`, `hi`, `id`).

## Инструкция по использованию и горячие клавиши

### Быстрый старт (Android и Windows)
1. Запустите **STORM GCW** и добавьте папки с образами в **«Настройки -> Библиотека, обложки и бейджи -> Папки с ROM»** или загрузите игру через **STORM GAMES WORLD**.
2. Для игр Nintendo Wii выберите профиль контроллера (Wiimote, Nunchuk, Classic Pro, MotionPlus) в настройках управления или меню паузы.
3. Выберите уровень **AMD FSR 3.1**, шейдер `.slangp`, 3D-скин и студийный безел, а также режим мультиплеера при необходимости.

### Горячие клавиши (Windows)
- **Управление**: Стрелки / `WASD` (D-Pad / стик), `Z` / `J` (B), `X` / `K` (A), `C` (Y), `V` (X), `A` / `Q` (L), `S` / `E` (R), `Enter` (Start), геймпады **XInput** и двойные аналоговые стики.
- **`Ctrl+K`** - Быстрый поиск и запуск игры
- **`Esc`** - Открыть / закрыть меню паузы
- **`F5` / `F8`** - Быстрое сохранение / Быстрая загрузка
- **`Space`** - Ускорение эмуляции (Fast-Forward)
- **`F11`** - Полноэкранный режим
- **`F12`** - Сохранить скриншот в PNG (`%APPDATA%\STORM_GCW\screenshots`)

## Сборка из исходного кода

### Требования
- **Android**: JDK 21, Android SDK Platform 36 (`compileSdk = 36`, `minSdk = 26`), Android NDK `28.0.13004108`, CMake `3.22.1+`, Ninja.
- **Windows x64**: Visual Studio 2022 / Insiders (MSVC), CMake, Ninja, Windows SDK 10.0, .NET 10 SDK (`10.0+`).

### Команды сборки
```bash
git clone https://github.com/ReiKatari/STORM_GCW.git
cd STORM_GCW

# 1. Нативное ядро (Windows x64, низконагруженная сборка)
cmake -S core -B core/build_win -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build core/build_win --parallel 4
./core/build_win/core_smoke_test.exe

# 2. Клиент Windows x64 (.NET 10 + Avalonia)
dotnet publish windows/src/StormGcw.Desktop/StormGcw.Desktop.csproj -c Release -r win-x64 --self-contained true -m:2

# 3. Релизная сборка Android APK (низконагруженная сборка)
./gradlew :app:assembleRelease --max-workers=2 -Dorg.gradle.priority=low
```

## Благодарности и открытые проекты (Credits)

Проект **STORM GCW** создан благодаря ценному вкладу тестировщиков и выдающейся работе авторов открытых проектов:

- **[master1274 (4PDA)](https://4pda.to/forum/index.php?showuser=5042804)** - особая благодарность за тестирование, подробные отчёты об ошибках и предложения по улучшению интерфейса и производительности.
- **[Dolphin (`dolphin-libretro`)](https://github.com/libretro/dolphin)** и **[Dolphin Emulator Project](https://github.com/dolphin-emu/dolphin)** - основное высокоточное ядро эмуляции Nintendo GameCube, Panasonic Q, Nintendo Wii и аркадных платформ (GPL-2.0-or-later).
- **[libretro-common](https://github.com/libretro/libretro-common)**, **[zlib-ng](https://github.com/zlib-ng/zlib-ng)** и **[Zstandard (zstd)](https://github.com/facebook/zstd)** - общие утилиты libretro (MIT) и быстрое сжатие данных (zlib / BSD-3-Clause).
- **[AMD FidelityFX Super Resolution 3.1 (FSR 3.1)](https://github.com/GPUOpen-Effects/FidelityFX-SDK)** - масштабирование EASU и резкость RCAS (MIT).
- **[librashader](https://github.com/SnowflakePowered/librashader)** (**Ronny Chan / SnowflakePowered**, версия `0.8+`) - движок шейдеров RetroArch `.slangp` (MPL-2.0 / MIT).
- **[RetroAchievements / rcheevos](https://github.com/RetroAchievements/rcheevos)** (**Jamiras** и сообщество RetroAchievements, версия `12.5.0`) - официальная C-библиотека достижений, таблиц лидеров, Rich Presence и режима **Hardcore** (MIT).
- **[Google Oboe](https://github.com/google/oboe)** (версия `1.11.2`) - библиотека низколатентного вывода аудио AAudio / OpenSL ES для Android (Apache-2.0).
- **[WatermelonDS](https://github.com/SapphireRhodonite/WatermelonDS)** (**SapphireRhodonite**) - референс визуальной дизайн-системы, структуры настроек, меню паузы, процедурных 3D-скинов и двойного зеркала обновлений.
- **[Avalonia UI](https://avaloniaui.net/)** (`12.x`), **[SkiaSharp](https://github.com/mono/SkiaSharp)** (`3.119.x`), **Jetpack Compose**, **Coil** (`2.7.0`), **OkHttp** (`5.3.2`), **Apache Commons Compress** (`1.27.1`), **XZ for Java** (`1.11`), **Markwon** (`4.6.2`) и **[Libretro Thumbnails](https://github.com/libretro-thumbnails)** (`Nintendo - GameCube`, `Nintendo - Wii`).

## Лицензия, конфиденциальность и информация о бесплатности

**STORM GCW** полностью бесплатен и распространяется с открытым исходным кодом (**GPL-2.0+ / MPL-2.0**): **0** рекламы, **0** платных версий и подписок, **0** встроенных покупок и **0** телеметрии. Подробные условия и перечень компонентов доступны в файлах [PRIVACY_POLICY.md](PRIVACY_POLICY.md), [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) и на портале [stormgamesworld.ru](https://stormgamesworld.ru/programs?repo=STORM_GCW).
