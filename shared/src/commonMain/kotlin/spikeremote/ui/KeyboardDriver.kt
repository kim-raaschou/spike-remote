package spikeremote.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import spikeremote.remote.RemoteController

class KeyboardDriver(private val controller: RemoteController) {
    private val held = mutableSetOf<Key>()

    fun onKey(event: KeyEvent): Boolean {
        val key = event.key
        if (key == Key.Spacebar) {
            if (event.type == KeyEventType.KeyDown) {
                held.clear()
                controller.stop()
            }
            return true
        }
        if (key !in DRIVE_KEYS) return false
        when (event.type) {
            KeyEventType.KeyDown -> held.add(key)
            KeyEventType.KeyUp -> held.remove(key)
            else -> return false
        }
        val x = axis(Key.DirectionRight, Key.D) - axis(Key.DirectionLeft, Key.A)
        val y = axis(Key.DirectionUp, Key.W) - axis(Key.DirectionDown, Key.S)
        controller.joystick(x, y)
        return true
    }

    private fun axis(arrow: Key, letter: Key): Float = if (arrow in held || letter in held) 1f else 0f

    private companion object {
        val DRIVE_KEYS = setOf(
            Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
            Key.W, Key.A, Key.S, Key.D,
        )
    }
}
