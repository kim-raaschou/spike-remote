package spikeremote.hub

import kotlin.concurrent.Volatile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import spikeremote.protocol.Crc32
import spikeremote.protocol.FrameReader
import spikeremote.protocol.Frames
import spikeremote.protocol.HubInfo
import spikeremote.protocol.MessageId
import spikeremote.protocol.Messages

sealed interface HubEvent {
    data class Console(val text: String) : HubEvent
    data class Tunnel(val text: String) : HubEvent
    data object ProgramStopped : HubEvent
    data object Disconnected : HubEvent
}

class HubException(message: String) : Exception(message)

class SpikeHub(private val link: BleLink, scope: CoroutineScope) {
    private val reader = FrameReader()
    private val writeLock = Mutex()
    private val requestLock = Mutex()
    @Volatile
    private var pending: Pair<Int, CompletableDeferred<ByteArray>>? = null
    private val tunnelBuffer = StringBuilder()
    private val _events = MutableSharedFlow<HubEvent>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var packetSize = 20
    private val receiver: Job

    val events: SharedFlow<HubEvent> = _events
    var info: HubInfo? = null
        private set

    init {
        receiver = scope.launch {
            try {
                link.incoming.collect { data -> reader.push(data).forEach(::dispatch) }
            } finally {
                pending?.second?.completeExceptionally(HubException("Hub disconnected"))
                _events.tryEmit(HubEvent.Disconnected)
            }
        }
    }

    suspend fun handshake(): HubInfo {
        val hubInfo = Messages.parseInfo(request(Messages.infoRequest(), MessageId.INFO_RESPONSE))
        packetSize = minOf(hubInfo.maxPacketSize, link.maxWriteLength).coerceAtLeast(20)
        info = hubInfo
        return hubInfo
    }

    suspend fun uploadAndStart(source: String, slot: Int, onProgress: (Float) -> Unit = {}) {
        val hubInfo = info ?: handshake()
        val program = source.encodeToByteArray()
        request(Messages.clearSlot(slot), MessageId.CLEAR_SLOT_RESPONSE)
        val started = request(
            Messages.startFileUpload(BridgeProgram.FILE_NAME, slot, Crc32.of(Crc32.padded(program))),
            MessageId.START_FILE_UPLOAD_RESPONSE,
        )
        if (Messages.status(started) != 0) throw HubException("Hub refused the program upload")
        val chunkSize = (minOf(hubInfo.maxChunkSize, 512) / 4 * 4).coerceAtLeast(4)
        var crc = 0
        var offset = 0
        while (offset < program.size) {
            val chunk = program.copyOfRange(offset, minOf(program.size, offset + chunkSize))
            crc = Crc32.of(Crc32.padded(chunk), crc)
            val response = request(Messages.transferChunk(crc, chunk), MessageId.TRANSFER_CHUNK_RESPONSE)
            if (Messages.status(response) != 0) throw HubException("Hub refused upload chunk at byte $offset")
            offset += chunk.size
            onProgress(offset.toFloat() / program.size)
        }
        val flow = request(Messages.startProgram(slot), MessageId.PROGRAM_FLOW_RESPONSE)
        if (Messages.status(flow) != 0) throw HubException("Hub could not start the program")
    }

    suspend fun stopProgram(slot: Int) {
        request(Messages.stopProgram(slot), MessageId.PROGRAM_FLOW_RESPONSE)
    }

    suspend fun sendTunnel(text: String) {
        send(Messages.tunnel(text.encodeToByteArray()))
    }

    suspend fun close() {
        receiver.cancel()
        link.close()
    }

    private suspend fun request(message: ByteArray, responseId: Int, timeoutMs: Long = 5000): ByteArray =
        requestLock.withLock {
            val deferred = CompletableDeferred<ByteArray>()
            pending = responseId to deferred
            try {
                send(message)
                withTimeout(timeoutMs) { deferred.await() }
            } finally {
                pending = null
            }
        }

    private suspend fun send(message: ByteArray) {
        val frame = Frames.pack(message)
        writeLock.withLock {
            var offset = 0
            while (offset < frame.size) {
                link.write(frame.copyOfRange(offset, minOf(frame.size, offset + packetSize)))
                offset += packetSize
            }
        }
    }

    private fun dispatch(message: ByteArray) {
        if (message.isEmpty()) return
        val id = message[0].toInt() and 0xFF
        val waiting = pending
        if (waiting != null && waiting.first == id) {
            waiting.second.complete(message)
            return
        }
        when (id) {
            MessageId.CONSOLE_NOTIFICATION -> _events.tryEmit(HubEvent.Console(Messages.consoleText(message)))
            MessageId.TUNNEL_MESSAGE -> collectTunnel(Messages.tunnelPayload(message).decodeToString())
            MessageId.PROGRAM_FLOW_NOTIFICATION ->
                if (message.size > 1 && message[1].toInt() == 1) _events.tryEmit(HubEvent.ProgramStopped)
        }
    }

    private fun collectTunnel(text: String) {
        tunnelBuffer.append(text)
        while (true) {
            val newline = tunnelBuffer.indexOf("\n")
            if (newline < 0) break
            val line = tunnelBuffer.substring(0, newline).trim()
            tunnelBuffer.deleteRange(0, newline + 1)
            if (line.isNotEmpty()) _events.tryEmit(HubEvent.Tunnel(line))
        }
    }
}
