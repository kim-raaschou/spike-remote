package spikeremote.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.MainScope
import spikeremote.remote.ConfigStore
import spikeremote.remote.GamepadDriver
import spikeremote.remote.RemoteConfig
import spikeremote.remote.RemoteController
import spikeremote.ui.KeyboardDriver
import spikeremote.ui.RemoteApp

class MainActivity : ComponentActivity() {
    private val scope = MainScope()
    private lateinit var controller: RemoteController
    private lateinit var gamepadDriver: GamepadDriver
    private lateinit var gamepad: AndroidGamepad

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controller = RemoteController(AndroidHubConnector(applicationContext), PrefsConfigStore(applicationContext), scope)
        val keyboard = KeyboardDriver(controller)
        gamepadDriver = GamepadDriver(controller)
        gamepad = AndroidGamepad(this, gamepadDriver)
        gamepad.start()
        if (!BluetoothPermissions.granted(this)) permissionRequest.launch(BluetoothPermissions.required)
        setContent {
            Box(Modifier.fillMaxSize().onPreviewKeyEvent(keyboard::onKey)) {
                RemoteApp(controller)
            }
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        gamepad.onKey(event) || super.dispatchKeyEvent(event)

    override fun onPause() {
        super.onPause()
        gamepadDriver.stop()
    }

    override fun onDestroy() {
        gamepad.close()
        controller.disconnect()
        super.onDestroy()
    }
}

object BluetoothPermissions {
    val required: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun granted(context: Context): Boolean =
        required.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

class PrefsConfigStore(context: Context) : ConfigStore {
    private val prefs = context.getSharedPreferences("remote", Context.MODE_PRIVATE)

    override fun load(): RemoteConfig =
        RemoteConfig.fromMap(prefs.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap())

    override fun save(config: RemoteConfig) {
        prefs.edit().apply {
            clear()
            config.toMap().forEach { (key, value) -> putString(key, value) }
        }.apply()
    }
}
