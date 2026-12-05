package com.example.audiofrompc.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audiofrompc.audio.AndroidAudioTrackOutput
import com.example.audiofrompc.model.ReceiverStats
import com.example.audiofrompc.model.ReceiverStatus
import com.example.audiofrompc.net.UdpReceiver
import kotlinx.coroutines.flow.StateFlow

class MainViewModel : ViewModel() {

    private val udpReceiver = UdpReceiver(
        scope = viewModelScope,
        audioOutputFactory = { AndroidAudioTrackOutput() }
    )

    val stats: StateFlow<ReceiverStats> = udpReceiver.statsFlow

    init {
        startListening(50000)
    }

    fun startListening(port: Int) {
        udpReceiver.startListening(port)
    }

    fun stopListening() {
        udpReceiver.stopListening()
    }

    fun toggleListening(port: Int) {
        if (stats.value.status == ReceiverStatus.LISTENING) {
            stopListening()
        } else {
            startListening(port)
        }
    }

    fun resetStats() {
        udpReceiver.resetStats()
    }

    override fun onCleared() {
        super.onCleared()
        udpReceiver.stopListening()
    }
}
