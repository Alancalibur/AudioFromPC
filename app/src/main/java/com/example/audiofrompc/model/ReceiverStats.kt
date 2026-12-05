package com.example.audiofrompc.model

enum class ReceiverStatus {
    STOPPED,
    LISTENING,
    ERROR
}

enum class AudioTrackState(val label: String) {
    UNINITIALIZED("Uninitialized"),
    INITIALIZED("Initialized"),
    PLAYING("Playing"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    ERROR("Error")
}

/**
 * Live transport statistics tracked by the UDP receiver.
 */
data class ReceiverStats(
    val status: ReceiverStatus = ReceiverStatus.STOPPED,
    val listeningPort: Int = 50000,
    val totalDatagrams: Long = 0L,
    val packetsReceived: Long = 0L,
    val invalidPackets: Long = 0L,
    val duplicates: Long = 0L,
    val outOfOrder: Long = 0L,
    val sessionId: Long = 0L,
    val lastSequence: Long = -1L,
    val highestSequence: Long = -1L,
    val lastSamplePosition: Long = -1L,
    val highestSamplePosition: Long = -1L,
    val senderTimestampNs: Long = 0L,
    val bytesReceived: Long = 0L,
    val lastError: String? = null,
    val pcmFrameCount: Int = 0,
    val peakLevel: Double = 0.0,
    val peakRaw: Int = 0,
    val rmsLevel: Double = 0.0,
    val rmsRaw: Double = 0.0,
    val avgAbsAmplitude: Double = 0.0,
    val avgAbsRaw: Double = 0.0,
    val leftPeakLevel: Double = 0.0,
    val leftRmsLevel: Double = 0.0,
    val leftAvgAbsAmplitude: Double = 0.0,
    val rightPeakLevel: Double = 0.0,
    val rightRmsLevel: Double = 0.0,
    val rightAvgAbsAmplitude: Double = 0.0,
    val sampleLeft0: Short = 0,
    val sampleRight0: Short = 0,
    val audioTrackInitialized: Boolean = false,
    val audioTrackState: AudioTrackState = AudioTrackState.UNINITIALIZED,
    val playbackPacketsSubmitted: Long = 0L,
    val playbackBytesSubmitted: Long = 0L,
)
