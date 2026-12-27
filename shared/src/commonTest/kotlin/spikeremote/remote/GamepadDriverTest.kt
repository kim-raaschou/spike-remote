package spikeremote.remote

import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import spikeremote.hub.BleLink
import spikeremote.hub.HubConnector

class GamepadDriverTest {
    @Test
    fun leftStickDrivesInJoystickMode() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)

        // act
        driver.move(Sticks(leftY = 1f, rightY = -1f))

        // assert
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun eachStickDrivesItsOwnTrackInTankMode() {
        // arrange
        val controller = controller(ControlMode.TANK)
        val driver = readyDriver(controller)

        // act
        driver.move(Sticks(leftY = 1f, rightY = -1f))

        // assert
        assertEquals(Tracks(1f, -1f), controller.state.value.tracks)
    }

    @Test
    fun steeringIsShownUntilSticksAreReleased() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)

        // act
        driver.move(Sticks(leftX = -1f))
        val whileSteering = controller.state.value
        driver.move(Sticks.CENTERED)

        // assert
        assertEquals(Sticks(leftX = -1f), whileSteering.sticks)
        assertEquals(Tracks(-0.4f, 0.4f), whileSteering.tracks)
        assertEquals(Sticks.CENTERED, controller.state.value.sticks)
    }

    @Test
    fun releasedSticksStop() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f))

        // act
        driver.move(Sticks(leftX = 0.03f, leftY = -0.03f))

        // assert
        assertEquals(Tracks.STOPPED, controller.state.value.tracks)
    }

    @Test
    fun stopHoldsUntilSticksAreReleased() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f))

        // act
        driver.stop()
        driver.move(Sticks(leftY = 0.9f))
        val whileHeld = controller.state.value.tracks
        driver.move(Sticks.CENTERED)
        driver.move(Sticks(leftY = 1f))

        // assert
        assertEquals(Tracks.STOPPED, whileHeld)
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun lostGamepadStops() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f))

        // act
        driver.disconnected()

        // assert
        assertEquals(Tracks.STOPPED, controller.state.value.tracks)
        assertNull(controller.state.value.gamepad)
    }

    @Test
    fun idleGamepadLeavesOtherInputAlone() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)
        controller.joystick(0f, 1f)

        // act
        driver.move(Sticks(leftX = 0.03f))

        // assert
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun rightStickMovesTheChosenHelperWhileDriving() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK, "C", "E")
        val driver = readyDriver(controller)

        // act
        driver.press(GamepadButton.NEXT_HELPER)
        driver.move(Sticks(leftY = 1f, rightY = -1f))

        // assert
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
        assertEquals(Tools("E", -1f), controller.state.value.tools)
    }

    @Test
    fun helperButtonsGoRoundInBothDirections() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK, "C", "E")
        val driver = readyDriver(controller)

        // act
        val chosen = listOf(GamepadButton.NEXT_HELPER, GamepadButton.NEXT_HELPER, GamepadButton.PREVIOUS_HELPER).map {
            driver.press(it)
            controller.state.value.helper
        }

        // assert
        assertEquals(listOf<String?>("E", "C", "E"), chosen)
    }

    @Test
    fun helperKeysChooseTheirOwnMotorWithoutStopping() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK, "C", "E")
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f))

        // act
        val chosen = listOf(GamepadButton.Y, GamepadButton.Y, GamepadButton.X).map {
            driver.press(it)
            controller.state.value.helper
        }

        // assert
        assertEquals(listOf<String?>("E", "E", "C"), chosen)
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun newHelperWaitsUntilTheStickIsReleased() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK, "C", "E")
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f, rightY = 1f))

        // act
        driver.press(GamepadButton.NEXT_HELPER)
        driver.move(Sticks(leftY = 1f, rightY = 0.9f))
        val whileHeld = controller.state.value
        driver.move(Sticks(leftY = 1f))
        driver.move(Sticks(leftY = 1f, rightY = 1f))

        // assert
        assertNull(whileHeld.tools.helper)
        assertEquals(Tracks(1f, 1f), whileHeld.tracks)
        assertEquals("E", controller.state.value.tools.helper)
    }

    @Test
    fun switchingWithoutHelpersDoesNothing() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)

        // act
        controller.nextHelper()

        // assert
        assertNull(controller.state.value.helper)
    }

    @Test
    fun keyboardDrivesStraightInTankMode() {
        // arrange
        val controller = controller(ControlMode.TANK)

        // act
        controller.joystick(0f, 1f)

        // assert
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun pressedButtonsAreShownUntilReleased() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)

        // act
        driver.press(GamepadButton.GEAR_UP)
        driver.press(GamepadButton.STOP)
        val held = controller.state.value.pressed
        driver.release(GamepadButton.GEAR_UP)
        val oneLeft = controller.state.value.pressed
        driver.disconnected()

        // assert
        assertEquals(setOf(GamepadButton.GEAR_UP, GamepadButton.STOP), held)
        assertEquals(setOf(GamepadButton.STOP), oneLeft)
        assertEquals(emptySet(), controller.state.value.pressed)
    }

    @Test
    fun dpadWorksInTankMode() {
        // arrange
        val controller = controller(ControlMode.TANK)
        val driver = readyDriver(controller)

        // act
        driver.move(Sticks(dpadY = 1f))

        // assert
        assertEquals(1f, controller.state.value.tools.dpadY)
        assertEquals(Tracks.STOPPED, controller.state.value.tracks)
    }

    @Test
    fun shoulderButtonsShiftGearsWhileDriving() {
        // arrange
        val controller = controller(ControlMode.JOYSTICK)
        val driver = readyDriver(controller)
        driver.move(Sticks(leftY = 1f))

        // act
        val speeds = listOf(GamepadButton.GEAR_DOWN, GamepadButton.GEAR_DOWN, GamepadButton.GEAR_DOWN, GamepadButton.GEAR_DOWN, GamepadButton.GEAR_UP)
            .map { button ->
                driver.press(button)
                controller.state.value.config.maxSpeedPercent
            }

        // assert
        assertEquals(listOf(15, 10, 5, 5, 10), speeds)
        assertEquals(Tracks(1f, 1f), controller.state.value.tracks)
    }

    @Test
    fun highestGearIsFullSpeed() {
        // act
        val speeds = listOf(80, 100).map(Gears::up)

        // assert
        assertEquals(listOf(100, 100), speeds)
    }

    private fun readyDriver(controller: RemoteController) = GamepadDriver(controller).apply {
        connected("Pro Controller")
        move(Sticks.CENTERED)
    }

    private fun controller(mode: ControlMode, vararg helpers: String) = RemoteController(
        connector = object : HubConnector {
            override suspend fun connect(nameFilter: String, onStatus: (String) -> Unit): BleLink = error("unused")
        },
        store = object : ConfigStore {
            override fun load() = helpers.fold(RemoteConfig(mode = mode)) { config, port ->
                config.withPort(port, PortSetup(PortRole.HELPER))
            }
            override fun save(config: RemoteConfig) = Unit
        },
        scope = CoroutineScope(EmptyCoroutineContext),
    )
}
