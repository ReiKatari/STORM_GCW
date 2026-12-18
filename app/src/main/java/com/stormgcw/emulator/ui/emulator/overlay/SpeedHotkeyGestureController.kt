package com.stormgcw.emulator.ui.emulator.overlay

const val SPEED_HOTKEY_HOLD_THRESHOLD_MS = 260L
const val SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS = 450L

/**
 * Unified 3-gesture state machine for Fast-Forward and Rewind speed hotkeys (Rule 27):
 * - Single short tap (< 260ms): Toggle ON / OFF
 * - Press-and-hold (>= 260ms): Momentary active while held, turns OFF on release (NO radial wheel)
 * - Fast double-tap (<= 280ms): Restores pre-tap state cleanly and opens Circular Speed Radial Wheel
 */
class SpeedHotkeyGestureController(
    private val holdThresholdMs: Long = SPEED_HOTKEY_HOLD_THRESHOLD_MS,
    private val doubleTapWindowMs: Long = SPEED_HOTKEY_DOUBLE_TAP_WINDOW_MS,
    private val isCurrentlyActive: () -> Boolean,
    private val onActiveChanged: (Boolean) -> Unit,
    private val onOpenRadialMenu: () -> Unit,
) {
    private var isPressed = false
    private var pressStartMs = 0L
    private var becameHold = false
    private var stateBeforePress = false
    private var awaitingSecondTap = false
    private var isSecondTapCandidate = false
    private var lastTapUpMs = 0L
    private var preFirstTapActiveState = false

    val isHoldingMomentary: Boolean
        get() = isPressed && becameHold

    fun onPressDown(nowMs: Long) {
        isPressed = true
        pressStartMs = nowMs
        becameHold = false

        if (awaitingSecondTap && (nowMs - lastTapUpMs) <= doubleTapWindowMs) {
            isSecondTapCandidate = true
            awaitingSecondTap = false
        } else {
            isSecondTapCandidate = false
            awaitingSecondTap = false
            stateBeforePress = isCurrentlyActive()
        }
    }

    fun onHoldTimerElapsed(@Suppress("UNUSED_PARAMETER") nowMs: Long = pressStartMs + holdThresholdMs) {
        if (!isPressed || becameHold) return
        becameHold = true
        isSecondTapCandidate = false
        awaitingSecondTap = false
        onActiveChanged(true)
    }

    fun onPressUp(nowMs: Long) {
        if (!isPressed) return
        isPressed = false
        val heldDuration = nowMs - pressStartMs

        if (becameHold || heldDuration >= holdThresholdMs) {
            becameHold = false
            isSecondTapCandidate = false
            awaitingSecondTap = false
            onActiveChanged(false)
            return
        }

        if (isSecondTapCandidate) {
            isSecondTapCandidate = false
            awaitingSecondTap = false
            onActiveChanged(preFirstTapActiveState)
            onOpenRadialMenu()
            return
        }

        preFirstTapActiveState = stateBeforePress
        lastTapUpMs = nowMs
        awaitingSecondTap = true
        onActiveChanged(!stateBeforePress)
    }

    fun onCancel() {
        val wasHold = becameHold
        isPressed = false
        becameHold = false
        isSecondTapCandidate = false
        awaitingSecondTap = false
        if (wasHold) {
            onActiveChanged(false)
        }
    }

    fun reset() {
        isPressed = false
        becameHold = false
        isSecondTapCandidate = false
        awaitingSecondTap = false
    }
}
