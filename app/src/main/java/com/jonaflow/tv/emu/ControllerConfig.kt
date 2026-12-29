package com.jonaflow.tv.emu

import android.content.Context
import android.view.KeyEvent

/**
 * Libretro Joypad bit indices (RETRO_DEVICE_ID_JOYPAD_*)
 */
enum class EmuButton(val label: String, val retroBit: Int?) {
    UP("Arriba", 4),
    DOWN("Abajo", 5),
    LEFT("Izquierda", 6),
    RIGHT("Derecha", 7),
    A("Botón A", 8),
    B("Botón B", 0),
    X("Botón X", 9),
    Y("Botón Y", 1),
    L("Botón L", 10),
    R("Botón R", 11),
    START("Start", 3),
    SELECT("Select", 2),
    PAUSE_MENU("Menú de Pausa / Guardar", null)
}

/**
 * Persists manual button mappings in SharedPreferences with DualShock 4 defaults.
 */
object ControllerConfig {
    private const val PREFS_NAME = "jonaflow_controller_prefs"

    private val ds4Defaults: Map<EmuButton, Int> = mapOf(
        EmuButton.UP to KeyEvent.KEYCODE_DPAD_UP,
        EmuButton.DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
        EmuButton.LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
        EmuButton.RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
        EmuButton.B to KeyEvent.KEYCODE_BUTTON_A,      // DS4 Cross -> B
        EmuButton.Y to KeyEvent.KEYCODE_BUTTON_X,      // DS4 Square -> Y
        EmuButton.A to KeyEvent.KEYCODE_BUTTON_B,      // DS4 Circle -> A
        EmuButton.X to KeyEvent.KEYCODE_BUTTON_Y,      // DS4 Triangle -> X
        EmuButton.L to KeyEvent.KEYCODE_BUTTON_L1,     // DS4 L1 -> L
        EmuButton.R to KeyEvent.KEYCODE_BUTTON_R1,     // DS4 R1 -> R
        EmuButton.START to KeyEvent.KEYCODE_BUTTON_START,   // DS4 Options
        EmuButton.SELECT to KeyEvent.KEYCODE_BUTTON_SELECT, // DS4 Share
        EmuButton.PAUSE_MENU to KeyEvent.KEYCODE_BUTTON_MODE // DS4 PS button
    )

    fun getKeyCode(context: Context, button: EmuButton): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("map_${button.name}", ds4Defaults[button] ?: KeyEvent.KEYCODE_UNKNOWN)
    }

    fun setKeyCode(context: Context, button: EmuButton, keyCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("map_${button.name}", keyCode)
            .apply()
    }

    fun resetToDualShock4(context: Context) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for ((btn, code) in ds4Defaults) {
            editor.putInt("map_${btn.name}", code)
        }
        editor.apply()
    }

    fun loadAllMappings(context: Context): Map<EmuButton, Int> {
        return EmuButton.entries.associateWith { getKeyCode(context, it) }
    }

    fun formatKeyName(keyCode: Int): String {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "Cruz (X) / A"
            KeyEvent.KEYCODE_BUTTON_B -> "Círculo (O) / B"
            KeyEvent.KEYCODE_BUTTON_X -> "Cuadrado (□) / X"
            KeyEvent.KEYCODE_BUTTON_Y -> "Triángulo (△) / Y"
            KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
            KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
            KeyEvent.KEYCODE_BUTTON_START -> "Options / Start"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "Share / Select"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Botón PS / Mode"
            else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
        }
    }
}
