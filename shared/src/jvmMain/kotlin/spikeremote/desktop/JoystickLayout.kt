package spikeremote.desktop

import spikeremote.remote.GamepadButton

class JoystickLayout private constructor(private val axes: List<Int>, private val buttons: List<Int>) {
    private val rightX = if (RX in axes && RY in axes) RX else Z
    private val rightY = if (RX in axes && RY in axes) RY else RZ

    val isGamepad: Boolean = X in axes && Y in axes && SOUTH in buttons

    fun axis(number: Int): StickAxis? = when (axes.getOrNull(number)) {
        X -> StickAxis.LEFT_X
        Y -> StickAxis.LEFT_Y
        rightX -> StickAxis.RIGHT_X
        rightY -> StickAxis.RIGHT_Y
        HAT_X -> StickAxis.DPAD_X
        HAT_Y -> StickAxis.DPAD_Y
        else -> null
    }

    fun button(number: Int): GamepadButton? = when (buttons.getOrNull(number)) {
        SOUTH, EAST -> GamepadButton.STOP
        NORTH -> GamepadButton.X
        WEST -> GamepadButton.Y
        LEFT_SHOULDER -> GamepadButton.NEXT_HELPER
        RIGHT_SHOULDER -> GamepadButton.GEAR_UP
        LEFT_TRIGGER -> GamepadButton.PREVIOUS_HELPER
        RIGHT_TRIGGER -> GamepadButton.GEAR_DOWN
        else -> null
    }

    companion object {
        private const val X = 0
        private const val Y = 1
        private const val Z = 2
        private const val RX = 3
        private const val RY = 4
        private const val RZ = 5
        private const val HAT_X = 16
        private const val HAT_Y = 17
        private const val FIRST_MISC_BUTTON = 0x100
        private const val FIRST_JOYSTICK_BUTTON = 0x120
        private const val SOUTH = 0x130
        private const val EAST = 0x131
        private const val NORTH = 0x133
        private const val WEST = 0x134
        private const val LEFT_SHOULDER = 0x136
        private const val RIGHT_SHOULDER = 0x137
        private const val LEFT_TRIGGER = 0x138
        private const val RIGHT_TRIGGER = 0x139

        fun fromCapabilities(abs: String, key: String): JoystickLayout {
            val (joystick, misc) = bits(key).filter { it >= FIRST_MISC_BUTTON }.partition { it >= FIRST_JOYSTICK_BUTTON }
            return JoystickLayout(bits(abs), joystick + misc)
        }

        private fun bits(capabilities: String): List<Int> =
            capabilities.trim().split(' ').reversed().flatMapIndexed { index, word ->
                val value = word.toULong(16)
                (0 until 64).filter { (value shr it) and 1uL == 1uL }.map { index * 64 + it }
            }
    }
}

enum class StickAxis { LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y, DPAD_X, DPAD_Y }
