# AudioFromPC

**Low-latency, real-time system audio streaming from Windows to Android over UDP.**

![Platform](https://img.shields.io/badge/transmitter-Windows%20%7C%20C%2B%2B-blue)
![Platform](https://img.shields.io/badge/receiver-Android%20%7C%20Kotlin-green)
![Transport](https://img.shields.io/badge/transport-UDP-orange)
![Tests](https://img.shields.io/badge/tests-18%20passed-brightgreen)
![Status](https://img.shields.io/badge/status-working%20prototype-yellow)

---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [System Architecture](#system-architecture)
- [Audio Format](#audio-format)
- [Protocol Specification](#protocol-specification)
- [Validation](#validation)
- [Diagnostics](#diagnostics)
- [Testing](#testing)
- [Network Observations](#network-observations)
- [Known Limitations](#known-limitations)
- [Roadmap](#roadmap)
- [Tech Stack](#tech-stack)
- [Motivation](#motivation)
- [Project Status](#project-status)

---

## Overview

AudioFromPC is a personal networking and audio-systems project that streams live system audio from a Windows PC to an Android device over a local network.

The transmitter captures audio with **WASAPI loopback**, packetizes the PCM data into a **custom binary protocol**, and sends it over **UDP**. The Android receiver validates each packet, reconstructs the stream, and plays it back in real time using **AudioTrack**.

The goal was to explore low-latency audio transport, packet-based communication, and real-time playback, while keeping the protocol simple and transparent.

## Features

### Windows Transmitter

- WASAPI loopback audio capture
- 48 kHz stereo PCM audio
- Custom UDP transport protocol
- Sequence tracking
- Sample-position tracking
- Session identification
- Real-time packet transmission

### Android Receiver

- UDP socket receiver
- Protocol validation and packet parsing
- Sequence tracking with duplicate and out-of-order detection
- PCM16 stereo extraction
- Real-time audio level metrics
- Playback via `AudioTrack`

## System Architecture

```
Windows PC
    │
    │  WASAPI Loopback
    ▼
PCM16 Stereo Audio
    │
    │  Packetization
    ▼
UDP Datagram
    │
    │  Wi-Fi / LAN
    ▼
Android Receiver
    │
    │  Protocol Validation
    ▼
PCM Extraction
    │
    │  AudioTrack
    ▼
Phone Speaker
```

## Audio Format

| Parameter         | Value         |
| ----------------- | ------------- |
| Sample rate       | 48 kHz        |
| Channels          | Stereo        |
| Encoding          | PCM16         |
| Endianness        | Little endian |
| Frames per packet | 240           |
| Payload size      | 960 bytes     |

### Packet Duration

Each packet carries 240 frames at 48,000 frames/second:

```
240 / 48,000 ≈ 5 ms
```

This works out to roughly 200 packets per second, or about 1.6 Mbit/s on the wire including headers (1,000 bytes × 200 packets/s).

## Protocol Specification

Each UDP datagram is **1000 bytes**: a **40-byte header** followed by a **960-byte PCM payload**.

### Header Layout

| Offset | Size | Field            | Notes                         |
| -----: | ---: | ---------------- | ----------------------------- |
|      0 |    4 | Magic            | ASCII `"AUDP"`                |
|      4 |    1 | Version          | Protocol version              |
|      5 |    1 | Header size      | Header length in bytes        |
|      6 |    2 | Flags            |                               |
|      8 |    8 | Session ID       | Identifies the stream session |
|     16 |    4 | Sequence number  | 32-bit, wraps around          |
|     20 |    8 | Sample position  | Position in the audio stream  |
|     28 |    8 | Sender timestamp |                               |
|     36 |    2 | Payload size     | PCM payload length in bytes   |
|     38 |    2 | Reserved         |                               |
|     40 |  960 | PCM payload      | 240 stereo frames, PCM16 LE   |

## Validation

### Protocol Validation

The receiver validates the following on every packet and rejects and counts any that fail:

- Magic value
- Version
- Datagram size
- Header size
- Flags
- Payload size
- Reserved field
- Sample-position alignment

### Sequence Validation

The receiver tracks:

- Highest sequence number seen
- Duplicate packets
- Out-of-order packets

Wraparound behavior for 32-bit sequence numbers has been tested.

### PCM Validation

Verified behaviors:

- PCM16 signed samples
- Little-endian decoding
- Stereo `LRLR` interleaving
- Frame-count consistency
- RMS calculation
- Peak detection
- Average amplitude measurement

## Diagnostics

The Android receiver exposes live diagnostics:

| Category   | Metrics                                                                                       |
| ---------- | --------------------------------------------------------------------------------------------- |
| Packets    | Received, invalid, duplicate, out-of-order                                                    |
| Stream     | Session ID, sequence number, sample position, sender timestamp, bytes received                |
| Audio      | RMS level, peak level, average absolute amplitude                                             |
| Playback   | `AudioTrack` state, playback packet counters                                                  |

## Testing

### Unit Tests

Coverage includes:

- Header parsing
- Protocol validation
- Invalid packet detection
- Sequence wraparound
- PCM extraction
- Amplitude calculations
- Playback integration

**Current status: 18 passed, 0 failed.**

### Real Device Validation

Tested end to end on real hardware (Windows PC → Android phone). Verified:

- ✅ Packet reception
- ✅ Protocol parsing
- ✅ PCM extraction
- ✅ Audio level monitoring
- ✅ `AudioTrack` playback
- ✅ End-to-end audio reproduction

## Network Observations

| Network                | Observed behavior                                                                                           |
| ---------------------- | ----------------------------------------------------------------------------------------------------------- |
| **5 GHz Wi-Fi**        | Stable playback, minimal audible artifacts, very low packet disorder, consistent synchronization. Performance stayed good even with weak signal. |
| **2.4 GHz Wi-Fi**      | Increased packet jitter, occasional out-of-order delivery, audible artifacts under some network conditions. |
| **Device hotspots**    | Good performance and reduced contention compared to shared networks (tested with laptop and mobile hotspots). |

## Known Limitations

The current design deliberately favors simplicity and low latency. The following are **not yet implemented**:

- Jitter buffer
- Packet reordering buffer
- Packet loss concealment
- Adaptive buffering
- Resampling
- Compression (Opus, AAC, etc.)
- Clock synchronization
- Latency compensation

As a result, playback quality may degrade on networks with significant jitter or packet reordering.

## Roadmap

**Playback stability**
- [ ] Fixed-size jitter buffer
- [ ] Packet reordering queue
- [ ] Packet loss handling

**Measurement**
- [ ] End-to-end latency instrumentation
- [ ] Network RTT monitoring
- [ ] Playback buffer occupancy visualization

**Transmitter**
- [ ] Dedicated desktop UI
- [ ] Audio device selection
- [ ] Stream statistics dashboard

**Audio enhancements**
- [ ] Optional Opus codec mode
- [ ] Adaptive buffering
- [ ] Sample-rate conversion

## Tech Stack

| Area        | Technologies                                                        |
| ----------- | ------------------------------------------------------------------- |
| Windows     | C++, WASAPI loopback, Winsock UDP                                   |
| Android     | Kotlin, Coroutines, StateFlow, Jetpack Compose, `AudioTrack`        |
| Networking  | UDP, custom binary protocol, IPv4 LAN                               |

## Motivation

AudioFromPC was built to explore practical applications of:

- Digital signal processing
- Audio systems
- Computer networks
- Communication systems
- Real-time streaming
- Protocol design

and to build a complete end-to-end system from scratch.

## Project Status

**Working prototype.** End-to-end streaming and playback have been demonstrated on physical hardware:

```
Windows System Audio
         ↓
    UDP Transport
         ↓
   Android Playback
         ↓
  Real-Time Monitoring
```
