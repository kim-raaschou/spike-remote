package spikeremote.remote

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class Tracks(val left: Float, val right: Float) {
    companion object {
        val STOPPED = Tracks(0f, 0f)
    }
}

data class Tools(
    val helper: String? = null,
    val helperAmount: Float = 0f,
    val dpadX: Float = 0f,
    val dpadY: Float = 0f,
) {
    companion object {
        val STOPPED = Tools()
    }
}

object DriveMixer {
    private const val DEAD_ZONE = 0.06f
    private const val CURVE = 0.6f
    private const val WHEEL_TEST_SPEED = 300
    private const val TOOL_TEST_SPEED = 100

    fun joystick(x: Float, y: Float, turnPercent: Int = 100): Tracks {
        val turn = turnPercent / 100f
        val steer = shape(x) * turn
        val limit = 1f - abs(shape(x)) + abs(steer)
        val throttle = shape(y)
        var left = throttle + steer
        var right = throttle - steer
        val biggest = max(abs(left), abs(right))
        if (biggest > limit) {
            left *= limit / biggest
            right *= limit / biggest
        }
        return Tracks(left, right)
    }

    fun tank(left: Float, right: Float): Tracks =
        Tracks(shape(left), shape(right))

    fun helper(x: Float, y: Float): Float = shape(if (abs(y) >= abs(x)) y else x)

    fun motorSpeeds(config: RemoteConfig, tracks: Tracks, tools: Tools = Tools.STOPPED): Map<String, Int> {
        val scale = config.motorMaxSpeed * config.maxSpeedPercent / 100f
        return PORTS.mapNotNull { name ->
            val setup = config.port(name)
            val speed = when (setup.role) {
                PortRole.LEFT_WHEEL -> tracks.left * scale
                PortRole.RIGHT_WHEEL -> tracks.right * scale
                PortRole.HELPER -> if (name == tools.helper) tools.helperAmount * setup.toolSpeed else 0f
                PortRole.DPAD_VERTICAL -> tools.dpadY * setup.toolSpeed
                PortRole.DPAD_HORIZONTAL -> tools.dpadX * setup.toolSpeed
                PortRole.NONE -> return@mapNotNull null
            }
            name to directed(setup, speed.roundToInt())
        }.toMap()
    }

    fun testSpeeds(config: RemoteConfig, port: String): Map<String, Int> =
        motorSpeeds(config, Tracks.STOPPED) + (port to directed(config.port(port), testSpeed(config.port(port))))

    private fun testSpeed(setup: PortSetup): Int = if (setup.role.isTool) TOOL_TEST_SPEED else WHEEL_TEST_SPEED

    private fun directed(setup: PortSetup, speed: Int): Int = if (setup.reversed) -speed else speed

    fun worthSending(sent: Map<String, Int>, speeds: Map<String, Int>): Boolean =
        sent.keys != speeds.keys || speeds.any { (port, speed) ->
            val before = sent.getValue(port)
            speed != before && (speed == 0 || before == 0 || abs(speed - before) >= max(3, abs(before) / 25))
        }

    fun wheelAcceleration(config: RemoteConfig): Int =
        (config.motorMaxSpeed * config.maxSpeedPercent / 100 * 3).coerceIn(300, 1500)

    fun driveCommand(config: RemoteConfig, speeds: Map<String, Int>): String {
        val wheels = config.ports.filterValues { it.role == PortRole.LEFT_WHEEL || it.role == PortRole.RIGHT_WHEEL }.keys
        val glide = ",\"w\":\"${wheels.sorted().joinToString("")}\",\"a\":${wheelAcceleration(config)}"
        return driveCommand(speeds, config.toolPorts, glide)
    }

    fun driveCommand(speeds: Map<String, Int>, hold: Set<String> = emptySet(), extra: String = ""): String {
        val motors = speeds.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
        val held = if (hold.isEmpty()) "" else ",\"h\":\"${hold.sorted().joinToString("")}\""
        return "{\"m\":{$motors}$held$extra}\n"
    }

    const val STOP_COMMAND = "{\"s\":1}\n"

    private fun shape(value: Float): Float {
        val amount = abs(value).coerceAtMost(1f)
        if (amount < DEAD_ZONE) return 0f
        val travel = (amount - DEAD_ZONE) / (1f - DEAD_ZONE)
        val curved = (1f - CURVE) * travel + CURVE * travel * travel * travel
        return if (value < 0f) -curved else curved
    }
}
