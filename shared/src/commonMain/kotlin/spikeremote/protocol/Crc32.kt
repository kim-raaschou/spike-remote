package spikeremote.protocol

object Crc32 {
    private val table = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    fun of(data: ByteArray, seed: Int = 0): Int {
        var crc = seed.inv()
        for (byte in data) crc = table[(crc xor byte.toInt()) and 0xFF] xor (crc ushr 8)
        return crc.inv()
    }

    fun padded(data: ByteArray): ByteArray {
        val remainder = data.size % 4
        return if (remainder == 0) data else data.copyOf(data.size + 4 - remainder)
    }
}
