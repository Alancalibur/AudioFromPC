package com.example.audiofrompc.net

import com.example.audiofrompc.audio.AudioOutput
import com.example.audiofrompc.model.AudioTrackState
import com.example.audiofrompc.model.ReceiverStats
import com.example.audiofrompc.model.ReceiverStatus
import com.example.audiofrompc.parser.PacketParser
import com.example.audiofrompc.parser.ParseResult
import com.example.audiofrompc.parser.PcmSampleExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketException
import java.util.Collections

/**
 * High-performance coroutine UDP receiver component.
 * Listens for 1000-byte protocol datagrams and updates transport statistics.
 */
class UdpReceiver(
    private val scope: CoroutineScope,
    private val audioOutputFactory: (() -> AudioOutput)? = null,
) {

    private val _statsFlow = MutableStateFlow(ReceiverStats())
    val statsFlow: StateFlow<ReceiverStats> = _statsFlow.asStateFlow()

    private var socket: DatagramSocket? = null
    private var receiveJob: Job? = null

    @Volatile
    private var activeAudioOutput: AudioOutput? = null

    // Track recently seen sequence numbers (bounded history)
    private val recentSequences = Collections.synchronizedSet(LinkedHashSet<Long>())
    private val maxSequenceHistorySize = 2000

    @Synchronized
    fun startListening(port: Int) {
        stopListeningInternal()

        recentSequences.clear()
        _statsFlow.value = ReceiverStats(
            status = ReceiverStatus.LISTENING,
            listeningPort = port
        )

        receiveJob = scope.launch(Dispatchers.IO) {
            var datagramSocket: DatagramSocket? = null
            var localAudioOutput: AudioOutput? = null
            try {
                val createdOutput = audioOutputFactory?.invoke()
                if (createdOutput != null) {
                    localAudioOutput = createdOutput
                    activeAudioOutput = createdOutput
                    val initResult = createdOutput.initializeAndStart()
                    _statsFlow.update { old ->
                        old.copy(
                            audioTrackInitialized = initResult.initialized,
                            audioTrackState = initResult.state,
                            lastError = initResult.errorMessage ?: old.lastError
                        )
                    }
                }

                datagramSocket = DatagramSocket(port).apply {
                    reuseAddress = true
                    receiveBufferSize = 2 * 1024 * 1024 // 2MB buffer to prevent OS packet drops
                    soTimeout = 500 // 500ms timeout for periodic cancellation check
                }
                socket = datagramSocket

                val receiveBuffer = ByteArray(2048)
                val packet = DatagramPacket(receiveBuffer, receiveBuffer.size)

                while (isActive && !datagramSocket.isClosed) {
                    try {
                        datagramSocket.receive(packet)
                        val length = packet.length
                        if (length > 0) {
                            processIncomingPacket(receiveBuffer, length)
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        // Timeout expected for coroutine cancellation loop
                    } catch (e: SocketException) {
                        if (!isActive || datagramSocket.isClosed) {
                            break
                        }
                        throw e
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    _statsFlow.update { old ->
                        old.copy(
                            status = ReceiverStatus.ERROR,
                            lastError = e.message ?: "Socket error"
                        )
                    }
                }
            } finally {
                datagramSocket?.close()
                if (socket == datagramSocket) {
                    socket = null
                }
                localAudioOutput?.stop()
                localAudioOutput?.release()
                val isCurrentOutput = activeAudioOutput === localAudioOutput
                if (isCurrentOutput) {
                    activeAudioOutput = null
                    _statsFlow.update { old ->
                        old.copy(
                            audioTrackInitialized = false,
                            audioTrackState = if (old.audioTrackState == AudioTrackState.ERROR) {
                                AudioTrackState.ERROR
                            } else {
                                AudioTrackState.STOPPED
                            }
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun stopListening() {
        stopListeningInternal()
        _statsFlow.update { old ->
            old.copy(
                status = ReceiverStatus.STOPPED,
                audioTrackInitialized = false,
                audioTrackState = if (old.audioTrackState == AudioTrackState.ERROR) {
                    AudioTrackState.ERROR
                } else {
                    AudioTrackState.STOPPED
                }
            )
        }
    }

    private fun stopListeningInternal() {
        receiveJob?.cancel()
        receiveJob = null
        try {
            socket?.close()
        } catch (_: Exception) {}
        socket = null
        activeAudioOutput?.stop()
    }

    fun resetStats() {
        recentSequences.clear()
        _statsFlow.update { old ->
            ReceiverStats(
                status = old.status,
                listeningPort = old.listeningPort,
                audioTrackInitialized = old.audioTrackInitialized,
                audioTrackState = old.audioTrackState
            )
        }
    }

    private fun processIncomingPacket(buffer: ByteArray, length: Int) {
        val parseResult = PacketParser.parse(buffer, length)

        if (parseResult is ParseResult.Failure) {
            _statsFlow.update { oldStats ->
                oldStats.copy(
                    totalDatagrams = oldStats.totalDatagrams + 1,
                    invalidPackets = oldStats.invalidPackets + 1,
                    lastError = parseResult.message
                )
            }
            return
        }

        val audioPacket = (parseResult as ParseResult.Success).packet
        val pcmAnalysis = PcmSampleExtractor.extractAndAnalyze(audioPacket.payload)

        // Feed validated 960-byte (240-frame) PCM16 stereo payload directly to AudioTrack
        var submittedPacketCount = 0L
        var submittedByteCount = 0L
        var playbackError: String? = null
        val output = activeAudioOutput
        val currentTrackInitialized = output?.isInitialized ?: false
        var currentTrackState = output?.currentState ?: _statsFlow.value.audioTrackState

        if (output != null && output.isInitialized) {
            val written = output.write(audioPacket.payload, 0, audioPacket.payload.size)
            currentTrackState = output.currentState
            if (written > 0) {
                submittedPacketCount = 1L
                submittedByteCount = written.toLong()
            } else if (written < 0) {
                playbackError = "AudioTrack write error ($written)"
            }
        }

        _statsFlow.update { oldStats ->
            val seq = audioPacket.sequenceNumber
            val samplePos = audioPacket.samplePosition
            val sessId = audioPacket.sessionId

            var newDuplicates = oldStats.duplicates
            var newOutOfOrder = oldStats.outOfOrder
            var newHighestSeq = oldStats.highestSequence
            var newHighestSamplePos = oldStats.highestSamplePosition
            var currentSessionId = oldStats.sessionId

            if (oldStats.packetsReceived == 0L || oldStats.sessionId != sessId) {
                currentSessionId = sessId
                recentSequences.clear()
                recentSequences.add(seq)
                newHighestSeq = seq
                newHighestSamplePos = samplePos
            } else {
                val isDuplicate = !recentSequences.add(seq)
                if (isDuplicate) {
                    newDuplicates++
                } else {
                    if (recentSequences.size > maxSequenceHistorySize) {
                        val iterator = recentSequences.iterator()
                        if (iterator.hasNext()) {
                            iterator.next()
                            iterator.remove()
                        }
                    }

                    // 32-bit modulo sequence difference check for out-of-order arrival
                    if (oldStats.highestSequence >= 0) {
                        val diff = (seq - oldStats.highestSequence).toInt()
                        if (diff < 0) {
                            newOutOfOrder++
                        }
                    }
                }

                if (oldStats.highestSequence < 0 || (seq - newHighestSeq).toInt() > 0) {
                    newHighestSeq = seq
                }
                if (samplePos > newHighestSamplePos) {
                    newHighestSamplePos = samplePos
                }
            }

            oldStats.copy(
                totalDatagrams = oldStats.totalDatagrams + 1,
                packetsReceived = oldStats.packetsReceived + 1,
                duplicates = newDuplicates,
                outOfOrder = newOutOfOrder,
                sessionId = currentSessionId,
                lastSequence = seq,
                highestSequence = newHighestSeq,
                lastSamplePosition = samplePos,
                highestSamplePosition = newHighestSamplePos,
                senderTimestampNs = audioPacket.senderTimestampNs,
                bytesReceived = oldStats.bytesReceived + length,
                lastError = playbackError,
                pcmFrameCount = pcmAnalysis.frameCount,
                peakLevel = pcmAnalysis.overall.peakNormalized,
                peakRaw = pcmAnalysis.overall.peakRaw,
                rmsLevel = pcmAnalysis.overall.rmsNormalized,
                rmsRaw = pcmAnalysis.overall.rmsRaw,
                avgAbsAmplitude = pcmAnalysis.overall.avgAbsNormalized,
                avgAbsRaw = pcmAnalysis.overall.avgAbsRaw,
                leftPeakLevel = pcmAnalysis.left.peakNormalized,
                leftRmsLevel = pcmAnalysis.left.rmsNormalized,
                leftAvgAbsAmplitude = pcmAnalysis.left.avgAbsNormalized,
                rightPeakLevel = pcmAnalysis.right.peakNormalized,
                rightRmsLevel = pcmAnalysis.right.rmsNormalized,
                rightAvgAbsAmplitude = pcmAnalysis.right.avgAbsNormalized,
                sampleLeft0 = pcmAnalysis.leftSamples[0],
                sampleRight0 = pcmAnalysis.rightSamples[0],
                audioTrackInitialized = currentTrackInitialized,
                audioTrackState = currentTrackState,
                playbackPacketsSubmitted = oldStats.playbackPacketsSubmitted + submittedPacketCount,
                playbackBytesSubmitted = oldStats.playbackBytesSubmitted + submittedByteCount
            )
        }
    }
}
