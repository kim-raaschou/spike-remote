package spikeremote.protocol

object MessageId {
    const val INFO_REQUEST = 0x00
    const val INFO_RESPONSE = 0x01
    const val START_FILE_UPLOAD_REQUEST = 0x0C
    const val START_FILE_UPLOAD_RESPONSE = 0x0D
    const val TRANSFER_CHUNK_REQUEST = 0x10
    const val TRANSFER_CHUNK_RESPONSE = 0x11
    const val PROGRAM_FLOW_REQUEST = 0x1E
    const val PROGRAM_FLOW_RESPONSE = 0x1F
    const val PROGRAM_FLOW_NOTIFICATION = 0x20
    const val CONSOLE_NOTIFICATION = 0x21
    const val TUNNEL_MESSAGE = 0x32
    const val CLEAR_SLOT_REQUEST = 0x46
    const val CLEAR_SLOT_RESPONSE = 0x47
}

data class HubInfo(
    val rpcVersion: String,
    val firmwareVersion: String,
    val maxPacketSize: Int,
    val maxMessageSize: Int,
    val maxChunkSize: Int,
    val productGroupDevice: Int,
)

object Messages {
    fun infoRequest(): ByteArray = byteArrayOf(MessageId.INFO_REQUEST.toByte())

    fun clearSlot(slot: Int): ByteArray = byteArrayOf(MessageId.CLEAR_SLOT_REQUEST.toByte(), slot.toByte())

    fun startFileUpload(fileName: String, slot: Int, crc: Int): ByteArray {
        val name = fileName.encodeToByteArray()
        require(name.size <= 31) { "File name too long" }
        return Bytes()
            .u8(MessageId.START_FILE_UPLOAD_REQUEST)
            .raw(name).u8(0)
            .u8(slot)
            .u32(crc)
            .toByteArray()
    }

    fun transferChunk(runningCrc: Int, chunk: ByteArray): ByteArray = Bytes()
        .u8(MessageId.TRANSFER_CHUNK_REQUEST)
        .u32(runningCrc)
        .u16(chunk.size)
        .raw(chunk)
        .toByteArray()

    fun startProgram(slot: Int): ByteArray =
        byteArrayOf(MessageId.PROGRAM_FLOW_REQUEST.toByte(), 0x00, slot.toByte())

    fun stopProgram(slot: Int): ByteArray =
        byteArrayOf(MessageId.PROGRAM_FLOW_REQUEST.toByte(), 0x01, slot.toByte())

    fun tunnel(payload: ByteArray): ByteArray = Bytes()
        .u8(MessageId.TUNNEL_MESSAGE)
        .u16(payload.size)
        .raw(payload)
        .toByteArray()

    fun parseInfo(message: ByteArray): HubInfo {
        require(message.size >= 17 && message[0].toInt() == MessageId.INFO_RESPONSE) { "Not an InfoResponse" }
        return HubInfo(
            rpcVersion = "${message.u8(1)}.${message.u8(2)}.${message.u16(3)}",
            firmwareVersion = "${message.u8(5)}.${message.u8(6)}.${message.u16(7)}",
            maxPacketSize = message.u16(9),
            maxMessageSize = message.u16(11),
            maxChunkSize = message.u16(13),
            productGroupDevice = message.u16(15),
        )
    }

    fun status(message: ByteArray): Int = message.u8(1)

    fun tunnelPayload(message: ByteArray): ByteArray {
        val size = message.u16(1)
        return message.copyOfRange(3, minOf(message.size, 3 + size))
    }

    fun consoleText(message: ByteArray): String {
        var end = message.size
        while (end > 1 && message[end - 1].toInt() == 0) end--
        return message.copyOfRange(1, end).decodeToString()
    }
}

private fun ByteArray.u8(offset: Int): Int = this[offset].toInt() and 0xFF

private fun ByteArray.u16(offset: Int): Int = u8(offset) or (u8(offset + 1) shl 8)

private class Bytes {
    private val out = ArrayList<Byte>()

    fun u8(value: Int) = apply { out.add(value.toByte()) }

    fun u16(value: Int) = apply {
        out.add(value.toByte())
        out.add((value ushr 8).toByte())
    }

    fun u32(value: Int) = apply {
        for (shift in 0..24 step 8) out.add((value ushr shift).toByte())
    }

    fun raw(bytes: ByteArray) = apply { for (b in bytes) out.add(b) }

    fun toByteArray(): ByteArray = out.toByteArray()
}
