package com.example.audiofrompc.audio

import com.example.audiofrompc.model.AudioTrackState

data class AudioOutputInitResult(
    val initialized: Boolean,
    val state: AudioTrackState,
    val errorMessage: String? = null,
)

/**
 * Minimal abstraction over PCM audio playback for AudioTrack lifecycle and testability.
 */
interface AudioOutput {
    val isInitialized: Boolean
    val currentState: AudioTrackState

    fun initializeAndStart(): AudioOutputInitResult
    fun write(pcmData: ByteArray, offset: Int = 0, length: Int = pcmData.size): Int
    fun stop()
    fun release()
}
