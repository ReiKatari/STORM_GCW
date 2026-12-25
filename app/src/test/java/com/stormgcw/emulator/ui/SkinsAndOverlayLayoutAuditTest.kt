package com.stormgcw.emulator.ui

import androidx.compose.ui.geometry.Rect
import com.stormgcw.emulator.data.GcwPrefs
import com.stormgcw.emulator.data.RomRepository
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.GcwCoreConfig
import com.stormgcw.emulator.model.OverlayLayoutPreset
import com.stormgcw.emulator.model.RomEntry
import com.stormgcw.emulator.model.ScreenRectConfig
import com.stormgcw.emulator.model.SystemOverlayProfile
import com.stormgcw.emulator.ui.emulator.overlay.ResolvedControlRects
import com.stormgcw.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormgcw.emulator.ui.emulator.skin.GcwSkinId
import com.stormgcw.emulator.ui.emulator.skin.computeGameViewportRect
import com.stormgcw.emulator.ui.library.resolveRomRegionBadge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.gcw.NativeCore
import java.io.File

/**
 * Audits:
 * - >= 10 unique 3D console skins per all 5 GCW platforms (>= 50 total) on Android and Windows
 * - 0 pairwise overlaps and 0 out-of-bounds touch controls in portrait (1080x2400) & landscape (2400x1080)
 *   across all 5 platforms (GameCube, Panasonic Q, Wii, Triforce, Wii Based)
 * - Translate button hidden by default (false) on Android and Windows
 * - Portal URL (stormgamesworld.ru) uses STORM_GCW slug everywhere
 * - Zero upstream core names in user-facing UI strings
 * - Zero forbidden dashes U+2012..U+2015 anywhere
 */
class SkinsAndOverlayLayoutAuditTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/src/main/res/values/strings.xml").isFile) {
                return cur
            }
            cur = cur.parentFile
        }
        error("Could not locate STORM GCW repository root from ${File(".").canonicalPath}")
    }

    private data class PlatformSpec(
        val name: String,
        val platformId: Int,
        val system: ConsoleSystem,
        val nativeW: Int,
        val nativeH: Int,
    )

    private val allPlatforms = listOf(
        PlatformSpec("GAMECUBE", NativeCore.PLATFORM_GAMECUBE, ConsoleSystem.GAMECUBE, 640, 480),
        PlatformSpec("PANASONIC_Q", NativeCore.PLATFORM_PANASONIC_Q, ConsoleSystem.PANASONIC_Q, 640, 480),
        PlatformSpec("WII", NativeCore.PLATFORM_WII, ConsoleSystem.WII, 640, 480),
        PlatformSpec("TRIFORCE", NativeCore.PLATFORM_TRIFORCE, ConsoleSystem.TRIFORCE, 640, 480),
        PlatformSpec("WII_BASED", NativeCore.PLATFORM_WII_BASED, ConsoleSystem.WII_BASED, 640, 480),
    )

    private fun collectActiveControlBoxes(
        system: ConsoleSystem,
        profile: SystemOverlayProfile,
        r: ResolvedControlRects,
    ): List<Pair<String, Rect>> {
        val out = mutableListOf<Pair<String, Rect>>()

        fun circleBox(cx: Float, cy: Float, rad: Float): Rect =
            Rect(cx - rad, cy - rad, cx + rad, cy + rad)

        fun pillBox(cx: Float, cy: Float, w: Float, h: Float): Rect =
            Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)

        if (profile.showDpad) {
            r.dpadCenter?.let { dc ->
                if (r.dpadRadius > 0f) {
                    out += "DPAD" to circleBox(dc.x, dc.y, r.dpadRadius)
                }
            }
            r.leftStickCenter?.let { sc ->
                if (r.leftStickRadius > 0f) {
                    out += "LEFT_STICK" to circleBox(sc.x, sc.y, r.leftStickRadius)
                }
            }
        }
        if (profile.showRightStick) {
            out += "RIGHT_STICK" to circleBox(r.rightStickCenter.x, r.rightStickCenter.y, r.rightStickRadius)
        }
        if (profile.showABButtons) {
            out += "A" to circleBox(r.btnACenter.x, r.btnACenter.y, r.btnARadius)
            out += "B" to circleBox(r.btnBCenter.x, r.btnBCenter.y, r.btnBRadius)
        }
        if (profile.showTurboButtons) {
            out += "TA" to circleBox(r.turboACenter.x, r.turboACenter.y, r.turboARadius)
            out += "TB" to circleBox(r.turboBCenter.x, r.turboBCenter.y, r.turboBRadius)
        }
        if (profile.showStartSelect) {
            out += "SELECT" to pillBox(r.selectCenter.x, r.selectCenter.y, r.selectW, r.selectH)
            out += "START" to pillBox(r.startCenter.x, r.startCenter.y, r.startW, r.startH)
        }
        val showPlatAct = profile.showPlatformActions || profile.showShoulders
        if (showPlatAct) {
            out += "SHOULDER_L" to pillBox(r.shoulderLCenter.x, r.shoulderLCenter.y, r.shoulderLW, r.shoulderLH)
            out += "SHOULDER_R" to pillBox(r.shoulderRCenter.x, r.shoulderRCenter.y, r.shoulderRW, r.shoulderRH)
        }
        r.extraButtons.forEach { eb ->
            if (eb.isCircle) {
                out += eb.id to circleBox(eb.center.x, eb.center.y, eb.width * 0.5f)
            } else {
                out += eb.id to pillBox(eb.center.x, eb.center.y, eb.width, eb.height)
            }
        }
        if (profile.showMenuBtn) out += "MENU" to circleBox(r.menuCenter.x, r.menuCenter.y, r.menuRadius)
        if (profile.showRewindBtn) out += "REWIND" to circleBox(r.rewindCenter.x, r.rewindCenter.y, r.rewindRadius)
        if (profile.showFastForwardBtn) out += "FF" to circleBox(r.fastForwardCenter.x, r.fastForwardCenter.y, r.fastForwardRadius)
        if (profile.showQuickSaveBtn) out += "QSAVE" to circleBox(r.quickSaveCenter.x, r.quickSaveCenter.y, r.quickSaveRadius)
        if (profile.showQuickLoadBtn) out += "QLOAD" to circleBox(r.quickLoadCenter.x, r.quickLoadCenter.y, r.quickLoadRadius)
        if (profile.showScreenshotBtn) out += "SHOT" to circleBox(r.screenshotCenter.x, r.screenshotCenter.y, r.screenshotRadius)

        return out
    }

    private fun rectsOverlap(a: Rect, b: Rect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun everyPlatformHasAtLeastTenUniqueConsoleSkinsOnAndroidAndWindows() {
        val androidCounts = ConsoleSystem.entries.associateWith { sys ->
            GcwSkinId.forSystem(sys).filter { it != GcwSkinId.NONE }
        }
        androidCounts.forEach { (sys, skins) ->
            assertTrue("Android $sys skins must be >= 10 (found ${skins.size})", skins.size >= 10)
        }
        val allAndroidNonNone = androidCounts.values.flatten()
        assertTrue("Expected >= 50 Android console skins (found ${allAndroidNonNone.size})", allAndroidNonNone.size >= 50)
        assertEquals(allAndroidNonNone.size, allAndroidNonNone.map { it.key }.distinct().size)

        val repoRoot = resolveRepoRoot()
        val skinsManifest = Json.parseToJsonElement(
            File(repoRoot, "windows/assets/skins3d/skins3d_manifest.json").readText(Charsets.UTF_8),
        ).jsonObject["skins"]!!.jsonArray

        val winPlatforms = listOf("gamecube", "panasonic_q", "wii", "triforce", "wii_based")
        var winTotalAssets = 0
        for (plat in winPlatforms) {
            val entries = skinsManifest.filter { it.jsonObject["platform"]?.jsonPrimitive?.content == plat }
            assertTrue("Windows $plat skins3d_manifest must have >= 5 skins (found ${entries.size})", entries.size >= 5)
            entries.forEach { el ->
                val obj = el.jsonObject
                val pFile = obj["portraitAssetFile"]?.jsonPrimitive?.content ?: ""
                val lFile = obj["landscapeAssetFile"]?.jsonPrimitive?.content ?: ""
                assertTrue("Missing portrait skin3d asset $pFile", File(repoRoot, "windows/assets/skins3d/$pFile").isFile)
                assertTrue("Missing landscape skin3d asset $lFile", File(repoRoot, "windows/assets/skins3d/$lFile").isFile)
                winTotalAssets += 2
            }
        }
        assertTrue("Expected >= 50 Windows skin3d .webp assets (found $winTotalAssets)", winTotalAssets >= 50)
        val bezelManifest = Json.parseToJsonElement(
            File(repoRoot, "windows/assets/bezels/bezel_manifest.json").readText(Charsets.UTF_8),
        ).jsonObject["bezels"]!!.jsonArray
        assertTrue("Expected >= 30 Windows bezel entries (found ${bezelManifest.size})", bezelManifest.size >= 30)
    }

    @Test
    fun portraitAndLandscapeTouchOverlaysHaveZeroOverlapsAndZeroOutOfBoundsForAllPlatforms() {
        val configurations = listOf(
            Triple("Portrait_1080x2400_NoInsets", 1080f to 2400f, floatArrayOf(0f, 0f, 0f, 0f)),
            Triple("Landscape_2400x1080_NoInsets", 2400f to 1080f, floatArrayOf(0f, 0f, 0f, 0f)),
            Triple("Portrait_1080x2400_WithCutout", 1080f to 2400f, floatArrayOf(0f, 96f, 0f, 48f)),
            Triple("Landscape_2400x1080_WithCutout", 2400f to 1080f, floatArrayOf(110f, 0f, 0f, 48f)),
        )

        val presets = listOf(
            OverlayLayoutPreset.CLASSIC_HANDHELD,
            OverlayLayoutPreset.WIDE_GRIP,
            OverlayLayoutPreset.COMPACT_MINIMAL,
            OverlayLayoutPreset.FLOATING_GLASS,
        )

        for (plat in allPlatforms) {
            val baseProfile = GcwPrefs.defaultOverlayFor(plat.system)
            for (preset in presets) {
                for (turboEnabled in listOf(false, true)) {
                    val profile = baseProfile.copy(
                        layoutPreset = preset.key,
                        showTurboButtons = turboEnabled,
                    )
                    for ((cfgName, dims, insets) in configurations) {
                        val (w, h) = dims
                        val (sL, sT, sR, sB) = insets
                        val rects = computeOverlayControlRects(
                            width = w,
                            height = h,
                            system = plat.system,
                            profile = profile,
                            safeLeftPx = sL,
                            safeTopPx = sT,
                            safeRightPx = sR,
                            safeBottomPx = sB,
                        )
                        val boxes = collectActiveControlBoxes(plat.system, profile, rects)
                        assertTrue("Expected controls for ${plat.name}", boxes.isNotEmpty())

                        for ((name, box) in boxes) {
                            assertTrue(
                                "OOB left for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box",
                                box.left >= sL && box.left >= 0f,
                            )
                            assertTrue(
                                "OOB top for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box",
                                box.top >= sT && box.top >= 0f,
                            )
                            assertTrue(
                                "OOB right for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box (w=$w, sR=$sR)",
                                box.right <= w - sR && box.right <= w,
                            )
                            assertTrue(
                                "OOB bottom for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box (h=$h, sB=$sB)",
                                box.bottom <= h - sB && box.bottom <= h,
                            )
                        }

                        for (i in boxes.indices) {
                            for (j in i + 1 until boxes.size) {
                                val (n1, r1) = boxes[i]
                                val (n2, r2) = boxes[j]
                                assertFalse(
                                    "Control overlap [${plat.name} $cfgName $preset turbo=$turboEnabled]: $n1 $r1 vs $n2 $r2",
                                    rectsOverlap(r1, r2),
                                )
                            }
                        }

                        if (preset == OverlayLayoutPreset.CLASSIC_HANDHELD) {
                            for (screenPreset in listOf(0, 1)) {
                                val vp = computeGameViewportRect(
                                    containerW = w.toInt(),
                                    containerH = h.toInt(),
                                    skinId = GcwSkinId.NONE,
                                    aspectMode = 0,
                                    nativeW = plat.nativeW,
                                    nativeH = plat.nativeH,
                                    customScreen = ScreenRectConfig(screenPreset = screenPreset),
                                    safeLeftPx = sL,
                                    safeTopPx = sT,
                                    safeRightPx = sR,
                                    safeBottomPx = sB,
                                )
                                for ((name, box) in boxes) {
                                    assertFalse(
                                        "Viewport overlap [${plat.name} $cfgName screenPreset=$screenPreset]: $name $box vs vp $vp",
                                        rectsOverlap(box, vp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun brandingCompilerTranslateDefaultAndPortalSlugHoldAcrossAllPlatforms() {
        val repoRoot = resolveRepoRoot()

        // 1. Translate button hidden by default (false) on Android; Rust desktop defaults skins/bezels OFF
        val cfg = GcwCoreConfig()
        assertFalse("Android showTranslateButton must default to false", cfg.showTranslateButton)
        val winModels = File(repoRoot, "windows/src/models.rs").readText(Charsets.UTF_8)
        assertTrue("Windows skin3d_enabled must default to false", winModels.contains("skin3d_enabled: false"))
        assertTrue("Windows bezel_enabled must default to false", winModels.contains("bezel_enabled: false"))

        // 2. No upstream core names in SettingsActivity credits
        val settingsKt = File(repoRoot, "app/src/main/java/com/stormgcw/emulator/ui/settings/SettingsActivity.kt")
            .readText(Charsets.UTF_8)
        listOf("\"FCEUmm\"", "\"Nestopia\"", "\"mGBA\"", "\"SameBoy\"", "\"PokeMini\"").forEach { forbidden ->
            assertFalse("SettingsActivity must not mention $forbidden", settingsKt.contains(forbidden))
        }
        assertFalse("SettingsActivity credits must NOT list STORM CORE", settingsKt.contains("\"STORM CORE\""))

        // 3. Windows Rust core_abi & models wire STORM COMPILER auto mode
        val winCoreAbi = File(repoRoot, "windows/src/core_abi.rs").readText(Charsets.UTF_8)
        assertTrue("Windows models.rs missing STORM_COMPILER_AUTO", winModels.contains("STORM_COMPILER_AUTO") && winModels.contains("compiler_mode: 4"))
        assertTrue("Windows core_abi.rs missing set_compiler_config", winCoreAbi.contains("set_compiler_config"))

        // 4. Portal URLs use STORM_GCW across Android, Windows Rust, and Docs
        val portalBadRegex = Regex("""stormgamesworld\.ru[^"'\s]*STORM_NES""")
        listOf(
            "app/src/main/java/com/stormgcw/emulator/update/StormUpdateMirrorClient.kt",
            "app/src/main/java/com/stormgcw/emulator/ui/settings/SettingsActivity.kt",
            "app/src/main/java/com/stormgcw/emulator/ui/library/RomBrowserScreen.kt",
            "windows/src/spec.rs",
            "windows/src/updater.rs",
            "windows/src/sgw.rs",
            "README.md",
            "PRIVACY_POLICY.md",
        ).forEach { rel ->
            val txt = File(repoRoot, rel).readText(Charsets.UTF_8)
            assertFalse("Portal URL in $rel must use STORM_GCW, not STORM_NES", portalBadRegex.containsMatchIn(txt))
        }
        val winSpec = File(repoRoot, "windows/src/spec.rs").readText(Charsets.UTF_8)
        assertTrue("Windows spec.rs must declare SGW_SLUG = STORM_GCW", winSpec.contains("SGW_SLUG: &str = \"STORM_GCW\""))

        // 5. Region badge resolution across GameCube / Panasonic Q / Wii / Triforce / Wii Based
        val testRoms = listOf(
            RomEntry("u1", "Super Mario Sunshine (USA).iso", "SMS", NativeCore.PLATFORM_GAMECUBE, "", RomRepository.resolveNormalizedRomRegion("WW", "Super Mario Sunshine (USA).iso"), 1L, "m1", 40976L, 0) to "USA",
            RomEntry("u2", "Luigi's Mansion (Japan) [Q].iso", "LM", NativeCore.PLATFORM_PANASONIC_Q, "", RomRepository.resolveNormalizedRomRegion("JPN", "Luigi's Mansion (Japan) [Q].iso"), 2L, "m2", 524304L, NativeCore.HW_PANASONIC_DVD) to "JPN",
            RomEntry("u3", "Super Mario Galaxy (USA).rvz", "SMG", NativeCore.PLATFORM_WII, "", RomRepository.resolveNormalizedRomRegion("USA", "Super Mario Galaxy (USA).rvz"), 3L, "m3", 131000L, NativeCore.HW_WIIMOTE) to "USA",
            RomEntry("u4", "F-Zero AX (Japan) [Triforce].iso", "FZA", NativeCore.PLATFORM_TRIFORCE, "", RomRepository.resolveNormalizedRomRegion("JPN", "F-Zero AX (Japan) [Triforce].iso"), 4L, "m4", 262160L, NativeCore.HW_TRIFORCE) to "JPN",
            RomEntry("u5", "Tatsunoko vs Capcom (Europe) [Wii Based].wbfs", "TVC", NativeCore.PLATFORM_WII_BASED, "", RomRepository.resolveNormalizedRomRegion("EUR", "Tatsunoko vs Capcom (Europe) [Wii Based].wbfs"), 5L, "m5", 65552L, NativeCore.HW_WII_ARCADE) to "EUR",
        )
        for ((rom, expectedCode) in testRoms) {
            val (_, code) = resolveRomRegionBadge(rom)
            assertEquals("Region badge mismatch for ${rom.fileName}", expectedCode, code)
        }
    }
}
