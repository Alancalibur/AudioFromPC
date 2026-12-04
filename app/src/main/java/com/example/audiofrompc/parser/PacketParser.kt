package com.example.audiofrompc.parser

import com.example.audiofrompc.model.AudioPacket
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Result of attempting to parse a raw UDP datagram into an [AudioPacket].
 */
sealed class ParseResult {
    data class Success(val packet: AudioPacket) : ParseResult()
    data class Failure(val error: ParseError, val message: String) : ParseResult()
}

enum class ParseError {
    INVALID_DATAGRAM_SIZE,
    INVALID_MAGIC,
    INVALID_VERSION,
    INVALID_HEADER_SIZE,
    INVALID_FLAGS,
    INVALID_PAYLOAD_SIZE,
    INVALID_RESERVED,
    INVALID_SAMPLE_POSITION
}

object PacketParser {
    // Protocol constants from header specification
    const val MAGIC_AUDP: Int = 0x41554450 // "AUDP" in Big-Endian
    const val PROTOCOL_VERSION: Int = 1
    const val HEADER_SIZE: Int = 40
    const val PAYLOAD_SIZE: Int = 960
    const val DATAGRAM_SIZE: Int = 1000
    const val FRAMES_PER_PACKET: Int = 240
    const val EXPECTED_FLAGS: Int = 0
    const val EXPECTED_RESERVED: Int = 0

    /**
     * Parses raw UDP datagram byte array into an [AudioPacket].
     *
     * Field Layout (Big-Endian network byte order):
     * Offset  0 [4 bytes]: Magic (0x41554450 "AUDP")
     * Offset  4 [1 byte ]: Version (1)
     * Offset  5 [1 byte ]: Header size (40)
     * Offset  6 [2 bytes]: Flags (0)
     * Offset  8 [8 bytes]: Session ID
     * Offset 16 [4 bytes]: Sequence number (32-bit uint)
     * Offset 20 [8 bytes]: Sample position (must be divisible by 240)
     * Offset 28 [8 bytes]: Monotonic timestamp (nanoseconds)
     * Offset 36 [2 bytes]: Payload size (960)
     * Offset 38 [2 bytes]: Reserved (0)
     * Offset 40 [960B  ]: Payload (PCM16 Stereo 48kHz Little-Endian samples)
     *
     * Total datagram size: 1000 bytes.
     */
    fun parse(data: ByteArray, length: Int): ParseResult {
        if (length != DATAGRAM_SIZE) {
            return ParseResult.Failure(
                ParseError.INVALID_DATAGRAM_SIZE,
                "Invalid datagram size: $length bytes (expected $DATAGRAM_SIZE bytes)"
            )
        }

        // Multi-byte header fields use Big-Endian / Network Byte Order
        val buffer = ByteBuffer.wrap(data, 0, length).order(ByteOrder.BIG_ENDIAN)

        // 1. Validate Magic at Offset 0 (4 bytes)
        val magic = buffer.getInt(0)
        if (magic != MAGIC_AUDP) {
            return ParseResult.Failure(
                ParseError.INVALID_MAGIC,
                "Invalid magic: 0x${Integer.toHexString(magic).uppercase()} (expected 0x41554450 'AUDP')"
            )
        }

        // 2. Validate Protocol Version at Offset 4 (1 byte)
        val version = buffer.get(4).toInt() and 0xFF
        if (version != PROTOCOL_VERSION) {
            return ParseResult.Failure(
                ParseError.INVALID_VERSION,
                "Invalid version: $version (expected $PROTOCOL_VERSION)"
            )
        }

        // 3. Validate Header Size at Offset 5 (1 byte)
        val headerSize = buffer.get(5).toInt() and 0xFF
        if (headerSize != HEADER_SIZE) {
            return ParseResult.Failure(
                ParseError.INVALID_HEADER_SIZE,
                "Invalid header size: $headerSize (expected $HEADER_SIZE)"
            )
        }

        // 4. Validate Flags at Offset 6 (2 bytes)
        val flags = buffer.getShort(6).toInt() and 0xFFFF
        if (flags != EXPECTED_FLAGS) {
            return ParseResult.Failure(
                ParseError.INVALID_FLAGS,
                "Invalid flags: $flags (expected $EXPECTED_FLAGS)"
            )
        }

        // 5. Extract Session ID at Offset 8 (8 bytes)
        val sessionId = buffer.getLong(8)

        // 6. Extract Sequence Number at Offset 16 (4 bytes)
        val sequenceNumber = buffer.getInt(16).toLong() and 0xFFFFFFFFL

        // 7. Extract & Validate Sample Position at Offset 20 (8 bytes)
        val samplePosition = buffer.getLong(20)
        if (samplePosition % FRAMES_PER_PACKET != 0L) {
            return ParseResult.Failure(
                ParseError.INVALID_SAMPLE_POSITION,
                "Invalid sample position: $samplePosition (must be divisible by $FRAMES_PER_PACKET)"
            )
        }

        // 8. Extract Monotonic Timestamp at Offset 28 (8 bytes)
        val senderTimestampNs = buffer.getLong(28)

        // 9. Validate Payload Size at Offset 36 (2 bytes)
        val payloadSize = buffer.getShort(36).toInt() and 0xFFFF
        if (payloadSize != PAYLOAD_SIZE) {
            return ParseResult.Failure(
                ParseError.INVALID_PAYLOAD_SIZE,
                "Invalid payload size: $payloadSize (expected $PAYLOAD_SIZE)"
            )
        }

        // 10. Validate Reserved at Offset 38 (2 bytes)
        val reserved = buffer.getShort(38).toInt() and 0xFFFF
        if (reserved != EXPECTED_RESERVED) {
            return ParseResult.Failure(
                ParseError.INVALID_RESERVED,
                "Invalid reserved field: $reserved (expected $EXPECTED_RESERVED)"
            )
        }

        // 11. Extract Payload at Offset 40 (960 bytes)
        val payload = ByteArray(PAYLOAD_SIZE)
        System.arraycopy(data, HEADER_SIZE, payload, 0, PAYLOAD_SIZE)

        val packet = AudioPacket(
            magic = magic,
            version = version,
            headerSize = headerSize,
            flags = flags,
            sessionId = sessionId,
            sequenceNumber = sequenceNumber,
            samplePosition = samplePosition,
            senderTimestampNs = senderTimestampNs,
            payloadSize = payloadSize,
            reserved = reserved,
            frameCount = FRAMES_PER_PACKET,
            payload = payload
        )

        return ParseResult.Success(packet)
    }
}
