package com.stormgcw.emulator.model

import kotlinx.serialization.Serializable

/**
 * Single Source of Truth for all per-game override categories in STORM GCW.
 * Null / -1 / blank means inherit the global or per-system setting.
 */
@Serializable
data class PerGameGcwConfig(
    val cpuCoreOverride: Int = -1,
    val compilerModeOverride: Int = -1,
    val filterOverride: Int = -1,
    val shaderPathOverride: String = "",
    val aspectOverride: Int = -1,
    val resolutionScaleOverride: Int = -1,
    val skinKeyOverride: String = "",
    val bezelStyleOverride: String = "",
    val audioMutedOverride: Int = -1,
    val audioLatencyMsOverride: Int = -1,
    val audioStereoPanoramaOverride: Int = -1,
    val overlayPresetOverride: String = "",
    val buttonStyleOverride: String = "",
    val dpadStyleOverride: String = "",
) {
    fun activeOverridesCount(): Int = listOf(
        cpuCoreOverride != -1,
        compilerModeOverride != -1,
        filterOverride != -1,
        shaderPathOverride.isNotBlank(),
        aspectOverride != -1,
        resolutionScaleOverride != -1,
        skinKeyOverride.isNotBlank(),
        bezelStyleOverride.isNotBlank(),
        audioMutedOverride != -1,
        audioLatencyMsOverride != -1,
        audioStereoPanoramaOverride != -1,
        overlayPresetOverride.isNotBlank(),
        buttonStyleOverride.isNotBlank(),
        dpadStyleOverride.isNotBlank(),
    ).count { it }
}
