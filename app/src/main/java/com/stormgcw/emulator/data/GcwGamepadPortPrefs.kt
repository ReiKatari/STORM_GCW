package com.stormgcw.emulator.data

import android.content.Context
import android.content.SharedPreferences
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import androidx.preference.PreferenceManager
import com.stormgcw.emulator.model.PhysicalAction

data class ConnectedGamepadInfo(
    val deviceId: Int,
    val name: String,
    val descriptor: String,
    val assignedPlayer: Int,
)

object GcwGamepadPortPrefs {
    const val MAX_PLAYERS = 4

    private fun prefs(context: Context): SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    fun getPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction): Int {
        val clamped = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (clamped == 0) {
            return GcwPrefs.getKeyCodeForAction(action)
        }
        return prefs(context).getInt("key_map_p${clamped + 1}_${action.name}", action.defaultKeyCode)
    }

    fun setPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction, keyCode: Int) {
        val clamped = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (clamped == 0) {
            GcwPrefs.setKeyCodeForAction(action, keyCode)
            return
        }
        prefs(context).edit().putInt("key_map_p${clamped + 1}_${action.name}", keyCode).apply()
    }

    fun clearPlayerKeyCodeForAction(context: Context, playerIndex: Int, action: PhysicalAction) {
        setPlayerKeyCodeForAction(context, playerIndex, action, 0)
    }

    fun clearAllPlayerKeyMappings(context: Context, playerIndex: Int) {
        val clamped = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (clamped == 0) {
            GcwPrefs.clearAllKeyMappings()
            return
        }
        val edit = prefs(context).edit()
        PhysicalAction.entries.forEach { edit.putInt("key_map_p${clamped + 1}_${it.name}", 0) }
        edit.apply()
    }

    fun resetPlayerKeyMappings(context: Context, playerIndex: Int) {
        val clamped = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        if (clamped == 0) {
            GcwPrefs.resetKeyMappings()
            return
        }
        val edit = prefs(context).edit()
        PhysicalAction.entries.forEach { edit.remove("key_map_p${clamped + 1}_${it.name}") }
        edit.apply()
    }

    fun getAssignedDescriptor(context: Context, playerIndex: Int): String =
        prefs(context).getString("gamepad_port_desc_${playerIndex.coerceIn(0, MAX_PLAYERS - 1)}", "") ?: ""

    fun setAssignedDescriptor(context: Context, playerIndex: Int, descriptor: String) {
        val clamped = playerIndex.coerceIn(0, MAX_PLAYERS - 1)
        val edit = prefs(context).edit()
        // Remove duplicate claim of the same descriptor from other ports
        if (descriptor.isNotBlank()) {
            for (p in 0 until MAX_PLAYERS) {
                if (p != clamped && getAssignedDescriptor(context, p) == descriptor) {
                    edit.remove("gamepad_port_desc_$p")
                }
            }
            edit.putString("gamepad_port_desc_$clamped", descriptor)
        } else {
            edit.remove("gamepad_port_desc_$clamped")
        }
        edit.apply()
    }

    fun isPhysicalGamepadDevice(dev: InputDevice?): Boolean {
        if (dev == null || dev.isVirtual) return false
        val src = dev.sources
        val isPad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!isPad) return false
        val hasButton = dev.hasKeys(
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_DPAD_CENTER,
        ).any { it } || (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        return hasButton
    }

    fun listConnectedGamepads(context: Context): List<ConnectedGamepadInfo> {
        val im = context.getSystemService(InputManager::class.java) ?: return emptyList()
        val raw = mutableListOf<InputDevice>()
        for (id in im.inputDeviceIds) {
            val dev = im.getInputDevice(id) ?: continue
            if (isPhysicalGamepadDevice(dev)) raw.add(dev)
        }
        val explicitP1 = getAssignedDescriptor(context, 0)
        val explicitP2 = getAssignedDescriptor(context, 1)
        val takenPorts = HashSet<Int>()
        val result = ArrayList<ConnectedGamepadInfo>(raw.size)

        // First assign explicitly bound ports
        val assignedById = HashMap<Int, Int>()
        raw.forEach { dev ->
            val desc = dev.descriptor ?: ""
            when {
                desc.isNotBlank() && desc == explicitP1 && 0 !in takenPorts -> {
                    assignedById[dev.id] = 0
                    takenPorts.add(0)
                }
                desc.isNotBlank() && desc == explicitP2 && 1 !in takenPorts -> {
                    assignedById[dev.id] = 1
                    takenPorts.add(1)
                }
            }
        }
        // Assign remaining devices to the lowest free port
        raw.forEach { dev ->
            val port = assignedById[dev.id] ?: run {
                var free = 0
                while (free in takenPorts && free < MAX_PLAYERS - 1) free++
                takenPorts.add(free)
                free
            }
            result.add(
                ConnectedGamepadInfo(
                    deviceId = dev.id,
                    name = dev.name?.ifBlank { "Gamepad ${dev.id}" } ?: "Gamepad ${dev.id}",
                    descriptor = dev.descriptor ?: dev.id.toString(),
                    assignedPlayer = port.coerceIn(0, MAX_PLAYERS - 1),
                ),
            )
        }
        return result.sortedBy { it.assignedPlayer }
    }

    fun buildDevicePortMap(context: Context): Map<Int, Int> =
        listConnectedGamepads(context).associate { it.deviceId to it.assignedPlayer }

    fun swapPlayer1AndPlayer2(context: Context) {
        val p1Codes = PhysicalAction.entries.map { getPlayerKeyCodeForAction(context, 0, it) }
        val p2Codes = PhysicalAction.entries.map { getPlayerKeyCodeForAction(context, 1, it) }
        PhysicalAction.entries.forEachIndexed { idx, action ->
            setPlayerKeyCodeForAction(context, 0, action, p2Codes[idx])
            setPlayerKeyCodeForAction(context, 1, action, p1Codes[idx])
        }
        val d1 = getAssignedDescriptor(context, 0)
        val d2 = getAssignedDescriptor(context, 1)
        val connected = listConnectedGamepads(context)
        val effD1 = d1.ifBlank { connected.firstOrNull { it.assignedPlayer == 0 }?.descriptor ?: "" }
        val effD2 = d2.ifBlank { connected.firstOrNull { it.assignedPlayer == 1 }?.descriptor ?: "" }
        val edit = prefs(context).edit()
        if (effD2.isNotBlank()) edit.putString("gamepad_port_desc_0", effD2) else edit.remove("gamepad_port_desc_0")
        if (effD1.isNotBlank()) edit.putString("gamepad_port_desc_1", effD1) else edit.remove("gamepad_port_desc_1")
        edit.apply()
    }
}
