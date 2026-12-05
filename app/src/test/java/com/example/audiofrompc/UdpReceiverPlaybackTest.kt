package com.example.audiofrompc

import com.example.audiofrompc.audio.AudioOutput
import com.example.audiofrompc.audio.AudioOutputInitResult
import com.example.audiofrompc.model.AudioTrackState
import com.example.audiofrompc.net.UdpReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UdpReceiverPlaybackTest {

    private class FakeAudioOutput(
        private val shouldSucceedInit: Boolean = true,
    ) : AudioOutput {
        override var isInitialized: Boolean = false
            private set

        override var currentState: AudioTrackState = AudioTrackState.UNINITIALIZED
            private set

        var initCalled = 0
        var stopCalled = 0
        var releaseCalled = 0
        val writtenPayloads = mutableListOf<ByteArray>()

        override fun initializeAndStart(): AudioOutputInitResult {
            initCalled++
            return if (shouldSucceedInit) {
                isInitialized = true
                currentState = AudioTrackState.PLAYING
                AudioOutputInitResult(initialized = true, state = AudioTrackState.PLAYING)
            } else {
                isInitialized = false
                currentState = AudioTrackState.ERROR
                AudioOutputInitResult(
                    initialized = false,
                    state = AudioTrackState.ERROR,
                    errorMessage = "Simulated AudioTrack init failure",
                )
            }
        }

        override fun write(pcmData: ByteArray, offset: Int, length: Int): Int {
            if (!isInitialized) return 0
            writtenPayloads.add(pcmData.copyOfRange(offset, offset + length))
            return length
        }

        override fun stop() {
            stopCalled++
            if (isInitialized) {
                currentState = AudioTrackState.STOPPED
            }
        }

        override fun release() {
            releaseCalled++
            isInitialized = false
            currentState = AudioTrackState.STOPPED
        }
    }

    private fun buildDatagram(
        payload: ByteArray,
        sequenceNumber: Long = 1L,
        samplePosition: Long = 240L,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(1000).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(0x41554450)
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

    private fun invokeProcessPacket(receiver: UdpReceiver, buffer: ByteArray) {
        val processMethod = UdpReceiver::class.java.getDeclaredMethod(
            "processIncomingPacket",
            ByteArray::class.java,
            Int::class.javaPrimitiveType,
        ).apply { isAccessible = true }
        processMethod.invoke(receiver, buffer, buffer.size)
    }

    private fun setActiveAudioOutput(receiver: UdpReceiver, output: AudioOutput) {
        val field = UdpReceiver::class.java.getDeclaredField("activeAudioOutput")
            .apply { isAccessible = true }
        field.set(receiver, output)
    }

    @Test
    fun `valid packets feed 960-byte payload directly to initialized AudioOutput`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val fakeOutput = FakeAudioOutput(shouldSucceedInit = true)
        val receiver = UdpReceiver(scope) { fakeOutput }

        val initResult = fakeOutput.initializeAndStart()
        assertTrue(initResult.initialized)
        setActiveAudioOutput(receiver, fakeOutput)

        val expectedPayload = ByteArray(960) { index -> (index and 0xFF).toByte() }
        val datagram = buildDatagram(expectedPayload)

        invokeProcessPacket(receiver, datagram)

        val stats = receiver.statsFlow.value
        assertEquals(1L, stats.packetsReceived)
        assertEquals(0L, stats.invalidPackets)
        assertTrue(stats.audioTrackInitialized)
        assertEquals(AudioTrackState.PLAYING, stats.audioTrackState)
        assertEquals(1L, stats.playbackPacketsSubmitted)
        assertEquals(960L, stats.playbackBytesSubmitted)
        assertEquals(1, fakeOutput.writtenPayloads.size)
        assertArrayEquals(expectedPayload, fakeOutput.writtenPayloads[0])

        // Invalid datagram must not be submitted to AudioOutput
        invokeProcessPacket(receiver, ByteArray(100))
        assertEquals(1, fakeOutput.writtenPayloads.size)
        assertEquals(1L, receiver.statsFlow.value.playbackPacketsSubmitted)

        scope.cancel()
    }

    @Test
    fun `uninitialized AudioOutput does not receive audio writes`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val fakeOutput = FakeAudioOutput(shouldSucceedInit = false)
        val receiver = UdpReceiver(scope) { fakeOutput }

        val initResult = fakeOutput.initializeAndStart()
        assertFalse(initResult.initialized)
        setActiveAudioOutput(receiver, fakeOutput)

        val datagram = buildDatagram(ByteArray(960))
        invokeProcessPacket(receiver, datagram)

        val stats = receiver.statsFlow.value
        assertEquals(1L, stats.packetsReceived)
        assertFalse(stats.audioTrackInitialized)
        assertEquals(AudioTrackState.ERROR, stats.audioTrackState)
        assertEquals(0L, stats.playbackPacketsSubmitted)
        assertEquals(0L, stats.playbackBytesSubmitted)
        assertEquals(0, fakeOutput.writtenPayloads.size)

        scope.cancel()
    }

    @Test
    fun `stopListening stops active AudioOutput and updates state`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val fakeOutput = FakeAudioOutput(shouldSucceedInit = true)
        val receiver = UdpReceiver(scope) { fakeOutput }

        fakeOutput.initializeAndStart()
        setActiveAudioOutput(receiver, fakeOutput)
        receiver.stopListening()

        val stats = receiver.statsFlow.value
        assertEquals(1, fakeOutput.stopCalled)
        assertFalse(stats.audioTrackInitialized)
        assertEquals(AudioTrackState.STOPPED, stats.audioTrackState)

        scope.cancel()
    }
}
