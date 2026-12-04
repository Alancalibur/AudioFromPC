package com.example.audiofrompc.model

/**
 * Data class representing a parsed UDP Audio Packet according to the exact C++ specification:
 *
 * Header (40 bytes, Big-Endian):
 * - Magic (4 bytes): 0x41554450 ("AUDP")
 * - Version (1 byte): 1
 * - Header Size (1 byte): 40
 * - Flags (2 bytes): 0
 * - Session ID (8 bytes): 64-bit uint/int
 * - Sequence Number (4 bytes): 32-bit uint (0 .. 2^32 - 1)
 * - Sample Position (8 bytes): 64-bit uint/int (must be divisible by 240)
 * - Monotonic Timestamp (8 bytes): 64-bit uint/int nanoseconds
 * - Payload Size (2 bytes): 960
 * - Reserved (2 bytes): 0
 *
 * Payload (960 bytes):
 * - PCM16 Stereo 48kHz Little-Endian L/R interleaved (240 frames * 4 bytes/frame)
 */
data class AudioPacket(
    val magic: Int,
    val version: Int,
    val headerSize: Int,
    val flags: Int,
    val sessionId: Long,
    val sequenceNumber: Long,
    val samplePosition: Long,
    val senderTimestampNs: Long,
    val payloadSize: Int,
    val reserved: Int,
    val frameCount: Int = 240,
    val payload: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as AudioPacket

        if (magic != other.magic) return false
        if (version != other.version) return false
        if (headerSize != other.headerSize) return false
        if (flags != other.flags) return false
        if (sessionId != other.sessionId) return false
        if (sequenceNumber != other.sequenceNumber) return false
        if (samplePosition != other.samplePosition) return false
        if (senderTimestampNs != other.senderTimestampNs) return false
        if (payloadSize != other.payloadSize) return false
        if (reserved != other.reserved) return false
        if (frameCount != other.frameCount) return false
        if (!payload.contentEquals(other.payload)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = magic
        result = 31 * result + version
        result = 31 * result + headerSize
        result = 31 * result + flags
        result = 31 * result + sessionId.hashCode()
        result = 31 * result + sequenceNumber.hashCode()
        result = 31 * result + samplePosition.hashCode()
        result = 31 * result + senderTimestampNs.hashCode()
        result = 31 * result + payloadSize
        result = 31 * result + reserved
        result = 31 * result + frameCount
        result = 31 * result + payload.contentHashCode()
        return result
    }
}
