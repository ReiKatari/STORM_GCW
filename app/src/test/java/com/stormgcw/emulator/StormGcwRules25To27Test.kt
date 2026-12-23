package com.stormgcw.emulator

import com.stormgcw.emulator.data.RetroArchShaderPreset
import com.stormgcw.emulator.data.ShaderRepository
import com.stormgcw.emulator.sgw.SgwVersionMatcher
import com.stormgcw.emulator.ui.common.BUILTIN_DISPLAY_FILTERS
import com.stormgcw.emulator.ui.common.GalleryEntry
import com.stormgcw.emulator.ui.common.resolveSelectedGalleryKey
import com.stormgcw.emulator.ui.emulator.overlay.SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS
import com.stormgcw.emulator.ui.emulator.overlay.SPEED_HOTKEY_HOLD_THRESHOLD_MS
import com.stormgcw.emulator.ui.emulator.overlay.STORM_FF_SPEED_PRESETS
import com.stormgcw.emulator.ui.emulator.overlay.STORM_RW_SPEED_PRESETS
import com.stormgcw.emulator.ui.emulator.overlay.SpeedHotkeyGestureController
import com.stormgcw.emulator.ui.sgw.iconResForSgwRegion
import com.stormgcw.emulator.ui.sgw.iconResForSgwSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.gcw.NativeCore
import java.io.File

class StormGcwRules25To27Test {

    private fun resolveProjectRoot(): File {
        val cwd = File(".").absoluteFile
        return listOf(cwd, cwd.parentFile, cwd.parentFile?.parentFile)
            .filterNotNull()
            .firstOrNull { File(it, "app/src/main/assets/shaders/shaders_catalog.json").isFile }
            ?: cwd
    }

    @Test
    fun rule25_all11RegionAndSourceIconsDeployedAndWiredOnAndroidAndWindows() {
        val root = resolveProjectRoot()
        val requiredIcons = listOf(
            "ic_reg_all.png",
            "ic_reg_usa.png",
            "ic_reg_eur.png",
            "ic_reg_jpn.png",
            "ic_reg_ww.png",
            "ic_reg_bra.png",
            "ic_reg_kor.png",
            "ic_src_all.png",
            "ic_src_storm_team.png",
            "ic_src_installed.png",
            "ic_src_other_team.png",
            "ic_cat_translations.png",
        )
        for (icon in requiredIcons) {
            assertTrue(
                "Android icon missing: $icon",
                File(root, "app/src/main/res/drawable-nodpi/$icon").isFile,
            )
            assertTrue(
                "Windows icon missing: $icon",
                File(root, "windows/src/StormGcw.UI/Assets/Icons/Dropdowns/$icon").isFile,
            )
        }

        // Android Region mapping + fallback -> ic_reg_ww
        assertEquals(R.drawable.ic_reg_all, iconResForSgwRegion(null))
        assertEquals(R.drawable.ic_reg_all, iconResForSgwRegion("ALL"))
        assertEquals(R.drawable.ic_reg_usa, iconResForSgwRegion("USA"))
        assertEquals(R.drawable.ic_reg_eur, iconResForSgwRegion("EUR"))
        assertEquals(R.drawable.ic_reg_jpn, iconResForSgwRegion("JPN"))
        assertEquals(R.drawable.ic_reg_ww, iconResForSgwRegion("WW"))
        assertEquals(R.drawable.ic_reg_bra, iconResForSgwRegion("BRA"))
        assertEquals(R.drawable.ic_reg_kor, iconResForSgwRegion("KOR"))
        assertEquals(R.drawable.ic_reg_ww, iconResForSgwRegion("UNKNOWN_REG"))

        // Android Source/Team mapping + any other team -> ic_src_other_team
        assertEquals(R.drawable.ic_src_all, iconResForSgwSource("ALL"))
        assertEquals(R.drawable.ic_src_storm_team, iconResForSgwSource("STORM TEAM"))
        assertEquals(R.drawable.ic_cat_translations, iconResForSgwSource("TRANSLATIONS"))
        assertEquals(R.drawable.ic_src_installed, iconResForSgwSource("INSTALLED"))
        assertEquals(R.drawable.ic_src_other_team, iconResForSgwSource("Shedevr"))
        assertEquals(R.drawable.ic_src_other_team, iconResForSgwSource("Chief-NET"))

        // Region normalization supports BRA & KOR
        assertEquals(listOf("BR", "KR"), SgwVersionMatcher.normalizeRegions(listOf("BRA", "Korea")))

        // Windows Dropdown wiring checks
        val winIcons = File(root, "windows/src/StormGcw.UI/Common/StormDropdownIcons.cs").readText(Charsets.UTF_8)
        val winCatalog = File(root, "windows/src/StormGcw.UI/Views/Sections/CatalogView.cs").readText(Charsets.UTF_8)
        assertTrue(winIcons.contains("IconFileNameForRegion"))
        assertTrue(winIcons.contains("IconFileNameForSource"))
        assertTrue(winCatalog.contains("_sourceDropdown"))
        assertTrue(winCatalog.contains("_regionDropdown"))
        assertTrue(winCatalog.contains("IconFileNameForSource") || winCatalog.contains("StormPlatformDropdownHelper.GetSourceTeamIconFile"))
        assertTrue(winCatalog.contains("IconFileNameForRegion") || winCatalog.contains("StormPlatformDropdownHelper.GetRegionIconFile"))
    }

    @Test
    fun rule26_shaderCatalogDeduplicatedAndStrictSingleRowSelection() {
        val root = resolveProjectRoot()
        for (rel in listOf(
            "app/src/main/assets/shaders/shaders_catalog.json",
            "windows/assets/shaders/shaders_catalog.json",
        )) {
            val arr = Json.parseToJsonElement(File(root, rel).readText(Charsets.UTF_8)).jsonArray
            val ids = HashSet<String>()
            val paths = HashSet<String>()
            for (el in arr) {
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: ""
                val fb = obj["slangpFallback"]?.jsonPrimitive?.content ?: ""
                val pp = obj["presetPath"]?.jsonPrimitive?.content ?: ""
                val path = fb.ifBlank { pp }.lowercase()
                assertTrue("Duplicate shader id in $rel: $id", ids.add(id))
                if (path.isNotBlank()) {
                    assertTrue("Duplicate shader path in $rel: $path", paths.add(path))
                }
            }
            assertFalse("Duplicate dot_glsl alias must be removed from $rel", ids.contains("dot_glsl"))
            assertFalse("Duplicate ds_builtin_lcd alias must be removed from $rel", ids.contains("ds_builtin_lcd"))
            assertFalse("Duplicate ds_builtin_hq4x alias must be removed from $rel", ids.contains("ds_builtin_hq4x"))
        }

        // Deduplication helper collapses duplicate aliases across folders
        val dupPresets = listOf(
            RetroArchShaderPreset("dot_matrix_slang", "Dot Matrix", "", "/shaders/handheld/dot.slangp"),
            RetroArchShaderPreset("dot.slangp", "Dot Matrix", "", "/shaders/dot.slangp"),
            RetroArchShaderPreset("ra_lcd3x", "LCD3x", "", "/shaders/handheld/lcd3x.slangp"),
            RetroArchShaderPreset("lcd3x-sharp.slangp", "LCD3x Sharp", "", "/shaders/lcd3x-sharp.slangp"),
            RetroArchShaderPreset("storm_fsr1", "FSR 1", "", "/shaders/fsr1-easu-rcas.slangp"),
            RetroArchShaderPreset("ra_crt_lottes", "CRT Lottes", "", "/shaders/crt/crt-lottes.slangp"),
        )
        val deduped = ShaderRepository.deduplicateShaderPresets(dupPresets)
        assertEquals(listOf("dot_matrix_slang", "ra_lcd3x", "ra_crt_lottes"), deduped.map { it.id })

        // Strict single-row selection: at most 1 entry matches
        val entries: List<GalleryEntry> = BUILTIN_DISPLAY_FILTERS.map { GalleryEntry.BuiltinFilter(it) } +
            deduped.map { GalleryEntry.SlangpPreset(it) }

        val selSlangpKey = resolveSelectedGalleryKey(
            entries = entries,
            stagedFilter = NativeCore.FILTER_NEAREST,
            stagedSlangpPath = "/shaders/handheld/dot.slangp",
        )
        assertEquals("slangp_dot_matrix_slang", selSlangpKey)
        assertEquals(1, entries.count { it.stableKey == selSlangpKey })

        val selBuiltinKey = resolveSelectedGalleryKey(
            entries = entries,
            stagedFilter = NativeCore.FILTER_CRT_SCANLINES,
            stagedSlangpPath = "",
        )
        assertEquals("builtin_${NativeCore.FILTER_CRT_SCANLINES}", selBuiltinKey)
        assertEquals(1, entries.count { it.stableKey == selBuiltinKey })

        // Windows strict selection & dedup checks
        val winEngine = File(root, "windows/src/StormGcw.UI/Views/Emulation/RetroArchSkslShaderEngine.cs").readText(Charsets.UTF_8)
        val winSettings = File(root, "windows/src/StormGcw.UI/Views/Settings/SettingsView.cs").readText(Charsets.UTF_8)
        assertTrue(winEngine.contains("CanonicalShaderKey"))
        assertTrue(winEngine.contains("NormalizeShaderPath"))
        assertTrue(winSettings.contains("selectedEntryId"))
        assertTrue(winSettings.contains("string.Equals(entry.Id, selectedEntryId"))
    }

    @Test
    fun rule27_unifiedSpeedHotkeyGesturesWorkForTapHoldAndDoubleTap() {
        assertEquals(260L, SPEED_HOTKEY_HOLD_THRESHOLD_MS)
        assertEquals(450L, SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS)
        assertEquals(listOf(1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 8.0f), STORM_FF_SPEED_PRESETS)
        assertEquals(listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f), STORM_RW_SPEED_PRESETS)

        var active = false
        var radialOpens = 0
        val controller = SpeedHotkeyGestureController(
            isCurrentlyActive = { active },
            onActiveChanged = { active = it },
            onOpenRadialMenu = { radialOpens++ },
        )

        // 1. Single short tap (< 260ms) -> Toggle ON, then spaced tap -> Toggle OFF
        controller.onPressDown(100L)
        controller.onPressUp(200L)
        assertTrue("Short tap must toggle ON", active)
        assertEquals(0, radialOpens)

        controller.onPressDown(700L)
        controller.onPressUp(800L)
        assertFalse("Second spaced tap must toggle OFF", active)
        assertEquals(0, radialOpens)

        // 2. Press-and-hold (>= 260ms) -> Momentary active while held, OFF on release, NO radial wheel
        controller.onPressDown(1300L)
        controller.onHoldTimerElapsed(1560L)
        assertTrue("Hold must activate while held", active)
        assertEquals(0, radialOpens)
        controller.onPressUp(1900L)
        assertFalse("Hold release must deactivate", active)
        assertEquals("Hold must NEVER open radial wheel", 0, radialOpens)

        // 3. Fast Double-Tap (<= 280ms) from OFF -> restores OFF and opens radial wheel
        active = false
        controller.onPressDown(2000L)
        controller.onPressUp(2060L)
        assertTrue(active)
        controller.onPressDown(2180L)
        controller.onPressUp(2240L)
        assertFalse("Double-tap from OFF must restore OFF state", active)
        assertEquals("Double-tap must open radial wheel", 1, radialOpens)

        // 4. Fast Double-Tap (<= 280ms) from ON -> restores ON and opens radial wheel
        active = true
        controller.onPressDown(3000L)
        controller.onPressUp(3050L)
        assertFalse(active)
        controller.onPressDown(3150L)
        controller.onPressUp(3210L)
        assertTrue("Double-tap from ON must restore ON state", active)
        assertEquals(2, radialOpens)

        // 5. Tap 1 followed quickly by Hold on 2nd press -> momentary hold, OFF on release, NO radial wheel
        active = false
        controller.onPressDown(4000L)
        controller.onPressUp(4050L)
        controller.onPressDown(4150L)
        controller.onHoldTimerElapsed(4410L)
        assertTrue(active)
        controller.onPressUp(4700L)
        assertFalse(active)
        assertEquals(2, radialOpens)

        // Android & Windows mutual exclusion + auto-disable checks
        val root = resolveProjectRoot()
        val emuAct = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuAct.contains("fun applyRewindState"))
        assertTrue(emuAct.contains("if (enabled && fastForward.get())"))
        assertTrue(emuAct.contains("if (enabled && rewindHeld.get())"))
        assertTrue(emuAct.contains("if (paused && rewindHeld.get())"))

        val winSession = File(root, "windows/src/StormGcw.Core/Engine/GcwEmulatorSession.cs").readText(Charsets.UTF_8)
        assertTrue(winSession.contains("SetRewindLatched"))
        assertTrue(winSession.contains("_uiRewindLatched"))
        assertNotNull(File(root, "windows/src/StormGcw.UI/Views/Emulation/SpeedHotkeyGestureController.cs"))
    }
}
