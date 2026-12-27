package spikeremote.protocol

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProtocolTest {
    @Test
    fun cobsRoundTripsRandomData() {
        val random = Random(42)
        repeat(500) {
            // arrange
            val data = ByteArray(random.nextInt(0, 400)) { random.nextInt(0, 6).let { v -> if (v < 3) v else random.nextInt(256) }.toByte() }

            // act
            val decoded = Cobs.decode(Cobs.encode(data))

            // assert
            assertContentEquals(data, decoded)
        }
    }

    @Test
    fun cobsHandlesLongRunsWithoutDelimiters() {
        // arrange
        val data = ByteArray(300) { 0x55 }

        // act
        val encoded = Cobs.encode(data)

        // assert
        assertEquals(0xFF, encoded[0].toInt() and 0xFF)
        assertContentEquals(data, Cobs.decode(encoded))
    }

    @Test
    fun packedFrameOnlyEndsWithDelimiter() {
        // arrange
        val message = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x32, 0x00)

        // act
        val frame = Frames.pack(message)

        // assert
        assertEquals(Frames.END, frame.last())
        assertTrue(frame.dropLast(1).none { it == Frames.END || it == Frames.HIGH_PRIORITY })
        assertContentEquals(message, Frames.unpack(frame.copyOf(frame.size - 1)))
    }

    @Test
    fun infoRequestIsEncodedAsLegoExpects() {
        // act
        val frame = Frames.pack(Messages.infoRequest())

        // assert
        assertContentEquals(byteArrayOf(0x00, 0x00, 0x02), frame)
    }

    @Test
    fun frameReaderReassemblesSplitAndInterleavedFrames() {
        // arrange
        val first = Frames.pack(Messages.tunnel("hello".encodeToByteArray()))
        val urgent = byteArrayOf(Frames.HIGH_PRIORITY) + Frames.pack(byteArrayOf(0x20, 0x01))
        val reader = FrameReader()

        // act
        val messages = reader.push(first.copyOfRange(0, 4)) +
            reader.push(urgent) +
            reader.push(first.copyOfRange(4, first.size))

        // assert
        assertEquals(2, messages.size)
        assertContentEquals(byteArrayOf(0x20, 0x01), messages[0])
        assertEquals("hello", Messages.tunnelPayload(messages[1]).decodeToString())
    }

    @Test
    fun crc32MatchesStandardCheckValue() {
        // act
        val crc = Crc32.of("123456789".encodeToByteArray())

        // assert
        assertEquals(0xCBF43926.toInt(), crc)
    }

    @Test
    fun chainedCrcOfWordAlignedChunksEqualsWholeFileCrc() {
        // arrange
        val program = ByteArray(1001) { (it * 7).toByte() }

        // act
        var running = 0
        program.toList().chunked(256).forEach { running = Crc32.of(Crc32.padded(it.toByteArray()), running) }

        // assert
        assertEquals(Crc32.of(Crc32.padded(program)), running)
    }

    @Test
    fun parsesInfoResponse() {
        // arrange
        val message = byteArrayOf(0x01, 1, 0, 5, 0, 1, 8, 0x95.toByte(), 0, 0xF4.toByte(), 0x01, 0x00, 0x10, 0x00, 0x01, 0, 0)

        // act
        val info = Messages.parseInfo(message)

        // assert
        assertEquals("1.8.149", info.firmwareVersion)
        assertEquals(500, info.maxPacketSize)
        assertEquals(4096, info.maxMessageSize)
        assertEquals(256, info.maxChunkSize)
    }
}
