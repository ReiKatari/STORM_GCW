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
