package spikeremote.android

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import spikeremote.remote.GamepadButton
import spikeremote.remote.GamepadDriver
import spikeremote.remote.Sticks

class AndroidGamepad(context: Context, private val driver: GamepadDriver) : InputManager.InputDeviceListener {
    private val inputManager = context.getSystemService(InputManager::class.java)
    private var activeId: Int? = null

    fun start() {
        inputManager.registerInputDeviceListener(this, null)
        findGamepad()
    }

    fun close() {
        inputManager.unregisterInputDeviceListener(this)
    }

    fun onMotion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.actionMasked != MotionEvent.ACTION_MOVE) return false
        if (event.deviceId != activeId) return false
        val hasStandardRight = event.device?.getMotionRange(MotionEvent.AXIS_RZ, InputDevice.SOURCE_JOYSTICK) != null
        val rightX = if (hasStandardRight) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX
        val rightY = if (hasStandardRight) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY
        driver.move(
            Sticks(
                leftX = event.getAxisValue(MotionEvent.AXIS_X),
                leftY = -event.getAxisValue(MotionEvent.AXIS_Y),
                rightX = event.getAxisValue(rightX),
                rightY = -event.getAxisValue(rightY),
                dpadX = event.getAxisValue(MotionEvent.AXIS_HAT_X),
                dpadY = -event.getAxisValue(MotionEvent.AXIS_HAT_Y),
            ),
        )
        return true
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.deviceId != activeId || !KeyEvent.isGamepadButton(event.keyCode)) return false
        val nintendo = event.device?.vendorId == NINTENDO
        val button = (if (nintendo) printedButton(event.scanCode) else null) ?: button(event.keyCode) ?: return true
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) driver.press(button)
        if (event.action == KeyEvent.ACTION_UP) driver.release(button)
        return true
    }

    private fun printedButton(scanCode: Int): GamepadButton? = when (scanCode) {
        0x133 -> GamepadButton.X
        0x134 -> GamepadButton.Y
        else -> null
    }

    private fun button(keyCode: Int): GamepadButton? = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B -> GamepadButton.STOP
        KeyEvent.KEYCODE_BUTTON_X -> GamepadButton.X
        KeyEvent.KEYCODE_BUTTON_Y -> GamepadButton.Y
        KeyEvent.KEYCODE_BUTTON_L1 -> GamepadButton.NEXT_HELPER
        KeyEvent.KEYCODE_BUTTON_R1 -> GamepadButton.GEAR_UP
        KeyEvent.KEYCODE_BUTTON_L2 -> GamepadButton.PREVIOUS_HELPER
        KeyEvent.KEYCODE_BUTTON_R2 -> GamepadButton.GEAR_DOWN
        else -> null
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        if (activeId == null) findGamepad()
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        if (deviceId != activeId) return
        activeId = null
        driver.disconnected()
        findGamepad()
    }

    override fun onInputDeviceChanged(deviceId: Int) = Unit

    private fun findGamepad() {
        val device = inputManager.inputDeviceIds.toList().mapNotNull(inputManager::getInputDevice).firstOrNull {
            it.supportsSource(InputDevice.SOURCE_JOYSTICK) && it.supportsSource(InputDevice.SOURCE_GAMEPAD)
        } ?: return
        activeId = device.id
        driver.connected(device.name)
    }

    private companion object {
        const val NINTENDO = 0x057e
    }
}
