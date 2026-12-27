package spikeremote.android

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import spikeremote.hub.BleLink
import spikeremote.hub.HubConnector
import spikeremote.hub.HubException
import spikeremote.hub.SpikeUuids

@SuppressLint("MissingPermission")
class AndroidHubConnector(private val context: Context) : HubConnector {

    override suspend fun connect(nameFilter: String, onStatus: (String) -> Unit): BleLink {
        if (!BluetoothPermissions.granted(context)) throw HubException("Appen mangler tilladelse til Bluetooth")
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw HubException("Enheden har ikke Bluetooth")
        if (!adapter.isEnabled) throw HubException("Slå Bluetooth til og prøv igen")
        val wanted = nameFilter.trim()
        onStatus(if (wanted.isEmpty()) "Leder efter SPIKE-hub" else "Leder efter \"$wanted\"")
        val device = try {
            withTimeout(20_000) { scan(adapter, wanted) }
        } catch (e: TimeoutCancellationException) {
            throw HubException("Fandt ingen hub. Tryk på Bluetooth-knappen, så den blinker, og prøv igen.")
        }
        onStatus("Forbinder til ${device.name ?: device.address}")
        return AndroidLink(context, device).also { it.open() }
    }

    private suspend fun scan(adapter: BluetoothAdapter, wanted: String): BluetoothDevice =
        suspendCancellableCoroutine { continuation ->
            val scanner = adapter.bluetoothLeScanner ?: run {
                continuation.resumeWithException(HubException("Bluetooth-scanner er ikke klar"))
                return@suspendCancellableCoroutine
            }
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val name = result.scanRecord?.deviceName ?: result.device.name
                    val matches = wanted.isEmpty() ||
                        name.equals(wanted, ignoreCase = true) ||
                        result.device.address.equals(wanted, ignoreCase = true)
                    if (matches && continuation.isActive) {
                        scanner.stopScan(this)
                        continuation.resume(result.device)
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    if (continuation.isActive) continuation.resumeWithException(HubException("Scanning fejlede (kode $errorCode)"))
                }
            }
            val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(SpikeUuids.SERVICE)).build())
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            scanner.startScan(filters, settings, callback)
            continuation.invokeOnCancellation { runCatching { scanner.stopScan(callback) } }
        }
}

@SuppressLint("MissingPermission")
private class AndroidLink(private val context: Context, private val device: BluetoothDevice) : BleLink {
    private val channel = Channel<ByteArray>(Channel.UNLIMITED)
    private val ready = CompletableDeferred<Unit>()
    private val writeLock = Mutex()
    private var writeDone: CompletableDeferred<Unit>? = null
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var mtu = 23

    override val name: String = device.name ?: device.address
    override val incoming: Flow<ByteArray> = channel.receiveAsFlow()
    override val maxWriteLength: Int get() = mtu - 3

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> if (!gatt.requestMtu(517)) gatt.discoverServices()
                BluetoothProfile.STATE_DISCONNECTED -> {
                    ready.completeExceptionally(HubException("Forbindelsen blev afbrudt (status $status)"))
                    writeDone?.completeExceptionally(HubException("Forbindelsen blev afbrudt"))
                    channel.close()
                    gatt.close()
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) this@AndroidLink.mtu = mtu
            gatt.discoverServices()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(UUID.fromString(SpikeUuids.SERVICE))
            val rxChar = service?.getCharacteristic(UUID.fromString(SpikeUuids.RX))
            val txChar = service?.getCharacteristic(UUID.fromString(SpikeUuids.TX))
            if (rxChar == null || txChar == null) {
                ready.completeExceptionally(HubException("Hubben har ikke SPIKE-servicen. Kører den App 3-firmware?"))
                return
            }
            rx = rxChar
            gatt.setCharacteristicNotification(txChar, true)
            val descriptor = txChar.getDescriptor(CCCD)
            if (descriptor == null) {
                ready.complete(Unit)
                return
            }
            val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value)
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = value
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) ready.complete(Unit)
            else ready.completeExceptionally(HubException("Kunne ikke slå notifikationer til (status $status)"))
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            writeDone?.complete(Unit)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            channel.trySend(value.copyOf())
        }

        @Deprecated("Used before Android 13")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                characteristic.value?.let { channel.trySend(it.copyOf()) }
            }
        }
    }

    suspend fun open() {
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        try {
            withTimeout(15_000) { ready.await() }
        } catch (e: Exception) {
            close()
            throw if (e is TimeoutCancellationException) HubException("Hubben svarede ikke") else e
        }
    }

    override suspend fun write(data: ByteArray) {
        val connection = gatt ?: throw HubException("Ikke forbundet")
        val characteristic = rx ?: throw HubException("Ikke forbundet")
        writeLock.withLock {
            repeat(20) {
                val done = CompletableDeferred<Unit>()
                writeDone = done
                if (startWrite(connection, characteristic, data)) {
                    withTimeout(2_000) { done.await() }
                    return
                }
                delay(10)
            }
            throw HubException("Bluetooth-skrivning fejlede")
        }
    }

    override suspend fun close() {
        gatt?.let {
            runCatching { it.disconnect() }
            runCatching { it.close() }
        }
        gatt = null
        channel.close()
    }

    private fun startWrite(connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, data: ByteArray): Boolean {
        val type = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            connection.writeCharacteristic(characteristic, data, type) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = type
            @Suppress("DEPRECATION")
            characteristic.value = data
            @Suppress("DEPRECATION")
            connection.writeCharacteristic(characteristic)
        }
    }

    private companion object {
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
