package spikeremote.desktop

import com.github.hypfvieh.bluetooth.DeviceManager
import com.github.hypfvieh.bluetooth.wrapper.BluetoothDevice
import com.github.hypfvieh.bluetooth.wrapper.BluetoothGattCharacteristic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import org.freedesktop.dbus.handlers.AbstractPropertiesChangedHandler
import org.freedesktop.dbus.interfaces.Properties
import spikeremote.hub.BleLink
import spikeremote.hub.HubConnector
import spikeremote.hub.HubException
import spikeremote.hub.SpikeUuids

class BluezConnector : HubConnector {
    private val manager: DeviceManager by lazy {
        runCatching { DeviceManager.getInstance() }.getOrNull() ?: DeviceManager.createInstance(false)
    }

    override suspend fun connect(nameFilter: String, onStatus: (String) -> Unit): BleLink = withContext(Dispatchers.IO) {
        val device = findHub(nameFilter, onStatus)
        onStatus("Forbinder til ${device.name ?: device.address}")
        if (device.isConnected != true && !device.connect()) throw HubException("Kunne ikke forbinde til ${device.address}")
        for (attempt in 0 until 100) {
            if (device.isServicesResolved == true) break
            delay(100)
        }
        device.refreshGattServices()
        val service = device.getGattServiceByUuid(SpikeUuids.SERVICE)
            ?: throw HubException("Hubben har ikke SPIKE-servicen. Kører den App 3-firmware?")
        val rx = service.getGattCharacteristicByUuid(SpikeUuids.RX) ?: throw HubException("RX mangler")
        val tx = service.getGattCharacteristicByUuid(SpikeUuids.TX) ?: throw HubException("TX mangler")
        BluezLink(manager, device, rx, tx).also { it.start() }
    }

    private suspend fun findHub(nameFilter: String, onStatus: (String) -> Unit): BluetoothDevice {
        val wanted = nameFilter.trim()
        repeat(4) { attempt ->
            onStatus(if (wanted.isEmpty()) "Leder efter SPIKE-hub" else "Leder efter \"$wanted\"")
            val candidates = manager.scanForBluetoothDevices(if (attempt == 0) 3000 else 5000)
                .filter { device -> device.uuids?.any { it.equals(SpikeUuids.SERVICE, ignoreCase = true) } == true }
            val match = candidates.firstOrNull { wanted.isEmpty() || it.name.equals(wanted, ignoreCase = true) }
                ?: candidates.firstOrNull { it.address.equals(wanted, ignoreCase = true) }
            if (match != null) return match
        }
        throw HubException("Fandt ingen hub. Tryk på Bluetooth-knappen, så den blinker, og prøv igen.")
    }
}

private fun com.github.hypfvieh.bluetooth.wrapper.BluetoothGattService.getGattCharacteristicByUuid(uuid: String): BluetoothGattCharacteristic? =
    gattCharacteristics.firstOrNull { it.uuid.equals(uuid, ignoreCase = true) }

private class BluezLink(
    private val manager: DeviceManager,
    private val device: BluetoothDevice,
    private val rx: BluetoothGattCharacteristic,
    private val tx: BluetoothGattCharacteristic,
) : BleLink {
    private val channel = Channel<ByteArray>(Channel.UNLIMITED)
    private val txPath = tx.dbusPath
    private val devicePath = device.dbusPath

    private val handler = object : AbstractPropertiesChangedHandler() {
        override fun handle(signal: Properties.PropertiesChanged) {
            val changed = signal.propertiesChanged
            when (signal.path) {
                txPath -> changed["Value"]?.value?.let(::toBytes)?.let { channel.trySend(it) }
                devicePath -> if (changed["Connected"]?.value == false) channel.close()
            }
        }
    }

    override val name: String = device.name ?: device.address
    override val incoming: Flow<ByteArray> = channel.receiveAsFlow()
    override val maxWriteLength: Int = readMtu()?.let { it - 3 } ?: 20

    fun start() {
        manager.registerPropertyHandler(handler)
        tx.startNotify()
    }

    override suspend fun write(data: ByteArray) = withContext(Dispatchers.IO) {
        rx.writeValue(data, mapOf("type" to "command"))
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        runCatching { tx.stopNotify() }
        runCatching { manager.unRegisterPropertyHandler(handler) }
        runCatching { device.disconnect() }
        channel.close()
        Unit
    }

    private fun toBytes(value: Any): ByteArray? = when (value) {
        is ByteArray -> value
        is List<*> -> ByteArray(value.size) { (value[it] as Number).toByte() }
        else -> null
    }

    private fun readMtu(): Int? = runCatching {
        val properties = manager.dbusConnection.getRemoteObject("org.bluez", rx.dbusPath, Properties::class.java)
        (properties.Get<Any>("org.bluez.GattCharacteristic1", "MTU") as Number).toInt()
    }.getOrNull()?.takeIf { it > 23 }
}
