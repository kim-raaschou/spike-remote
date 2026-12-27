package spikeremote.hub

import kotlinx.coroutines.flow.Flow

object SpikeUuids {
    const val SERVICE = "0000fd02-0000-1000-8000-00805f9b34fb"
    const val RX = "0000fd02-0001-1000-8000-00805f9b34fb"
    const val TX = "0000fd02-0002-1000-8000-00805f9b34fb"
}

interface BleLink {
    val name: String
    val incoming: Flow<ByteArray>
    val maxWriteLength: Int
    suspend fun write(data: ByteArray)
    suspend fun close()
}

interface HubConnector {
    suspend fun connect(nameFilter: String, onStatus: (String) -> Unit): BleLink
}
