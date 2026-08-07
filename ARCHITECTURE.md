# SyncPlay — Technical Architecture Document

## 1. Architectural Philosophy

SyncPlay avoids streaming raw audio buffers over the wireless link. Instead:
- **Audio Decoding:** Stays 100% local to each device using Media3 ExoPlayer.
- **Inter-Device Transport:** A tiny stream of monotonic clock synchronization and control messages travel over a direct Wi-Fi Direct (P2P) or local mDNS TCP socket.
- **Synchronization Engine:** Reconciles relative clock offsets and micro-nudges playback speed ($1.0 \pm 0.02\times$) to keep devices aligned within <500ms drift.

---

## 2. Technology Stack

| Layer | Technology | Purpose |
|---|---|---|
| **UI** | Jetpack Compose + Material3 | Modern, responsive dark glassmorphic UI |
| **Playback Engine** | Media3 ExoPlayer | Local audio decode, gapless playback, micro speed adjustments |
| **Local Database** | Room | Audio metadata index, playlists, paired device history |
| **Dependency Injection** | Hilt | Low-boilerplate singleton & viewmodel injection |
| **Network Transport** | Wi-Fi Direct (`WifiP2pManager`) + mDNS LAN (`NsdManager`) | Peer discovery & low-latency TCP control socket |
| **Serialization** | Kotlinx Serialization | JSON/CBOR polymorphic wire protocol framing |
| **Foreground Service** | Media3 `MediaSessionService` | Background execution with `mediaPlayback` type |

---

## 3. Clock Synchronization & Drift Math

### Monotonic Logical Clock
Devices maintain timeline alignment using `System.nanoTime()` (monotonic, immune to wall-clock changes).

### Cristian's NTP-Style 4-Timestamp Exchange
Every 2s, devices exchange `SyncPing` and `SyncPong` packets:
- $t_1$: Local send time
- $t_2$: Remote receive time
- $t_3$: Remote transmit time
- $t_4$: Local receive time

$$\text{RTT} = (t_4 - t_1) - (t_3 - t_2)$$
$$\text{Offset} = \frac{(t_2 - t_1) + (t_3 - t_4)}{2}$$

The estimated offset is smoothed using an Exponential Moving Average ($\alpha = 0.3$) to dampen network jitter:
$$\text{Offset}_{\text{EMA}} = \text{Offset}_{\text{prev}} + \alpha \cdot (\text{Offset}_{\text{sample}} - \text{Offset}_{\text{prev}})$$

### Two-Tier Playback Drift Correction
Every 3s, the host broadcasts a `Heartbeat`. The guest evaluates position drift ($\Delta_{\text{drift}} = \text{Expected} - \text{Actual}$):
1. **$|\Delta_{\text{drift}}| \le 30\text{ms}$:** Perfect alignment. Playback speed = $1.0\times$.
2. **$30\text{ms} < |\Delta_{\text{drift}}| \le 250\text{ms}$:** Micro speed adjustment ($1.0 \pm 0.02\times$) via `ExoPlayer.setPlaybackSpeed()`.
3. **$|\Delta_{\text{drift}}| > 250\text{ms}$:** Hard seek to target position and re-anchor.

---

## 4. System Component Structure

```
com.syncplay.app/
 ├── app/
 │    ├── MainActivity.kt               # Jetpack Compose Shell & Navigation
 │    └── theme/                        # Glassmorphism dark mode theme
 │
 ├── core/
 │    ├── database/                     # Room Entities (Track, PairedDevice, QueueItem) & DAOs
 │    ├── media/                        # PlaybackManager, BtLatencyManager, AcousticCalibrator
 │    └── di/                           # Hilt Database & Media modules
 │
 ├── sync/
 │    ├── clock/                        # ClockSyncManager (NTP offset math & EMA filter)
 │    ├── connection/                   # ConnectionManager, NsdManagerWrapper, StarTopologyManager
 │    ├── protocol/                     # SyncMessage wire serialization models
 │    ├── transfer/                     # FileTransferManager (opportunistic P2P chunk transfer)
 │    └── coordinator/                  # SyncCoordinator (drift monitor & PLAY_AT scheduling)
 │
 ├── service/
 │    └── PlaybackForegroundService.kt  # MediaSession & Foreground Service
 │
 └── feature/
      ├── library/                      # MusicLibraryRepository & Library UI
      ├── lyrics/                       # LrcParser & lyric synchronization engine
      ├── visualizer/                   # AudioSpectrumBars 64-band visualizer
      ├── queue/                        # QueueCoordinator & shared voting UI
      ├── pairing/                      # P2P, mDNS LAN & Star Topology pairing UI
      ├── nowplaying/                   # Now Playing player & vinyl animation UI
      └── settings/                     # Acoustic mic calibration UI
```

---

## 5. Network Protocol Messages

All wire packets are serialized via Kotlinx Serialization (`SyncMessage`):

- `SyncPing(t1LocalNano)` / `SyncPong(t1, t2, t3)`: Clock offset measurement.
- `LoadTrack(trackId, title, artist, duration, hash, fileSizeBytes)`: Metadata handshake.
- `PlayAt(trackId, startPositionMs, targetClockNano)`: Scheduled start at future clock instant.
- `PauseAt(targetClockNano)` / `SeekTo(targetPositionMs, targetClockNano)`: Control commands.
- `Heartbeat(trackId, positionMs, clockTimeNano, playbackSpeed)`: Continuous drift monitoring.
- `AddToQueue(...)` / `VoteQueueTrack(...)` / `SyncQueueState(...)`: Shared queue voting.
- `RequestFileChunk(...)` / `FileChunkResponse(...)`: P2P file transfer.

---

## 6. Testing

- **Unit Tests (`app/src/test/`):**
  - `ClockSyncManagerTest.kt`: Validates NTP offset math and monotonic clock conversions.
  - `SyncCoordinatorTest.kt`: Validates micro speed adjustments and hard seek thresholds.
  - `ProtocolSerializerTest.kt`: Validates wire serialization encoding/decoding.
  - `CrashResilienceTest.kt`: Validates malformed JSON fuzzing, `C.TIME_UNSET` safety & speed bounds.
  - `LrcParserTest.kt`: Validates lyric timestamp line matching.
  - `QueueCoordinatorTest.kt`: Validates queue sorting by votes and timestamps.

- **Instrumented Integration Tests (`app/src/androidTest/`):**
  - `SyncPlayIntegrationTest.kt`: End-to-end P2P clock sync and playback scheduling verification.
