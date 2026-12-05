package com.example.audiofrompc

import com.example.audiofrompc.net.UdpReceiver
import com.example.audiofrompc.parser.PcmSampleExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class PcmSampleExtractorTest {

    private fun buildStereoPayload(
        leftAt: (Int) -> Short,
        rightAt: (Int) -> Short
    ): ByteArray {
        val buffer = ByteBuffer.allocate(PcmSampleExtractor.EXPECTED_PAYLOAD_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until PcmSampleExtractor.EXPECTED_FRAMES_PER_PACKET) {
            buffer.putShort(leftAt(frame))
            buffer.putShort(rightAt(frame))
        }
        return buffer.array()
    }

    private fun buildDatagram(
        payload: ByteArray,
        sequenceNumber: Long = 1L,
        samplePosition: Long = 240L
    ): ByteArray {
        val buffer = ByteBuffer.allocate(1000).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(0x41554450) // "AUDP"
        buffer.put(1.toByte())
        buffer.put(40.toByte())
        buffer.putShort(0.toShort())
        buffer.putLong(0x0102030405060708L)
        buffer.putInt(sequenceNumber.toInt())
        buffer.putLong(samplePosition)
        buffer.putLong(5000000L)
        buffer.putShort(960.toShort())
        buffer.putShort(0.toShort())
        buffer.put(payload)
        return buffer.array()
    }

    @Test
    fun `extracts little-endian signed 16-bit stereo interleaved samples across 240 frames`() {
        val payload = ByteArray(960)
        // Frame 0: L = 0x1234 (4660), R = -12345 (0xCFC7 -> C7 CF in LE)
        payload[0] = 0x34.toByte()
        payload[1] = 0x12.toByte()
        payload[2] = 0xC7.toByte()
        payload[3] = 0xCF.toByte()

        // Frame 1: L = -32768 (0x8000 -> 00 80), R = 32767 (0x7FFF -> FF 7F)
        payload[4] = 0x00.toByte()
        payload[5] = 0x80.toByte()
        payload[6] = 0xFF.toByte()
        payload[7] = 0x7F.toByte()

        // Frame 239 (last frame): L = -1 (FF FF), R = 1000 (E8 03)
        val lastOffset = 239 * 4
        payload[lastOffset] = 0xFF.toByte()
        payload[lastOffset + 1] = 0xFF.toByte()
        payload[lastOffset + 2] = 0xE8.toByte()
        payload[lastOffset + 3] = 0x03.toByte()

        val analysis = PcmSampleExtractor.extractAndAnalyze(payload)

        assertEquals(240, analysis.frameCount)
        assertEquals(240, analysis.leftSamples.size)
        assertEquals(240, analysis.rightSamples.size)

        assertEquals(4660.toShort(), analysis.leftSamples[0])
        assertEquals((-12345).toShort(), analysis.rightSamples[0])

        assertEquals(Short.MIN_VALUE, analysis.leftSamples[1])
        assertEquals(Short.MAX_VALUE, analysis.rightSamples[1])

        assertEquals((-1).toShort(), analysis.leftSamples[239])
        assertEquals(1000.toShort(), analysis.rightSamples[239])
    }

    @Test
    fun `silent payload produces zero peak rms and average absolute amplitude`() {
        val payload = ByteArray(960)
        val analysis = PcmSampleExtractor.extractAndAnalyze(payload)

        assertEquals(240, analysis.frameCount)
        assertEquals(0, analysis.overall.peakRaw)
        assertEquals(0.0, analysis.overall.peakNormalized, 1e-9)
        assertEquals(0.0, analysis.overall.rmsNormalized, 1e-9)
        assertEquals(0.0, analysis.overall.avgAbsNormalized, 1e-9)
        assertEquals(0, analysis.left.peakRaw)
        assertEquals(0, analysis.right.peakRaw)
    }

    @Test
    fun `computes independent left right and overall peak rms and average absolute amplitude`() {
        // Left: constant +16384 (0.5 full scale)
        // Right: alternating -8192 and 0 (-0.25 and 0 -> peak 0.25, avg abs 0.125, rms sqrt(0.5)*0.25)
        val payload = buildStereoPayload(
            leftAt = { 16384.toShort() },
            rightAt = { frame -> if (frame % 2 == 0) (-8192).toShort() else 0.toShort() }
        )

        val analysis = PcmSampleExtractor.extractAndAnalyze(payload)

        assertEquals(16384, analysis.left.peakRaw)
        assertEquals(0.5, analysis.left.peakNormalized, 1e-6)
        assertEquals(0.5, analysis.left.rmsNormalized, 1e-6)
        assertEquals(0.5, analysis.left.avgAbsNormalized, 1e-6)

        assertEquals(8192, analysis.right.peakRaw)
        assertEquals(0.25, analysis.right.peakNormalized, 1e-6)
        assertEquals(0.125, analysis.right.avgAbsNormalized, 1e-6)
        assertEquals(sqrt(0.5) * 0.25, analysis.right.rmsNormalized, 1e-6)

        assertEquals(16384, analysis.overall.peakRaw)
        assertEquals(0.5, analysis.overall.peakNormalized, 1e-6)
        assertEquals((0.5 + 0.125) / 2.0, analysis.overall.avgAbsNormalized, 1e-6)
        val expectedOverallRms = sqrt((0.5 * 0.5 + 0.5 * (0.25 * 0.25)) / 2.0)
        assertEquals(expectedOverallRms, analysis.overall.rmsNormalized, 1e-6)
    }

    @Test
    fun `udpReceiver updates ReceiverStats with extracted PCM metrics`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val receiver = UdpReceiver(scope)
        val processMethod = UdpReceiver::class.java.getDeclaredMethod(
            "processIncomingPacket",
            ByteArray::class.java,
            Int::class.javaPrimitiveType
        ).apply { isAccessible = true }

        val payload = buildStereoPayload(
            leftAt = { 16384.toShort() },
            rightAt = { (-16384).toShort() }
        )
        val datagram = buildDatagram(payload)
        processMethod.invoke(receiver, datagram, datagram.size)

        val stats = receiver.statsFlow.value
        assertEquals(1L, stats.packetsReceived)
        assertEquals(0L, stats.invalidPackets)
        assertEquals(240, stats.pcmFrameCount)
        assertEquals(16384, stats.peakRaw)
        assertEquals(0.5, stats.peakLevel, 1e-6)
        assertEquals(0.5, stats.rmsLevel, 1e-6)
        assertEquals(0.5, stats.avgAbsAmplitude, 1e-6)
        assertEquals(16384.toShort(), stats.sampleLeft0)
        assertEquals((-16384).toShort(), stats.sampleRight0)
    }
}
