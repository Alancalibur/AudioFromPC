package com.example.audiofrompc.parser

import kotlin.math.abs
import kotlin.math.sqrt

data class PcmChannelMetrics(
    val peakRaw: Int = 0,
    val peakNormalized: Double = 0.0,
    val rmsRaw: Double = 0.0,
    val rmsNormalized: Double = 0.0,
    val avgAbsRaw: Double = 0.0,
    val avgAbsNormalized: Double = 0.0
)

data class PcmPacketAnalysis(
    val frameCount: Int,
    val leftSamples: ShortArray,
    val rightSamples: ShortArray,
    val left: PcmChannelMetrics,
    val right: PcmChannelMetrics,
    val overall: PcmChannelMetrics
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PcmPacketAnalysis

        if (frameCount != other.frameCount) return false
        if (!leftSamples.contentEquals(other.leftSamples)) return false
        if (!rightSamples.contentEquals(other.rightSamples)) return false
        if (left != other.left) return false
        if (right != other.right) return false
        if (overall != other.overall) return false

        return true
    }

    override fun hashCode(): Int {
        var result = frameCount
        result = 31 * result + leftSamples.contentHashCode()
        result = 31 * result + rightSamples.contentHashCode()
        result = 31 * result + left.hashCode()
        result = 31 * result + right.hashCode()
        result = 31 * result + overall.hashCode()
        return result
    }
}

/**
 * Extracts signed 16-bit little-endian stereo PCM samples from a 960-byte payload
 * (240 frames, interleaved L/R) and computes amplitude verification statistics.
 */
object PcmSampleExtractor {
    const val CHANNEL_COUNT: Int = 2
    const val BYTES_PER_SAMPLE: Int = 2
    const val BYTES_PER_FRAME: Int = CHANNEL_COUNT * BYTES_PER_SAMPLE // 4 bytes
    const val EXPECTED_FRAMES_PER_PACKET: Int = PacketParser.FRAMES_PER_PACKET // 240
    const val EXPECTED_PAYLOAD_SIZE: Int = PacketParser.PAYLOAD_SIZE // 960
    const val PCM16_FULL_SCALE: Double = 32768.0

    fun extractAndAnalyze(payload: ByteArray, length: Int = payload.size): PcmPacketAnalysis {
        require(length == EXPECTED_PAYLOAD_SIZE && payload.size >= length) {
            "Expected $EXPECTED_PAYLOAD_SIZE-byte PCM16 stereo payload, got length=$length (array size=${payload.size})"
        }

        val frameCount = EXPECTED_FRAMES_PER_PACKET
        val leftSamples = ShortArray(frameCount)
        val rightSamples = ShortArray(frameCount)

        var leftPeak = 0
        var rightPeak = 0
        var leftAbsSum = 0L
        var rightAbsSum = 0L
        var leftSquareSum = 0.0
        var rightSquareSum = 0.0

        for (frame in 0 until frameCount) {
            val offset = frame * BYTES_PER_FRAME

            // Little-endian signed 16-bit: low byte first, high byte second (sign-extended)
            val leftInt = (payload[offset].toInt() and 0xFF) or
                (payload[offset + 1].toInt() shl 8)
            val rightInt = (payload[offset + 2].toInt() and 0xFF) or
                (payload[offset + 3].toInt() shl 8)

            val leftSample = leftInt.toShort()
            val rightSample = rightInt.toShort()

            leftSamples[frame] = leftSample
            rightSamples[frame] = rightSample

            val leftValue = leftSample.toInt()
            val rightValue = rightSample.toInt()

            val leftAbs = abs(leftValue)
            val rightAbs = abs(rightValue)

            if (leftAbs > leftPeak) leftPeak = leftAbs
            if (rightAbs > rightPeak) rightPeak = rightAbs

            leftAbsSum += leftAbs
            rightAbsSum += rightAbs

            leftSquareSum += leftValue.toDouble() * leftValue.toDouble()
            rightSquareSum += rightValue.toDouble() * rightValue.toDouble()
        }

        val leftMetrics = buildMetrics(
            peakRaw = leftPeak,
            absSum = leftAbsSum,
            squareSum = leftSquareSum,
            sampleCount = frameCount
        )
        val rightMetrics = buildMetrics(
            peakRaw = rightPeak,
            absSum = rightAbsSum,
            squareSum = rightSquareSum,
            sampleCount = frameCount
        )
        val overallMetrics = buildMetrics(
            peakRaw = maxOf(leftPeak, rightPeak),
            absSum = leftAbsSum + rightAbsSum,
            squareSum = leftSquareSum + rightSquareSum,
            sampleCount = frameCount * CHANNEL_COUNT
        )

        return PcmPacketAnalysis(
            frameCount = frameCount,
            leftSamples = leftSamples,
            rightSamples = rightSamples,
            left = leftMetrics,
            right = rightMetrics,
            overall = overallMetrics
        )
    }

    private fun buildMetrics(
        peakRaw: Int,
        absSum: Long,
        squareSum: Double,
        sampleCount: Int
    ): PcmChannelMetrics {
        val rmsRaw = sqrt(squareSum / sampleCount.toDouble())
        val avgAbsRaw = absSum.toDouble() / sampleCount.toDouble()
        return PcmChannelMetrics(
            peakRaw = peakRaw,
            peakNormalized = peakRaw.toDouble() / PCM16_FULL_SCALE,
            rmsRaw = rmsRaw,
            rmsNormalized = rmsRaw / PCM16_FULL_SCALE,
            avgAbsRaw = avgAbsRaw,
            avgAbsNormalized = avgAbsRaw / PCM16_FULL_SCALE
        )
    }
}
