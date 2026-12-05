# AudioFromPC - Android UDP Audio Receiver

An Android application built with Kotlin, Coroutines, and Jetpack Compose for receiving low-latency real-time PCM audio streams from a PC via UDP datagrams.

---

## 🚀 What's New / Comparison with Original Repository

Compared to the initial commit of [Alancalibur/AudioFromPC](https://github.com/Alancalibur/AudioFromPC), this updated version transitions the project from a purely diagnostic network packet logger into a fully functional **real-time low-latency audio receiver and playback engine**.

### Summary of Enhancements

| Feature | Base Commit (`506f920`) | Current Version |
| :--- | :--- | :--- |
| **Audio Playback** | ❌ None (Network transport stats only) | ✅ **Live 48 kHz Stereo AudioTrack Playback Engine** |
| **PCM Decoding** | ❌ Raw byte buffer tracking | ✅ **PCM16 Little-Endian Extraction & Verification** |
| **Audio Level Metering** | ❌ None | ✅ **Real-Time Peak, RMS, & Channel VU Metering** |
| **Playback Stats UI** | ❌ Transport stats only | ✅ **Dedicated PCM Extraction & AudioTrack Status Cards** |
| **Testing** | ⚠️ Basic parser unit tests | ✅ **Full Unit Test Suite (AudioTrack output & PCM Extractor)** |

---

## 🎧 Architecture & Features

### 1. Low-Latency Audio Playback (`com.example.audiofrompc.audio`)
- **`AudioOutput` Interface**: Abstraction layer for audio output hardware lifecycle (`initializeAndStart`, `write`, `stop`, `release`).
- **`AndroidAudioTrackOutput`**: High-performance streaming `AudioTrack` configured for **48 kHz, 16-bit PCM, Stereo**.
- **Thread Safety**: Synchronized playback lifecycle preventing race conditions between socket coroutines and UI updates.

### 2. PCM16 Extraction & Metering (`com.example.audiofrompc.parser.PcmSampleExtractor`)
- Extracts 16-bit signed little-endian PCM stereo samples (240 frames / 960 bytes per packet).
- Calculates per-channel (Left / Right) and overall audio metrics:
  - **Peak Level**: Peak sample magnitude (raw & normalized `0.0` - `1.0`).
  - **RMS Level**: Root Mean Square signal energy.
  - **Average Absolute Amplitude**: Overall signal level.

### 3. Jetpack Compose Real-Time UI (`com.example.audiofrompc.ui`)
- **Transport Statistics**: Live packet count, bitrate, sequence tracking, duplicate detection, and out-of-order stats.
- **PCM16 Stereo Extraction Card**: Visual representation of audio signal energy with live dual-channel `LinearProgressIndicator` level bars.
- **AudioTrack Playback Card**: Displays initialization state, active state (`PLAYING`, `PAUSED`, `STOPPED`, `ERROR`), and submitted playback statistics.

---

## 📡 Protocol Specification

- **Transport**: UDP IPv4 / IPv6
- **Default Port**: `4000`
- **Datagram Size**: `1000` bytes (Fixed)
  - **Header**: `40` bytes
    - Magic Bytes: `0x41 0x55 0x44 0x4F` ("AUDO")
    - Version: `0x01`
    - Channels: `2` (Stereo)
    - Bit Depth: `16` bit PCM
    - Sample Rate: `48,000` Hz
    - Sequence Number: 64-bit Big-Endian UInt
    - Sample Position: 64-bit Big-Endian UInt
    - Timestamp: 64-bit Big-Endian UInt (nanoseconds)
    - Session ID: 64-bit Big-Endian UInt
  - **Payload**: `960` bytes (240 stereo frames = 5 ms at 48 kHz)

---

## 🧪 Testing

Run unit tests via Gradle:
```bash
./gradlew test
```

Included unit test coverage:
- `PacketParserTest`: Validates 40-byte binary header parsing & error conditions.
- `PcmSampleExtractorTest`: Validates PCM16 Little-Endian sample decoding, stereo channel separation, and RMS/Peak metric calculations.
- `SequenceWraparoundTest`: Verifies 32-bit/64-bit sequence difference checks.
- `UdpReceiverPlaybackTest`: Tests end-to-end integration between UDP packet reception and `AudioOutput`.

---

## 🛠 Tech Stack

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose (Material 3)
- **Concurrency**: Kotlin Coroutines & `StateFlow`
- **Audio System**: Android Native `AudioTrack` API (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`)
- **Target SDK**: Android 35 (Minimum SDK 24)
