package com.stormgcw.emulator.ui

import com.stormgcw.emulator.ui.emulator.overlay.STORM_FF_SPEED_PRESETS
import com.stormgcw.emulator.ui.emulator.overlay.findClosestFastForwardPresetIndex
import com.stormgcw.emulator.ui.emulator.overlay.formatFastForwardSpeedLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wave3UiAndL10nContractTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (cur != null && File(cur, "app/build.gradle.kts").isFile) return cur!!
            cur = cur?.parentFile
        }
        return File("""F:\STORM GCW""")
    }

    @Test
    fun speedPresetsAndRuntimeWiringMatchWave3() {
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f), STORM_FF_SPEED_PRESETS)
        assertEquals("0.5x", formatFastForwardSpeedLabel(0.5f, "MAX"))
        assertEquals("MAX", formatFastForwardSpeedLabel(16.0f, "MAX"))
        assertEquals(0, findClosestFastForwardPresetIndex(0.5f))
        assertEquals(7, findClosestFastForwardPresetIndex(16.0f))

        val root = resolveRepoRoot()
        val emuKt = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("autoLoadOnStart"))
        assertTrue(emuKt.contains("autoSaveOnExit"))
        assertTrue(emuKt.contains("periodicAutoSaveMin"))
        assertTrue(emuKt.contains("ffIsSlow"))
        assertFalse(emuKt.contains(".coerceIn(1.5f, 8.0f)"))
    }

    @Test
    fun hotkeyBarWalkthroughBackButtonWii16x9AndNoHorizontalScroll() {
        val root = resolveRepoRoot()
        val dock = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/overlay/GcwOverlayDockHelpers.kt").readText(Charsets.UTF_8)
        assertTrue(dock.contains("this.contentDescription = spec.contentDesc"))
        assertTrue(dock.contains("drawBehind"))

        val walkthrough = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/StormWalkthroughOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(walkthrough.contains("Alignment.TopCenter"))
        assertTrue(walkthrough.contains("BackHandler"))
        assertTrue(walkthrough.contains("UnifiedBackButton"))

        val skinOverlay = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/skin/ConsoleSkinOverlayView.kt").readText(Charsets.UTF_8)
        assertTrue(skinOverlay.contains("16f / 9f"))

        val skinDialog = File(root, "app/src/main/java/com/stormgcw/emulator/ui/emulator/skin/UnifiedSkinBezelDialog.kt").readText(Charsets.UTF_8)
        assertFalse(skinDialog.contains(".horizontalScroll("))
    }
}
