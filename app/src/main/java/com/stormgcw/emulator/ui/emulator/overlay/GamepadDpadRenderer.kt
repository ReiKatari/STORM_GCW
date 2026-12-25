package com.stormgcw.emulator.ui.emulator.overlay

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared deferred 3D D-pad tilt & press transform matching canonical STORM NES GamepadDpadRenderer.
 */
internal fun Modifier.dpad3DTiltGraphicsLayer(
    tiltXProvider: () -> Float,
    tiltYProvider: () -> Float,
    pressProvider: () -> Float,
    skirtDepthPx: Float,
    densityPx: Float,
    resolvedStyle: String = "sculpted",
): Modifier = this.graphicsLayer {
    val tiltX = tiltXProvider()
    val tiltY = tiltYProvider()
    val press = pressProvider()
    if (resolvedStyle == "classic") {
        val s = 1f - 0.020f * press
        scaleX = s
        scaleY = s
        translationY = 2.0f * press
    } else {
        rotationX = -tiltY * 8.5f
        rotationY = tiltX * 8.5f
        cameraDistance = 28f * densityPx
        scaleX = 1f - 0.015f * press
        scaleY = 1f - 0.015f * press
        translationX = tiltX * skirtDepthPx * 0.14f
        translationY = press * skirtDepthPx * 0.36f + tiltY * skirtDepthPx * 0.22f
    }
}
