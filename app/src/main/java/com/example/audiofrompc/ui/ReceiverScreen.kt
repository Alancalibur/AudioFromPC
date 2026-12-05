package com.example.audiofrompc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.audiofrompc.model.AudioTrackState
import com.example.audiofrompc.model.ReceiverStatus
import java.util.Locale

@Composable
fun ReceiverScreen(viewModel: MainViewModel) {
    val stats by viewModel.stats.collectAsState()
    var portInput by remember { mutableStateOf(stats.listeningPort.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "PC Audio Transport Validator",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        // Control Panel
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it },
                        label = { Text("UDP Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = stats.status != ReceiverStatus.LISTENING
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    val isListening = stats.status == ReceiverStatus.LISTENING
                    Button(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 50000
                            viewModel.toggleListening(port)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(if (isListening) "Stop" else "Start")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = { viewModel.resetStats() }) {
                        Text("Reset Statistics")
                    }
                }
            }
        }

        // Live Statistics Display Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val statusText = when (stats.status) {
                    ReceiverStatus.LISTENING -> "Listening on port ${stats.listeningPort}"
                    ReceiverStatus.STOPPED -> "Stopped"
                    ReceiverStatus.ERROR -> "Error: ${stats.lastError ?: "Unknown"}"
                }
                val statusColor = when (stats.status) {
                    ReceiverStatus.LISTENING -> Color(0xFF2E7D32)
                    ReceiverStatus.STOPPED -> Color.Gray
                    ReceiverStatus.ERROR -> Color.Red
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Status: ",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                HorizontalDivider()

                // Required Statistics
                StatRow("Packets Received:", "${stats.packetsReceived}")
                StatRow("Invalid Packets:", "${stats.invalidPackets}", isAlert = stats.invalidPackets > 0)
                StatRow("Duplicates:", "${stats.duplicates}", isAlert = stats.duplicates > 0)
                StatRow("Out Of Order:", "${stats.outOfOrder}", isAlert = stats.outOfOrder > 0)

                HorizontalDivider()

                // Session ID, Sequence, Sample Position
                StatRow("Session ID:", if (stats.sessionId != 0L) "0x${longToHex(stats.sessionId)} (${stats.sessionId})" else "None")
                StatRow("Sequence:", if (stats.highestSequence >= 0) "${stats.highestSequence}" else "N/A")
                StatRow("Sample Position:", if (stats.highestSamplePosition >= 0) "${stats.highestSamplePosition}" else "N/A")

                HorizontalDivider()

                // Additional Protocol Information
                StatRow("Sender Timestamp (ns):", if (stats.senderTimestampNs != 0L) "${stats.senderTimestampNs}" else "N/A")
                StatRow("Total Data Received:", formatBytes(stats.bytesReceived))

                if (stats.lastError != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Last Error: ${stats.lastError}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // PCM16 Stereo Extraction Verification Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "PCM16 Stereo Extraction",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )

                HorizontalDivider()

                StatRow("Frames / Packet:", if (stats.packetsReceived > 0) "${stats.pcmFrameCount}" else "N/A")
                StatRow(
                    "Peak Level:",
                    "${formatLevel(stats.peakLevel)} (${stats.peakRaw})"
                )
                StatRow(
                    "RMS Level:",
                    "${formatLevel(stats.rmsLevel)} (${formatRaw(stats.rmsRaw)})"
                )
                StatRow(
                    "Avg Abs Amplitude:",
                    "${formatLevel(stats.avgAbsAmplitude)} (${formatRaw(stats.avgAbsRaw)})"
                )

                HorizontalDivider()

                StatRow(
                    "Left (Peak / RMS / Avg):",
                    "${formatLevel(stats.leftPeakLevel)} / ${formatLevel(stats.leftRmsLevel)} / ${formatLevel(stats.leftAvgAbsAmplitude)}"
                )
                LinearProgressIndicator(
                    progress = { stats.leftRmsLevel.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )

                StatRow(
                    "Right (Peak / RMS / Avg):",
                    "${formatLevel(stats.rightPeakLevel)} / ${formatLevel(stats.rightRmsLevel)} / ${formatLevel(stats.rightAvgAbsAmplitude)}"
                )
                LinearProgressIndicator(
                    progress = { stats.rightRmsLevel.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )

                StatRow(
                    "First Frame (L, R):",
                    if (stats.packetsReceived > 0) "${stats.sampleLeft0}, ${stats.sampleRight0}" else "N/A"
                )
            }
        }

        // AudioTrack Playback Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "AudioTrack Playback (48 kHz Stereo PCM16)",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )

                HorizontalDivider()

                StatRow(
                    "AudioTrack Initialized:",
                    if (stats.audioTrackInitialized) "Yes" else "No",
                    isAlert = stats.audioTrackState == AudioTrackState.ERROR
                )
                StatRow(
                    "AudioTrack State:",
                    stats.audioTrackState.label,
                    isAlert = stats.audioTrackState == AudioTrackState.ERROR
                )
                StatRow(
                    "Playback Packets Submitted:",
                    "${stats.playbackPacketsSubmitted}"
                )
                StatRow(
                    "Playback Bytes Submitted:",
                    "${stats.playbackBytesSubmitted} (${formatBytes(stats.playbackBytesSubmitted)})"
                )
            }
        }

        // Protocol Info Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Expected Protocol Spec",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "AUDP Header (40B Big-Endian) • PCM16 Stereo (960B) • Datagram (1000B) • 240 frames/pkt",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatRow(
    label: String,
    value: String,
    isAlert: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = if (isAlert) Color.Red else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun longToHex(value: Long): String {
    return java.lang.Long.toHexString(value).uppercase()
}

private fun formatLevel(level: Double): String {
    return String.format(Locale.US, "%.4f", level)
}

private fun formatRaw(raw: Double): String {
    return String.format(Locale.US, "%.1f", raw)
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.2f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
