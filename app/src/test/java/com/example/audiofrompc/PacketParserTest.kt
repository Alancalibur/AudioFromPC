package com.example.audiofrompc

import com.example.audiofrompc.parser.PacketParser
import com.example.audiofrompc.parser.ParseError
import com.example.audiofrompc.parser.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PacketParserTest {

    private fun createTestPacket(
        magic: Int = PacketParser.MAGIC_AUDP,
        version: Int = PacketParser.PROTOCOL_VERSION,
        headerSize: Int = PacketParser.HEADER_SIZE,
        flags: Int = PacketParser.EXPECTED_FLAGS,
        sessionId: Long = 0x123456789ABCDEF0L,
        sequenceNumber: Long = 100L,
        samplePosition: Long = 24000L, // Divisible by 240
        senderTimestampNs: Long = 1000000000L,
        payloadSize: Int = PacketParser.PAYLOAD_SIZE,
        reserved: Int = PacketParser.EXPECTED_RESERVED,
        totalDatagramSize: Int = PacketParser.DATAGRAM_SIZE
    ): ByteArray {
        val buffer = ByteBuffer.allocate(totalDatagramSize).order(ByteOrder.BIG_ENDIAN)

        buffer.putInt(magic) // Offset 0 (4 bytes)
        buffer.put(version.toByte()) // Offset 4 (1 byte)
        buffer.put(headerSize.toByte()) // Offset 5 (1 byte)
        buffer.putShort(flags.toShort()) // Offset 6 (2 bytes)
        buffer.putLong(sessionId) // Offset 8 (8 bytes)
        buffer.putInt(sequenceNumber.toInt()) // Offset 16 (4 bytes)
        buffer.putLong(samplePosition) // Offset 20 (8 bytes)
        buffer.putLong(senderTimestampNs) // Offset 28 (8 bytes)
        buffer.putShort(payloadSize.toShort()) // Offset 36 (2 bytes)
        buffer.putShort(reserved.toShort()) // Offset 38 (2 bytes)

        // Fill PCM payload from Offset 40 onwards
        val pcmData = ByteArray(totalDatagramSize - PacketParser.HEADER_SIZE) { (it % 256).toByte() }
        buffer.put(pcmData)

        return buffer.array()
    }

    @Test
    fun `parse valid 1000-byte datagram returns success`() {
        val rawData = createTestPacket()
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Success)
        val packet = (result as ParseResult.Success).packet

        assertEquals(PacketParser.MAGIC_AUDP, packet.magic)
        assertEquals(1, packet.version)
        assertEquals(40, packet.headerSize)
        assertEquals(0, packet.flags)
        assertEquals(0x123456789ABCDEF0L, packet.sessionId)
        assertEquals(100L, packet.sequenceNumber)
        assertEquals(24000L, packet.samplePosition)
        assertEquals(1000000000L, packet.senderTimestampNs)
        assertEquals(960, packet.payloadSize)
        assertEquals(0, packet.reserved)
        assertEquals(240, packet.frameCount)
        assertEquals(960, packet.payload.size)
    }

    @Test
    fun `parse invalid datagram size returns failure`() {
        val rawData = createTestPacket(totalDatagramSize = 900)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_DATAGRAM_SIZE, failure.error)
    }

    @Test
    fun `parse invalid magic returns failure`() {
        val rawData = createTestPacket(magic = 0x12345678)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_MAGIC, failure.error)
    }

    @Test
    fun `parse invalid version returns failure`() {
        val rawData = createTestPacket(version = 2)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_VERSION, failure.error)
    }

    @Test
    fun `parse invalid header size returns failure`() {
        val rawData = createTestPacket(headerSize = 38)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_HEADER_SIZE, failure.error)
    }

    @Test
    fun `parse invalid flags returns failure`() {
        val rawData = createTestPacket(flags = 1)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_FLAGS, failure.error)
    }

    @Test
    fun `parse invalid payload size returns failure`() {
        val rawData = createTestPacket(payloadSize = 900)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_PAYLOAD_SIZE, failure.error)
    }

    @Test
    fun `parse invalid reserved field returns failure`() {
        val rawData = createTestPacket(reserved = 1)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_RESERVED, failure.error)
    }

    @Test
    fun `parse sample position not divisible by 240 returns failure`() {
        val rawData = createTestPacket(samplePosition = 24001L)
        val result = PacketParser.parse(rawData, rawData.size)

        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertEquals(ParseError.INVALID_SAMPLE_POSITION, failure.error)
    }
}
