# SyncPlay 🎵
> Cross-Device Synchronized Music Player for Android

**SyncPlay** is an offline-first Android music player built with Jetpack Compose, Media3 (ExoPlayer), Room Database, Hilt, and Kotlin Coroutines. It plays the same track across multiple paired phones in sample-accurate sync (<30ms drift), with each device outputting audio independently to its own Bluetooth earbuds or speakers.

---

## 💡 Why SyncPlay?

- **Share Music Privately:** Listen to the exact same track with friends on separate Bluetooth headphones—ideal for shared walks, silent discos, or gym sessions.
- **Local HTTP Audio Streaming & Local Files:** Stream audio bytes directly over local Wi-Fi from the Host device or play matching local files seamlessly.
- **100% Offline & Account-Free:** Works anywhere without internet, cellular data, cloud servers, or user sign-ups.

---

## ⚡ Key Features & Innovations

### 🌐 Real-Time Local HTTP Audio Streaming
- **`LocalAudioStreamServer` (Port 8890)**: Host device serves raw audio bytes over HTTP local LAN directly to guest devices in real time.
- **Temporary Stream Cache**: Guest devices cache streamed audio in `cacheDir/stream_cache/` and can clear stream cache anytime via Settings.

### 🔒 Host Control Locking & Guest Queue Requests
- **Host Master Control**: Playback, Pause, Seek, Next, and Previous controls are managed by the Host device. Guest devices display a `🔒 Controlled by Host` badge.
- **Guest 1-Song Request Rate Limit**: Guests can request 1 song at a time in the shared Queue. Host has `[Accept / Play Now]` and `[Remove]` controls to manage the queue.

### 💬 Intra-Network Group Chat (WhatsApp-Style)
- **Real-Time P2P Chat**: Send and receive instant text messages inside the Queue tab over local P2P network (`SyncMessage.GroupChatMessage`).
- **Persistent Chat History**: All messages are stored permanently in Room Database (`ChatMessageEntity`), preserving chat history across app restarts.

### 📅 Custom Session Naming & Calendar History Rewind
- **Custom Session Titles**: Host can name or rename active listening sessions (e.g., *"Friday Acoustic Party 🎉"*).
- **Calendar History Rewind**: Permanent session history (`SessionHistoryEntity` & `SessionTrackHistoryEntity`) allows users to select any past date and view sessions joined and songs played.

### 📱 Custom Device Naming & Handshake Dialog
- **Hardware Identity**: Auto-detects device model (e.g., *"Redmi Note 7 Pro"*, *"Realme GT 7T"*) with editable custom device name.
- **Pair Request Dialog**: Host receives an interactive Compose `AlertDialog` ("Accept" / "Decline") when a guest requests pairing.
- **Batch "Pair All"**: Single-click button on Host to invite all discovered LAN devices simultaneously.

### ⏱️ Sub-30ms Monotonic Clock Synchronization
- **Micro-Speed Auto-Correction**: Subtle, imperceptible speed nudges ($1.0 \pm 0.02\times$) continuously correct audio drift without audible jumps.
- **Acoustic Mic Auto-Calibration**: Built-in microphone chirp measurement automatically compensates for earbud-specific A2DP latency.

---

## 📖 App Architecture & Tabs

1. **Library Tab**: Browse local music library with instant search, track selection, re-sync scanner button, and guest request integration.
2. **Now Playing Tab**: Animated vinyl album art, 32-band spectrum visualizer, synchronized LRC lyrics, lock status badge, and P2P song download request button.
3. **Queue Tab**: Real-time collaborative voting queue, Host control buttons (`Play Now`/`Remove`), intra-network group chat, and Calendar History Rewind.
4. **Sync P2P Tab**: Wi-Fi Direct and mDNS LAN discovery, custom device identity card, Star Topology (3+) guest list, and batch *"Pair All"* button.
5. **Settings Tab**: File debug logging toggle (`syncplay_debug.log`), log file viewer/copy, temporary stream audio cache clearing, and acoustic mic calibration.

---

## 🧪 Comprehensive Unit & Integration Test Suite

SyncPlay includes full unit test coverage using JUnit 4 and Mockito:

```bash
# Run all unit and integration tests
JAVA_HOME=/path/to/jdk-17 ./gradlew test
```

- `DeviceNameManagerTest`: Verifies hardware model auto-detection, custom device naming, whitespace trimming, and JVM null safety.
- `ProtocolSerializerTest`: Verifies serialization of `Handshake`, `ConnectionRequest`, `ConnectionResponse`, `LoadTrack`, `PlayAt`, `PauseAt`, `SeekTo`, and `GroupChatMessage`.
- `NowPlayingViewModelTest`: Verifies Next/Previous track skipping, position-based seeking, and Host control locking.
- `ConnectionManagerTest`: Verifies connection state transitions, discovery state retention across tab navigation, and disconnect cleanups.
- `SyncCoordinatorTest`: Verifies 0ms standalone instant play, position reset prevention (`isSameTrack`), and drift speed tier corrections.

---

## 📦 Automated Releases

SyncPlay uses GitHub Actions for zero-effort automated builds.

Whenever a version tag is pushed:
```bash
git tag v1.2.0
git push origin v1.2.0
```
GitHub Actions automatically compiles the production APK and attaches it to a new GitHub Release.

---

## 📜 Version Changelog

For complete version-by-version release history, see [CHANGELOG.md](CHANGELOG.md).
