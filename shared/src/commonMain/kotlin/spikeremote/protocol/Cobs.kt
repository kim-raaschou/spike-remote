package spikeremote.protocol

object Cobs {
    private const val MAX_BLOCK = 84
    private const val CODE_OFFSET = 3
    private const val NO_DELIMITER = 0xFF

    fun encode(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>(data.size + data.size / MAX_BLOCK + 2)
        var codeIndex = 0
        var blockLength = 0
        out.add(0)
        for (byte in data) {
            val value = byte.toInt() and 0xFF
            if (value <= 2) {
                out[codeIndex] = (CODE_OFFSET + blockLength + value * MAX_BLOCK).toByte()
                codeIndex = out.size
                out.add(0)
                blockLength = 0
            } else {
                out.add(byte)
                blockLength++
                if (blockLength == MAX_BLOCK) {
                    out[codeIndex] = NO_DELIMITER.toByte()
                    codeIndex = out.size
                    out.add(0)
                    blockLength = 0
                }
            }
        }
        out[codeIndex] = (CODE_OFFSET + blockLength).toByte()
        return out.toByteArray()
    }

    fun decode(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>(data.size)
        var index = 0
        while (index < data.size) {
            val code = data[index].toInt() and 0xFF
            index++
            require(code >= CODE_OFFSET) { "Invalid COBS code $code" }
            val length: Int
            val delimiter: Int?
            if (code == NO_DELIMITER) {
                length = MAX_BLOCK
                delimiter = null
            } else {
                length = (code - CODE_OFFSET) % MAX_BLOCK
                delimiter = (code - CODE_OFFSET) / MAX_BLOCK
            }
            require(index + length <= data.size) { "COBS block runs past end of frame" }
            for (i in 0 until length) out.add(data[index + i])
            index += length
            if (delimiter != null && index < data.size) out.add(delimiter.toByte())
        }
        return out.toByteArray()
    }
}
