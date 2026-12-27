package spikeremote.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import spikeremote.remote.GamepadDriver
import spikeremote.remote.RemoteController
import spikeremote.ui.KeyboardDriver
import spikeremote.ui.RemoteApp

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--probe") probe(args.getOrNull(1) ?: FileConfigStore().load().hubName)
    runApp()
}

private fun runApp() = application {
    val scope = rememberCoroutineScope()
    val controller = remember { RemoteController(BluezConnector(), FileConfigStore(), scope) }
    val keyboard = remember { KeyboardDriver(controller) }
    DisposableEffect(controller) {
        val gamepad = LinuxGamepad(GamepadDriver(controller))
        gamepad.start()
        onDispose { gamepad.close() }
    }
    Window(
        onCloseRequest = {
            controller.disconnect()
            exitApplication()
        },
        title = "SPIKE Fjernbetjening",
        state = rememberWindowState(width = 1100.dp, height = 820.dp),
        onPreviewKeyEvent = keyboard::onKey,
    ) {
        RemoteApp(controller)
    }
}
