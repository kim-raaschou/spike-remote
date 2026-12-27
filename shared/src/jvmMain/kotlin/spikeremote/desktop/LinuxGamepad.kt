package spikeremote.desktop

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import spikeremote.remote.GamepadDriver
import spikeremote.remote.Sticks

class LinuxGamepad(private val driver: GamepadDriver) {
    @Volatile
    private var running = false

    fun start() {
        running = true
        thread(isDaemon = true, name = "gamepad") {
            while (running) {
                find()?.let(::follow)
                Thread.sleep(1000)
            }
        }
    }

    fun close() {
        running = false
    }

    private fun find(): Joystick? =
        File("/dev/input").listFiles { file -> file.name.startsWith("js") && file.canRead() }
            .orEmpty()
            .sortedBy { it.name }
            .firstNotNullOfOrNull(::describe)

    private fun describe(device: File): Joystick? = try {
        val info = File("/sys/class/input/${device.name}/device")
        val layout = JoystickLayout.fromCapabilities(
            abs = info.resolve("capabilities/abs").readText(),
            key = info.resolve("capabilities/key").readText(),
        )
        Joystick(device, info.resolve("name").readText().trim(), layout).takeIf { layout.isGamepad }
    } catch (_: IOException) {
        null
    }

    private fun follow(joystick: Joystick) {
        try {
            FileInputStream(joystick.device).use { input ->
                driver.connected(joystick.name)
                read(input, joystick.layout)
            }
        } catch (_: IOException) {
        } finally {
            driver.disconnected()
        }
    }

    private fun read(input: FileInputStream, layout: JoystickLayout) {
        val bytes = ByteArray(EVENT_SIZE * 64)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var sticks = Sticks.CENTERED
        while (running) {
            val count = input.read(bytes)
            if (count < EVENT_SIZE) return
            for (offset in 0..count - EVENT_SIZE step EVENT_SIZE) {
                val value = buffer.getShort(offset + 4)
                val type = bytes[offset + 6].toInt() and 0xFF
                val number = bytes[offset + 7].toInt() and 0xFF
                if (type and AXIS != 0) sticks = sticks.with(layout.axis(number), value)
                if (type == BUTTON) layout.button(number)?.let { if (value.toInt() == 1) driver.press(it) else driver.release(it) }
            }
            driver.move(sticks)
        }
    }

    private fun Sticks.with(axis: StickAxis?, raw: Short): Sticks {
        val value = (raw / 32767f).coerceIn(-1f, 1f)
        return when (axis) {
            StickAxis.LEFT_X -> copy(leftX = value)
            StickAxis.LEFT_Y -> copy(leftY = -value)
            StickAxis.RIGHT_X -> copy(rightX = value)
            StickAxis.RIGHT_Y -> copy(rightY = -value)
            StickAxis.DPAD_X -> copy(dpadX = value)
            StickAxis.DPAD_Y -> copy(dpadY = -value)
            null -> this
        }
    }

    private class Joystick(val device: File, val name: String, val layout: JoystickLayout)

    private companion object {
        const val EVENT_SIZE = 8
        const val BUTTON = 0x01
        const val AXIS = 0x02
    }
}
