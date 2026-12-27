package spikeremote.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DriveMixerTest {
    @Test
    fun forwardDrivesBothTracksEqually() {
        // act
        val tracks = DriveMixer.joystick(0f, 1f)

        // assert
        assertEquals(Tracks(1f, 1f), tracks)
    }

    @Test
    fun turningWhileDrivingIsNormalised() {
        // act
        val tracks = DriveMixer.joystick(1f, 1f)

        // assert
        assertEquals(Tracks(1f, 0f), tracks)
    }

    @Test
    fun turningIsSofterThanDriving() {
        // act
        val spinning = DriveMixer.joystick(1f, 0f, 40)
        val curving = DriveMixer.joystick(1f, 1f, 50)

        // assert
        assertEquals(Tracks(0.4f, -0.4f), spinning)
        assertEquals(0.5f, curving.left, 0.001f)
        assertEquals(0.167f, curving.right, 0.001f)
    }

    @Test
    fun speedDropsGraduallyWhileTurning() {
        // act
        val fastest = listOf(0f, 0.3f, 0.6f, 1f).map { DriveMixer.joystick(it, 1f, 40).left }

        // assert
        assertEquals(fastest.sortedDescending(), fastest)
        assertEquals(1f, fastest.first())
        assertEquals(0.4f, fastest.last(), 0.001f)
    }

    @Test
    fun tremorsAreNotSentButStopsAre() {
        // arrange
        val sent = mapOf("A" to 200, "B" to 4)

        // act
        val decisions = listOf(mapOf("A" to 205, "B" to 4), mapOf("A" to 230, "B" to 4), mapOf("A" to 200, "B" to 0), mapOf("A" to 200))
            .map { DriveMixer.worthSending(sent, it) }

        // assert
        assertEquals(listOf(false, true, true, true), decisions)
    }

    @Test
    fun wheelsAccelerateToFitTheGear() {
        // act
        val accelerations = listOf(5, 25, 100).map { DriveMixer.wheelAcceleration(RemoteConfig(maxSpeedPercent = it)) }
        val command = DriveMixer.driveCommand(RemoteConfig(maxSpeedPercent = 25).withPort("C", PortSetup(PortRole.HELPER)), mapOf("A" to 100, "C" to 0))

        // assert
        assertEquals(listOf(300, 750, 1500), accelerations)
        assertEquals("{\"m\":{\"A\":100,\"C\":0},\"h\":\"C\",\"w\":\"AB\",\"a\":750}\n", command)
    }

    @Test
    fun smallMovementsAreIgnored() {
        // act
        val tracks = DriveMixer.joystick(0.03f, -0.02f)

        // assert
        assertEquals(Tracks.STOPPED, tracks)
    }

    @Test
    fun speedsUsePortsInversionAndLimit() {
        // arrange
        val config = RemoteConfig(
            ports = mapOf("E" to PortSetup(PortRole.LEFT_WHEEL, reversed = true), "F" to PortSetup(PortRole.RIGHT_WHEEL)),
            maxSpeedPercent = 50,
            motorMaxSpeed = 1000,
        )

        // act
        val speeds = DriveMixer.motorSpeeds(config, Tracks(1f, 0.5f))

        // assert
        assertEquals(mapOf("E" to -500, "F" to 250), speeds)
        assertEquals("{\"m\":{\"E\":-500,\"F\":250}}\n", DriveMixer.driveCommand(speeds))
    }

    @Test
    fun configSurvivesRoundTrip() {
        // arrange
        val config = RemoteConfig(hubName = "Hupsi", maxSpeedPercent = 5, turnPercent = 65, mode = ControlMode.TANK, slot = 3, textSize = TextSize.LARGEST)
            .withPort("A", PortSetup())
            .withPort("C", PortSetup(PortRole.LEFT_WHEEL, reversed = true))

        // act
        val restored = RemoteConfig.fromMap(config.toMap())

        // assert
        assertEquals(config.toMap(), restored.toMap())
        assertEquals(PortSetup(PortRole.LEFT_WHEEL, reversed = true), restored.port("C"))
        assertEquals(PortSetup(), restored.port("A"))
    }

    @Test
    fun eachHelperGetsItsOwnKey() {
        // arrange
        val config = RemoteConfig().withPort("C", PortSetup(PortRole.HELPER)).withPort("D", PortSetup(PortRole.HELPER))

        // act
        val moved = config.withPort("D", config.port("D").copy(key = GamepadButton.X))
        val restored = RemoteConfig.fromMap(moved.toMap())

        // assert
        assertEquals(listOf<String?>("C", "D"), listOf(GamepadButton.X, GamepadButton.Y).map(config::helperWith))
        assertEquals("D", restored.helperWith(GamepadButton.X))
        assertEquals(null, restored.port("C").key)
    }

    @Test
    fun oldWheelSettingsAreKept() {
        // act
        val config = RemoteConfig.fromMap(mapOf("leftPort" to "D", "rightPort" to "C", "invertLeft" to "true", "invertRight" to "false"))

        // assert
        assertEquals(mapOf("D" to PortSetup(PortRole.LEFT_WHEEL, true), "C" to PortSetup(PortRole.RIGHT_WHEEL)), config.ports)
    }

    @Test
    fun defaultWheelsAreMirrored() {
        // act
        val speeds = DriveMixer.motorSpeeds(RemoteConfig(maxSpeedPercent = 100), Tracks(1f, 1f))

        // assert
        assertEquals(mapOf("A" to -1000, "B" to 1000), speeds)
    }

    @Test
    fun smallStickMovementsAreGentle() {
        // act
        val half = DriveMixer.joystick(0f, 0.5f).left
        val full = DriveMixer.joystick(0f, -1f).left

        // assert
        assertTrue(half > 0.15f && half < 0.3f)
        assertEquals(-1f, full)
    }

    @Test
    fun helpersIgnoreGearsAndHoldTheirPosition() {
        // arrange
        val config = RemoteConfig(maxSpeedPercent = 25)
            .withPort("C", PortSetup(PortRole.HELPER, toolSpeed = 400))
            .withPort("D", PortSetup(PortRole.HELPER, reversed = true, toolSpeed = 200))

        // act
        val first = DriveMixer.motorSpeeds(config, Tracks.STOPPED, Tools("C", DriveMixer.helper(0.4f, 1f)))
        val second = DriveMixer.motorSpeeds(config, Tracks.STOPPED, Tools("D", DriveMixer.helper(1f, 0.4f)))

        // assert
        assertEquals(listOf(400, 0), listOf(first["C"], first["D"]))
        assertEquals(listOf(0, -200), listOf(second["C"], second["D"]))
        assertEquals("{\"m\":{\"C\":0},\"h\":\"CD\"}\n", DriveMixer.driveCommand(mapOf("C" to 0), config.toolPorts))
    }

    @Test
    fun oldSharedToolSpeedIsKept() {
        // act
        val config = RemoteConfig.fromMap(mapOf("port.C.role" to "LIFT", "toolSpeed" to "150"))

        // assert
        assertEquals(PortSetup(PortRole.HELPER, toolSpeed = 150, key = GamepadButton.X), config.port("C"))
    }

    @Test
    fun dpadDirectionsRunTheirOwnMotors() {
        // arrange
        val config = RemoteConfig()
            .withPort("C", PortSetup(PortRole.DPAD_VERTICAL, toolSpeed = 200))
            .withPort("D", PortSetup(PortRole.DPAD_HORIZONTAL, toolSpeed = 400))

        // act
        val speeds = DriveMixer.motorSpeeds(config, Tracks.STOPPED, Tools.STOPPED.copy(dpadX = -1f, dpadY = 1f))

        // assert
        assertEquals(listOf(200, -400), listOf(speeds["C"], speeds["D"]))
    }

    @Test
    fun severalPortsCanDriveTheSameSide() {
        // arrange
        val config = RemoteConfig(maxSpeedPercent = 100).withPort("C", PortSetup(PortRole.LEFT_WHEEL, reversed = true))

        // act
        val speeds = DriveMixer.motorSpeeds(config, Tracks(1f, -1f))

        // assert
        assertEquals(mapOf("A" to -1000, "B" to -1000, "C" to -1000), speeds)
    }

    @Test
    fun testRunsOnlyTheChosenPort() {
        // arrange
        val config = RemoteConfig().withPort("B", PortSetup(PortRole.RIGHT_WHEEL, reversed = true))

        // act
        val speeds = DriveMixer.testSpeeds(config, "B")

        // assert
        assertEquals(mapOf("A" to 0, "B" to -300), speeds)
    }

    @Test
    fun hubReportShowsDevices() {
        // act
        val devices = PortDevice.parseReport("{\"ports\": {\"A\": 48, \"F\": 61}}")

        // assert
        assertEquals(mapOf("A" to PortDevice(48), "F" to PortDevice(61)), devices)
        assertEquals(listOf(true, false), devices?.values?.map { it.isMotor })
        assertEquals(null, PortDevice.parseReport("{\"ready\": 1}"))
    }
}
