package spikeremote.protocol

object Frames {
    const val END: Byte = 0x02
    const val HIGH_PRIORITY: Byte = 0x01
    private const val XOR = 0x03

    fun pack(message: ByteArray): ByteArray {
        val encoded = Cobs.encode(message)
        val frame = ByteArray(encoded.size + 1)
        for (i in encoded.indices) frame[i] = (encoded[i].toInt() xor XOR).toByte()
        frame[frame.size - 1] = END
        return frame
    }

    fun unpack(body: ByteArray): ByteArray {
        val unmasked = ByteArray(body.size) { (body[it].toInt() xor XOR).toByte() }
        return Cobs.decode(unmasked)
    }
}

class FrameReader {
    private val normal = ArrayList<Byte>()
    private var urgent: ArrayList<Byte>? = null

    fun push(data: ByteArray): List<ByteArray> {
        val messages = ArrayList<ByteArray>()
        for (byte in data) {
            when (byte) {
                Frames.HIGH_PRIORITY -> urgent = ArrayList()
                Frames.END -> {
                    val target = urgent ?: normal
                    if (target.isNotEmpty()) messages.add(Frames.unpack(target.toByteArray()))
                    if (urgent != null) urgent = null else normal.clear()
                }
                else -> (urgent ?: normal).add(byte)
            }
        }
        return messages
    }
}
