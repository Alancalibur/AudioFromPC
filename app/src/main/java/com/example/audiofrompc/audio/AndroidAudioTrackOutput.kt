package com.example.audiofrompc.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.audiofrompc.model.AudioTrackState
import com.example.audiofrompc.parser.PacketParser

/**
 * Minimal streaming AudioTrack output for 48 kHz, stereo, signed 16-bit PCM payloads.
 */
class AndroidAudioTrackOutput : AudioOutput {

    companion object {
        const val SAMPLE_RATE_HZ: Int = 48_000
        const val CHANNEL_MASK: Int = AudioFormat.CHANNEL_OUT_STEREO
        const val ENCODING: Int = AudioFormat.ENCODING_PCM_16BIT
        private const val MIN_BUFFER_PACKETS: Int = 4
    }

    private val writeLock = Any()

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var stopped: Boolean = false

    @Volatile
    private var lastErrorState: Boolean = false

    override val isInitialized: Boolean
        get() = initialized

    override val currentState: AudioTrackState
        get() {
            if (lastErrorState) return AudioTrackState.ERROR
            val track = audioTrack ?: return if (stopped) AudioTrackState.STOPPED else AudioTrackState.UNINITIALIZED
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                return AudioTrackState.UNINITIALIZED
            }
            return when (track.playState) {
                AudioTrack.PLAYSTATE_PLAYING -> AudioTrackState.PLAYING
                AudioTrack.PLAYSTATE_PAUSED -> AudioTrackState.PAUSED
                AudioTrack.PLAYSTATE_STOPPED -> AudioTrackState.STOPPED
                else -> AudioTrackState.INITIALIZED
            }
        }

    override fun initializeAndStart(): AudioOutputInitResult {
        stopped = false
        lastErrorState = false

        val minBufferSize = AudioTrack.getMinBufferSize(SAMPLE_RATE_HZ, CHANNEL_MASK, ENCODING)
        if (minBufferSize <= 0) {
            initialized = false
            lastErrorState = true
            return AudioOutputInitResult(
                initialized = false,
                state = AudioTrackState.ERROR,
                errorMessage = "AudioTrack.getMinBufferSize failed ($minBufferSize)",
            )
        }

        val bufferSizeBytes = maxOf(minBufferSize, PacketParser.PAYLOAD_SIZE * MIN_BUFFER_PACKETS)

        return try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(ENCODING)
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setChannelMask(CHANNEL_MASK)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                initialized = false
                lastErrorState = true
                return AudioOutputInitResult(
                    initialized = false,
                    state = AudioTrackState.UNINITIALIZED,
                    errorMessage = "AudioTrack failed to initialize (state=${track.state})",
                )
            }

            audioTrack = track
            initialized = true

            // Start playback only after AudioTrack initialization succeeds.
            track.play()

            AudioOutputInitResult(
                initialized = true,
                state = currentState,
            )
        } catch (e: Exception) {
            initialized = false
            lastErrorState = true
            AudioOutputInitResult(
                initialized = false,
                state = AudioTrackState.ERROR,
                errorMessage = e.message ?: "AudioTrack initialization error",
            )
        }
    }

    override fun write(pcmData: ByteArray, offset: Int, length: Int): Int {
        if (stopped || !initialized) return 0
        synchronized(writeLock) {
            if (stopped || !initialized) return 0
            val track = audioTrack ?: return 0
            if (track.state != AudioTrack.STATE_INITIALIZED) return AudioTrack.ERROR_INVALID_OPERATION
            val result = track.write(pcmData, offset, length)
            if (result < 0 && !stopped) {
                lastErrorState = true
            }
            return result
        }
    }

    override fun stop() {
        stopped = true
        val track = audioTrack ?: return
        try {
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
                track.stop()
            }
        } catch (_: IllegalStateException) {
        }
    }

    override fun release() {
        stopped = true
        synchronized(writeLock) {
            val track = audioTrack
            audioTrack = null
            initialized = false
            if (track != null) {
                try {
                    if (track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState != AudioTrack.PLAYSTATE_STOPPED
                    ) {
                        track.stop()
                    }
                } catch (_: IllegalStateException) {
                }
                try {
                    track.release()
                } catch (_: Exception) {
                }
            }
        }
    }
}
