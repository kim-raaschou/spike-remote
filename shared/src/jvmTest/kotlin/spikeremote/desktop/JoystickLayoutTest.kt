package spikeremote.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import spikeremote.remote.GamepadButton

class JoystickLayoutTest {
    @Test
    fun readsProControllerLayout() {
        // act
        val layout = JoystickLayout.fromCapabilities("3001b\n", "7ffb000000000000 0 0 0 0\n")

        // assert
        assertTrue(layout.isGamepad)
        assertEquals(
            listOf(StickAxis.LEFT_X, StickAxis.LEFT_Y, StickAxis.RIGHT_X, StickAxis.RIGHT_Y, StickAxis.DPAD_X, StickAxis.DPAD_Y),
            (0..5).map(layout::axis),
        )
        assertEquals(
            listOf(GamepadButton.STOP, GamepadButton.STOP, GamepadButton.X, GamepadButton.Y, null, GamepadButton.NEXT_HELPER, GamepadButton.GEAR_UP, GamepadButton.PREVIOUS_HELPER, GamepadButton.GEAR_DOWN, null, null, null),
            (0..11).map(layout::button),
        )
    }

    @Test
    fun skipsTriggersBetweenTheSticks() {
        // act
        val layout = JoystickLayout.fromCapabilities("3003f", "7cdb000000000000 0 0 0 0")

        // assert
        assertNull(layout.axis(2))
        assertEquals(StickAxis.RIGHT_X, layout.axis(3))
        assertEquals(StickAxis.RIGHT_Y, layout.axis(4))
    }

    @Test
    fun rejectsDevicesWithoutGamepadButtons() {
        // act
        val layout = JoystickLayout.fromCapabilities("3f", "0")

        // assert
        assertFalse(layout.isGamepad)
    }
}
