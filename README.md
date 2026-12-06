Absolutely. Since this is a personal engineering project, I'd write the README like a real GitHub project rather than a university report.

AudioFromPC

Low-latency real-time audio streaming from Windows to Android over UDP.

Overview

AudioFromPC is a personal networking and audio systems project that streams live system audio from a Windows PC to an Android device over a local network.

The project captures audio using Windows WASAPI loopback capture, packetizes the PCM audio into a custom binary protocol, transmits the stream via UDP, and reconstructs and plays the audio on Android using AudioTrack.

The primary objective was to explore low-latency audio transport, networking, packet-based communication, and real-time playback while keeping the protocol simple and transparent.

Features
Windows Transmitter
WASAPI loopback audio capture
48 kHz stereo PCM audio
Custom UDP transport protocol
Sequence tracking
Sample-position tracking
Session identification
Real-time packet transmission
Android Receiver
UDP socket receiver
Protocol validation
Packet parsing
Sequence tracking
Duplicate detection
Out-of-order detection
PCM16 stereo extraction
Real-time audio level metrics
Audio playback using AudioTrack
Diagnostics
Packets received
Invalid packets
Duplicate packets
Out-of-order packets
Session ID
Sequence number
Sample position
Sender timestamp
Bytes received
Audio RMS level
Peak level
Average absolute amplitude
AudioTrack state
Playback packet counters
System Architecture
Windows PC
    │
    │ WASAPI Loopback
    ▼
PCM16 Stereo Audio
    │
    │ Packetization
    ▼
UDP Datagram
    │
    │ Wi‑Fi / LAN
    ▼
Android Receiver
    │
    │ Protocol Validation
    ▼
PCM Extraction
    │
    │ AudioTrack
    ▼
Phone Speaker

Audio Format
Parameter	ValueSample Rate	48 kHz
Channels	Stereo
Encoding	PCM16
Endianness	Little Endian
Frames Per Packet	240
Payload Size	960 bytes
Packet Duration

Each packet contains:

240 frames


At:

48,000 frames/second


Packet duration:

240 / 48,000
≈ 5 ms

Protocol
Datagram Size
1000 bytes

Header
40 bytes

PCM Payload
960 bytes

Header Layout
Offset  Size  Field

0       4     Magic ("AUDP")
4       1     Version
5       1     Header Size
6       2     Flags
8       8     Session ID
16      4     Sequence Number
20      8     Sample Position
28      8     Sender Timestamp
36      2     Payload Size
38      2     Reserved
40      960   PCM Payload

Validation Performed
Protocol Validation

Receiver validates:

Magic value
Version
Datagram size
Header size
Flags
Payload size
Reserved field
Sample-position alignment

Invalid packets are rejected and tracked.

Sequence Validation

Receiver tracks:

Highest sequence number
Duplicate packets
Out-of-order packets

Wraparound behavior for 32-bit sequence numbers has been tested.

PCM Validation

Verified:

PCM16 signed samples
Little-endian decoding
Stereo LRLR interleaving
Frame count consistency
RMS calculation
Peak detection
Average amplitude measurement
Testing
Unit Tests

Test coverage includes:

Header parsing
Protocol validation
Invalid packet detection
Sequence wraparound
PCM extraction
Amplitude calculations
Playback integration

Current test status:

18 passed
0 failed

Real Device Validation

The project has been tested on:

Windows PC
    ↓
Android Phone


using actual hardware.

Verified:

✅ Packet reception

✅ Protocol parsing

✅ PCM extraction

✅ Audio level monitoring

✅ AudioTrack playback

✅ End-to-end audio reproduction

Network Observations
5 GHz Wi‑Fi

Observed:

Stable playback
Minimal audible artifacts
Very low packet disorder
Consistent synchronization

Performance remained good even under weak signal conditions.

2.4 GHz Wi‑Fi

Observed:

Increased packet jitter
Occasional out-of-order delivery
Audible artifacts under some network conditions
Device Hotspots

Testing with laptop and mobile hotspots showed good performance and reduced contention compared to shared networks.

Known Limitations

Current design intentionally prioritizes simplicity and low latency.

Not currently implemented:

Jitter buffer
Packet reordering buffer
Packet loss concealment
Adaptive buffering
Resampling
Compression (Opus/AAC/etc.)
Clock synchronization
Latency compensation

As a result, performance may vary under networks exhibiting significant packet jitter or packet reordering.

Future Improvements
Playback Stability
Fixed-size jitter buffer
Packet reordering queue
Packet loss handling
Measurement
End-to-end latency instrumentation
Network RTT monitoring
Playback buffer occupancy visualization
Transmitter
Dedicated desktop UI
Audio device selection
Stream statistics dashboard
Audio Enhancements
Optional Opus codec mode
Adaptive buffering
Sample-rate conversion
Technologies Used
Windows
C++
WASAPI Loopback
Winsock UDP
Android
Kotlin
Coroutines
StateFlow
Jetpack Compose
AudioTrack
Networking
UDP
Custom Binary Protocol
IPv4 LAN Communication
Project Motivation

The project was created to explore practical applications of:

Digital Signal Processing
Audio Systems
Computer Networks
Communication Systems
Real-Time Streaming
Protocol Design

while building a complete end-to-end system from scratch.

Project Status
Status: Working Prototype


Current capability:

Windows System Audio
           ↓
      UDP Transport
           ↓
    Android Playback
           ↓
   Real-Time Monitoring


End-to-end streaming and playback have been successfully demonstrated on physical hardware. 🚀
