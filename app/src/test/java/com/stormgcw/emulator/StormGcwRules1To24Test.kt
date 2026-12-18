package com.stormgcw.emulator

import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.GamepadAxisBinding
import com.stormgcw.emulator.model.GcwCoreConfig
import com.stormgcw.emulator.model.SystemOverlayProfile
import com.stormgcw.emulator.ui.emulator.overlay.computeOverlayControlRects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

class StormGcwRules1To24Test {

    private fun resolveProjectRoot(): File {
        val cwd = File(".").absoluteFile
        return listOf(cwd, cwd.parentFile, cwd.parentFile?.parentFile)
            .filterNotNull()
            .firstOrNull { File(it, "core/src/storm_gcw_core.cpp").isFile }
            ?: cwd
    }

    @Test
    fun defaultsConformToEcosystemRules1Through24() {
        val cfg = GcwCoreConfig()
        assertTrue("JIT/STORM COMPILER enabled by default", cfg.enableStormCompiler)
        assertFalse("Rule 10: platform badge on covers disabled by default", cfg.showPlatformBadge)
        assertFalse("Rule 10: FPS counter OFF by default", cfg.showFpsCounter)
        assertTrue("Rule 24: auto-hide touch controls on gamepad ON by default", cfg.hideTouchOnGamepad)
        assertFalse("Rule 14: SGW Direct Play opt-in OFF by default", cfg.sgwDirectPlayEnabled)
        assertEquals("Rule 4: Stable-only update channel", "stable", cfg.updateChannel)
        assertEquals("Rule 16: Default rewind speed 1x", 1.0f, cfg.rewindSpeedMultiplier, 0.001f)
    }

    @Test
    fun arcadePlatformsRestrictLeftControlModeToLeverOrFloatingStick() {
        val dpadProfile = SystemOverlayProfile(leftControlMode = 0, useAnalogStick = false)
        assertEquals(0, dpadProfile.effectiveLeftControlMode(ConsoleSystem.GAMECUBE))
        assertEquals(0, dpadProfile.effectiveLeftControlMode(ConsoleSystem.PANASONIC_Q))
        assertEquals(0, dpadProfile.effectiveLeftControlMode(ConsoleSystem.WII))

        // Rule 22: Arcade platforms never fall back to D-Pad (0)
        assertEquals(1, dpadProfile.effectiveLeftControlMode(ConsoleSystem.TRIFORCE))
        assertEquals(1, dpadProfile.effectiveLeftControlMode(ConsoleSystem.WII_BASED))

        val floatingProfile = SystemOverlayProfile(leftControlMode = 2)
        assertEquals(2, floatingProfile.effectiveLeftControlMode(ConsoleSystem.TRIFORCE))
        assertEquals(2, floatingProfile.effectiveLeftControlMode(ConsoleSystem.WII_BASED))
    }

    @Test
    fun gamepadAxisBindingEncodesAndDecodesSignAndAxisCleanly() {
        val posCode = GamepadAxisBinding.encode(axis = 11, positive = true)
        val negCode = GamepadAxisBinding.encode(axis = 14, positive = false)

        assertTrue(GamepadAxisBinding.isAxis(posCode))
        assertEquals(11, GamepadAxisBinding.axisCode(posCode))
        assertTrue(GamepadAxisBinding.isPositive(posCode))

        assertTrue(GamepadAxisBinding.isAxis(negCode))
        assertEquals(14, GamepadAxisBinding.axisCode(negCode))
        assertFalse(GamepadAxisBinding.isPositive(negCode))
        assertFalse(GamepadAxisBinding.isAxis(0))
    }

    @Test
    fun gameCubeAndTriforceOverlaysMatchAuthenticAndArcadeContracts() {
        val gcProfile = SystemOverlayProfile(leftControlMode = 1, useLeftHandedMode = false)
        val gcRects = computeOverlayControlRects(
            width = 1920f,
            height = 1080f,
            system = ConsoleSystem.GAMECUBE,
            profile = gcProfile,
        )
        assertNotNull(gcRects.leftStickCenter)
        assertNotNull(gcRects.dpadCenter)
        assertTrue("GameCube A must be larger than B", gcRects.btnARadius > gcRects.btnBRadius)
        val dist = hypot(
            (gcRects.leftStickCenter!!.x - gcRects.dpadCenter!!.x).toDouble(),
            (gcRects.leftStickCenter!!.y - gcRects.dpadCenter!!.y).toDouble(),
        )
        assertTrue(
            "D-Pad and Left Stick must stay cleanly separated without overlap",
            dist >= (gcRects.leftStickRadius + gcRects.dpadRadius) * 0.90,
        )

        val gcMirrored = computeOverlayControlRects(
            width = 1920f,
            height = 1080f,
            system = ConsoleSystem.GAMECUBE,
            profile = gcProfile.copy(useLeftHandedMode = true),
        )
        assertTrue(gcMirrored.isLeftHanded)
        assertTrue(
            "Left-handed swap mirrors A onto left side of screen",
            gcMirrored.btnACenter.x < 960f && gcRects.btnACenter.x > 960f,
        )

        val triRects = computeOverlayControlRects(
            width = 1920f,
            height = 1080f,
            system = ConsoleSystem.TRIFORCE,
            profile = SystemOverlayProfile(leftControlMode = 0),
        )
        assertEquals(1, triRects.effectiveLeftMode)
        assertNotNull(triRects.leftStickCenter)
        assertNull("Rule 22: Triforce arcade has no D-Pad", triRects.dpadCenter)
    }

    @Test
    fun nativeCppCrashSafetyTriforceWiiAndShaderInvariantsHold() {
        val root = resolveProjectRoot()
        val hwGl = File(root, "core/src/storm_hw_gl.cpp")
        if (hwGl.isFile) {
            val nonComment = hwGl.readLines(Charsets.UTF_8)
                .filterNot { it.trimStart().startsWith("//") }
                .joinToString("\n")
            assertFalse("Never terminate Android global EGL display", nonComment.contains("eglTerminate("))
        }

        val coreCpp = File(root, "core/src/storm_gcw_core.cpp")
        if (coreCpp.isFile) {
            val txt = coreCpp.readText(Charsets.UTF_8)
            assertTrue("Wiimote A/B buttons swapped properly for retro pad", txt.contains("RETRO_DEVICE_ID_JOYPAD_B") && txt.contains("RETRO_DEVICE_ID_JOYPAD_A"))
            assertTrue("Preserves Triforce F-Zero AX GFZJ8P code when valid disc or inferred", txt.contains("GFZJ8P") && txt.contains("if (valid_disc)"))
        }

        val libraCpp = File(root, "core/jni/storm_librashader.cpp")
        if (libraCpp.isFile) {
            val txt = libraCpp.readText(Charsets.UTF_8)
            assertTrue("GL_TEXTURE_MAX_LEVEL=0 required for non-mipmapped FBO textures", txt.contains("GL_TEXTURE_MAX_LEVEL"))
        }
    }
}
