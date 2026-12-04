package com.example.audiofrompc.model

enum class ReceiverStatus {
    STOPPED,
    LISTENING,
    ERROR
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
    val lastError: String? = null
)
