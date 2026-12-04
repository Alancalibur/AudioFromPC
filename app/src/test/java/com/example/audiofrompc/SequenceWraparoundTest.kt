package com.example.audiofrompc

import com.example.audiofrompc.net.UdpReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SequenceWraparoundTest {

    private fun createDatagram(
        sequenceNumber: Long,
        samplePosition: Long,
        sessionId: Long = 0x123456789ABCDEF0L
    ): ByteArray {
        val buffer = ByteBuffer.allocate(1000).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(0x41554450) // "AUDP"
        buffer.put(1.toByte()) // Version
        buffer.put(40.toByte()) // Header size
        buffer.putShort(0.toShort()) // Flags
        buffer.putLong(sessionId) // Session ID
        buffer.putInt(sequenceNumber.toInt()) // Sequence number
        buffer.putLong(samplePosition) // Sample position
        buffer.putLong(1000000000L) // Timestamp
        buffer.putShort(960.toShort()) // Payload size
        buffer.putShort(0.toShort()) // Reserved
        // PCM Payload (960 bytes)
        buffer.put(ByteArray(960))
        return buffer.array()
    }

    @Test
    fun `verify modular 32-bit sequence tracking across wraparound boundary`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val udpReceiver = UdpReceiver(scope)

        val processMethod = UdpReceiver::class.java.getDeclaredMethod(
            "processIncomingPacket",
            ByteArray::class.java,
            Int::class.javaPrimitiveType
        ).apply { isAccessible = true }

        fun feedPacket(seq: Long, samplePos: Long) {
            val datagram = createDatagram(seq, samplePos)
            processMethod.invoke(udpReceiver, datagram, datagram.size)
        }

        // 1. Packet seq = 4294967294L
        feedPacket(4294967294L, 24000L)
        var stats = udpReceiver.statsFlow.value
        assertEquals(4294967294L, stats.highestSequence)
        assertEquals(0L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)

        // 2. Packet seq = 4294967295L
        feedPacket(4294967295L, 24240L)
        stats = udpReceiver.statsFlow.value
        assertEquals(4294967295L, stats.highestSequence)
        assertEquals(0L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)

        // 3. Packet seq = 0L (wraparound!)
        feedPacket(0L, 24480L)
        stats = udpReceiver.statsFlow.value
        assertEquals(0L, stats.highestSequence)
        assertEquals(0L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)

        // 4. Packet seq = 1L
        feedPacket(1L, 24720L)
        stats = udpReceiver.statsFlow.value
        assertEquals(1L, stats.highestSequence)
        assertEquals(0L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)

        // 5. Packet seq = 2L
        feedPacket(2L, 24960L)
        stats = udpReceiver.statsFlow.value
        assertEquals(2L, stats.highestSequence)
        assertEquals(0L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)

        // 6. Test duplicate: Packet seq = 1L again
        feedPacket(1L, 25200L)
        stats = udpReceiver.statsFlow.value
        assertEquals(2L, stats.highestSequence)
        assertEquals(1L, stats.duplicates)
        assertEquals(0L, stats.outOfOrder)
    }
}
