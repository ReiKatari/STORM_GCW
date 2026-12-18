package com.stormgcw.emulator.ui.emulator

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.stormgcw.emulator.data.GcwGamepadPortPrefs
import com.stormgcw.emulator.model.GamepadAxisBinding
import com.stormgcw.emulator.model.PhysicalAction
import ru.stormgames.gcw.NativeCore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs

/**
 * Coordinates physical gamepad/keyboard bindings, resting-axis baselines with hysteresis,
 * and simultaneous multi-player routing (P1 + P2) cleanly outside [EmulatorActivity].
 */
class EmulatorInputHelper {
    companion object {
        private const val PRESS_THRESHOLD = 0.50f
        private const val RELEASE_THRESHOLD = 0.28f
        private const val DPAD_BITS =
            NativeCore.KEY_UP or NativeCore.KEY_DOWN or NativeCore.KEY_LEFT or NativeCore.KEY_RIGHT
    }

    @Volatile
    private var devicePortMap: Map<Int, Int> = emptyMap()

    @Volatile
    private var portBindings: Array<Map<PhysicalAction, Int>> = Array(2) { emptyMap() }

    private val physicalKeyMasks = Array(2) { AtomicInteger(0) }
    private val physicalTurboMasks = Array(2) { AtomicInteger(0) }
    private val axisKeyMasks = Array(2) { AtomicInteger(0) }
    private val axisTurboMasks = Array(2) { AtomicInteger(0) }
    private val activeAxisActions = Array(2) { HashSet<PhysicalAction>() }
    private val axisRestBaseline = ConcurrentHashMap<Long, Float>()

    // Per-port analog state: [lx, ly, rx, ry, trigL, trigR]
    private val physAnalog = Array(2) { IntArray(6) }
    private val touchAnalog = IntArray(6)
    @Volatile private var hasActiveTouchAnalog = false

    fun refresh(context: Context) {
        devicePortMap = GcwGamepadPortPrefs.buildDevicePortMap(context)
        portBindings = Array(2) { player ->
            buildMap {
                for (action in PhysicalAction.entries) {
                    val code = GcwGamepadPortPrefs.getPlayerKeyCodeForAction(context, player, action)
                    if (code != 0) put(action, code)
                }
            }
        }
    }

    fun resetRuntimeMasks() {
        for (p in 0..1) {
            physicalKeyMasks[p].set(0)
            physicalTurboMasks[p].set(0)
            axisKeyMasks[p].set(0)
            axisTurboMasks[p].set(0)
            synchronized(activeAxisActions[p]) { activeAxisActions[p].clear() }
            physAnalog[p].fill(0)
        }
        touchAnalog.fill(0)
        hasActiveTouchAnalog = false
    }

    fun resolvePlayerForDevice(deviceId: Int): Int {
        val p = devicePortMap[deviceId] ?: 0
        return p.coerceIn(0, 1)
    }

    fun getPlayerCombinedKeys(
        player: Int,
        touchKeys: Int,
        sensorKeys: Int,
        turboPulse: Boolean,
        touchTurbo: Int,
    ): Int {
        val p = player.coerceIn(0, 1)
        val turboBits = if (turboPulse) {
            val activeTurbo = physicalTurboMasks[p].get() or axisTurboMasks[p].get() or (if (p == 0) touchTurbo else 0)
            activeTurbo
        } else 0
        val base = physicalKeyMasks[p].get() or axisKeyMasks[p].get() or turboBits
        return if (p == 0) base or touchKeys or sensorKeys else base
    }

    fun getPlayerImmediateKeys(player: Int, touchKeys: Int, sensorKeys: Int): Int {
        val p = player.coerceIn(0, 1)
        val base = physicalKeyMasks[p].get() or axisKeyMasks[p].get()
        return if (p == 0) base or touchKeys or sensorKeys else base
    }

    fun updateTouchSticks(lx: Int, ly: Int, rx: Int, ry: Int) {
        touchAnalog[0] = lx.coerceIn(-32767, 32767)
        touchAnalog[1] = ly.coerceIn(-32767, 32767)
        touchAnalog[2] = rx.coerceIn(-32767, 32767)
        touchAnalog[3] = ry.coerceIn(-32767, 32767)
        hasActiveTouchAnalog = touchAnalog.any { it != 0 }
    }

    fun updateTouchShoulders(trigLByte: Int, trigRByte: Int) {
        touchAnalog[4] = (trigLByte.coerceIn(0, 255) * 128).coerceIn(0, 32767)
        touchAnalog[5] = (trigRByte.coerceIn(0, 255) * 128).coerceIn(0, 32767)
        hasActiveTouchAnalog = touchAnalog.any { it != 0 }
    }

    fun pushAnalogForPlayer(nativeHandle: Long, coreLock: ReentrantLock, player: Int) {
        if (nativeHandle == 0L) return
        val p = player.coerceIn(0, 1)
        val src = physAnalog[p]
        val lx = if (p == 0 && abs(touchAnalog[0]) > abs(src[0])) touchAnalog[0] else src[0]
        val ly = if (p == 0 && abs(touchAnalog[1]) > abs(src[1])) touchAnalog[1] else src[1]
        val rx = if (p == 0 && abs(touchAnalog[2]) > abs(src[2])) touchAnalog[2] else src[2]
        val ry = if (p == 0 && abs(touchAnalog[3]) > abs(src[3])) touchAnalog[3] else src[3]
        val lt = if (p == 0 && touchAnalog[4] > src[4]) touchAnalog[4] else src[4]
        val rt = if (p == 0 && touchAnalog[5] > src[5]) touchAnalog[5] else src[5]
        coreLock.withLock {
            NativeCore.nativeSetPlayerAnalog(nativeHandle, p, lx, ly, rx, ry, lt, rt)
        }
    }

    fun onKeyEvent(
        keyCode: Int,
        isDown: Boolean,
        repeatCount: Int,
        deviceId: Int,
        onTogglePause: () -> Unit,
        onHotkey: (PhysicalAction, Boolean) -> Unit,
        onMaskUpdated: (player: Int) -> Unit,
    ): Boolean {
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return false
        val player = resolvePlayerForDevice(deviceId)
        val map = portBindings[player]
        val matches = map.entries
            .filter { !GamepadAxisBinding.isAxis(it.value) && it.value == keyCode }
            .map { it.key }

        if (keyCode == KeyEvent.KEYCODE_MENU || (keyCode == KeyEvent.KEYCODE_BUTTON_MODE && matches.isEmpty())) {
            if (isDown && repeatCount == 0) onTogglePause()
            return true
        }
        if (matches.isEmpty()) return false

        var updatedMask = false
        for (matched in matches) {
            if (matched.isTurbo && matched.coreKeyMask != 0) {
                physicalTurboMasks[player].updateAndGet { mask ->
                    if (isDown) mask or matched.coreKeyMask else mask and matched.coreKeyMask.inv()
                }
                updatedMask = true
            } else if (matched.coreKeyMask != 0) {
                physicalKeyMasks[player].updateAndGet { mask ->
                    if (isDown) mask or matched.coreKeyMask else mask and matched.coreKeyMask.inv()
                }
                updatedMask = true
            } else if (!isDown || repeatCount == 0) {
                onHotkey(matched, isDown)
            }
        }
        if (updatedMask) onMaskUpdated(player)
        return true
    }

    private fun isUnipolarTriggerAxis(axis: Int): Boolean = when (axis) {
        MotionEvent.AXIS_LTRIGGER,
        MotionEvent.AXIS_RTRIGGER,
        MotionEvent.AXIS_BRAKE,
        MotionEvent.AXIS_GAS,
        MotionEvent.AXIS_THROTTLE,
        MotionEvent.AXIS_RUDDER -> true
        else -> false
    }

    private fun calibratedAxisValue(deviceId: Int, axis: Int, rawValue: Float): Float {
        val key = (deviceId.toLong() shl 16) or (axis.toLong() and 0xFFFFL)
        val base = axisRestBaseline.getOrPut(key) {
            when {
                abs(rawValue) < 0.25f -> rawValue
                isUnipolarTriggerAxis(axis) && rawValue < -0.75f -> rawValue
                else -> 0f
            }
        }
        val adj = rawValue - base
        return if (isUnipolarTriggerAxis(axis) && base < -0.75f) (adj * 0.5f).coerceIn(0f, 1f) else adj.coerceIn(-1f, 1f)
    }

    fun onGenericMotionEvent(
        event: MotionEvent,
        nativeHandle: Long,
        coreLock: ReentrantLock,
        onHotkey: (PhysicalAction, Boolean) -> Unit,
        onMaskUpdated: (player: Int) -> Unit,
    ): Boolean {
        val src = event.source
        if ((src and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK &&
            (src and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
        ) {
            return false
        }
        val player = resolvePlayerForDevice(event.deviceId)
        val map = portBindings[player]
        var customKeyBits = 0
        var customTurboBits = 0
        val boundAxes = HashSet<Int>()

        synchronized(activeAxisActions[player]) {
            for ((action, mapped) in map) {
                if (!GamepadAxisBinding.isAxis(mapped)) continue
                val axis = GamepadAxisBinding.axisCode(mapped)
                val positive = GamepadAxisBinding.isPositive(mapped)
                boundAxes.add(axis)

                val cal = calibratedAxisValue(event.deviceId, axis, event.getAxisValue(axis))
                val directional = if (positive) cal else -cal
                val wasActive = action in activeAxisActions[player]
                val isNowActive = if (wasActive) {
                    directional >= RELEASE_THRESHOLD
                } else {
                    directional > PRESS_THRESHOLD
                }
                if (isNowActive != wasActive) {
                    if (isNowActive) activeAxisActions[player].add(action)
                    else activeAxisActions[player].remove(action)
                    if (action.coreKeyMask == 0) {
                        onHotkey(action, isNowActive)
                    }
                }
                if (isNowActive && action.coreKeyMask != 0) {
                    if (action.isTurbo) customTurboBits = customTurboBits or action.coreKeyMask
                    else customKeyBits = customKeyBits or action.coreKeyMask
                }
            }
        }
        axisKeyMasks[player].set(customKeyBits)
        axisTurboMasks[player].set(customTurboBits)

        val hatX = if (MotionEvent.AXIS_HAT_X in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_HAT_X, event.getAxisValue(MotionEvent.AXIS_HAT_X))
        val hatY = if (MotionEvent.AXIS_HAT_Y in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_HAT_Y, event.getAxisValue(MotionEvent.AXIS_HAT_Y))
        val stickX = if (MotionEvent.AXIS_X in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_X, event.getAxisValue(MotionEvent.AXIS_X))
        val stickY = if (MotionEvent.AXIS_Y in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_Y, event.getAxisValue(MotionEvent.AXIS_Y))

        val ax = if (abs(hatX) > 0.3f) hatX else stickX
        val ay = if (abs(hatY) > 0.3f) hatY else stickY

        var dpadBits = 0
        if (ax < -0.45f) dpadBits = dpadBits or NativeCore.KEY_LEFT
        if (ax > 0.45f) dpadBits = dpadBits or NativeCore.KEY_RIGHT
        if (ay < -0.45f) dpadBits = dpadBits or NativeCore.KEY_UP
        if (ay > 0.45f) dpadBits = dpadBits or NativeCore.KEY_DOWN

        physicalKeyMasks[player].updateAndGet { (it and DPAD_BITS.inv()) or dpadBits }
        onMaskUpdated(player)

        val rxVal = if (MotionEvent.AXIS_Z in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_Z, event.getAxisValue(MotionEvent.AXIS_Z))
        val ryVal = if (MotionEvent.AXIS_RZ in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_RZ, event.getAxisValue(MotionEvent.AXIS_RZ))
        val ltRaw = maxOf(
            if (MotionEvent.AXIS_LTRIGGER in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_LTRIGGER, event.getAxisValue(MotionEvent.AXIS_LTRIGGER)),
            if (MotionEvent.AXIS_BRAKE in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_BRAKE, event.getAxisValue(MotionEvent.AXIS_BRAKE)),
        ).coerceIn(0f, 1f)
        val rtRaw = maxOf(
            if (MotionEvent.AXIS_RTRIGGER in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_RTRIGGER, event.getAxisValue(MotionEvent.AXIS_RTRIGGER)),
            if (MotionEvent.AXIS_GAS in boundAxes) 0f else calibratedAxisValue(event.deviceId, MotionEvent.AXIS_GAS, event.getAxisValue(MotionEvent.AXIS_GAS)),
        ).coerceIn(0f, 1f)

        physAnalog[player][0] = (stickX * 32767f).toInt().coerceIn(-32767, 32767)
        physAnalog[player][1] = (stickY * 32767f).toInt().coerceIn(-32767, 32767)
        physAnalog[player][2] = (rxVal * 32767f).toInt().coerceIn(-32767, 32767)
        physAnalog[player][3] = (ryVal * 32767f).toInt().coerceIn(-32767, 32767)
        physAnalog[player][4] = (ltRaw * 32767f).toInt().coerceIn(0, 32767)
        physAnalog[player][5] = (rtRaw * 32767f).toInt().coerceIn(0, 32767)

        pushAnalogForPlayer(nativeHandle, coreLock, player)
        return true
    }
}
