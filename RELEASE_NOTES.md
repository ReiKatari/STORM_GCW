# STORM GCW 1.2.0

## Русский (RU)
- **Единые оверлеи, 3D-анимации и 8-осевой аркадный рычаг:** обновлена анимация утапливания крестовины во всех эмуляторах, добавлен анимированный 8-осевой рычаг для аркадных платформ, горячие клавиши скрываются по умолчанию в аккуратную 2-рядную панель с быстрой заменой и переменой местами стика и крестовины.
- **Стабильный Vulkan 1.0 и поворот экрана:** устранен ложный откат Vulkan на OpenGL при повороте в ландшафтный режим и добавлены безопасные фоллбэки Vulkan 1.0 для старых устройств.
- **Ядро, производительность и исправления:** исправлен вылет при закрытии игр, исправлены кнопки A/B в Wii и Wii Based, устранено наложение кнопок GameCube, включен 8-осевой рычаг для Triforce и асинхронная компиляция шейдеров Dolphin.

## English (EN)
- **Unified Overlays, 3D Press Animations & 8-Way Arcade Lever:** upgraded inward-depress D-Pad animations across all emulators, added an animated 8-way arcade lever for arcade systems, and unified hotkeys into a hidden-by-default 2-row drawer with 1-tap D-Pad/Stick toggle and position swap.
- **Stable Vulkan 1.0 & Landscape Rotation:** eliminated false Vulkan-to-OpenGL fallbacks during landscape rotation and added safe Vulkan 1.0 fallbacks for older devices.
- **Core, Performance & Fixes:** fixed crash when closing games, fixed swapped A/B buttons on Wii and Wii Based, resolved GameCube face-button overlap, enabled 8-way lever for Triforce, and enabled Dolphin async shader compilation.

## Español (ES)
- **STORM GCW 1.2.0:** Animaciones unificadas de cruceta hundida, palanca arcade de 8 direcciones, panel desplegable de 2 filas para teclas rapidas con intercambio de cruceta y stick, correccion de Vulkan 1.0 en horizontal y mejoras de rendimiento y estabilidad.

## Français (FR)
- **STORM GCW 1.2.0:** Animations unifiees de croix directionnelle, levier arcade 8 directions, tiroir de raccourcis sur 2 lignes masque par defaut avec permutation croix/stick, correctif Vulkan 1.0 en mode paysage et optimisations de performances.

## Deutsch (DE)
- **STORM GCW 1.2.0:** Einheitliche 3D-Steuerkreuz-Animationen, animierter 8-Wege-Arcade-Hebel, standardmaessig ausgeblendete 2-zeilige Hotkey-Leiste mit D-Pad/Stick-Tausch, Vulkan-1.0-Querformat-Fix sowie Leistungs- und Stabilitaetsverbesserungen.

## Italiano (IT)
- **STORM GCW 1.2.0:** Animazioni unificate del D-Pad, leva arcade a 8 direzioni, pannello tasti rapidi su 2 righe nascosto di default con scambio D-Pad/Stick, correzione Vulkan 1.0 in orizzontale e miglioramenti di prestazioni e stabilita.

## Português (PT-BR)
- **STORM GCW 1.2.0:** Animacoes unificadas do D-Pad, alavanca arcade de 8 direcoes, painel recolhivel de atalhos em 2 linhas com troca de posicao D-Pad/Stick, correcao do Vulkan 1.0 no modo paisagem e melhorias de desempenho e estabilidade.

## Bahasa Indonesia (ID)
- **STORM GCW 1.2.0:** Animasi D-Pad terpadu, tuas arkade 8 arah, panel tombol pintas 2 baris tersembunyi secara default dengan penukaran posisi D-Pad/Stick, perbaikan Vulkan 1.0 mode lanskap, serta peningkatan performa dan stabilitas.

## 日本語 (JA)
- **STORM GCW 1.2.0:** 全エミュレータ共通の十字キー押し込みアニメーション、8方向アーケードレバー、標準非表示の2段ホットキーパネル(十字キー/スティック切替・位置入替対応)、横画面Vulkan 1.0修正、パフォーマンスと安定性の向上を実施しました。

## 한국어 (KO)
- **STORM GCW 1.2.0:** 통합 십자키 눌림 애니메이션, 8방향 아케이드 레버, 기본 숨김 2줄 단축키 패널(십자키/스틱 전환 및 위치 교환 지원), 가로 화면 Vulkan 1.0 수정 및 성능/안정성 개선을 적용했습니다.

## 简体中文 (ZH-Hans)
- **STORM GCW 1.2.0:** 统一十字键下沉按压动画与8方向街机摇杆，新增默认隐藏的双行快捷键抽屉(支持十字键与摇杆切换及位置互换)，修复横屏 Vulkan 1.0 回退问题并全面优化核心性能与稳定性。

## हिन्दी (HI)
- **STORM GCW 1.2.0:** एकीकृत D-Pad एनिमेशन, 8-दिशा आर्केड लीवर, डिफॉल्ट रूप से छिपा हुआ 2-पंक्ति हॉटकी पैनल (D-Pad/स्टिक स्विच और स्थान अदला-बदली सहित), लैंडस्केप Vulkan 1.0 सुधार तथा प्रदर्शन और स्थिरता अनुकूलन शामिल हैं।

---

# STORM GCW 1.1.0

## Русский (RU)
- **Vulkan 1.0 и поддержка драйвера MaliSX2 0.7.0:** снижено минимальное требование Vulkan с 1.1 до 1.0 для старых устройств и внедрена полная поддержка драйвера `bmdhacks/malisx2` 0.7.0 (включая GPU Mali 5-го поколения и Android 9+).
- **Гибкая настройка управления и оверлеев:** расширены настройки оверлея (иконки, цветовые акценты, стили стиков и кнопок) и исправлено срабатывание анимации левого стика при нажатии на крестовину.
- **Оптимизация и исправления платформы:** переработаны оверлеи GameCube, Triforce, Wii и Wii Based без наложений, отключен отладочный OSD Dolphin, добавлены конфиги Triforce JVS I/O и обход запроса F-Zero License Card, ускорена работа GPU.

## English (EN)
- **Vulkan 1.0 & MaliSX2 0.7.0 Driver Support:** lowered minimum Vulkan requirement from 1.1 to 1.0 for older devices and integrated full `bmdhacks/malisx2` 0.7.0 driver support (including 5th-gen Mali GPUs and Android 9+).
- **Flexible Controls & Overlay Customization:** expanded touch overlay customization (icons, accent colors, stick and button styles) and fixed D-Pad presses triggering left stick animation.
- **Platform Optimizations & Fixes:** redesigned GameCube, Triforce, Wii, and Wii Based overlays without overlaps, disabled Dolphin debug OSD, added Triforce JVS I/O configs and F-Zero License Card bypass, and tuned GPU performance.

## Español (ES)
- **STORM GCW 1.1.0:** Soporte completo de Vulkan 1.0 y controlador `bmdhacks/malisx2` 0.7.0, personalizacion flexible de controles y superposiciones, ademas de mejoras de rendimiento y estabilidad de plataforma.

## Français (FR)
- **STORM GCW 1.1.0:** Prise en charge de Vulkan 1.0 et du pilote `bmdhacks/malisx2` 0.7.0, personnalisation avancee des commandes tactiles, ainsi que des optimisations de performances et correctifs de plateforme.

## Deutsch (DE)
- **STORM GCW 1.1.0:** Volle Vulkan-1.0-Unterstuetzung und `bmdhacks/malisx2` 0.7.0 Treiberintegration, flexible Overlay- und Steuerungsanpassung sowie Plattform-Optimierungen und Fehlerbehebungen.

## Italiano (IT)
- **STORM GCW 1.1.0:** Supporto completo Vulkan 1.0 e driver `bmdhacks/malisx2` 0.7.0, personalizzazione avanzata dei controlli e degli overlay, insieme a miglioramenti di prestazioni e stabilita.

## Português (PT-BR)
- **STORM GCW 1.1.0:** Suporte a Vulkan 1.0 e driver `bmdhacks/malisx2` 0.7.0, personalizacao flexivel de controles e overlays, alem de otimizacoes de desempenho e correcoes de plataforma.

## Bahasa Indonesia (ID)
- **STORM GCW 1.1.0:** Dukungan penuh Vulkan 1.0 dan driver `bmdhacks/malisx2` 0.7.0, kustomisasi kontrol dan overlay yang fleksibel, serta optimasi performa dan perbaikan platform.

## 日本語 (JA)
- **STORM GCW 1.1.0:** Vulkan 1.0対応および `bmdhacks/malisx2` 0.7.0 ドライバー統合、柔軟なオーバーレイ・操作カスタマイズ、プラットフォーム最適化と不具合修正を実施しました。

## 한국어 (KO)
- **STORM GCW 1.1.0:** Vulkan 1.0 지원 및 `bmdhacks/malisx2` 0.7.0 드라이버 통합, 유연한 오버레이 및 컨트롤 사용자 지정, 플랫폼 성능 최적화와 오류 수정을 적용했습니다.

## 简体中文 (ZH-Hans)
- **STORM GCW 1.1.0:** 完整支持 Vulkan 1.0 与 `bmdhacks/malisx2` 0.7.0 驱动，新增灵活的触控覆盖层与按键定制，并进行平台性能优化与问题修复。

## हिन्दी (HI)
- **STORM GCW 1.1.0:** Vulkan 1.0 और `bmdhacks/malisx2` 0.7.0 ड्राइवर समर्थन, लचीला कंट्रोल व ओवरले कस्टमाइजेशन, तथा प्लेटफॉर्म प्रदर्शन अनुकूलन और बग सुधार शामिल किए गए हैं।

---

# STORM GCW 1.0.1

## English (en)
- Fixed Sega Triforce boot by extracting `triforce_bootrom.bin` into both `dolphin-emu/Sys/Triforce/segaboot.gcm` and `dolphin-emu/Sys/segaboot.gcm` alongside full GameCube IPL, DSP/fonts, and Wii SYSCONF/setting staging.
- Overhauled Dolphin HW_RENDER OpenGL/EGL thread lifecycle with `clear_current()`, shared GL context support, Android GLES 3.2 -> 3.1 -> 3.0 fallback, dynamic EFB FBO scaling, and safe zipped disc extraction without crashes on non-disc MAME archives.
- Redesigned touch & Windows overlays to eliminate right-stick overlap across portrait/landscape and added complete GameCube/Panasonic Q/Triforce (Left Stick + D-Pad, C-Stick, A/B/X/Y/Z/L/R/START + Coin/Service/Test) and Wii/Wii Based (1/2/Z/C/ZL/ZR/L/R/-/+/HOME + Shake/IR) controls.
- Compacted RetroAchievements badges to `RA`, made SGW `All` filter first and default, added Libretro MAME + SGW catalog cover art fallback, and scrubbed leftover core labels across all 12 languages.

## Русский (ru)
- Исправлен запуск Sega Triforce: извлечен `triforce_bootrom.bin` в `dolphin-emu/Sys/Triforce/segaboot.gcm` и `dolphin-emu/Sys/segaboot.gcm`, а также настроена полная укладка файлов GameCube IPL, DSP/шрифтов и Wii SYSCONF/setting.
- Переработан жизненный цикл OpenGL/EGL (HW_RENDER) для Dolphin: добавлены `clear_current()`, общий контекст OpenGL, откат Android GLES 3.2 -> 3.1 -> 3.0, динамический размер FBO и безопасная распаковка образов из ZIP без вылетов на недисковых архивах MAME.
- Переработан оверлей управления на Android и Windows: полностью устранено наложение правого стика в портрете и ландшафте, добавлены все кнопки GameCube/Panasonic Q/Triforce и Wii/Wii Based (вкл. C-Stick, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Значок RetroAchievements сокращен до `RA`, фильтр SGW `Все` перенесен на первое место по умолчанию, добавлены индексы обложек MAME + резервная загрузка обложек из SGW и очищены устаревшие строки на всех 12 языках.

## Deutsch (de)
- Sega-Triforce-Start behoben durch Entpacken von `segaboot.gcm` sowie vollstaendiges Staging von GameCube IPL, DSP/Schriften und Wii SYSCONF/setting.
- Dolphin-HW_RENDER-OpenGL/EGL-Lebenszyklus mit `clear_current()`, Shared-Context, GLES-3.2/3.1/3.0-Fallback, dynamischem EFB-FBO und sicherer ZIP-Disc-Pruefung ueberarbeitet.
- Ueberlappungen des rechten Sticks beseitigt und vollstaendige GameCube/Triforce/Wii-Steuerung (C-Stick, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test) ergänzt.
- Kompaktes `RA`-Abzeichen, SGW-Filter `Alle` zuerst, MAME-/SGW-Cover-Fallback und bereinigte Texte in 12 Sprachen.

## Francais (fr)
- Demarrage de Sega Triforce corrige via extraction de `segaboot.gcm` et mise en place complete de GameCube IPL, DSP/polices et Wii SYSCONF/setting.
- Cycle OpenGL/EGL HW_RENDER refondu avec `clear_current()`, contexte partage, repli GLES 3.2/3.1/3.0, FBO dynamique et extraction ZIP securisee.
- Suppression du chevauchement du stick droit et ajout complet des touches GameCube/Triforce/Wii (Stick C, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Badge compact `RA`, filtre SGW `Tout` en premier par defaut, jaquettes MAME/SGW et nettoyage des textes en 12 langues.

## Espanol (es)
- Arranque de Sega Triforce corregido extrayendo `segaboot.gcm` junto con los archivos de sistema GameCube IPL, DSP/fuentes y Wii SYSCONF/setting.
- Ciclo de vida OpenGL/EGL HW_RENDER renovado con `clear_current()`, contexto compartido, respaldo GLES 3.2/3.1/3.0, FBO dinamico y extraccion ZIP segura.
- Eliminado el solapamiento del stick derecho y anadidos controles completos de GameCube/Triforce/Wii (Stick C, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Insignia compacta `RA`, filtro SGW `Todo` primero por defecto, portadas MAME/SGW y textos limpiados en 12 idiomas.

## Italiano (it)
- Avvio Sega Triforce corretto estraendo `segaboot.gcm` e completando i file di sistema GameCube IPL, DSP/font e Wii SYSCONF/setting.
- Ciclo OpenGL/EGL HW_RENDER aggiornato con `clear_current()`, contesto condiviso, fallback GLES 3.2/3.1/3.0, FBO dinamico e gestione sicura degli archivi ZIP.
- Rimosse le sovrapposizioni della levetta destra e aggiunti tutti i controlli GameCube/Triforce/Wii (Stick C, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Badge compatto `RA`, filtro SGW `Tutti` predefinito, copertine MAME/SGW e pulizia dei testi in 12 lingue.

## Portugues (pt)
- Inicializacao do Sega Triforce corrigida com extracao de `segaboot.gcm` e preparacao completa de GameCube IPL, DSP/fontes e Wii SYSCONF/setting.
- Ciclo OpenGL/EGL HW_RENDER atualizado com `clear_current()`, contexto compartilhado, fallback GLES 3.2/3.1/3.0, FBO dinamico e leitura segura de ZIP.
- Sobreposicao do analogico direito removida e controles completos GameCube/Triforce/Wii adicionados (Analogico C, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Distintivo compacto `RA`, filtro SGW `Tudo` em primeiro lugar, capas MAME/SGW e revisao de textos em 12 idiomas.

## 日本語 (ja)
- `triforce_bootrom.bin` を `segaboot.gcm` に展開し、GameCube IPL・DSP/フォント・Wii SYSCONF/setting の配置を完備して Sega Triforce の起動を修正。
- Dolphin HW_RENDER の OpenGL/EGL ライフサイクルに `clear_current()`、共有コンテキスト、GLES 3.2/3.1/3.0 フォールバック、動的 FBO、安全な ZIP 展開を導入。
- 右スティックの重なりを解消し、GameCube/Triforce/Wii の全操作 (Cスティック, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test) を実装。
- 実績バッジを `RA` に短縮し、SGW `すべて` フィルタを先頭・既定化、MAME/SGW カバー補完および 12 言語テキスト整理を実施。

## 简体中文 (zh)
- 提取 `triforce_bootrom.bin` 为 `segaboot.gcm` 并完善 GameCube IPL、DSP/字体及 Wii SYSCONF/setting 部署，修复 Sega Triforce 启动崩溃。
- 重构 Dolphin HW_RENDER 的 OpenGL/EGL 线程生命周期，增加 `clear_current()`、共享上下文、GLES 3.2/3.1/3.0 回退、动态 FBO 与 ZIP 安全校验。
- 消除右摇杆重叠并补全 GameCube/Triforce/Wii 完整按键 (C摇杆, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test)。
- 将成就徽章精简为 `RA`，SGW 默认优先显示 `全部`，新增 MAME 与 SGW 封面回退并清理全部 12 种语言文本。

## 한국어 (ko)
- `triforce_bootrom.bin`을 `segaboot.gcm`으로 추출하고 GameCube IPL, DSP/글꼴 및 Wii SYSCONF/setting 배치를 완료하여 Sega Triforce 부팅 오류를 수정했습니다.
- `clear_current()`, 공유 컨텍스트, GLES 3.2/3.1/3.0 폴백, 동적 FBO 및 안전한 ZIP 추출로 Dolphin HW_RENDER OpenGL/EGL 수명 주기를 개선했습니다.
- 오른쪽 스틱 겹침을 완전히 제거하고 GameCube/Triforce/Wii 전체 버튼(C스틱, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test)을 추가했습니다.
- 배지를 `RA`로 간소화하고 SGW `전체` 필터를 기본 첫 탭으로 설정했으며 MAME/SGW 표지 폴백 및 12개 언어 문자열 정리를 완료했습니다.

## हिन्दी (hi)
- `triforce_bootrom.bin` को `segaboot.gcm` में निकालकर तथा GameCube IPL, DSP/फ़ॉन्ट और Wii SYSCONF/setting जोड़कर Sega Triforce बूट ठीक किया गया।
- `clear_current()`, शेयर्ड कॉन्टेक्स्ट, GLES 3.2/3.1/3.0 फॉलबैक, डायनामिक FBO और सुरक्षित ZIP जांच के साथ Dolphin HW_RENDER OpenGL/EGL जीवनचक्र सुधारा गया।
- दाएँ स्टिक के ओवरलैप को हटाया गया और पूर्ण GameCube/Triforce/Wii नियंत्रण (C-स्टिक, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test) जोड़े गए।
- संक्षिप्त `RA` बैज, डिफ़ॉल्ट रूप से पहला SGW `सभी` फ़िल्टर, MAME/SGW कवर फ़ॉलबैक और सभी 12 भाषाओं की सफाई की गई।

## Bahasa Indonesia (id)
- Memperbaiki boot Sega Triforce dengan mengekstrak `segaboot.gcm` serta menyiapkan GameCube IPL, DSP/font, dan Wii SYSCONF/setting secara lengkap.
- Memperbarui siklus OpenGL/EGL HW_RENDER Dolphin dengan `clear_current()`, shared context, fallback GLES 3.2/3.1/3.0, FBO dinamis, dan ekstraksi ZIP yang aman.
- Menghapus tumpang tindih stik kanan di potret/lanskap dan melengkapi kontrol GameCube/Triforce/Wii (C-Stick, X/Y/Z/ZL/ZR/1/2/C/HOME/Shake/Coin/Service/Test).
- Meringkas lencana menjadi `RA`, menjadikan filter SGW `Semua` pertama & bawaan, menambah fallback sampul MAME/SGW, dan membersihkan teks di 12 bahasa.

---

# STORM GCW 1.0.0

## English (en)
- Initial flagship release of STORM GCW 1.0.0 for Android (ARM64) and Windows (x64).
- Supports all 5 official platforms: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce, and Nintendo Wii Based.
- Powered by STORM CORE (Dolphin Libretro engine) with bundled Sys/, GameCube IPL, and Triforce arcade support, JIT/Dual Core, and fast disc speed.
- Added full GameCube, Panasonic Q, Wiimote (Upright, Sideways, Nunchuk, Classic Pro, MotionPlus + IR touch & gyro), and Triforce / Wii Arcade Coin, Service & Test controls.
- Added 50 interactive 3D hardware console skins (10 per platform), Studio Bezels with Skin-Bezel interlocks, and 6-tier AMD FSR 3.1 upscaling (Super Quality 80% default).
- Full 12-language localization, 4-mode Netplay, RetroAchievements Hardcore support, and STORM GAMES WORLD catalog integration.

## Русский (ru)
- Первый флагманский выпуск STORM GCW 1.0.0 для Android (ARM64) и Windows (x64).
- Поддержка всех 5 официальных платформ: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce и Nintendo Wii Based.
- Единое ядро STORM CORE (движок Dolphin Libretro) со встроенными файлами Sys/, GameCube IPL и поддержкой Triforce, JIT/Dual Core и ускорением привода.
- Полное управление GameCube, Panasonic Q, Wiimote (вертикально, горизонтально, Nunchuk, Classic Pro, MotionPlus + ИК-прицел и гироскоп) и аркадные кнопки Coin/Service/Test для Triforce и Wii Based.
- 50 интерактивных 3D-корпусов консолей (по 10 на каждую платформу), студийные рамки с блокировкой Скин-Рамка и 6 пресетов AMD FSR 3.1 (по умолчанию Super Quality 80%).
- Полная локализация на 12 языков, 4-режимный Netplay, поддержка RetroAchievements и каталог STORM GAMES WORLD.

## Deutsch (de)
- Erste Hauptversion von STORM GCW 1.0.0 fuer Android (ARM64) und Windows (x64).
- Unterstuetzt alle 5 offiziellen Plattformen: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce und Nintendo Wii Based.
- Angetrieben von STORM CORE (Dolphin Libretro) mit integriertem Sys/, GameCube IPL, Triforce-Arcade, JIT/Dual Core und schneller Disc-Lesegeschwindigkeit.
- Vollstaendige Wiimote-Steuerung (Hochkant, Quer, Nunchuk, Classic Pro, MotionPlus + Touch-IR & Gyro) sowie Arcade Coin/Service/Test.
- 50 3D-Konsolengehaeuse, Studio-Bezels, AMD FSR 3.1 (Super Quality 80%), 4-Modi-Netplay und 12 Sprachen.

## Francais (fr)
- Premiere version majeure de STORM GCW 1.0.0 pour Android (ARM64) et Windows (x64).
- Prend en charge les 5 plateformes officielles : Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce et Nintendo Wii Based.
- Propulse par STORM CORE (Dolphin Libretro) avec Sys/ integre, GameCube IPL, arcade Triforce, JIT/Dual Core et lecture rapide.
- Controles complets Wiimote (vertical, horizontal, Nunchuk, Classic Pro, MotionPlus + IR tactile & gyroscope) et boutons arcade Coin/Service/Test.
- 50 coques 3D, bordures Studio, AMD FSR 3.1 (Super Quality 80%), Netplay 4 modes et 12 langues.

## Espanol (es)
- Primer lanzamiento oficial de STORM GCW 1.0.0 para Android (ARM64) y Windows (x64).
- Compatible con las 5 plataformas oficiales: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce y Nintendo Wii Based.
- Impulsado por STORM CORE (Dolphin Libretro) con Sys/ integrado, IPL de GameCube, arcade Triforce, JIT/Dual Core y lectura rapida.
- Controles completos de Wiimote (vertical, horizontal, Nunchuk, Classic Pro, MotionPlus + IR tactil y giroscopio) y botones Coin/Service/Test.
- 50 carcasas 3D, marcos Studio, AMD FSR 3.1 (Super Quality 80%), Netplay de 4 modos y 12 idiomas.

## Italiano (it)
- Prima versione principale di STORM GCW 1.0.0 per Android (ARM64) e Windows (x64).
- Supporta tutte le 5 piattaforme ufficiali: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce e Nintendo Wii Based.
- Basato su STORM CORE (Dolphin Libretro) con Sys/ integrato, GameCube IPL, arcade Triforce, JIT/Dual Core e lettura disco rapida.
- Controlli completi Wiimote (verticale, orizzontale, Nunchuk, Classic Pro, MotionPlus + IR touch e giroscopio) e tasti arcade Coin/Service/Test.
- 50 scocche 3D, cornici Studio, AMD FSR 3.1 (Super Quality 80%), Netplay a 4 modalita e 12 lingue.

## Portugues (pt)
- Lancamento inicial do STORM GCW 1.0.0 para Android (ARM64) e Windows (x64).
- Suporte completo as 5 plataformas oficiais: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce e Nintendo Wii Based.
- Alimentado por STORM CORE (Dolphin Libretro) com Sys/ integrado, GameCube IPL, arcade Triforce, JIT/Dual Core e leitura rapida.
- Controles completos Wiimote (vertical, horizontal, Nunchuk, Classic Pro, MotionPlus + IR por toque e giroscopio) e botoes Coin/Service/Test.
- 50 carcacas 3D, molduras Studio, AMD FSR 3.1 (Super Quality 80%), Netplay em 4 modos e 12 idiomas.

## 日本語 (ja)
- Android (ARM64) および Windows (x64) 向け STORM GCW 1.0.0 初回リリース。
- 公式5機種に対応: Nintendo GameCube、Panasonic Q、Nintendo Wii、Sega Triforce、Nintendo Wii Based。
- STORM CORE (Dolphin Libretro) を搭載し、Sys/・GameCube IPL・Triforce対応、JIT/デュアルコア、高速ディスク読み込みを実現。
- Wiiリモコン各モード (縦持ち・横持ち・ヌンチャク・クラシックPRO・モーションプラス + タッチIR/ジャイロ) とアーケードCoin/Service/Test操作を搭載。
- 50種類の3D本体スキン、スタジオベゼル、AMD FSR 3.1 (標準 Super Quality 80%)、4モードNetplay、12言語ローカライズ。

## 简体中文 (zh)
- 面向 Android (ARM64) 与 Windows (x64) 的 STORM GCW 1.0.0 正式首发版。
- 完整支持 5 个官方平台: Nintendo GameCube、Panasonic Q、Nintendo Wii、Sega Triforce 与 Nintendo Wii Based。
- 基于 STORM CORE (Dolphin Libretro 引擎)，内置 Sys/、GameCube IPL 与 Triforce 支持，提供 JIT/双核与高速光驱加速。
- 支持完整的 Wiimote 模式 (竖握、横握、双截棍、经典手柄 Pro、MotionPlus + 触控 IR 与陀螺仪) 以及街机 Coin/Service/Test 按键。
- 内置 50 款 3D 机身皮肤、Studio 边框联动锁定、AMD FSR 3.1 (默认 Super Quality 80%)、4 模式联机与 12 种语言本地化。

## 한국어 (ko)
- Android (ARM64) 및 Windows (x64)용 STORM GCW 1.0.0 첫 정식 출시.
- 공식 5개 플랫폼 지원: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce, Nintendo Wii Based.
- 내장 Sys/, GameCube IPL 및 Triforce 지원과 JIT/듀얼 코어, 고속 디스크 속도를 갖춘 STORM CORE (Dolphin Libretro) 기반.
- Wiimote 전 모드(세로, 가로, 눈차크, 클래식 프로, 모션플러스 + 터치 IR 및 자이로)와 아케이드 Coin/Service/Test 조작 지원.
- 50종의 3D 콘솔 스킨, 스튜디오 베젤, AMD FSR 3.1(기본 Super Quality 80%), 4모드 넷플레이 및 12개 언어 지원.

## हिन्दी (hi)
- Android (ARM64) और Windows (x64) के लिए STORM GCW 1.0.0 की पहली प्रमुख रिलीज़।
- सभी 5 आधिकारिक प्लेटफ़ॉर्म का समर्थन: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce और Nintendo Wii Based।
- बंडल Sys/, GameCube IPL, Triforce सहायता, JIT/डुअल कोर और तेज़ डिस्क गति के साथ STORM CORE (Dolphin Libretro) द्वारा संचालित।
- पूर्ण Wiimote नियंत्रण (सीधा, आड़ा, ननचक, क्लासिक प्रो, MotionPlus + टच IR और जायरो) तथा आर्केड Coin/Service/Test बटन।
- 50 3D कंसोल स्किन, स्टूडियो बेज़ल, AMD FSR 3.1 (डिफ़ॉल्ट Super Quality 80%), 4-मोड नेटप्ले और 12 भाषाएँ।

## Bahasa Indonesia (id)
- Rilis perdana STORM GCW 1.0.0 untuk Android (ARM64) dan Windows (x64).
- Mendukung semua 5 platform resmi: Nintendo GameCube, Panasonic Q, Nintendo Wii, Sega Triforce, dan Nintendo Wii Based.
- Didukung oleh STORM CORE (Dolphin Libretro) dengan Sys/ bawaan, GameCube IPL, arkade Triforce, JIT/Dual Core, dan kecepatan disk cepat.
- Kontrol Wiimote lengkap (vertikal, horizontal, Nunchuk, Classic Pro, MotionPlus + IR sentuh & giroskop) serta tombol arkade Coin/Service/Test.
- 50 skin konsol 3D, Studio Bezel, AMD FSR 3.1 (default Super Quality 80%), Netplay 4 mode, dan 12 bahasa lengkap.
