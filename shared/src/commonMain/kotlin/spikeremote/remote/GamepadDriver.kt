package spikeremote.remote

import kotlin.math.abs

data class Sticks(
    val leftX: Float = 0f,
    val leftY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f,
    val dpadX: Float = 0f,
    val dpadY: Float = 0f,
) {
    val centered: Boolean
        get() = rightCentered && listOf(leftX, leftY, dpadX, dpadY).all { abs(it) < CENTER_ZONE }

    val rightCentered: Boolean
        get() = abs(rightX) < CENTER_ZONE && abs(rightY) < CENTER_ZONE

    companion object {
        val CENTERED = Sticks()
        private const val CENTER_ZONE = 0.1f
    }
}

enum class GamepadButton { STOP, GEAR_UP, GEAR_DOWN, NEXT_HELPER, PREVIOUS_HELPER, X, Y }

val HELPER_KEYS = listOf(GamepadButton.X, GamepadButton.Y)

class GamepadDriver(private val controller: RemoteController) {
    private var driving = false
    private var waitForCenter = false
    private val held = mutableSetOf<GamepadButton>()

    fun connected(name: String) {
        reset()
        driving = false
        waitForCenter = true
        controller.gamepadChanged(name)
    }

    fun disconnected() {
        reset()
        driving = false
        controller.gamepadChanged(null)
    }

    fun press(button: GamepadButton) {
        held += button
        controller.buttonsChanged(held.toSet())
        when (button) {
            GamepadButton.STOP -> stop()
            GamepadButton.GEAR_UP -> controller.gearUp()
            GamepadButton.GEAR_DOWN -> controller.gearDown()
            GamepadButton.NEXT_HELPER -> controller.nextHelper()
            GamepadButton.PREVIOUS_HELPER -> controller.previousHelper()
            GamepadButton.X, GamepadButton.Y -> controller.chooseHelper(button)
        }
    }

    fun release(button: GamepadButton) {
        if (!held.remove(button)) return
        controller.buttonsChanged(held.toSet())
    }

    fun stop() {
        driving = false
        waitForCenter = true
        controller.stop()
    }

    fun move(sticks: Sticks) {
        if (sticks.centered) {
            waitForCenter = false
            if (driving) controller.stop()
            driving = false
            return
        }
        if (waitForCenter) return
        driving = true
        controller.sticks(sticks)
    }

    private fun reset() {
        held.clear()
        controller.buttonsChanged(emptySet())
    }
}
